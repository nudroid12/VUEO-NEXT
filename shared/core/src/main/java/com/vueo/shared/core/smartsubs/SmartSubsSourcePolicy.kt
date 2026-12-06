package com.vueo.shared.core.smartsubs

import com.vueo.shared.core.media.SubtitleTrack

object SmartSubsSourcePolicy {
    fun eligibleSources(tracks: List<SubtitleTrack>, includeAddonSources: Boolean = false): List<SubtitleTrack> =
        tracks.asSequence()
            .filter { track ->
                (includeAddonSources || track.providerId.startsWith("plugin:")) &&
                    track.providerId != SmartSubsPlaybackBridge.PROVIDER_ID &&
                    !track.id.contains("gemini-ai-", ignoreCase = true)
            }
            .take(50)
            .toList()
}
