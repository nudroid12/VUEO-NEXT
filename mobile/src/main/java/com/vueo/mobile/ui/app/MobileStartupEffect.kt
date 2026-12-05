package com.vueo.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.vueo.mobile.core.update.VueoUpdateManager
import com.vueo.shared.core.extensions.CatalogDiscoveryCache
import com.vueo.shared.core.plugin.PluginStore
import com.vueo.shared.core.plugin.ProviderCodeSyncManager
import com.vueo.shared.core.source.SourceDiscoveryCache
import com.vueo.shared.core.storage.ContentManagerStore
import com.vueo.shared.core.storage.ProfileStore
import com.vueo.shared.core.storage.SettingsStore
import kotlinx.coroutines.launch

@Composable
internal fun MobileStartupEffect(
    profileStore: ProfileStore,
    settingsStore: SettingsStore,
    store: ContentManagerStore,
    pluginStore: PluginStore,
    providerCodeSync: ProviderCodeSyncManager,
    reloadConfiguredAddons: suspend () -> Unit,
    onProfileReady: () -> Unit,
    onLocalStartupComplete: () -> Unit,
    onAddonsPrepared: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    LaunchedEffect(Unit) {
        profileStore.ensureDefaultProfile()
        onProfileReady()

        CatalogDiscoveryCache.restoreHome(context)
        SourceDiscoveryCache.clearExpired()

        if (settingsStore.automaticUpdateChecksEnabled()) {
            launch {
                VueoUpdateManager.check(context = context, force = false)
            }
        }

        store.seedDevelopmentDefaultsIfNeeded()
        pluginStore.seedDevelopmentDefaultsIfNeeded()

        launch {
            providerCodeSync.syncMissing(pluginStore.repositories())
        }

        // Local startup is complete at this point. Do not hold the entire app on
        // remote addon manifests; cached Home can render while addon preparation
        // runs through the same bounded coordinator as account/import reloads.
        onLocalStartupComplete()

        launch {
            reloadConfiguredAddons()

            // Trigger one catalog/search refresh after the configured addon set
            // has settled. Avoid restarting Home once per manifest.
            onAddonsPrepared()
        }
    }
}
