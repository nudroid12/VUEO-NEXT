package com.vueo.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vueo.shared.core.diagnostics.PerformanceDiagnostics
import com.vueo.shared.core.media.EpisodeItem
import com.vueo.shared.core.media.MediaItem
import com.vueo.shared.core.search.MediaEntityTarget
import com.vueo.shared.core.storage.LibraryPlaybackEntry
import com.vueo.tv.ui.motion.TvMotionGroup
import com.vueo.tv.ui.motion.TvMotionStyle
import com.vueo.tv.ui.motion.TvMotionTuning

internal enum class TvRoute {
    STARTUP,
    HOME,
    SEARCH,
    LIBRARY,
    SETTINGS,
    DNA,
    PROFILE,
    DETAIL,
    ENTITY_RESULTS,
    COLLECTION_FOLDER,
    SOURCE,
    PLAYER,
}

private data class TvEntityReturnDetailState(
    val media: MediaItem,
    val libraryEntry: LibraryPlaybackEntry?,
    val episode: EpisodeItem?,
    val initialPositionMs: Long,
    val backStack: List<MediaItem>,
    val returnRoute: TvRoute,
)

internal val retainedDetailParentRoutes = setOf(
    TvRoute.HOME,
    TvRoute.SEARCH,
    TvRoute.LIBRARY,
    TvRoute.ENTITY_RESULTS,
    TvRoute.COLLECTION_FOLDER,
)

internal class TvNavigation {
    val routeState = mutableStateOf(TvRoute.STARTUP)
    val detailMotionClosingState = mutableStateOf(false)
    val selectedMediaState = mutableStateOf<MediaItem?>(null)
    val selectedEntityTargetState = mutableStateOf<MediaEntityTarget?>(null)
    val selectedLibraryEntryState = mutableStateOf<LibraryPlaybackEntry?>(null)
    val selectedEpisodeState = mutableStateOf<EpisodeItem?>(null)
    val initialPositionMsState = mutableLongStateOf(0L)
    val detailBackStackState = mutableStateOf<List<MediaItem>>(emptyList())
    val detailReturnRouteState = mutableStateOf(TvRoute.HOME)
    val sourceReturnRouteState = mutableStateOf(TvRoute.DETAIL)
    val detailReturnedFromSourceState = mutableStateOf(false)
    val playerReturnRouteState = mutableStateOf(TvRoute.SOURCE)
    val detailParentRevealTraceTokenState = mutableIntStateOf(0)
    val detailParentRevealRouteState = mutableStateOf<TvRoute?>(null)

    private var route by routeState
    private var detailMotionClosing by detailMotionClosingState
    private var selectedMedia by selectedMediaState
    private var selectedEntityTarget by selectedEntityTargetState
    private var selectedLibraryEntry by selectedLibraryEntryState
    private var selectedEpisode by selectedEpisodeState
    private var initialPositionMs by initialPositionMsState
    private var detailBackStack by detailBackStackState
    private var detailReturnRoute by detailReturnRouteState
    private var sourceReturnRoute by sourceReturnRouteState
    private var detailReturnedFromSource by detailReturnedFromSourceState
    private var detailParentRevealTraceToken by detailParentRevealTraceTokenState
    private var detailParentRevealRoute by detailParentRevealRouteState
    private var entityReturnDetailState by mutableStateOf<TvEntityReturnDetailState?>(null)

    fun openDetail(media: MediaItem, from: TvRoute) {
        detailReturnedFromSource = false
        selectedEntityTarget = null
        entityReturnDetailState = null
        selectedMedia = media
        selectedLibraryEntry = null
        selectedEpisode = null
        initialPositionMs = 0L
        detailBackStack = emptyList()
        detailReturnRoute = from
        route = TvRoute.DETAIL
    }

    fun openPlaybackDetail(entry: LibraryPlaybackEntry, from: TvRoute) {
        detailReturnedFromSource = false
        selectedEntityTarget = null
        entityReturnDetailState = null
        selectedMedia = entry.media
        selectedLibraryEntry = entry
        selectedEpisode = null
        initialPositionMs = 0L
        detailBackStack = emptyList()
        detailReturnRoute = from
        route = TvRoute.DETAIL
    }

