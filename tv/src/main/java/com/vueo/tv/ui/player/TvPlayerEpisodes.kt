package com.vueo.tv.player

import com.vueo.tv.source.focusSourceTab
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.vueo.tv.source.TvPrivateSourceLabels
import com.vueo.tv.source.tvPrivateSourcesEnabled
import com.vueo.tv.ui.motion.revealFocusItem
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.key
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.vueo.tv.ui.motion.TvFocusLazyColumn
import com.vueo.tv.ui.motion.TvFocusLazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vueo.shared.core.media.EpisodeItem
import com.vueo.shared.core.storage.PlayerVideoFit
import com.vueo.tv.ui.rememberTvEpisodeRanges
import com.vueo.tv.ui.TvEpisodeRangeControls
import com.vueo.tv.ui.TvDesign
import com.vueo.tv.ui.TvNetworkImage

internal data class TvEpisodeProgress(
    val positionMs: Long,
    val durationMs: Long,
) {
    val fraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toDouble() / durationMs.toDouble()).coerceIn(0.0, 1.0).toFloat()
        } else 0f

    val completed: Boolean
        get() = durationMs > 0L && (positionMs >= durationMs - 20_000L || fraction >= 0.95f)

    val resumable: Boolean
        get() = !completed && positionMs > 0L && durationMs > 0L
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VueoPlayerEpisodesPanel(
    mediaTitle: String,
    media: com.vueo.shared.core.media.MediaItem,
    episodes: List<EpisodeItem>,
    currentEpisode: EpisodeItem?,
    watchedEpisodeKeys: Set<Pair<Int, Int>>,
    episodeProgress: Map<Pair<Int, Int>, TvEpisodeProgress>,
    onInteraction: () -> Unit,
    onDismiss: () -> Unit,
    onSelected: (EpisodeItem) -> Unit,
    panelModifier: Modifier = Modifier,
) {
    val seasons = remember(episodes) {
        val normal = episodes.map { it.season }.distinct().filter { it > 0 }.sorted()
        normal + episodes.map { it.season }.distinct().filter { it == 0 }
    }
    var selectedSeason by remember(episodes, currentEpisode?.season) {
        mutableIntStateOf(
            currentEpisode?.season?.takeIf { it in seasons }
                ?: seasons.firstOrNull()
                ?: 1
        )
    }
    val seasonEpisodes = remember(episodes, selectedSeason) {
        episodes.filter { it.season == selectedSeason }.sortedBy { it.episode }
    }
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val artworkSettings = remember(context) { com.vueo.shared.core.storage.SettingsStore(context) }
    val artworkPlugins = remember(context) { com.vueo.shared.core.plugin.PluginStore(context) }
    val tmdbApiKey = artworkPlugins.tmdbApiKey()
    val artworkEnabled = artworkSettings.tmdbArtworkEnrichmentEnabled()
    val metadataEnabled = artworkSettings.tmdbMetadataEnrichmentEnabled()
    var tmdbArtwork by remember(media.type, media.id, tmdbApiKey) {
        mutableStateOf<Map<Pair<Int, Int>, String>>(emptyMap())
    }
    var tmdbOverviews by remember(media.type, media.id, tmdbApiKey) {
        mutableStateOf<Map<Pair<Int, Int>, String>>(emptyMap())
    }
    var attemptedSeasons by remember(media.type, media.id, tmdbApiKey) { mutableStateOf(emptySet<Int>()) }
    var failedPrimaries by remember(media.type, media.id) { mutableStateOf(emptySet<Pair<Int, Int>>()) }
    val needsArtwork = artworkEnabled && seasonEpisodes.any {
        com.vueo.shared.core.player.EpisodeArtworkPolicy.usable(it.thumbnail) == null ||
            (it.season to it.episode) in failedPrimaries
    }
    val needsOverview = metadataEnabled && seasonEpisodes.any { it.overview.isNullOrBlank() }
    LaunchedEffect(media.type, media.id, selectedSeason, needsArtwork, needsOverview, tmdbApiKey) {
        val season = selectedSeason
        if (tmdbApiKey.isBlank() || (!needsArtwork && !needsOverview) || season in attemptedSeasons) return@LaunchedEffect
        try {
            val metadata = com.vueo.shared.core.diagnostics.PerformanceDiagnostics.measuredContext(
                kotlinx.coroutines.Dispatchers.IO, "tv_player_episode_artwork",
                com.vueo.shared.core.diagnostics.PerformanceDiagnostics.Tab.PLAYER,
            ) {
                com.vueo.shared.core.enrichment.TmdbEnhancementClient.playerSeasonMetadata(media, season, tmdbApiKey)
            }
            tmdbArtwork = tmdbArtwork + metadata.mapNotNull { episode ->
                com.vueo.shared.core.player.EpisodeArtworkPolicy.usable(episode.thumbnail)
                    ?.let { (episode.season to episode.episode) to it }
            }.toMap()
            tmdbOverviews = tmdbOverviews + metadata.mapNotNull { episode ->
                episode.overview?.takeIf { it.isNotBlank() }
                    ?.let { (episode.season to episode.episode) to it }
            }.toMap()
            attemptedSeasons = attemptedSeasons + season
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            attemptedSeasons = attemptedSeasons + season
        }
    }
    val ranges = rememberTvEpisodeRanges(seasonEpisodes, currentEpisode?.id)
    val rangeRequester = remember { FocusRequester() }
    val episodeEntryRequester = remember { FocusRequester() }
    var episodeEntryRequest by remember { mutableIntStateOf(0) }
    val seasonRequesters = remember(seasons) {
        List(seasons.size.coerceAtLeast(1)) { FocusRequester() }
    }
    val selectedSeasonIndex = seasons.indexOf(selectedSeason).coerceAtLeast(0)
    val seasonListState = rememberLazyListState()
    var lastFocusedSeasonIndex by remember(seasons) {
        mutableIntStateOf(selectedSeasonIndex)
    }
    val seasonReturnRequester = seasonRequesters.getOrNull(lastFocusedSeasonIndex)
        ?: seasonRequesters.getOrNull(selectedSeasonIndex)
        ?: FocusRequester.Cancel

    LaunchedEffect(selectedSeasonIndex, seasons) {
        if (seasons.isNotEmpty()) {
            seasonListState.revealFocusItem(selectedSeasonIndex)
        }
    }
    val listTopRequester = if (ranges.enabled) rangeRequester else if (seasons.size > 1) seasonReturnRequester else FocusRequester.Cancel

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .then(panelModifier)
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(VueoPlayerPanelWidth)
                .background(TvDesign.SurfaceElevated.copy(alpha = 0.961f))
                .padding(start = 20.dp, top = 24.dp, end = 28.dp, bottom = 28.dp),
        ) {
            VueoPanelHeader("Episodes", mediaTitle, Modifier.padding(horizontal = 8.dp))
            Spacer(Modifier.height(12.dp))
            if (seasons.size > 1) {
                TvFocusLazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    state = seasonListState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    itemsIndexed(seasons, key = { _, season -> season }) { index, season ->
                        VueoSeasonChip(
                            season = season,
                            selected = season == selectedSeason,
                            requester = seasonRequesters[index],
                            upRequester = FocusRequester.Cancel,
                            downRequester = FocusRequester.Cancel,
                            onDown = {
                                if (ranges.enabled) runCatching { rangeRequester.requestFocus() } else episodeEntryRequest++
                            },
                            blockLeft = index == 0,
                            blockRight = index == seasons.lastIndex,
                            onInteraction = onInteraction,
                            onFocused = { lastFocusedSeasonIndex = index },
                        ) {
                            selectedSeason = season
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            TvEpisodeRangeControls(ranges, rangeRequester,
                if (seasons.size > 1) seasonReturnRequester else FocusRequester.Cancel,
                onDown = { ranges.focusCards = true; ranges.focusRequest++ },
                onInteraction = onInteraction)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    VueoEpisodeList(
                        episodes = ranges.visible.map { episode ->
                            if (metadataEnabled && episode.overview.isNullOrBlank()) {
                                val overview = tmdbOverviews[episode.season to episode.episode]
                                if (overview != null) episode.copy(overview = overview) else episode
                            } else episode
                        },
                        artwork = if (artworkEnabled) tmdbArtwork else emptyMap(),
                        fallbackBackground = media.background,
                        fallbackPoster = media.poster,
                        onPrimaryArtworkFailed = { failedPrimaries = failedPrimaries + it },
                        currentEpisode = currentEpisode,
                        watchedEpisodeKeys = watchedEpisodeKeys,
                        episodeProgress = episodeProgress,
                        entryFocusRequester = episodeEntryRequester,
                        entryRequest = episodeEntryRequest,
                        topRequester = listTopRequester,
                        onInteraction = onInteraction,
                        onSelected = onSelected,
                        targetEpisodeId = if (ranges.enabled) ranges.targetId else null,
                        rangeFocusRequest = ranges.focusRequest,
                        focusRangeCards = ranges.focusCards,
                    )
                }
            }
        }
    }
}

