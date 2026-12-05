package com.vueo.tv

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vueo.shared.core.media.EpisodeItem
import com.vueo.shared.core.media.MediaItem
import com.vueo.shared.core.media.StreamSource
import com.vueo.shared.core.player.PlayerSourcePolicy
import com.vueo.shared.core.source.SourceDiscoveryBundle
import com.vueo.shared.core.source.SourceDiscoveryControl
import com.vueo.shared.core.source.SourceDiscoverySnapshot
import com.vueo.tv.core.TvRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Owns the active TV source scan and its exit frame. Episode switching uses the same scan state. */
internal class TvSourceDiscoverySession(
    private val runtime: TvRuntime,
    navigation: TvNavigation,
    private val sourceDiscoveryScope: CoroutineScope,
    playerSessionIdState: MutableIntState,
) {
    val sourceBundleState = mutableStateOf<SourceDiscoveryBundle?>(null)
    val selectedSourceState = mutableStateOf<StreamSource?>(null)
    val sourceDiscoverySnapshotState = mutableStateOf<SourceDiscoverySnapshot?>(null)
    val sourceOpenFailureKeyState = mutableStateOf<String?>(null)
    val sourceDiscoveryErrorState = mutableStateOf<String?>(null)
    val sourceDiscoveryKeyState = mutableStateOf<String?>(null)
    val sourceExitSnapshotState = mutableStateOf<SourceDiscoverySnapshot?>(null)
    val sourceExitErrorState = mutableStateOf<String?>(null)
    val sourceExitKeyState = mutableStateOf<String?>(null)
    val sourceExitRunningState = mutableStateOf(false)
    val sourceDiscoveryJobState = mutableStateOf<Job?>(null)
    val sourceDiscoveryGenerationState = mutableIntStateOf(0)
    val sourceDiscoveryControlState = mutableStateOf<SourceDiscoveryControl?>(null)
    val failedSourceKeysState = mutableStateOf<Set<String>>(emptySet())
    val launcherAutoPlayKeyState = mutableStateOf<String?>(null)

    private var sourceBundle by sourceBundleState
    private var route by navigation.routeState
    private val selectedMedia by navigation.selectedMediaState
    private val selectedEpisode by navigation.selectedEpisodeState
    private var playerReturnRoute by navigation.playerReturnRouteState
    private var playerSessionId by playerSessionIdState
    private var selectedSource by selectedSourceState
    private var sourceDiscoverySnapshot by sourceDiscoverySnapshotState
    private var sourceOpenFailureKey by sourceOpenFailureKeyState
    private var sourceDiscoveryError by sourceDiscoveryErrorState
    private var sourceDiscoveryKey by sourceDiscoveryKeyState
    private var sourceExitSnapshot by sourceExitSnapshotState
    private var sourceExitError by sourceExitErrorState
    private var sourceExitKey by sourceExitKeyState
    private var sourceExitRunning by sourceExitRunningState
    private var sourceDiscoveryJob by sourceDiscoveryJobState
    private var sourceDiscoveryGeneration by sourceDiscoveryGenerationState
    private var sourceDiscoveryControl by sourceDiscoveryControlState
    private var failedSourceKeys by failedSourceKeysState
    private var launcherAutoPlayKey by launcherAutoPlayKeyState

    fun sourceSessionKey(media: MediaItem, episode: EpisodeItem?): String =
        "${media.type}:${media.id}:${episode?.id ?: media.id}"

    fun holdSourceExitState(key: String) {
        sourceExitKey = key
        sourceExitSnapshot = sourceDiscoverySnapshot.takeIf { sourceDiscoveryKey == key }
        sourceExitError = sourceDiscoveryError.takeIf { sourceDiscoveryKey == key }
        sourceExitRunning = sourceDiscoveryJob?.isActive == true && sourceDiscoveryKey == key
    }

    fun stopSourceDiscovery(markStopped: Boolean) {
        sourceDiscoveryGeneration += 1
        sourceDiscoveryJob?.cancel()
        sourceDiscoveryJob = null
        sourceDiscoveryControl = null
        if (markStopped) {
            sourceDiscoverySnapshot = sourceDiscoverySnapshot?.let { current ->
                if (!current.searching) current
                else current.copy(
                    searching = false,
                    sourcesStopped = true,
                    loadingProviders = emptyList(),
                    progress = if (current.bundle.sources.isEmpty()) {
                        "Discovery stopped"
                    } else {
                        "Discovery stopped • ${current.bundle.sources.size} unique sources"
                    },
                )
            } ?: selectedMedia?.let { media ->
                sourceDiscoveryKey = sourceSessionKey(media, selectedEpisode)
                SourceDiscoverySnapshot(
                    bundle = SourceDiscoveryBundle(selectedEpisode?.id ?: media.id, emptyList(), emptyList()),
                    rawCount = 0,
                    notice = null,
                    searching = false,
                    progress = "Discovery stopped",
                    firstResultMs = null,
                    providerOrder = emptyList(),
                    fromCache = false,
                    subtitlesResolved = false,
                    sourcesStopped = true,
                )
            }
        } else {
            sourceOpenFailureKey = null
            sourceDiscoveryKey = null
            sourceDiscoverySnapshot = null
            sourceDiscoveryError = null
            sourceBundle = null
            selectedSource = null
        }
    }

    fun startSourceDiscovery(
        media: MediaItem,
        episode: EpisodeItem?,
        force: Boolean = false,
        cancelEpisodePrefetch: () -> Unit,
    ) {
        if (force && route == TvRoute.PLAYER) cancelEpisodePrefetch()
        val key = sourceSessionKey(media, episode)
        if (route == TvRoute.SOURCE) {
            sourceExitSnapshot = null
            sourceExitError = null
            sourceExitKey = null
            sourceExitRunning = false
        }
        val effectiveForce = force || key in failedSourceKeys
        if (
            !effectiveForce &&
            sourceDiscoveryKey == key &&
            (sourceDiscoveryJob?.isActive == true || sourceDiscoverySnapshot != null)
        ) {
            return
        }

        sourceDiscoveryGeneration += 1
        val generation = sourceDiscoveryGeneration
        val previousKey = sourceDiscoveryKey
        val previousSnapshot = sourceDiscoverySnapshot
        val retainPlayback = route == TvRoute.PLAYER
        val retainedBundle = sourceBundle?.takeIf { retainPlayback && previousKey == key }
        fun visibleBundle(next: SourceDiscoveryBundle): SourceDiscoveryBundle = if (retainedBundle != null)
            next.copy(
                sources = (retainedBundle.sources + next.sources).distinctBy { it.url },
                subtitles = (retainedBundle.subtitles + next.subtitles).distinctBy { it.url },
            ) else next

        fun maybeAutoPlayWatchNext(next: SourceDiscoveryBundle) {
            if (route != TvRoute.SOURCE || launcherAutoPlayKey != key) return
            val candidate = next.sources
                .asSequence()
                .filter(StreamSource::isDirectPlayable)
                .distinctBy { it.url.orEmpty().trim() }
                .sortedWith(
                    PlayerSourcePolicy.comparator(
                        preferredQuality = runtime.settingsStore.preferredQuality().rankKey,
                        originalLanguage = media.originalLanguage,
                    )
                )
                .firstOrNull()
                ?: return

            launcherAutoPlayKey = null
            holdSourceExitState(key)
            sourceBundle = next
            selectedSource = candidate
            sourceDiscoveryControl?.stopPlugins()
            playerReturnRoute = TvRoute.HOME
            playerSessionId += 1
            route = TvRoute.PLAYER
        }

        sourceDiscoveryJob?.cancel()
        val discoveryControl = SourceDiscoveryControl()
        sourceDiscoveryControl = discoveryControl
        sourceDiscoveryKey = key
        sourceDiscoverySnapshot = previousSnapshot
            ?.takeIf { effectiveForce && previousKey == key }
            ?.copy(
                searching = true,
                progress = "Refreshing sources…",
                pluginsStopped = false,
                sourcesStopped = false,
                loadingProviders = emptyList(),
            )
        sourceDiscoveryError = null
        if (!retainPlayback) {
            sourceBundle = null
            selectedSource = null
        }

        sourceDiscoveryJob = sourceDiscoveryScope.launch {
            try {
                val finalBundle = runtime.discover(
                    item = media,
                    episode = episode,
                    forceRefresh = effectiveForce,
                    discoveryControl = discoveryControl,
                    onUpdate = { snapshot ->
                        if (
                            sourceDiscoveryGeneration == generation &&
                            sourceDiscoveryKey == key
                        ) {
                            val displayedBundle = visibleBundle(snapshot.bundle)
                            sourceDiscoverySnapshot = snapshot.copy(bundle = displayedBundle)
                            sourceBundle = displayedBundle
                            maybeAutoPlayWatchNext(displayedBundle)
                            if (!snapshot.searching) {
                                failedSourceKeys =
                                    if (snapshot.bundle.sources.any { it.isDirectPlayable }) {
                                        failedSourceKeys - key
                                    } else {
                                        failedSourceKeys + key
                                    }
                            }
                        }
                    },
                )
                if (
                    sourceDiscoveryGeneration == generation &&
                    sourceDiscoveryKey == key
                ) {
                    val displayedBundle = visibleBundle(finalBundle)
                    sourceBundle = displayedBundle
                    maybeAutoPlayWatchNext(displayedBundle)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                if (
                    sourceDiscoveryGeneration == generation &&
                    sourceDiscoveryKey == key
                ) {
                    sourceDiscoveryError = throwable.message ?: "Source discovery failed"
                    sourceDiscoverySnapshot = sourceDiscoverySnapshot?.copy(
                        searching = false,
                        loadingProviders = emptyList(),
                    )
                    failedSourceKeys = failedSourceKeys + key
                }
            } finally {
                if (sourceDiscoveryGeneration == generation) {
                    sourceDiscoveryJob = null
                }
            }
        }
    }

}
