package com.vueo.tv.core

import com.vueo.shared.core.storage.RecommendationEngine
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.vueo.shared.core.extensions.AddonInstallationIdentity
import com.vueo.shared.core.extensions.CatalogDiscoveryCache
import com.vueo.shared.core.extensions.StremioAddonExtension
import com.vueo.shared.core.extensions.UnifiedMediaEngine
import com.vueo.shared.core.home.HomeCatalogPolicy
import com.vueo.shared.core.enrichment.MediaRating
import com.vueo.shared.core.enrichment.MdblistClient
import com.vueo.shared.core.dna.UserDnaEngine
import com.vueo.shared.core.dna.UserDnaPreferences
import com.vueo.shared.core.media.CatalogRow
import com.vueo.shared.core.media.EpisodeItem
import com.vueo.shared.core.media.MediaItem
import com.vueo.shared.core.media.MediaTypePolicy
import com.vueo.shared.core.media.SubtitleTrack
import com.vueo.shared.core.plugin.PluginSourceEngine
import com.vueo.shared.core.plugin.PluginStore
import com.vueo.shared.core.plugin.PluginRepositoryDescriptor
import com.vueo.shared.core.plugin.PluginRepositoryManager
import com.vueo.shared.core.plugin.PluginRepositoryRefreshSummary
import com.vueo.shared.core.plugin.PluginHealthStore
import com.vueo.shared.core.plugin.ProviderCodeSyncManager
import com.vueo.shared.core.recommendation.RelatedContentOrchestrator
import com.vueo.shared.core.source.SourceDiscoveryCache
import com.vueo.shared.core.source.SourceDiscoveryEngine
import com.vueo.shared.core.source.SourceDiscoveryRequest
import com.vueo.shared.core.storage.LibraryStore
import com.vueo.shared.core.storage.PlaybackStore
import com.vueo.shared.core.storage.ProfileStore
import com.vueo.shared.core.storage.SettingsStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Semaphore
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect

/**
 * New TV runtime. It deliberately mirrors Mobile's proven runtime boundaries
 * instead of depending on any legacy TV repositories/stores.
 */
class TvRuntime(context: Context) {
    private val appContext = context.applicationContext

    val content = TvContentPreferences(appContext)
    val profileStore = ProfileStore(appContext)
    val engine = UnifiedMediaEngine { profileStore.kidsAgeLimit() }
    // Match Mobile's proven Shared Core store semantics. TV is a separate
    // application sandbox, so these names do not couple TV to the Mobile app;
    // they simply remove legacy TV-specific storage behavior.
    val libraryStore = LibraryStore(
        context = appContext,
        profileStore = profileStore,
    )
    val playbackStore = PlaybackStore(
        context = appContext,
        profileStore = profileStore,
    )
    val settingsStore = SettingsStore(
        context = appContext,
        profileStore = profileStore,
    )
    val dnaPreferences = UserDnaPreferences(appContext)
    val dnaEngine = UserDnaEngine(libraryStore)
    val pluginStore = PluginStore(appContext)
    val pluginEngine = PluginSourceEngine(appContext, pluginStore)
    private val sourceDiscoveryEngine = SourceDiscoveryEngine(engine, pluginEngine, pluginStore)
    private val providerSync = ProviderCodeSyncManager(appContext)
    private val pluginRepositoryManager = PluginRepositoryManager(appContext)
    private val pluginHealthStore = PluginHealthStore(appContext)
    private val detailLibraryMutex = Mutex()

    // Cancelled requests waiting for local JSON never start another read.
    internal suspend fun <T> readDetailLibrary(block: () -> T): T = withContext(Dispatchers.IO) {
        detailLibraryMutex.withLock {
            currentCoroutineContext().ensureActive()
            val result = block()
            currentCoroutineContext().ensureActive()
            result
        }
    }

    private val addonLoadMutex = Mutex()

    @Volatile
    private var addonsPrepared = false
    val startupRepositoryRevision = MutableStateFlow(0)
    private val addonRevision = MutableStateFlow(0)
    private val homeLoadGate = Semaphore(4)
    private val homeViewportCatalogs = MutableStateFlow<List<String>>(emptyList())

