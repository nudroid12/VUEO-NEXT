package com.vueo.tv.source

import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.size
import com.vueo.tv.ui.motion.revealFocusItem
import androidx.compose.material.icons.filled.Schedule

import com.vueo.tv.ui.motion.*
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.vueo.tv.ui.motion.TvFocusLazyColumn
import com.vueo.tv.ui.motion.TvFocusLazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vueo.shared.core.media.StreamSource
import com.vueo.tv.ui.TvDesign
import com.vueo.tv.ui.TvNetworkImage
import com.vueo.tv.ui.motion.TvMotion
import kotlinx.coroutines.delay

private val SourceHorizontalOuterPadding = 52.dp
private val SourceRightTopPadding = 48.dp
private val SourcePanelShape = RoundedCornerShape(18.dp)
private val SourceCardShape = RoundedCornerShape(12.dp)
private val SourceChipShape = RoundedCornerShape(20.dp)
private const val SourceKeyRepeatThrottleMs = 112L

/** Vueo-inspired 40/60 TV source-selection composition. */
@Composable
internal fun TvSourcePresentation(
    active: Boolean = true,
    initialFocusedSourceKey: String? = null,
    state: TvSourcePresentationState,
    onSelectProvider: (String) -> Unit,
    onToggleDetails: () -> Unit,
    onRefresh: () -> Unit,
    onStop: () -> Unit,
    onSourceFocused: (StreamSource) -> Unit,
    onPlay: (StreamSource) -> Unit,
) {
    val listState = rememberLazyListState()
    val chipListState = rememberLazyListState()
    val handoffRequester = remember { FocusRequester() }
    val handoffEntry = remember { booleanArrayOf(false) }

    fun parkSourceFocus(): Boolean {
        handoffEntry[0] = true
        return try {
            runCatching { handoffRequester.requestFocus() }.getOrDefault(false)
        } finally {
            handoffEntry[0] = false
        }
    }
    val refreshRequester = remember(state.media.id, state.episode?.id) { FocusRequester() }
    val retryRequester = remember(state.media.id, state.episode?.id) { FocusRequester() }
    val allRequester = remember(state.media.id, state.episode?.id) { FocusRequester() }
    val detailsRequester = remember(state.media.id, state.episode?.id) { FocusRequester() }
    val providerRequesters = remember(state.media.id, state.episode?.id) {
        mutableMapOf<String, FocusRequester>()
    }
    val sourceRequesters = remember(state.media.id, state.episode?.id) {
        mutableMapOf<String, FocusRequester>()
    }
    var focusedSourceKey by remember(state.media.id, state.episode?.id) { mutableStateOf<String?>(null) }
    var userInteracted by remember(state.media.id, state.episode?.id) { mutableStateOf(false) }
    var focusFirstAfterProviderCycle by remember(state.media.id, state.episode?.id) { mutableStateOf(false) }
    var lastProviderCycleMs by remember { mutableLongStateOf(0L) }

    fun providerRequester(provider: String): FocusRequester =
        if (provider == SOURCE_PROVIDER_ALL) allRequester
        else providerRequesters.getOrPut(provider) { FocusRequester() }

    fun sourceRequester(source: StreamSource): FocusRequester =
        sourceRequesters.getOrPut(sourceStableKey(source)) { FocusRequester() }

    fun selectedProviderRequester(): FocusRequester =
        providerRequester(
            state.selectedProvider.takeIf { it in state.visibleProviders }
                ?: SOURCE_PROVIDER_ALL
        )

    fun cycleProvider(delta: Int): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - lastProviderCycleMs < SourceKeyRepeatThrottleMs) return true
        lastProviderCycleMs = now

        val options = listOf(SOURCE_PROVIDER_ALL) + state.visibleProviders
        if (options.size <= 1) return true
        val current = options.indexOf(state.selectedProvider).coerceAtLeast(0)
        val target = current + delta
        if (target !in options.indices) return true
        if (!parkSourceFocus()) return true
        userInteracted = true
        focusFirstAfterProviderCycle = true
        onSelectProvider(options[target])
        return true
    }

    val automaticSourceIndex = state.filteredSources.indexOfFirst {
        sourceStableKey(it) == initialFocusedSourceKey
    }.coerceAtLeast(0)
    val automaticSource = state.filteredSources.getOrNull(automaticSourceIndex)
    val automaticSourceKey = automaticSource?.let(::sourceStableKey)
    LaunchedEffect(automaticSourceKey, automaticSourceIndex, userInteracted, active) {
        if (!active || userInteracted || automaticSource == null || focusedSourceKey == automaticSourceKey) {
            return@LaunchedEffect
        }
        listState.revealFocusItem(automaticSourceIndex)
        val requester = sourceRequester(automaticSource)
        repeat(4) {
            withFrameNanos { }
            if (userInteracted || runCatching { requester.requestFocus() }.getOrDefault(false)) {
                return@LaunchedEffect
            }
        }
    }

    LaunchedEffect(state.selectedProvider, state.filteredSources, focusFirstAfterProviderCycle, active) {
        if (!active) return@LaunchedEffect
        if (!focusFirstAfterProviderCycle) return@LaunchedEffect
        val firstSource = state.filteredSources.firstOrNull()
        if (firstSource != null) {
            listState.scrollToItem(0)
            repeat(4) {
                withFrameNanos { }
                if (!focusFirstAfterProviderCycle) return@LaunchedEffect
                if (runCatching { sourceRequester(firstSource).requestFocus() }.getOrDefault(false)) {
                    focusFirstAfterProviderCycle = false
                    return@LaunchedEffect
                }
            }
        }
        val index = (listOf(SOURCE_PROVIDER_ALL) + state.visibleProviders).indexOf(state.selectedProvider)
        focusSourceTab(chipListState, index, selectedProviderRequester()) { focusFirstAfterProviderCycle }
        focusFirstAfterProviderCycle = false
    }

    LaunchedEffect(state.searching, state.error, state.rankedSources.isEmpty(), userInteracted, active) {
        if (!active) return@LaunchedEffect
        if (userInteracted || state.searching) return@LaunchedEffect
        if (state.rankedSources.isEmpty()) {
            delay(90)
            val target = if (state.error != null) retryRequester else refreshRequester
            runCatching { target.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (active && event.type == KeyEventType.KeyDown) userInteracted = true
                false
            }
            .background(TvDesign.Black),
    ) {
        Box(
            Modifier.size(1.dp)
                .focusProperties { onEnter = { if (!handoffEntry[0]) cancelFocusChange() } }
                .focusGroup(),
        ) {
            Box(Modifier.fillMaxSize().focusRequester(handoffRequester)
                .focusable(enabled = active && state.visibleProviders.isNotEmpty()))
        }
        SourceBackdrop(
            url = state.media.background ?: state.media.poster,
            loading = state.searching,
        )

        Row(Modifier.fillMaxSize()) {
            SourceIdentitySection(
                state = state,
                detailsRequester = detailsRequester,
                refreshRequester = refreshRequester,
                onToggleDetails = onToggleDetails,
                modifier = Modifier
                    .weight(.40f)
                    .fillMaxHeight(),
            )

            SourceResultsSection(
                chipListState = chipListState,
                state = state,
                listState = listState,
                refreshRequester = refreshRequester,
                retryRequester = retryRequester,
                allRequester = allRequester,
                providerRequester = ::providerRequester,
                sourceRequester = ::sourceRequester,
                selectedProviderRequester = ::selectedProviderRequester,
                onInteraction = {
                    userInteracted = true
                    focusFirstAfterProviderCycle = false
                },
                onSelectProvider = onSelectProvider,
                onRefresh = {
                    userInteracted = true
                    onRefresh()
                },
                onStop = {
                    userInteracted = true
                    onStop()
                },
                onSourceFocused = { source ->
                    focusedSourceKey = sourceStableKey(source)
                    if (userInteracted) onSourceFocused(source)
                },
                onCycleProvider = ::cycleProvider,
                onPlay = onPlay,
                modifier = Modifier
                    .weight(.60f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun SourceBackdrop(
    url: String?,
    loading: Boolean,
) {
    val alpha by animateFloatAsState(
        targetValue = if (loading) .70f else .50f,
        animationSpec = tvTunedSpec(TvMotionGroup.HERO, !loading, tween(
            durationMillis = TvMotion.BACKDROP_MS,
            easing = TvMotion.EaseOut,
        )),
        label = "sourceBackdropAlpha",
    )

    Box(Modifier.fillMaxSize()) {
        TvNetworkImage(
            url = url,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { this.alpha = alpha.coerceIn(0f, 1f) },
            contentScale = ContentScale.Crop,
            fallback = TvDesign.Black,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.0f to TvDesign.Black,
                            .15f to TvDesign.Black.copy(alpha = .85f),
                            .30f to TvDesign.Black.copy(alpha = .40f),
                            .50f to TvDesign.Black.copy(alpha = .15f),
                            .70f to TvDesign.Black.copy(alpha = .40f),
                            .85f to TvDesign.Black.copy(alpha = .85f),
                            1.0f to TvDesign.Black,
                        )
                    )
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to TvDesign.Black.copy(alpha = .10f),
                        .62f to Color.Transparent,
                        1f to TvDesign.Black.copy(alpha = .58f),
                    )
                ),
        )
    }
}

@Composable
private fun SourceIdentitySection(
    state: TvSourcePresentationState,
    detailsRequester: FocusRequester,
    refreshRequester: FocusRequester,
    onToggleDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val episodeLabel = sourceEpisodeLabel(state.episode)
    val mediaInfo = remember(state.media) {
        listOfNotNull(
            state.media.genres.take(2).takeIf { it.isNotEmpty() }?.joinToString(" • "),
            state.media.releaseInfo?.takeIf(String::isNotBlank),
            state.media.runtimeMinutes?.takeIf { it > 0 }?.let(::formatRuntimeMinutes),
        ).joinToString(" • ")
    }

    Box(
        modifier = modifier.padding(start = SourceHorizontalOuterPadding, end = 28.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(.82f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = state.media.name,
                color = TvDesign.White,
                fontSize = 34.sp,
                lineHeight = 39.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            episodeLabel?.let { label ->
                Spacer(Modifier.height(10.dp))
                Text(
                    text = label,
                    color = TvDesign.White.copy(alpha = .84f),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            if (mediaInfo.isNotBlank()) {
                Spacer(Modifier.height(9.dp))
                Text(
                    text = mediaInfo,
                    color = TvDesign.Muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(28.dp))
            SourceDiscoveryStatus(state)

            Spacer(Modifier.height(15.dp))
            SourceDetailsButton(
                selected = state.showEngineDetails,
                requester = detailsRequester,
                rightRequester = refreshRequester,
                onClick = onToggleDetails,
            )
        }
    }
}

@Composable
private fun SourceDetailsButton(
    selected: Boolean,
    requester: FocusRequester,
    rightRequester: FocusRequester,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .height(34.dp)
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (
                    event.type == KeyEventType.KeyDown &&
                    event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                ) {
                    runCatching { rightRequester.requestFocus() }
                    true
                } else {
                    false
                }
            }
            .background(
                color = when {
                    focused -> TvDesign.Accent.copy(alpha = .18f)
                    selected -> TvDesign.Accent.copy(alpha = .14f)
                    else -> TvDesign.Surface.copy(alpha = .72f)
                },
                shape = SourceChipShape,
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> TvDesign.Accent.copy(alpha = .92f)
                    selected -> TvDesign.Accent.copy(alpha = .46f)
                    else -> TvDesign.White.copy(alpha = .10f)
                },
                shape = SourceChipShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Details",
            color = when {
                focused -> TvDesign.White
                selected -> TvDesign.Accent
                else -> TvDesign.White.copy(alpha = .72f)
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SourceDiscoveryStatus(state: TvSourcePresentationState) {
    val discoveryActive = state.searching || state.loadingProviders.isNotEmpty()
    if (discoveryActive) {
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth(.76f)
                .height(2.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = TvDesign.Accent,
            trackColor = TvDesign.White.copy(alpha = .10f),
        )
        Spacer(Modifier.height(10.dp))
    }

    val statusText = when {
        discoveryActive && !state.privateSources -> state.progress.ifBlank {
            "Searching • ${state.rankedSources.size} found"
        }
        discoveryActive -> "Searching • ${state.rankedSources.size} found"
        state.rankedSources.isNotEmpty() ->
            "${state.rankedSources.size} playable • ${state.visibleProviders.size} providers"
        state.error != null -> "Source discovery failed"
        state.stopped -> "Discovery stopped"
        else -> "No playable sources"
    }
    val statusColor = if (discoveryActive) TvDesign.White.copy(alpha = .82f) else TvDesign.Muted
    val statusStyle = LocalTextStyle.current.copy(fontSize = 11.sp, lineHeight = 16.sp)
    val textMeasurer = rememberTextMeasurer()
    // Every bullet-separated status field is indivisible: wrap between fields,
    // never between a count and its label or within the elapsed/budget timer.
    val statusUnits = remember(statusText) {
        statusText.split(Regex("""\s*[•·]\s*""")).map(String::trim).filter(String::isNotEmpty)
    }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val statusLines = buildList {
            var line = ""
            for (unit in statusUnits) {
                val candidate = if (line.isEmpty()) unit else "$line • $unit"
                val width = textMeasurer.measure(
                    text = candidate,
                    style = statusStyle,
                    softWrap = false,
                    maxLines = 1,
                ).size.width
                if (line.isNotEmpty() && width > constraints.maxWidth) {
                    add(line)
                    line = unit
                } else {
                    line = candidate
                }
            }
            if (line.isNotEmpty()) add(line)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            statusLines.forEach { line ->
                Text(
                    text = line,
                    color = statusColor,
                    style = statusStyle,
                    softWrap = false,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }

    if (state.showEngineDetails) {
        Spacer(Modifier.height(11.dp))
        val detailLines = buildList {
            state.firstResultMs?.let { add("First source in $it ms") }
            val uniqueCount = state.bundle?.sources.orEmpty().size
            if (state.rawCount > uniqueCount) {
                add("${state.rawCount} raw • ${state.rawCount - uniqueCount} duplicates removed")
            }
            if (state.fromCache && state.searching) add("Showing cache while fresh providers respond")
            if (!state.privateSources) state.notice?.takeIf(String::isNotBlank)?.let(::add)
        }
        detailLines.forEach { line ->
            Text(
                text = line,
                color = TvDesign.Dim,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun SourceResultsSection(
    chipListState: androidx.compose.foundation.lazy.LazyListState,
    state: TvSourcePresentationState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    refreshRequester: FocusRequester,
    retryRequester: FocusRequester,
    allRequester: FocusRequester,
    providerRequester: (String) -> FocusRequester,
    sourceRequester: (StreamSource) -> FocusRequester,
    selectedProviderRequester: () -> FocusRequester,
    onInteraction: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onRefresh: () -> Unit,
    onStop: () -> Unit,
    onSourceFocused: (StreamSource) -> Unit,
    onCycleProvider: (Int) -> Boolean,
    onPlay: (StreamSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    val discoveryActive = state.searching || state.loadingProviders.isNotEmpty()
    val selectedProviderLoading =
        state.selectedProvider != SOURCE_PROVIDER_ALL &&
            state.selectedProvider in state.loadingProviders
    val sourceFocusScope = rememberCoroutineScope()
    val latestFilteredSources = rememberUpdatedState(state.filteredSources)
    val sourceEntryJob = remember { arrayOfNulls<Job>(1) }

    fun focusFirstSource(): Boolean {
        val target = latestFilteredSources.value.firstOrNull() ?: return false
        val targetKey = sourceStableKey(target)
        sourceEntryJob[0]?.cancel()
        sourceEntryJob[0] = sourceFocusScope.launch {
            try {
                repeat(6) {
                    val latest = latestFilteredSources.value
                    val index = latest.indexOfFirst { sourceStableKey(it) == targetKey }
                    if (index < 0) return@launch
                    listState.revealFocusItem(index)
                    withFrameNanos { }
                    val current = latestFilteredSources.value
                        .firstOrNull { sourceStableKey(it) == targetKey }
                        ?: return@launch
                    if (runCatching { sourceRequester(current).requestFocus() }.getOrDefault(false)) {
                        return@launch
                    }
                    delay(16L)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("VUEO_SOURCE_FOCUS", "Source-list entry focus failed", error)
            }
        }
        return true
    }

    DisposableEffect(Unit) {
        onDispose { sourceEntryJob[0]?.cancel() }
    }

    Column(
        modifier = modifier.padding(
            top = SourceRightTopPadding,
            end = SourceHorizontalOuterPadding,
            bottom = 44.dp,
        ),
    ) {
        SourceFilterRow(
            chipListState = chipListState,
            state = state,
            refreshRequester = refreshRequester,
            allRequester = allRequester,
            providerRequester = providerRequester,
            onFocusFirstSource = ::focusFirstSource,
            onInteraction = onInteraction,
            onSelectProvider = onSelectProvider,
            onRefresh = onRefresh,
            onStop = onStop,
        )

        Spacer(Modifier.height(14.dp))

        if (state.sourceOpenFailed) {
            Text(
                text = "Couldn’t open this source. Choose another link.",
                color = TvDesign.White,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(10.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(SourcePanelShape)
                .background(TvDesign.Surface.copy(alpha = .52f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                state.error != null && state.rankedSources.isEmpty() -> {
                    SourceMessageState(
                        title = "Source discovery failed",
                        message = if (state.privateSources) "Could not load sources." else state.error,
                        actionLabel = "Retry",
                        actionRequester = retryRequester,
                        onAction = onRefresh,
                    )
                }

                discoveryActive && state.rankedSources.isEmpty() -> {
                    SourceSkeletonList()
                }

                !discoveryActive && state.rankedSources.isEmpty() -> {
                    SourceMessageState(
                        title = if (state.stopped) "Discovery stopped" else "No playable sources",
                        message = if (state.stopped) {
                            "Retry to search for sources again."
                        } else if (state.bundle?.sources.orEmpty().isEmpty()) {
                            "No sources were returned for this title."
                        } else {
                            "Sources were found, but none can be played directly by VUEO."
                        },
                        actionLabel = "Retry",
                        actionRequester = retryRequester,
                        onAction = onRefresh,
                    )
                }

                selectedProviderLoading && state.filteredSources.isEmpty() -> {
                    SourceSkeletonList()
                }

                state.filteredSources.isEmpty() -> {
                    SourceMessageState(
                        title = "No sources from this provider",
                        message = "Choose another provider above.",
                    )
                }

                else -> {
                    SourceList(
                        state = state,
                        listState = listState,
                        sourceRequester = sourceRequester,
                        selectedProviderRequester = selectedProviderRequester,
                        onInteraction = onInteraction,
                        onSourceFocused = onSourceFocused,
                        onCycleProvider = onCycleProvider,
                        onPlay = onPlay,
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceFilterRow(
    chipListState: androidx.compose.foundation.lazy.LazyListState,
    state: TvSourcePresentationState,
    refreshRequester: FocusRequester,
    allRequester: FocusRequester,
    providerRequester: (String) -> FocusRequester,
    onFocusFirstSource: () -> Boolean,
    onInteraction: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onRefresh: () -> Unit,
    onStop: () -> Unit,
) {
    val discoveryActive = state.searching || state.loadingProviders.isNotEmpty()
    val chips = buildList {
        if (state.rankedSources.isNotEmpty() || state.visibleProviders.isNotEmpty()) {
            add(
                SourceChip(
                    id = SOURCE_PROVIDER_ALL,
                    label = "All",
                    selected = state.selectedProvider == SOURCE_PROVIDER_ALL,
                    loading = false,
                    requester = allRequester,
                    action = { onSelectProvider(SOURCE_PROVIDER_ALL) },
                )
            )
            state.visibleProviders.forEach { provider ->
                add(
                    SourceChip(
                        id = provider,
                        label = if (state.privateSources) state.privateProviderLabels[provider] ?: "Group"
                            else sourceProviderDisplayName(provider),
                        selected = state.selectedProvider == provider,
                        loading = provider in state.runningProviders,
                        waiting = provider in state.loadingProviders && provider !in state.runningProviders,
                        requester = providerRequester(provider),
                        action = { onSelectProvider(provider) },
                    )
                )
            }
        }
    }

    val navigationScope = rememberCoroutineScope()
    val latestChips = rememberUpdatedState(chips)
    val navigationJob = remember { arrayOfNulls<Job>(1) }
    var focusedChipId by remember { mutableStateOf<String?>(null) }
    var pendingChipId by remember { mutableStateOf<String?>(null) }
    var navigationGeneration by remember { mutableLongStateOf(0L) }

    fun cancelNavigation() {
        navigationGeneration += 1
        navigationJob[0]?.cancel()
        navigationJob[0] = null
        pendingChipId = null
    }

    fun moveChip(delta: Int): Boolean {
        onInteraction()
        val currentChips = latestChips.value
        val originId = pendingChipId ?: focusedChipId
        val origin = currentChips.indexOfFirst { it.id == originId }
        val targetIndex = origin + delta
        if (targetIndex < 0) {
            cancelNavigation()
            focusedChipId = null
            return if (origin >= 0) {
                runCatching { refreshRequester.requestFocus() }
                true
            } else false
        }
        val target = currentChips.getOrNull(targetIndex) ?: return true
        cancelNavigation()
        pendingChipId = target.id
        val generation = navigationGeneration
        navigationJob[0] = navigationScope.launch {
            try {
                focusSourceTab(chipListState, targetIndex, target.requester) {
                    navigationGeneration == generation && latestChips.value.getOrNull(targetIndex)?.id == target.id
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("VUEO_SOURCE_FOCUS", "Provider tab navigation failed", error)
            } finally {
                if (navigationGeneration == generation) pendingChipId = null
            }
        }
        return true
    }

    DisposableEffect(Unit) {
        onDispose { navigationJob[0]?.cancel() }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> moveChip(-1)
                    KeyEvent.KEYCODE_DPAD_RIGHT -> moveChip(1)
                    else -> {
                        // A newer nonhorizontal intent must never be followed by
                        // a late tab focus request from an earlier key press.
                        cancelNavigation()
                        false
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SourceRefreshButton(
            searching = discoveryActive,
            requester = refreshRequester,
            rightRequester = chips.firstOrNull()?.requester,
            onDown = onFocusFirstSource,
            onInteraction = onInteraction,
            onClick = if (discoveryActive) onStop else onRefresh,
        )
        Spacer(Modifier.width(8.dp))
        TvFocusLazyRow(
            state = chipListState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 1.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(chips, key = { _, chip -> chip.id }) { index, chip ->
                SourceFilterChip(
                    label = chip.label,
                    selected = chip.selected,
                    loading = chip.loading,
                    waiting = chip.waiting,
                    requester = chip.requester,
                    leftRequester = chips.getOrNull(index - 1)?.requester ?: refreshRequester,
                    rightRequester = chips.getOrNull(index + 1)?.requester,
                    onDown = onFocusFirstSource,
                    onInteraction = onInteraction,
                    onFocused = {
                        focusedChipId = chip.id
                        chip.action()
                    },
                    onClick = chip.action,
                )
            }
        }
    }
}

@Composable
private fun SourceRefreshButton(
    searching: Boolean,
    requester: FocusRequester,
    rightRequester: FocusRequester?,
    onDown: () -> Boolean,
    onInteraction: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(38.dp)
            .height(34.dp)
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_RIGHT -> rightRequester?.let {
                        onInteraction()
                        runCatching { it.requestFocus() }
                        true
                    } ?: false
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        onInteraction()
                        onDown()
                    }
                    else -> false
                }
            }
            .background(
                color = if (focused) TvDesign.Accent.copy(alpha = .18f)
                else TvDesign.Surface.copy(alpha = .74f),
                shape = SourceChipShape,
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvDesign.Accent.copy(alpha = .92f)
                else TvDesign.White.copy(alpha = .10f),
                shape = SourceChipShape,
            )
            .clickable {
                onInteraction()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (searching) Icons.Default.Stop else Icons.Default.Refresh,
            contentDescription = if (searching) "Stop source scan" else "Refresh sources",
            tint = when {
                searching -> TvDesign.Accent
                focused -> TvDesign.White
                else -> TvDesign.White.copy(alpha = .72f)
            },
            modifier = Modifier
                .width(17.dp)
                .height(17.dp),
        )
    }
}

private data class SourceChip(
    val id: String,
    val label: String,
    val selected: Boolean,
    val loading: Boolean,
    val requester: FocusRequester,
    val action: () -> Unit,
    val waiting: Boolean = false,
)

@Composable
private fun SourceFilterChip(
    label: String,
    selected: Boolean,
    loading: Boolean,
    waiting: Boolean = false,
    requester: FocusRequester,
    leftRequester: FocusRequester?,
    rightRequester: FocusRequester?,
    onDown: () -> Boolean,
    onInteraction: () -> Unit,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember(requester) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .height(34.dp)
            .focusRequester(requester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> leftRequester?.let {
                        onInteraction()
                        runCatching { it.requestFocus() }
                        true
                    } ?: false
                    KeyEvent.KEYCODE_DPAD_RIGHT -> rightRequester?.let {
                        onInteraction()
                        runCatching { it.requestFocus() }
                        true
                    } ?: false
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        onInteraction()
                        onDown()
                    }
                    else -> false
                }
            }
            .background(
                color = when {
                    focused || selected -> TvDesign.Accent
                    else -> TvDesign.Surface.copy(alpha = .74f)
                },
                shape = SourceChipShape,
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused || selected -> TvDesign.Accent
                    else -> TvDesign.White.copy(alpha = .10f)
                },
                shape = SourceChipShape,
            )
            .clickable {
                onInteraction()
                onClick()
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.width(11.dp).height(11.dp),
                color = if (focused || selected) TvDesign.OnAccent.copy(alpha = .64f)
                else TvDesign.Accent,
                strokeWidth = 1.4.dp,
            )
        }
        if (waiting && !loading) {
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Default.Schedule,
                contentDescription = "Waiting",
                modifier = Modifier.width(11.dp).height(11.dp),
                tint = if (focused || selected) TvDesign.OnAccent.copy(alpha = .64f)
                else TvDesign.White.copy(alpha = .55f),
            )
        }
        Text(
            text = label,
            color = if (focused || selected) TvDesign.OnAccent.copy(alpha = .78f)
            else TvDesign.White.copy(alpha = .72f),
            fontSize = 11.sp,
            fontWeight = if (focused || selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SourceList(
    state: TvSourcePresentationState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    sourceRequester: (StreamSource) -> FocusRequester,
    selectedProviderRequester: () -> FocusRequester,
    onInteraction: () -> Unit,
    onSourceFocused: (StreamSource) -> Unit,
    onCycleProvider: (Int) -> Boolean,
    onPlay: (StreamSource) -> Unit,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    TvFocusLazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        onInteraction()
                        onCycleProvider(if (isRtl) 1 else -1)
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        onInteraction()
                        onCycleProvider(if (isRtl) -1 else 1)
                    }
                    else -> false
                }
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
    ) {
        itemsIndexed(
            items = state.filteredSources,
            key = { _, source -> sourceStableKey(source) },
        ) { index, source ->
            val providerLogoUrl = state.providerLogos[
                sourceProviderKey(source).trim().lowercase()
            ] ?: state.providerLogos[source.providerId.trim().lowercase()]
            val privateLabel = state.privateSourceLabels[sourceStableKey(source)]
            val cardModel = remember(source, providerLogoUrl, state.privateSources, privateLabel) {
                if (state.privateSources) {
                    TvSourceCardModel(
                        providerName = privateLabel ?: "Server",
                        providerDot = null,
                        repositoryName = null,
                        serverName = null,
                        title = "",
                        logoUrl = null,
                        detailUrl = null,
                    )
                } else source.toTvSourceCardModel(logoUrl = providerLogoUrl)
            }
            SourceCard(
                model = cardModel,
                showEngineDetails = state.showEngineDetails,
                requester = sourceRequester(source),
                onFocused = { onSourceFocused(source) },
                onUpFromFirst = if (index == 0) {
                    {
                        runCatching { selectedProviderRequester().requestFocus() }
                        Unit
                    }
                } else null,
                onClick = { onPlay(source) },
            )
        }
    }
}

@Composable
private fun SourceCard(
    model: TvSourceCardModel,
    showEngineDetails: Boolean,
    requester: FocusRequester,
    onFocused: () -> Unit,
    onUpFromFirst: (() -> Unit)?,
    onClick: () -> Unit,
) {
    var focused by remember(model.detailUrl, model.providerName) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(requester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                if (
                    onUpFromFirst != null &&
                    event.type == KeyEventType.KeyDown &&
                    event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_UP
                ) {
                    onUpFromFirst()
                    true
                } else {
                    false
                }
            }
            .background(
                color = if (focused) {
                    TvDesign.SurfaceRaised.copy(alpha = .96f)
                } else {
                    TvDesign.SurfaceRaised.copy(alpha = .72f)
                },
                shape = SourceCardShape,
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) {
                    TvDesign.Accent.copy(alpha = .90f)
                } else {
                    TvDesign.White.copy(alpha = .07f)
                },
                shape = SourceCardShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                model.providerDot?.let { Text(text = it, fontSize = 10.sp) }
                Text(
                    text = model.providerName,
                    color = TvDesign.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            model.serverName?.let { server ->
                Text(
                    text = server,
                    color = if (focused) TvDesign.White.copy(alpha = .86f) else TvDesign.Muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 14.sp,
                )
            }

            if (model.title.isNotBlank()) {
                Text(
                    text = model.title,
                    color = if (focused) {
                        TvDesign.White.copy(alpha = .90f)
                    } else {
                        TvDesign.White.copy(alpha = .74f)
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 15.sp,
                )
            }

            model.detailUrl
                ?.takeIf { showEngineDetails }
                ?.let { url ->
                    Text(
                        text = url,
                        color = if (focused) {
                            TvDesign.White.copy(alpha = .58f)
                        } else {
                            TvDesign.Dim
                        },
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
        }

        if (model.logoUrl != null || model.repositoryName != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                model.logoUrl?.let { logoUrl ->
                    TvNetworkImage(
                        url = logoUrl,
                        contentDescription = model.providerName,
                        modifier = Modifier
                            .width(38.dp)
                            .height(30.dp),
                        contentScale = ContentScale.Fit,
                        fallback = Color.Transparent,
                    )
                }
                model.repositoryName?.let { repository ->
                    Text(
                        text = repository,
                        color = TvDesign.Dim,
                        fontSize = 8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(68.dp),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceSkeletonList() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(5) { index ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .clip(SourceCardShape)
                    .background(TvDesign.SurfaceRaised.copy(alpha = .48f)),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = 17.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .width((132 + index * 11).dp)
                            .height(11.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(TvDesign.White.copy(alpha = .11f))
                    )
                    Box(
                        Modifier
                            .width((208 + index * 8).dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(TvDesign.White.copy(alpha = .07f))
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceMessageState(
    title: String,
    message: String,
    actionLabel: String? = null,
    actionRequester: FocusRequester? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(30.dp),
    ) {
        Text(
            text = title,
            color = TvDesign.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            color = TvDesign.Muted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 7.dp),
        )

        if (actionLabel != null && onAction != null) {
            var focused by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .then(actionRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                    .onFocusChanged { focused = it.isFocused }
                    .background(
                        if (focused) TvDesign.Accent.copy(alpha = .18f)
                        else TvDesign.SurfaceRaised.copy(alpha = .84f),
                        SourceChipShape,
                    )
                    .border(
                        if (focused) 2.dp else 1.dp,
                        if (focused) TvDesign.Accent.copy(alpha = .90f)
                        else TvDesign.White.copy(alpha = .10f),
                        SourceChipShape,
                    )
                    .clickable(onClick = onAction)
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            ) {
                Text(
                    text = actionLabel,
                    color = TvDesign.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

private fun formatRuntimeMinutes(minutes: Int): String =
    if (minutes >= 60) {
        val hours = minutes / 60
        val rest = minutes % 60
        if (rest > 0) "${hours}h ${rest}m" else "${hours}h"
    } else {
        "${minutes}m"
    }
