package com.vueo.shared.core.storage
import com.vueo.shared.core.extensions.Descriptor
import java.util.concurrent.ConcurrentHashMap
class ContentManagerStore {
    val urls = ConcurrentHashMap.newKeySet<String>()
    val disabled = ConcurrentHashMap.newKeySet<String>()
    fun migrateAddonCatalogIdentity(descriptor: Descriptor) = Unit
    fun add(url: String) { urls.add(url) }

    fun remove(url: String) {
        urls.remove(url)
        disabled.remove(url)
    }

    fun setAddonEnabled(url: String, enabled: Boolean) {
        if (enabled) disabled.remove(url) else disabled.add(url)
    }

    fun manifestUrls() = urls.toList().sorted()
    fun isAddonEnabled(url: String) = url !in disabled
}