    fun updateHomeCatalogViewport(rowKeys: List<String>) {
        homeViewportCatalogs.value = rowKeys.mapNotNull {
            it.takeIf { key -> key.startsWith("catalog:") }?.removePrefix("catalog:")
        }
    }
    private val catalogScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val catalogLoadLock = Any()
    private class HomeLoad(
        val configuration: String,
        val rows: MutableStateFlow<List<CatalogRow>>,
        val pendingRows: MutableStateFlow<List<CatalogRow>>,
        val eager: MutableStateFlow<Boolean>,
        val result: Deferred<List<CatalogRow>>,
    )
    private var homeLoad: HomeLoad? = null
    private val homeCachePrefs = appContext.getSharedPreferences("vueo_tv_home_freshness", Context.MODE_PRIVATE)
    private val homeStartedAt = SystemClock.elapsedRealtime()
    private val homePresented = AtomicBoolean(false)

    private fun signalAddonChange() = synchronized(addonRevision) {
        addonRevision.value = addonRevision.value + 1
    }

    fun traceHome(stage: String, count: Int = 0) {
        Log.d("VUEO_HOME", "stage=$stage elapsed_ms=${SystemClock.elapsedRealtime() - homeStartedAt} count=$count")
    }

    fun markHomePresented() {
        if (homePresented.compareAndSet(false, true)) traceHome("first_rows_presented")
    }

