package com.vueo.shared.core.extensions
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ConcurrentHashMap

data class Descriptor(val id: String, val baseUrl: String) {
    val installationId: String get() = baseUrl
}
data class MediaExtension(val descriptor: Descriptor)
class UnifiedMediaEngine {
    private val extensions = CopyOnWriteArrayList<MediaExtension>()
    private val disabled = ConcurrentHashMap.newKeySet<String>()
    fun install(extension: MediaExtension, enabledState: (() -> Boolean)? = null) {
        val id = extension.descriptor.installationId
        extensions.removeAll { it.descriptor.installationId == id }
        extensions += extension
        if (enabledState != null) setExtensionEnabled(id, enabledState())
    }
    fun uninstall(id: String) { extensions.removeAll { it.descriptor.installationId == id }; disabled.remove(id) }
    fun stremioAddons(): List<MediaExtension> = extensions.toList()
    fun setExtensionEnabled(id: String, enabled: Boolean) { if(enabled) disabled.remove(id) else disabled.add(id) }
    fun isExtensionEnabled(id: String) = id !in disabled
}
object ExtensionInstaller {
    suspend fun installStremioAddon(url: String): MediaExtension = error("Unexpected real loader: $url")
}
