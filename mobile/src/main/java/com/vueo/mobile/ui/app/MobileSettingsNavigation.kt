package com.vueo.mobile.ui

import androidx.compose.runtime.Composable
import com.vueo.shared.core.extensions.UnifiedMediaEngine
import com.vueo.shared.core.storage.ContentManagerStore
import com.vueo.shared.core.storage.LibraryStore
import com.vueo.shared.core.storage.ProfileStore
import com.vueo.shared.core.storage.SettingsStore

internal enum class SettingsPage {
    ROOT,
    VUEO_SYNC,
    CONTENT_MANAGER,
    ADDONS,
    PLUGINS,
    CATALOG_ORDER,
    COLLECTIONS,
    ENHANCEMENTS,
    TRAKT,
    TMDB,
    MDBLIST,
    GEMINI,
    PLAYBACK,
    SUBTITLES,
    SOURCES,
    APPEARANCE,
    DATA_STORAGE,
    ABOUT,
}

internal fun parentSettingsPage(
    page: SettingsPage,
): SettingsPage =
    when (page) {
        SettingsPage.ADDONS,
        SettingsPage.PLUGINS,
        SettingsPage.COLLECTIONS,
        SettingsPage.CATALOG_ORDER ->
            SettingsPage.CONTENT_MANAGER

        SettingsPage.TRAKT,
        SettingsPage.TMDB,
        SettingsPage.MDBLIST,
        SettingsPage.GEMINI ->
            SettingsPage.ENHANCEMENTS

        SettingsPage.ROOT ->
            SettingsPage.ROOT

        else ->
            SettingsPage.ROOT
    }