    fun openEntityResults(target: MediaEntityTarget) {
        val media = selectedMedia ?: return
        entityReturnDetailState = TvEntityReturnDetailState(
            media = media,
            libraryEntry = selectedLibraryEntry,
            episode = selectedEpisode,
            initialPositionMs = initialPositionMs,
            backStack = detailBackStack,
            returnRoute = detailReturnRoute,
        )
        selectedEntityTarget = target
        route = TvRoute.ENTITY_RESULTS
    }

    fun closeEntityResults() {
        val previous = entityReturnDetailState
        selectedEntityTarget = null
        entityReturnDetailState = null
        if (previous == null) {
            route = TvRoute.DETAIL
            return
        }
        selectedMedia = previous.media
        selectedLibraryEntry = previous.libraryEntry
        selectedEpisode = previous.episode
        initialPositionMs = previous.initialPositionMs
        detailBackStack = previous.backStack
        detailReturnRoute = previous.returnRoute
        route = TvRoute.DETAIL
    }

    fun openDetailFromEntityResults(media: MediaItem) {
        detailReturnedFromSource = false
        selectedMedia = media
        selectedLibraryEntry = null
        selectedEpisode = null
        initialPositionMs = 0L
        detailBackStack = emptyList()
        detailReturnRoute = TvRoute.ENTITY_RESULTS
        route = TvRoute.DETAIL
    }

    fun finishCloseDetail() {
        detailMotionClosing = false
        val previous = detailBackStack.lastOrNull()
        if (previous != null) {
            PerformanceDiagnostics.captureRuntimeEvent(
                "DETAIL_BACK_RELATED remaining=${detailBackStack.size - 1}",
            )
            detailBackStack = detailBackStack.dropLast(1)
            selectedMedia = previous
            selectedLibraryEntry = null
            selectedEpisode = null
            initialPositionMs = 0L
        } else {
            val returnRoute = detailReturnRoute
            val retainedParent = returnRoute in retainedDetailParentRoutes && !detailReturnedFromSource
            PerformanceDiagnostics.captureRuntimeEvent(
                "DETAIL_BACK_REQUEST retainedParent=$retainedParent parent=${returnRoute.name}",
            )
            // Detach the heavy Detail payload in the same snapshot as the route
            // change. Browsing parents stay composed underneath Details, so Back
            // reveals the existing parent instead of rebuilding its grid/tree.
            selectedMedia = null
            selectedLibraryEntry = null
            selectedEpisode = null
            initialPositionMs = 0L
            detailReturnedFromSource = false
            route = returnRoute
            PerformanceDiagnostics.captureRuntimeEvent(
                "DETAIL_ROUTE_RETURN target=${returnRoute.name} retainedParent=$retainedParent",
            )
            if (retainedParent) {
                detailParentRevealRoute = returnRoute
                detailParentRevealTraceToken += 1
            }
        }
    }

    fun closeDetail() {
        if (detailMotionClosing) return
        val tunedRetainedBack = detailBackStack.isEmpty() &&
            detailReturnRoute in retainedDetailParentRoutes && !detailReturnedFromSource &&
            TvMotionTuning.active(TvMotionGroup.BACK) && !TvMotionTuning.reduceMotion &&
            TvMotionTuning.get(TvMotionGroup.BACK).style != TvMotionStyle.NONE
        if (tunedRetainedBack) detailMotionClosing = true else finishCloseDetail()
    }

    fun openSourcesFromDetails(media: MediaItem, episode: EpisodeItem?, startPositionMs: Long) {
        selectedMedia = media
        selectedEpisode = episode
        initialPositionMs = startPositionMs
        sourceReturnRoute = TvRoute.DETAIL
        route = TvRoute.SOURCE
    }

    fun openRelated(media: MediaItem) {
        selectedMedia?.let { current -> detailBackStack = detailBackStack + current }
        selectedMedia = media
        selectedLibraryEntry = null
        selectedEpisode = null
        initialPositionMs = 0L
    }
}