    private fun homeConfigurationKey(): String {
        val configuration = buildString {
            content.manifestUrls().sorted().forEach { append(it.trim()); append(':'); append(content.isAddonEnabled(it)); append('\n') }
            append(content.catalogOrder().joinToString("\n")); append('|')
            append(content.disabledCatalogKeys().sorted().joinToString("\n"))
        }
        return MessageDigest.getInstance("SHA-256").digest(configuration.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    /**
     * Startup-critical work only. Keep this path local so a slow addon can never
     * hold the launch screen. Network-backed addon preparation is deliberately
     * handled by [prepareAddonsInBackground] after the first app destination is shown.
     */
    fun boot() {
        profileStore.ensureDefaultProfile()
        content.seedDevelopmentDefaultsIfNeeded()
    }

    suspend fun restoreHomeCache() {
        val rows = CatalogDiscoveryCache.restoreHome(appContext)
        traceHome("cache_restored", rows.size)
    }

    fun cachedHomeRows(): List<CatalogRow> {
        val configuration = homeConfigurationKey()
        val partial = synchronized(catalogLoadLock) {
            homeLoad?.takeIf { it.configuration == configuration && !it.result.isCompleted }
                ?.rows?.value?.takeIf { it.isNotEmpty() }
        }
        return (partial ?: CatalogDiscoveryCache.home(allowStale = true))
            .orEmpty()
            .let(::visibleHomeRows)
            .let(engine::filterVisibleRows)
    }

    fun isHomeCatalogRuntimeReady(): Boolean = addonsPrepared

    suspend fun awaitConfiguredAddonsReady() {
        while (!addonsPrepared) {
            val observedRevision = addonRevision.value
            if (addonsPrepared) return
            addonRevision.first { it != observedRevision }
        }
    }

    suspend fun needsHomeRefresh(): Boolean = withContext(Dispatchers.Default) {
        // Called from Home/Search UI effects. Preference reads, hashing and any
        // concurrent cache handoff must never block the UI dispatcher.
        CatalogDiscoveryCache.home(allowStale = false).isNullOrEmpty() ||
            homeCachePrefs.getString("configuration", null) != homeConfigurationKey()
    }


    suspend fun prepareAddonsInBackground() {
        addonLoadMutex.lock()
        try {
            installConfiguredAddons()
        } finally {
            addonsPrepared = true
            signalAddonChange()
            traceHome("manifests_finished", engine.stremioAddons().size)
            addonLoadMutex.unlock()
        }
    }

    suspend fun prepareProvidersInBackground() {
        runCatching { pluginStore.seedDevelopmentDefaultsIfNeeded() }
        try {
            kotlinx.coroutines.coroutineScope {
                launch { providerSync.syncMissing(pluginStore.repositories()) }
                launch {
                    pluginRepositoryManager.refreshInstalledManifests()
                    startupRepositoryRevision.value++
                }
            }
            providerSync.syncMissing(pluginStore.repositories())
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Keep the installed repositories available when startup refresh fails.
        }
    }

    suspend fun homeRows(
        forceRefresh: Boolean = false,
        onPartial: ((List<CatalogRow>) -> Unit)? = null,
        onPending: ((List<CatalogRow>) -> Unit)? = null,
    ): List<CatalogRow> = coroutineScope {
        val configuration = homeConfigurationKey()
        val load = synchronized(catalogLoadLock) {
            homeLoad?.takeIf { it.configuration == configuration && !it.result.isCompleted }
                ?: run {
                    // Configuration changes must not publish an older load into cache.
                    homeLoad?.takeIf { it.configuration != configuration }?.result?.cancel()
                    val rows = MutableStateFlow(cachedHomeRows())
                    val pendingRows = MutableStateFlow<List<CatalogRow>>(emptyList())
                    val eager = MutableStateFlow(onPending == null || forceRefresh)
                    val result = catalogScope.async(start = CoroutineStart.LAZY) {
                        loadHomeRows(forceRefresh, eager, onPartial = { rows.value = it }, onPending = { pendingRows.value = it })
                    }
                    HomeLoad(configuration, rows, pendingRows, eager, result).also { homeLoad = it }
                }
        }
        // Callers such as Search need a complete catalogue without a Home viewport.
        if (onPending == null || forceRefresh) load.eager.value = true
        // Destination changes cancel only this subscriber, not the shared load.
        val publisher = if (onPartial != null) launch {
            load.rows.collect { if (it.isNotEmpty()) onPartial(it) }
        } else null
        val pendingPublisher = if (onPending != null) launch {
            load.pendingRows.collect { onPending(it) }
        } else null
        try {
            load.result.start()
            val rows = load.result.await()
            publisher?.cancelAndJoin()
            pendingPublisher?.cancelAndJoin()
            onPending?.invoke(emptyList())
            onPartial?.invoke(rows)
            rows
        } finally {
            publisher?.cancelAndJoin()
            pendingPublisher?.cancelAndJoin()
        }
    }

    private suspend fun loadHomeRows(
        forceRefresh: Boolean,
        eager: MutableStateFlow<Boolean>,
        onPartial: ((List<CatalogRow>) -> Unit)?,
        onPending: (List<CatalogRow>) -> Unit,
    ): List<CatalogRow> = coroutineScope {
        val configurationKey = homeConfigurationKey()
        val cachedConfiguration = homeCachePrefs.getString("configuration", null)
        val freshCached = CatalogDiscoveryCache.home(allowStale = false).orEmpty()
        if (!forceRefresh && freshCached.isNotEmpty() &&
            cachedConfiguration == configurationKey
        ) {
            traceHome("fresh_cache_used", freshCached.size)
            return@coroutineScope visibleHomeRows(freshCached)
        }
        val staleCached = CatalogDiscoveryCache.home(allowStale = true).orEmpty()
        val freshRows = linkedMapOf<String, CatalogRow>()
        val scheduled = mutableSetOf<String>()
        var firstFreshRow = true

        fun publish(rows: List<CatalogRow>) = synchronized(freshRows) {
            rows.forEach { freshRows[it.id] = it }
            if (freshRows.isNotEmpty()) {
                if (firstFreshRow) {
                    firstFreshRow = false
                    traceHome("first_fresh_row", freshRows.size)
                }
                // Keep untouched cached rows visible while fresh rows replace them.
                val combined = staleCached.map { freshRows[it.id] ?: it } +
                    freshRows.values.filter { fresh -> staleCached.none { it.id == fresh.id } }
                onPartial?.invoke(visibleHomeRows(combined))
            }
            Unit
        }

        fun pendingCatalogs(): List<CatalogRow> = visibleHomeRows(
            engine.activeStremioAddons().flatMap { addon ->
                val descriptor = addon.descriptor
                descriptor.catalogs.filter { it.shouldShowOnHome }.map { catalog ->
                    CatalogRow(
                        id = AddonInstallationIdentity.catalogKey(descriptor.installationId, catalog.type, catalog.id),
                        title = catalog.name ?: "${descriptor.name} ${catalog.type.replaceFirstChar { it.uppercase() }}",
                        providerName = descriptor.name,
                        items = emptyList(),
                    )
                }
            },
        ).distinctBy { it.id }.filterNot { it.id in scheduled }

        while (true) {
            val observedRevision = addonRevision.value
            val preparationComplete = addonsPrepared
            val pending = pendingCatalogs()
            onPending(pending)
            if (pending.isEmpty()) {
                if (preparationComplete) break
                addonRevision.first { it != observedRevision }
                continue
            }

            // The Home viewport can move any time a batch is loading.
            // Re-read its priorities before scheduling the next batch.
            val visibleOrder = homeViewportCatalogs.value.withIndex().associate { it.value to it.index }
            val ordered = pending.sortedBy { visibleOrder[it.id] ?: Int.MAX_VALUE }
            val firstBatch = scheduled.isEmpty() && visibleOrder.isEmpty()
            val batch = (if (eager.value || firstBatch) ordered else ordered.filter {
                it.id in visibleOrder
            }).take(4)
            if (batch.isEmpty()) {
                val pendingKeys = pending.mapTo(hashSetOf()) { it.id }
                combine(homeViewportCatalogs, eager, addonRevision) { viewport, all, revision ->
                    all || revision != observedRevision || viewport.any { it in pendingKeys }
                }.first { it }
                continue
            }
            val keys = batch.mapTo(hashSetOf()) { it.id }
            val loaded = engine.loadCatalogRows(
                forceRefresh = true,
                catalogOrder = content.catalogOrder(),
                disabledCatalogKeys = content.disabledCatalogKeys(),
                updateHomeCache = false,
                catalogLoadGate = homeLoadGate,
                requestedCatalogKeys = keys,
                onPartial = ::publish,
            )
            publish(loaded)
            scheduled.addAll(keys)
        }
        val fresh = synchronized(freshRows) { freshRows.values.toList() }
        if (fresh.isNotEmpty()) {
            val activeIds = engine.activeStremioAddons().map { it.descriptor.installationId }
            val fallback = staleCached.filter { row ->
                (cachedConfiguration == null || cachedConfiguration == configurationKey ||
                    activeIds.any { row.id.startsWith("$it:") }) && fresh.none { it.id == row.id }
            }
            val result = visibleHomeRows(fresh + fallback)
            if (profileStore.kidsAgeLimit() == null) {
                CatalogDiscoveryCache.putHome(result)
                CatalogDiscoveryCache.persistHome(appContext, result)
            }
            homeCachePrefs.edit().putString("configuration", homeConfigurationKey()).apply()
            traceHome("catalogs_finished", result.size)
            result
        } else {
            traceHome("catalogs_finished_using_fallback", staleCached.size)
            visibleHomeRows(staleCached)
        }
    }

    suspend fun refreshAddons(pruneRemoved: Boolean = false): TvAddonRefreshSummary {
        addonLoadMutex.lock()
        synchronized(catalogLoadLock) {
            homeLoad?.result?.cancel()
            homeLoad = null
        }
        addonsPrepared = false
        try {
            if (pruneRemoved) {
                val configured = content.manifestUrls().map { it.trim() }.toSet()
                engine.stremioAddons()
                    .filter { it.descriptor.baseUrl.trim() !in configured }
                    .forEach { engine.uninstall(it.descriptor.installationId) }
            }
            val summary = installConfiguredAddons()
            CatalogDiscoveryCache.clearAll(appContext)
            return summary
        } finally {
            addonsPrepared = true
            signalAddonChange()
            addonLoadMutex.unlock()
        }
    }

    private suspend fun installConfiguredAddons(): TvAddonRefreshSummary =
        coroutineScope {
            val results = content.manifestUrls().map { manifestUrl ->
                async {
                    val result = runCatching {
                        StremioAddonExtension.fromManifestUrlWithRetry(manifestUrl)
                    }
                    result.onSuccess { extension ->
                        if (manifestUrl.trim() in content.manifestUrls().map(String::trim)) {
                            content.migrateAddonCatalogIdentity(extension.descriptor)
                            engine.install(extension) { content.isAddonEnabled(manifestUrl) }
                        }
                        traceHome("manifest_ready")
                        signalAddonChange()
                    }
                    result.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it }
                    result
                }
            }.awaitAll()
            TvAddonRefreshSummary(
                refreshed = results.count { it.isSuccess },
                failed = results.count { it.isFailure },
            )
        }

    suspend fun reloadPersistentConfiguration() {
        content.seedDevelopmentDefaultsIfNeeded()
        pluginStore.seedDevelopmentDefaultsIfNeeded()
        refreshAddons(pruneRemoved = true)
        providerSync.syncMissing(pluginStore.repositories())
        profileStore.ensureDefaultProfile()
        SourceDiscoveryCache.clearAll()
    }

    suspend fun addAddon(manifestUrl: String) {
        val normalized = com.vueo.shared.core.stremio.StremioUrls.normalizeManifest(manifestUrl)
        val extension = StremioAddonExtension.fromManifestUrl(normalized)
        content.add(extension.descriptor.baseUrl)
        content.migrateAddonCatalogIdentity(extension.descriptor)
        engine.install(extension) { content.isAddonEnabled(extension.descriptor.baseUrl) }
        CatalogDiscoveryCache.clearAll(appContext)
    }

    suspend fun refreshAddon(manifestUrl: String) {
        val extension = StremioAddonExtension.fromManifestUrlWithRetry(manifestUrl)
        if (manifestUrl.trim() !in content.manifestUrls()) return
        content.migrateAddonCatalogIdentity(extension.descriptor)
        engine.install(extension) { content.isAddonEnabled(manifestUrl) }
        CatalogDiscoveryCache.clearAll(appContext)
    }

    suspend fun removeAddon(manifestUrl: String) {
        val normalized = manifestUrl.trim()
        engine.stremioAddons()
            .firstOrNull { it.descriptor.baseUrl == normalized }
            ?.let { engine.uninstall(it.descriptor.installationId) }
        content.remove(normalized)
        CatalogDiscoveryCache.clearAll(appContext)
    }

    suspend fun setAddonEnabled(manifestUrl: String, enabled: Boolean) {
        val normalized = manifestUrl.trim()
        content.setAddonEnabled(normalized, enabled)
        engine.stremioAddons()
            .firstOrNull { it.descriptor.baseUrl == normalized }
            ?.let { engine.setExtensionEnabled(it.descriptor.installationId, enabled) }
        CatalogDiscoveryCache.clearAll(appContext)
    }

    suspend fun addPluginRepository(inputUrl: String): PluginRepositoryDescriptor {
        val result = pluginRepositoryManager.installOrRefresh(
            inputUrl = inputUrl,
            forceCodeRefresh = true,
        )
        pluginStore.setRepositoryEnabled(result.repository, true)
        return result.repository
    }

    suspend fun refreshPluginRepositories(): PluginRepositoryRefreshSummary =
        pluginRepositoryManager.refreshInstalled(forceCodeRefresh = true)

    suspend fun refreshPluginRepository(
        repository: PluginRepositoryDescriptor,
    ): PluginRepositoryDescriptor =
        pluginRepositoryManager.installOrRefresh(
            inputUrl = repository.manifestUrl,
            forceCodeRefresh = true,
        ).repository

    suspend fun removePluginRepository(repository: PluginRepositoryDescriptor) {
        pluginHealthStore.removeRepository(repository.manifestUrl)
        pluginStore.remove(repository.manifestUrl)
    }

    suspend fun discover(
        item: MediaItem,
        episode: EpisodeItem?,
        forceRefresh: Boolean = false,
        discoveryControl: com.vueo.shared.core.source.SourceDiscoveryControl? = null,
        sourceProviderName: String? = null,
        discoverSubtitles: Boolean = true,
        onProgress: (String) -> Unit = {},
        onUpdate: (TvSourceDiscoverySnapshot) -> Unit = {},
    ): TvSourceBundle {
        val videoId = if (MediaTypePolicy.isSeries(item.type)) {
            episode?.id ?: item.id
        } else {
            item.id
        }
        return sourceDiscoveryEngine.discover(
            request = SourceDiscoveryRequest(
                item = item,
                episode = episode,
                videoId = videoId,
                preferredQuality = settingsStore.preferredQuality().rankKey,
                forceRefresh = forceRefresh,
                sourceProviderName = sourceProviderName,
                discoverSubtitles = discoverSubtitles,
            ),
            control = discoveryControl,
        ) { snapshot ->
            onProgress(snapshot.progress)
            onUpdate(snapshot)
        }
    }

    suspend fun refreshSubtitles(
        item: MediaItem,
        episode: EpisodeItem?,
        onProgress: (List<SubtitleTrack>) -> Unit = {},
    ): List<SubtitleTrack> {
        val videoId = if (MediaTypePolicy.isSeries(item.type)) {
            episode?.id ?: item.id
        } else {
            item.id
        }
        return sourceDiscoveryEngine.discoverSubtitlesOnly(
            item = item,
            videoId = videoId,
            onProgress = onProgress,
        )
    }

    suspend fun relatedTitles(item: MediaItem): List<MediaItem> =
        RelatedContentOrchestrator.direct(
            item = item,
            apiKey = pluginStore.tmdbApiKey(),
            recommendationsEnabled = settingsStore.tmdbRecommendationsEnabled(),
            similarEnabled = settingsStore.tmdbSimilarTitlesEnabled(),
            limit = 18,
            engine = settingsStore.recommendationEngine(),
            traktClientId = settingsStore.traktClientId(),
        )

    suspend fun ratings(item: MediaItem): List<MediaRating> {
        if (!settingsStore.mdblistRatingsEnabled() || settingsStore.mdblistApiKey().isBlank()) {
            return emptyList()
        }
        return MdblistClient.ratings(item, settingsStore.mdblistApiKey())
            .filter { rating ->
                when (rating.source) {
                    "imdb" -> settingsStore.mdblistImdbEnabled()
                    "tomatoes" -> settingsStore.mdblistRottenTomatoesEnabled()
                    "metacritic" -> settingsStore.mdblistMetacriticEnabled()
                    "tmdb" -> settingsStore.mdblistTmdbRatingEnabled()
                    "trakt" -> settingsStore.mdblistTraktEnabled()
                    "myanimelist" -> true
                    else -> false
                }
            }
    }


    suspend fun dnaMatch(item: MediaItem): Int? {
        val profileId = profileStore.activeProfileId()
        if (!dnaPreferences.shouldShowDnaMatch(profileId)) return null
        val history = readDetailLibrary { libraryStore.history() }
        val myList = readDetailLibrary { libraryStore.watchlist() }
        currentCoroutineContext().ensureActive()
        val context = currentCoroutineContext()
        val dna = dnaEngine.analyze(history, myList, checkActive = { context.ensureActive() })
        currentCoroutineContext().ensureActive()
        return dnaEngine.matchPercent(item, dna)
    }

    fun visibleHomeRows(rows: List<CatalogRow>): List<CatalogRow> {
        val installed = engine.stremioAddons()
        val available = HomeCatalogPolicy.defaultOrder(engine.activeStremioAddons()).toSet()
        val disabledAddons = installed.filterNot { engine.isExtensionEnabled(it.descriptor.installationId) }
            .map { it.descriptor.installationId }
        val validRows = rows.filter { row ->
            if (addonsPrepared) row.id in available
            else com.vueo.shared.core.extensions.AddonInstallationIdentity.isScopedCatalogKey(row.id) && disabledAddons.none { row.id.startsWith("$it:") }
        }
        return HomeCatalogPolicy.orderRows(
            rows = validRows,
            catalogOrder = content.catalogOrder(),
            disabledCatalogKeys = content.disabledCatalogKeys(),
            defaultCatalogOrder = HomeCatalogPolicy.defaultOrder(installed),
            random = content.randomCatalogOrder(),
        )
    }

}

data class TvAddonRefreshSummary(
    val refreshed: Int,
    val failed: Int,
)

typealias TvSourceDiscoverySnapshot = com.vueo.shared.core.source.SourceDiscoverySnapshot
typealias TvSourceBundle = com.vueo.shared.core.source.SourceDiscoveryBundle
