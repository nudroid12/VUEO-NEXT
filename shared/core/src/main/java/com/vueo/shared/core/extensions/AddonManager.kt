package com.vueo.shared.core.extensions

import com.vueo.shared.core.storage.ContentManagerStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Keeps the addon registry and persisted configuration in step for both apps. */
class AddonManager(
    private val engine: UnifiedMediaEngine,
    private val store: ContentManagerStore,
) {
    suspend fun install(manifestUrl: String) {
        val extension = ExtensionInstaller.installStremioAddon(manifestUrl)
        currentCoroutineContext().ensureActive()
        synchronized(engine) {
            val url = extension.descriptor.baseUrl
            store.add(url)
            publish(extension, url)
        }
    }

    suspend fun refresh(manifestUrl: String): Boolean {
        val url = manifestUrl.trim()
        if (url !in store.manifestUrls()) return false
        val extension = ExtensionInstaller.installStremioAddon(url)
        currentCoroutineContext().ensureActive()
        return publishIfConfigured(extension, url)
    }

    fun remove(manifestUrl: String) {
        val url = manifestUrl.trim()
        synchronized(engine) {
            store.remove(url)
            engine.stremioAddons().firstOrNull { it.descriptor.baseUrl == url }
                ?.let { engine.uninstall(it.descriptor.installationId) }
        }
    }

    fun setEnabled(manifestUrl: String, enabled: Boolean) {
        val url = manifestUrl.trim()
        synchronized(engine) {
            store.setAddonEnabled(url, enabled)
            engine.stremioAddons().firstOrNull { it.descriptor.baseUrl == url }
                ?.let { engine.setExtensionEnabled(it.descriptor.installationId, enabled) }
        }
    }

    internal fun publishIfConfigured(extension: MediaExtension, manifestUrl: String): Boolean = synchronized(engine) {
        if (manifestUrl !in store.manifestUrls()) return@synchronized false
        publish(extension, manifestUrl)
        true
    }

    private fun publish(extension: MediaExtension, manifestUrl: String) {
        store.migrateAddonCatalogIdentity(extension.descriptor)
        engine.install(extension) { store.isAddonEnabled(manifestUrl) }
    }
}
