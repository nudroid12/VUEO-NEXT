package com.vueo.tv

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.vueo.shared.core.diagnostics.RuntimeDiagnostics
import com.vueo.shared.core.media.EpisodeItem
import com.vueo.shared.core.media.MediaItem
import com.vueo.shared.core.media.SubtitleTrack
import com.vueo.tv.core.TvRuntime

internal class TvSubtitleRefresh(
    private val runtime: TvRuntime,
    navigation: TvNavigation,
    sourceDiscovery: TvSourceDiscoverySession,
    playerSessionIdState: MutableIntState,
) {
    private val route by navigation.routeState
    private val playerSessionId by playerSessionIdState
    private var sourceBundle by sourceDiscovery.sourceBundleState

    suspend fun refreshPlayerSubtitles(
        media: MediaItem,
        episode: EpisodeItem?,
        expectedVideoId: String,
        expectedSession: Int,
    ): Int {
        val initialBundle = sourceBundle
            ?.takeIf { it.videoId == expectedVideoId }
            ?: return 0
        val beforeUrls = initialBundle.subtitles.mapTo(linkedSetOf()) { it.url }
        RuntimeDiagnostics.recordPlayerEvent(
            "TV",
            "SUBTITLE_REFRESH_START",
            "video=$expectedVideoId existing=${beforeUrls.size}",
        )

        fun mergeIfCurrent(discovered: List<SubtitleTrack>) {
            if (
                route != TvRoute.PLAYER ||
                playerSessionId != expectedSession ||
                sourceBundle?.videoId != expectedVideoId
            ) return
            val current = sourceBundle ?: return
            sourceBundle = current.copy(
                subtitles = (current.subtitles + discovered).distinctBy { it.url },
            )
        }

        val refreshed = runtime.refreshSubtitles(
            item = media,
            episode = episode,
            onProgress = ::mergeIfCurrent,
        )
        mergeIfCurrent(refreshed)

        val current = sourceBundle
            ?.takeIf {
                route == TvRoute.PLAYER &&
                    playerSessionId == expectedSession &&
                    it.videoId == expectedVideoId
            }
            ?: return 0
        val added = current.subtitles.count { it.url !in beforeUrls }
        RuntimeDiagnostics.recordPlayerEvent(
            "TV",
            "SUBTITLE_REFRESH_DONE",
            "video=$expectedVideoId added=$added total=${current.subtitles.size}",
        )
        return added
    }
}
