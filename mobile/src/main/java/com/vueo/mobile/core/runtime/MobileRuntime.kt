package com.vueo.mobile.core

import android.content.Context
import com.vueo.shared.core.extensions.AddonConfigurationReloader
import com.vueo.shared.core.extensions.UnifiedMediaEngine
import com.vueo.shared.core.plugin.PluginStore
import com.vueo.shared.core.plugin.ProviderCodeSyncManager
import com.vueo.shared.core.storage.ContentManagerStore
import com.vueo.shared.core.storage.LibraryStore
import com.vueo.shared.core.storage.ProfileStore
import com.vueo.shared.core.storage.SettingsStore

internal class MobileRuntime(context: Context) {
    private val appContext = context.applicationContext

    val profileStore = ProfileStore(appContext)
    val engine = UnifiedMediaEngine { profileStore.kidsAgeLimit() }
    val addonStore = ContentManagerStore(appContext)
    val addonConfigurationReloader = AddonConfigurationReloader(engine, addonStore, platform = "Mobile")
    val pluginStore = PluginStore(appContext)
    val libraryStore = LibraryStore(appContext)
    val settingsStore = SettingsStore(appContext)
    val providerCodeSync = ProviderCodeSyncManager(appContext)
}