@Composable
private fun VueoSeasonChip(
    season: Int,
    selected: Boolean,
    requester: FocusRequester,
    upRequester: FocusRequester,
    downRequester: FocusRequester,
    onDown: () -> Unit,
    blockLeft: Boolean,
    blockRight: Boolean,
    onInteraction: () -> Unit,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember(season) { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .focusRequester(requester)
            .focusProperties {
                up = upRequester
                down = downRequester
                if (blockLeft) left = FocusRequester.Cancel
                if (blockRight) right = FocusRequester.Cancel
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) {
                    onInteraction()
                    onFocused()
                }
            }
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    if (event.type == KeyEventType.KeyDown) {
                        onInteraction()
                        onDown()
                    }
                    return@onPreviewKeyEvent true
                }
                if (!event.isTvPanelActivationKey()) return@onPreviewKeyEvent false
                onInteraction()
                if (event.type == KeyEventType.KeyUp) onClick()
                true
            }
            .focusable()
            .clickable(onClick = onClick)
            .background(
                when {
                    selected -> TvDesign.Accent
                    focused -> TvDesign.FocusSurface
                    else -> TvDesign.SurfaceRaised
                },
                shape,
            )
            .border(
                1.dp,
                if (focused) TvDesign.Accent else Color.White.copy(alpha = .12f),
                shape,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            if (season == 0) "Specials" else "Season $season",
            color = if (selected) TvDesign.OnAccent else Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VueoEpisodeList(
    episodes: List<EpisodeItem>,
    artwork: Map<Pair<Int, Int>, String>,
    fallbackBackground: String?,
    fallbackPoster: String?,
    onPrimaryArtworkFailed: (Pair<Int, Int>) -> Unit,
    currentEpisode: EpisodeItem?,
    watchedEpisodeKeys: Set<Pair<Int, Int>>,
    episodeProgress: Map<Pair<Int, Int>, TvEpisodeProgress>,
    entryFocusRequester: FocusRequester,
    entryRequest: Int,
    topRequester: FocusRequester,
    onInteraction: () -> Unit,
    onSelected: (EpisodeItem) -> Unit,
    targetEpisodeId: String? = null,
    rangeFocusRequest: Int = 0,
    focusRangeCards: Boolean = false,
) {
    val currentIndex = episodes.indexOfFirst { episode ->
        if (targetEpisodeId != null) targetEpisodeId == episode.id else currentEpisode?.let {
            it.id == episode.id ||
                (it.season == episode.season && it.episode == episode.episode)
        } == true
    }.coerceAtLeast(0)
    val state = key(episodes.firstOrNull()?.id) { rememberLazyListState(initialFirstVisibleItemIndex = currentIndex) }
    val requesters = remember(episodes.map { it.id }, currentIndex, entryFocusRequester) {
        List(episodes.size.coerceAtLeast(1)) { index ->
            if (index == currentIndex) entryFocusRequester else FocusRequester()
        }
    }
    var initialFocusAssigned by remember { mutableStateOf(false) }

    LaunchedEffect(initialFocusAssigned, episodes, currentEpisode?.id) {
        if (initialFocusAssigned || episodes.isEmpty()) return@LaunchedEffect
        state.revealFocusItem(currentIndex)
        if (requesters[currentIndex].requestTvFocus()) {
            initialFocusAssigned = true
        }
    }


    LaunchedEffect(entryRequest) {
        if (entryRequest == 0 || episodes.isEmpty()) return@LaunchedEffect
        state.revealFocusItem(currentIndex)
        withFrameNanos { }
        entryFocusRequester.requestTvFocus()
    }

    LaunchedEffect(rangeFocusRequest) {
        if (rangeFocusRequest > 0 && focusRangeCards && episodes.isNotEmpty()) {
            state.revealFocusItem(currentIndex)
            withFrameNanos { }
            entryFocusRequester.requestTvFocus()
        }
    }

    TvFocusLazyColumn(
        state = state,
        modifier = Modifier.fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
    ) {
        itemsIndexed(episodes, key = { _, episode -> episode.id }) { index, episode ->
            val selected = currentEpisode?.let {
                it.id == episode.id ||
                    (it.season == episode.season && it.episode == episode.episode)
            } == true
            VueoEpisodeRow(
                episode = episode,
                alternateThumbnail = artwork[episode.season to episode.episode],
                fallbackBackground = fallbackBackground,
                fallbackPoster = fallbackPoster,
                onPrimaryArtworkFailed = { onPrimaryArtworkFailed(episode.season to episode.episode) },
                selected = selected,
                watched = (episode.season to episode.episode) in watchedEpisodeKeys,
                progress = episodeProgress[episode.season to episode.episode],
                requester = requesters[index],
                topRequester = topRequester,
                blockUp = index == 0,
                blockDown = index == episodes.lastIndex,
                onInteraction = onInteraction,
                onSelected = { onSelected(episode) },
            )
        }
    }
}

@Composable
private fun VueoEpisodeRow(
    episode: EpisodeItem,
    alternateThumbnail: String?,
    fallbackBackground: String?,
    fallbackPoster: String?,
    onPrimaryArtworkFailed: () -> Unit,
    selected: Boolean,
    watched: Boolean,
    progress: TvEpisodeProgress?,
    requester: FocusRequester,
    topRequester: FocusRequester,
    blockUp: Boolean,
    blockDown: Boolean,
    onInteraction: () -> Unit,
    onSelected: () -> Unit,
) {
    var focused by remember(episode.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(requester)
            .focusProperties {
                if (blockUp) up = topRequester
                if (blockDown) down = FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onInteraction()
            }
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                if (native.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                    native.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                    (native.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && blockDown)
                ) {
                    if (event.type == KeyEventType.KeyDown && native.repeatCount == 0) onInteraction()
                    // Episode cards never change the 50-episode group. Range changes
                    // belong exclusively to the range chips above the list.
                    return@onPreviewKeyEvent true
                }
                if (!event.isTvPanelActivationKey()) return@onPreviewKeyEvent false
                onInteraction()
                if (event.type == KeyEventType.KeyUp) onSelected()
                true
            }
            .focusable()
            .clickable(onClick = onSelected)
            .background(if (selected) TvDesign.Accent else if (focused) TvDesign.FocusSurface else Color.Transparent, shape)
            .border(
                if (focused) 2.dp else 1.dp,
                when {
                    focused -> TvDesign.Accent
                    selected -> TvDesign.Accent
                    else -> Color.White.copy(alpha = .07f)
                },
                shape,
            )
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(120.dp)
                .height(68.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(TvDesign.SurfaceRaised)
        ) {
            val artworkCandidates = remember(episode.thumbnail, alternateThumbnail, fallbackBackground, fallbackPoster) {
                com.vueo.shared.core.player.EpisodeArtworkPolicy.candidates(
                    episode.thumbnail, alternateThumbnail, fallbackBackground, fallbackPoster,
                )
            }
            var failedArtwork by remember(episode.id, episode.season, episode.episode, episode.thumbnail) {
                mutableStateOf(emptySet<String>())
            }
            val artworkUrl = com.vueo.shared.core.player.EpisodeArtworkPolicy.next(artworkCandidates, failedArtwork)
            TvNetworkImage(
                artworkUrl,
                episode.title,
                Modifier.fillMaxSize(),
                ContentScale.Crop,
                TvDesign.SurfaceRaised,
                onLoadResult = { loaded ->
                    if (!loaded && artworkUrl != null) {
                        failedArtwork = failedArtwork + artworkUrl
                        if (artworkUrl == com.vueo.shared.core.player.EpisodeArtworkPolicy.usable(episode.thumbnail)) {
                            onPrimaryArtworkFailed()
                        }
                    }
                },
                fadeEnabled = false,
            )
            val progressFraction = when {
                selected && (progress?.durationMs ?: 0L) > 0L -> progress?.fraction
                !selected && watched -> 1f
                (progress?.durationMs ?: 0L) > 0L && (progress?.positionMs ?: 0L) > 0L -> progress?.fraction
                else -> null
            }
            progressFraction?.let { fraction ->
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(Color.Black.copy(alpha = .58f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(TvDesign.Accent.copy(alpha = .92f))
                    )
                }
            }
            Text(
                "S${episode.season}E${episode.episode}",
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(7.dp)
                    .background(Color.Black.copy(alpha = .72f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(9.dp)
                        .background(TvDesign.Accent, CircleShape)
                )
            } else if (watched) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .background(Color.Black.copy(alpha = .74f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Watched",
                        tint = Color.White.copy(alpha = .88f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val foreground = if (selected) TvDesign.OnAccent else Color.White
            Text(
                episode.title.ifBlank { "Episode ${episode.episode}" },
                color = foreground,
                fontSize = 13.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            vueoPlayerFormatReleaseDate(episode.released)?.let {
                Text(it, color = foreground.copy(alpha = .65f), fontSize = 10.sp)
            }
            episode.overview?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    color = (if (selected) TvDesign.OnAccent else Color.White).copy(alpha = .48f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when {
                selected -> Unit
                watched -> {
                    Text(
                        "Watched",
                        color = Color.White.copy(alpha = .62f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                progress?.resumable == true -> {
                    Text(
                        "Resume ${vueoEpisodeProgressTime(progress.positionMs)}",
                        color = Color.White.copy(alpha = .72f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            VueoPanelStatusBadge("Playing", TvDesign.OnAccent)
        }
    }
}

private fun vueoEpisodeProgressTime(positionMs: Long): String {
    val totalSeconds = (positionMs.coerceAtLeast(0L) / 1_000L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