@Composable
internal fun MobileSettingsNavigation(
    page: SettingsPage,
    engine: UnifiedMediaEngine,
    store: ContentManagerStore,
    settingsStore: SettingsStore,
    libraryStore: LibraryStore,
    profileStore: ProfileStore,
    retainedState: MobileSettingsRetainedState,
    profileId: String,
    profileVersion: Int,
    libraryVersion: Int,
    contentVersion: Int,
    addonListRevision: Int,
    accountReturnHint: String?,
    pendingAddonManifestUrl: String?,
    onPendingAddonManifestConsumed: () -> Unit,
    onNavigate: (SettingsPage) -> Unit,
    onProfiles: () -> Unit,
    onContentChanged: () -> Unit,
    onLibraryChanged: () -> Unit,
    onPersistentDataChanged: suspend () -> Unit,
) {
    when (page) {
        SettingsPage.ROOT ->
            VueoSettingsHub(
                engine = engine,
                settingsStore = settingsStore,
                profileStore = profileStore,
                retainedState = retainedState,
                profileVersion = profileVersion,
                libraryVersion = libraryVersion,
                contentVersion = contentVersion,
                onProfiles = onProfiles,
                onSync = { onNavigate(SettingsPage.VUEO_SYNC) },
                onContentManager = { onNavigate(SettingsPage.CONTENT_MANAGER) },
                onEnhancements = { onNavigate(SettingsPage.ENHANCEMENTS) },
                onPlayback = { onNavigate(SettingsPage.PLAYBACK) },
                onSubtitles = { onNavigate(SettingsPage.SUBTITLES) },
                onSources = { onNavigate(SettingsPage.SOURCES) },
                onAppearance = { onNavigate(SettingsPage.APPEARANCE) },
                onDataStorage = { onNavigate(SettingsPage.DATA_STORAGE) },
                onAbout = { onNavigate(SettingsPage.ABOUT) },
            )

        SettingsPage.VUEO_SYNC -> VueoSyncSettingsScreen(onBack = { onNavigate(SettingsPage.ROOT) }, returnHint = accountReturnHint)

        SettingsPage.CONTENT_MANAGER ->
            ContentManagerScreen(
                engine = engine,
                onBack = { onNavigate(SettingsPage.ROOT) },
                onAddons = { onNavigate(SettingsPage.ADDONS) },
                onPlugins = { onNavigate(SettingsPage.PLUGINS) },
                onCollections = { onNavigate(SettingsPage.COLLECTIONS) },
                onCatalogOrder = { onNavigate(SettingsPage.CATALOG_ORDER) },
            )

        SettingsPage.ADDONS ->
            AddonsScreen(
                engine = engine,
                store = store,
                contentVersion = contentVersion + addonListRevision,
                pendingInstallManifestUrl = pendingAddonManifestUrl,
                onPendingInstallConsumed = onPendingAddonManifestConsumed,
                onContentChanged = onContentChanged,
                onBack = { onNavigate(SettingsPage.CONTENT_MANAGER) },
            )

        SettingsPage.PLUGINS ->
            PluginsScreen(
                onBack = { onNavigate(SettingsPage.CONTENT_MANAGER) },
            )
        SettingsPage.COLLECTIONS ->
            com.vueo.shared.collections.ui.CollectionManagerScreen(
                engine = engine, profileId = profileId,
                onBack = { onNavigate(SettingsPage.CONTENT_MANAGER) },
                image = { url, label, modifier -> com.vueo.mobile.ui.components.NetworkImage(url, label, modifier) },
            )
        SettingsPage.CATALOG_ORDER ->
            CatalogOrderScreen(
                engine = engine,
                store = store,
                contentVersion =
                    contentVersion,
                onContentChanged = onContentChanged,
                onBack = { onNavigate(SettingsPage.CONTENT_MANAGER) },
            )

        SettingsPage.ENHANCEMENTS ->
            EnhancementsSettingsScreen(
                settingsStore = settingsStore,
                onBack = { onNavigate(SettingsPage.ROOT) },
                onTrakt = { onNavigate(SettingsPage.TRAKT) },
                onTmdb = { onNavigate(SettingsPage.TMDB) },
                onMdblist = { onNavigate(SettingsPage.MDBLIST) },
                onGemini = { onNavigate(SettingsPage.GEMINI) },
            )

        SettingsPage.TRAKT ->
            TraktEnhancementSettingsScreen(
                onBack = { onNavigate(SettingsPage.ENHANCEMENTS) },
            )

        SettingsPage.TMDB ->
            TmdbEnhancementSettingsScreen(
                settingsStore = settingsStore,
                onBack = { onNavigate(SettingsPage.ENHANCEMENTS) },
            )

        SettingsPage.MDBLIST ->
            MdblistEnhancementSettingsScreen(
                settingsStore = settingsStore,
                onBack = { onNavigate(SettingsPage.ENHANCEMENTS) },
            )


        SettingsPage.GEMINI ->
            GeminiEnhancementSettingsScreen(
                onBack = { onNavigate(SettingsPage.ENHANCEMENTS) },
            )

        SettingsPage.PLAYBACK ->
            PlaybackSettingsScreen(
                settingsStore = settingsStore,
                onBack = { onNavigate(SettingsPage.ROOT) },
            )

        SettingsPage.SUBTITLES ->
            SubtitleSettingsScreen(
                settingsStore = settingsStore,
                onBack = { onNavigate(SettingsPage.ROOT) },
            )

        SettingsPage.SOURCES ->
            SourceSettingsScreen(
                settingsStore = settingsStore,
                onBack = { onNavigate(SettingsPage.ROOT) },
            )

        SettingsPage.APPEARANCE ->
            AppearanceSettingsScreen(
                settingsStore =
                    settingsStore,
                onBack = { onNavigate(SettingsPage.ROOT) },
            )

        SettingsPage.DATA_STORAGE ->
            DataStorageSettingsScreen(
                libraryStore = libraryStore,
                settingsStore = settingsStore,
                onLibraryChanged = onLibraryChanged,
                onCatalogCacheCleared = onContentChanged,
                onPersistentDataChanged = onPersistentDataChanged,
                onBack = { onNavigate(SettingsPage.ROOT) },
            )

        SettingsPage.ABOUT ->
            AboutVueoSettingsScreen(
                onBack = { onNavigate(SettingsPage.ROOT) },
            )
    }
}
