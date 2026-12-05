package com.vueo.shared.core.extensions

import com.vueo.shared.core.stremio.StremioUrls

object ExtensionInstaller {
    suspend fun installStremioAddon(manifestUrl: String): MediaExtension {
        val url = StremioUrls.normalizeManifest(manifestUrl)
        return StremioAddonExtension.fromManifestUrlWithRetry(url)
    }
}
