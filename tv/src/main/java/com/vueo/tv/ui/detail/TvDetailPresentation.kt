package com.vueo.tv.detail

import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.focusable
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.BackHandler
import com.vueo.tv.ui.motion.*
import androidx.compose.animation.core.animateFloatAsState
import android.os.SystemClock
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import com.vueo.shared.core.detail.DetailPeoplePolicy
import com.vueo.shared.core.search.MediaEntityKind
import com.vueo.shared.core.search.MediaEntityTarget
import com.vueo.tv.ui.TvDesign
import com.vueo.tv.ui.motion.TvMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** TV Details composition and remote focus map. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun TvDetailPresentation(
    active: Boolean = true,
    state: TvDetailPresentationState,
    onPlay: () -> Unit,
    onToggleList: () -> Unit,
    onToggleWatched: () -> Unit,
    onSeasonSelected: (Int) -> Unit,
    onEpisodeFocused: (com.vueo.shared.core.media.EpisodeItem) -> Unit,
    onEpisodeSelected: (com.vueo.shared.core.media.EpisodeItem) -> Unit,
    onManageEpisodes: (List<com.vueo.shared.core.media.EpisodeItem>, Boolean) -> Unit,
    onOpenRelated: (com.vueo.shared.core.media.MediaItem) -> Unit,
    onOpenEntity: (MediaEntityTarget) -> Unit,
) {
    val mediaKey = "${state.item.type}:${state.item.id}"
    val listState = rememberLazyListState()
    var movingBetweenSections by remember(mediaKey) { mutableStateOf(false) }
    var detailHasFocus by remember(mediaKey) { mutableStateOf(false) }
    var heroFocused by remember(mediaKey) { mutableStateOf(false) }
    var episodeToolbarFocused by remember(mediaKey) { mutableStateOf(false) }
    var lastVerticalRepeat by remember(mediaKey) { mutableStateOf(0L) }
    // Same row relocation boundary as Nuvio: the horizontal list handles its
    // child animation without re-running the parent's vertical relocation.
    val episodeRowResponder = remember(mediaKey) {
        object : BringIntoViewResponder {
            override fun calculateRectForParent(localRect: Rect): Rect = localRect
            override suspend fun bringChildIntoView(localRect: () -> Rect?) { }
        }
    }
    val detailBringIntoView = remember(mediaKey) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = when {
                movingBetweenSections || heroFocused -> 0f
                containerSize <= 0f || size <= 0f -> 0f
                size >= containerSize -> 0f
                else -> offset - (containerSize * .42f - size / 2f)
                    .coerceIn(0f, containerSize - size)
            }
        }
    }

    val playRequester = remember(mediaKey) { FocusRequester() }
    val listRequester = remember(mediaKey) { FocusRequester() }
    val synopsisRequester = remember(mediaKey) { FocusRequester() }
    val synopsis = state.item.description?.trim()?.takeIf { it.isNotBlank() }
    var synopsisOpen by remember(mediaKey) { mutableStateOf(false) }

    LaunchedEffect(active, synopsis) {
        if (!active || synopsis == null) synopsisOpen = false
    }
    BackHandler(enabled = active && synopsisOpen) {
        synopsisOpen = false
        playRequester.requestFocus()
    }
    val seasonRequester = remember(mediaKey) { FocusRequester() }
    val episodeRequester = remember(mediaKey) { FocusRequester() }
    val peopleContentRequester = remember(mediaKey) { FocusRequester() }
    val relatedContentRequester = remember(mediaKey) { FocusRequester() }

    val people = remember(state.item) {
        DetailPeoplePolicy.cast(state.item)
    }
    val hasCast = people.isNotEmpty()
    val hasRelated = state.related.isNotEmpty()
    val hasCompanies = state.item.networks.isNotEmpty() || state.item.productionCompanies.isNotEmpty()
    val hasPeopleTabs = hasCast || hasCompanies
    val hasSeasons = state.item.isDetailSeries() && state.seasons.isNotEmpty()
    val hasEpisodes = state.item.isDetailSeries() && state.episodes.isNotEmpty()

    val hasEpisodeMessage = state.item.isDetailSeries() && !state.loading && state.item.episodes.isEmpty()
    val peopleIndex = 1 + (if (hasSeasons) 1 else 0) + (if (hasEpisodes || hasEpisodeMessage) 1 else 0)
    val relatedIndex = peopleIndex + (if (hasPeopleTabs) 1 else 0)
    fun belowIndex(target: FocusRequester): Int = when (target) {
        seasonRequester -> 1
        episodeRequester -> if (hasSeasons) 2 else 1
        peopleContentRequester -> peopleIndex
        else -> relatedIndex
    }

    val firstBelowHero = when {
        hasSeasons -> seasonRequester
        hasEpisodes -> episodeRequester
        hasPeopleTabs -> peopleContentRequester
        hasRelated -> relatedContentRequester
        else -> null
    }
    val navigationScope = rememberCoroutineScope()
    var navigationJob by remember(mediaKey) { mutableStateOf<Job?>(null) }
    var navigationGeneration by remember(mediaKey) { mutableStateOf(0L) }
    LaunchedEffect(active) {
        if (!active) navigationJob?.cancel()
    }
    fun revealAndFocus(index: Int, target: FocusRequester) {
        // Latest navigation replaces the previous center/reveal animation.
        // Attached targets use normal focus relocation, as in Nuvio.
        val generation = ++navigationGeneration
        navigationJob?.cancel()
        movingBetweenSections = false
        if (index != 0 && runCatching { target.requestFocus() }.getOrDefault(false)) return
        movingBetweenSections = true
        navigationJob = navigationScope.launch {
            try {
                val viewport = listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
                // Reveal the next lazy item before requesting its not-yet-attached focus node.
                val visibleItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                if (visibleItem != null) {
                    val destinationOffset = if (index == 0) 0 else
                        (viewport * .42f - visibleItem.size / 2f).toInt()
                    // Place the row before focusing it, without waiting for a scroll animation.
                    listState.scrollBy((visibleItem.offset - destinationOffset).toFloat())
                } else {
                    listState.scrollToItem(index, if (index == 0) 0 else -viewport / 2)
                }
                for (attempt in 0 until 8) {
                    if (runCatching { target.requestFocus() }.getOrDefault(false)) break
                    withFrameNanos { }
                }
            } finally {
                if (navigationGeneration == generation) movingBetweenSections = false
            }
        }
    }
    fun sectionNavigation(up: Pair<Int, FocusRequester>?, down: Pair<Int, FocusRequester>?, episodeRanges: Boolean = false, blockDown: Boolean = false): Modifier =
        Modifier.onPreviewKeyEvent { event ->
            if (blockDown && event.key == Key.DirectionDown) return@onPreviewKeyEvent true
            if (episodeRanges && state.episodes.size > 50 &&
                ((event.key == Key.DirectionUp && !episodeToolbarFocused) ||
                    (event.key == Key.DirectionDown && episodeToolbarFocused))) return@onPreviewKeyEvent false
            val destination = when (event.key) {
                Key.DirectionDown -> down
                Key.DirectionUp -> up
                else -> null
            } ?: return@onPreviewKeyEvent false
            if (event.type == KeyEventType.KeyDown) {
                val now = SystemClock.uptimeMillis()
                if (event.nativeKeyEvent.repeatCount > 0 && now - lastVerticalRepeat < 80L) {
                    return@onPreviewKeyEvent true
                }
                lastVerticalRepeat = now
                revealAndFocus(destination.first, destination.second)
            }
            true
        }

    val firstBelowSeasons = when {
        hasEpisodes -> episodeRequester
        hasPeopleTabs -> peopleContentRequester
        hasRelated -> relatedContentRequester
        else -> null
    }
    val firstBelowEpisodes = when {
        hasPeopleTabs -> peopleContentRequester
        hasRelated -> relatedContentRequester
        else -> null
    }
    val peopleUp = when {
        hasEpisodes -> episodeRequester
        hasSeasons -> seasonRequester
        else -> playRequester
    }
    val relatedUpRequester = when {
        hasPeopleTabs -> peopleContentRequester
        hasEpisodes -> episodeRequester
        hasSeasons -> seasonRequester
        else -> playRequester
    }

    val backdropScrolled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 190
    val backdropAlpha by animateFloatAsState(
        targetValue = if (backdropScrolled) .55f else 1f,
        animationSpec = tvTunedSpec(TvMotionGroup.HERO, !backdropScrolled, tween(
            durationMillis = if (backdropScrolled) 180 else TvMotion.BACKDROP_MS,
            easing = if (backdropScrolled) TvMotion.EaseInOut else TvMotion.EaseOut,
        )),
        label = "detail39BackdropAlpha",
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tvTunedSpec(TvMotionGroup.HERO, !backdropScrolled, tween(
            durationMillis = if (backdropScrolled) 180 else TvMotion.BACKDROP_MS,
            easing = if (backdropScrolled) TvMotion.EaseInOut else TvMotion.EaseOut,
        )),
        label = "detail39ScrimAlpha",
    )

    // Choose one destination per activation. Later metadata updates must not
    // move focus away from a control the user has already reached.
    LaunchedEffect(mediaKey, active) {
        if (!active || detailHasFocus) return@LaunchedEffect

        fun tryFocus(target: FocusRequester): Boolean =
            runCatching { target.requestFocus() }.getOrDefault(false)

        val rememberedEpisode = VueoDetailFocusMemory.episodeId
            .takeIf { VueoDetailFocusMemory.mediaKey == mediaKey }
        val restoreEpisode = hasEpisodes && rememberedEpisode != null &&
            rememberedEpisode == state.selectedEpisode?.id
        if (restoreEpisode) {
            listState.scrollToItem(if (hasSeasons) 2 else 1)
            repeat(8) {
                if (detailHasFocus || tryFocus(episodeRequester)) return@LaunchedEffect
                withFrameNanos { }
            }
        }

        if (detailHasFocus) return@LaunchedEffect
        if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
            listState.scrollToItem(0)
        }
        repeat(8) {
            if (detailHasFocus || tryFocus(playRequester)) return@LaunchedEffect
            withFrameNanos { }
        }
        if (!detailHasFocus) tryFocus(listRequester)
    }

    val detailView = LocalView.current
    LaunchedEffect(mediaKey, active, detailHasFocus) {
        if (!active || detailHasFocus) return@LaunchedEffect
        // Let explicit row/dialog handoffs settle before recovering lost focus.
        repeat(10) { withFrameNanos { } }
        if (detailHasFocus || !detailView.hasWindowFocus()) return@LaunchedEffect
        listState.scrollToItem(0)
        repeat(4) {
            withFrameNanos { }
            if (detailHasFocus || !detailView.hasWindowFocus()) return@LaunchedEffect
            if (runCatching { playRequester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
        runCatching { listRequester.requestFocus() }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(TvDesign.Black),
    ) {
        val heroHeight = maxHeight
        VueoDetailBackdrop(
            item = state.item,
            imageAlpha = backdropAlpha,
            scrimAlpha = scrimAlpha,
        )

        CompositionLocalProvider(LocalBringIntoViewSpec provides detailBringIntoView) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().onFocusChanged { detailHasFocus = it.hasFocus }.focusGroup(),
            state = listState,
            contentPadding = PaddingValues(bottom = when {
                hasRelated -> 12.dp
                hasPeopleTabs -> maxOf(88.dp, maxHeight / 2 - 96.dp)
                else -> 88.dp
            }),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "vueo-hero:$mediaKey") {
                Box(Modifier.onFocusChanged { heroFocused = it.hasFocus }.focusGroup()
                    .then(sectionNavigation(null, firstBelowHero?.let { belowIndex(it) to it }))) {
                VueoDetailHero(
                    state = state,
                    heroHeight = heroHeight,
                    playRequester = playRequester,
                    listRequester = listRequester,
                    downRequester = firstBelowHero,
                    onPlay = onPlay,
                    onOpenSynopsis = if (active && synopsis != null) ({ synopsisOpen = true }) else null,
                    onToggleList = onToggleList,
                    onToggleWatched = onToggleWatched,
                )
                }
            }

            if (hasSeasons) {
                item(key = "vueo-seasons:$mediaKey") {
                    Box(sectionNavigation(0 to playRequester, firstBelowSeasons?.let { belowIndex(it) to it })) {
                    VueoDetailSeasonTabs(
                        seasons = state.seasons,
                        selectedSeason = state.selectedSeason,
                        sectionRequester = seasonRequester,
                        upRequester = playRequester,
                        downRequester = firstBelowSeasons,
                        onSelect = onSeasonSelected,
                    )
                    }
                }
            }

            if (hasEpisodes) {
                item(key = "vueo-episodes:$mediaKey:${state.selectedSeason}") {
                    Box(sectionNavigation(
                        if (hasSeasons) 1 to seasonRequester else 0 to playRequester,
                        firstBelowEpisodes?.let { belowIndex(it) to it },
                        episodeRanges = true,
                    ).bringIntoViewResponder(episodeRowResponder)) {
                    VueoDetailEpisodes(
                        media = state.item,
                        episodes = state.episodes,
                        episodeRatings = state.episodeRatings,
                        selectedEpisode = state.selectedEpisode,
                        history = state.history,
                        watchedEpisodeKeys = state.watchedEpisodeKeys,
                        onManageEpisodes = onManageEpisodes,
                        sectionRequester = episodeRequester,
                        upRequester = if (hasSeasons) seasonRequester else playRequester,
                        downRequester = firstBelowEpisodes,
                        onFocused = onEpisodeFocused,
                        onOpen = onEpisodeSelected,
                        onToolbarFocus = { episodeToolbarFocused = it },
                    )
                    }
                }
            } else if (state.item.isDetailSeries() && !state.loading && state.item.episodes.isEmpty()) {
                item(key = "vueo-episodes-empty:$mediaKey") {
                    VueoDetailMessage("Episodes are not available for this title yet.")
                }
            }

            if (hasPeopleTabs) {
                item(key = "vueo-people-tabs:$mediaKey") {
                    val upIndex = when {
                        hasEpisodes -> if (hasSeasons) 2 else 1
                        hasSeasons -> 1
                        else -> 0
                    }
                    VueoDetailCastCompanyTabs(
                        mediaKey = mediaKey,
                        cast = people,
                        production = state.item.productionCompanies,
                        networks = state.item.networks,
                        sectionRequester = peopleContentRequester,
                        upRequester = peopleUp,
                        downRequester = if (hasRelated) relatedContentRequester else null,
                        onCenterContent = { contentTop, contentHeight ->
                            val generation = ++navigationGeneration
                            navigationJob?.cancel()
                            movingBetweenSections = true
                            navigationJob = navigationScope.launch {
                                try {
                                    val layout = listState.layoutInfo
                                    val section = layout.visibleItemsInfo.firstOrNull { it.index == peopleIndex }
                                    if (section != null) {
                                        val viewportCenter = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
                                        val distance = section.offset + contentTop + contentHeight / 2f - viewportCenter
                                        if (kotlin.math.abs(distance) > 1f) {
                                            listState.animateScrollBy(distance,
                                                animationSpec = spring(dampingRatio = .95f, stiffness = 180f))
                                        }
                                    }
                                } finally {
                                    if (navigationGeneration == generation) movingBetweenSections = false
                                }
                            }
                        },
                        onMoveUp = { revealAndFocus(upIndex, peopleUp) },
                        onMoveDown = if (hasRelated) ({ revealAndFocus(relatedIndex, relatedContentRequester) }) else null,
                        onOpenCast = { person ->
                            onOpenEntity(MediaEntityTarget(kind = MediaEntityKind.ACTOR, name = person.name))
                        },
                        onOpenCompany = { company, isNetwork ->
                            onOpenEntity(MediaEntityTarget(
                                kind = if (isNetwork) MediaEntityKind.NETWORK else MediaEntityKind.COMPANY,
                                name = company.name,
                                tmdbId = company.tmdbId,
                            ))
                        },
                    )
                }
            }

            if (hasRelated) {
                item(key = "vueo-related:$mediaKey") {
                    val relatedUpIndex = when {
                        hasPeopleTabs -> peopleIndex
                        hasEpisodes -> if (hasSeasons) 2 else 1
                        hasSeasons -> 1
                        else -> 0
                    }
                    Box(sectionNavigation(relatedUpIndex to relatedUpRequester, null, blockDown = true)
                        .bringIntoViewResponder(episodeRowResponder)) {
                    VueoDetailRelatedSection(
                        items = state.related,
                        sectionRequester = relatedContentRequester,
                        upRequester = relatedUpRequester,
                        usesTmdb = state.tmdbMoreLikeThisEnabled,
                        onOpen = onOpenRelated,
                    )
                    }
                }
            }

        }

        }

        if (state.loading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 28.dp, end = 36.dp)
                    .size(22.dp),
                color = TvDesign.Accent,
                strokeWidth = 2.dp,
            )
        }

        AnimatedVisibility(
            visible = active && synopsisOpen && synopsis != null,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = fadeIn(tween(180)) + slideInHorizontally(tween(180, easing = TvMotion.EaseOut)) { it / 8 },
            exit = fadeOut(tween(130)) + slideOutHorizontally(tween(130)) { it / 8 },
        ) {
            if (synopsis != null) {
                TvDetailSynopsisPanel(synopsis, synopsisRequester, active && synopsisOpen)
            }
        }
    }
}

@Composable
private fun TvDetailSynopsisPanel(synopsis: String, requester: FocusRequester, active: Boolean) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val scrollStep = with(LocalDensity.current) { 56.dp.toPx() }
    LaunchedEffect(active) {
        if (active) requester.requestFocus()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth(.44f)
            .fillMaxHeight()
            .background(TvDesign.SurfaceElevated.copy(alpha = .97f))
            .focusRequester(requester)
            .focusProperties {
                up = FocusRequester.Cancel
                down = FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            }
            .onPreviewKeyEvent { event ->
                val direction = when (event.key) {
                    Key.DirectionUp -> -1
                    Key.DirectionDown -> 1
                    else -> return@onPreviewKeyEvent false
                }
                if (active && event.type == KeyEventType.KeyDown) {
                    scope.launch { scroll.animateScrollBy(direction * scrollStep, spring(dampingRatio = .95f, stiffness = 180f)) }
                }
                true
            }
            .focusable(active)
            .padding(horizontal = 30.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Sinopsis", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Text(
            synopsis,
            modifier = Modifier.verticalScroll(scroll),
            color = Color.White.copy(alpha = .90f),
            fontSize = 16.sp,
            lineHeight = 24.sp,
        )
    }
}
