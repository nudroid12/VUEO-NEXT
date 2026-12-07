package com.vueo.tv.library

import com.vueo.shared.core.storage.WatchHistoryVisibility
import androidx.compose.runtime.collectAsState
import com.vueo.tv.search.TV_SEARCH_POSTER_COLUMNS









import com.vueo.tv.ui.TvPosterGridReveal
import com.vueo.tv.ui.motion.*
import android.content.Context
import com.vueo.shared.core.diagnostics.PerformanceDiagnostics
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vueo.shared.core.media.MediaItem
import com.vueo.shared.core.storage.LibraryHistoryPresentation
import com.vueo.shared.core.storage.LibraryPlaybackEntry
import com.vueo.tv.core.TvRuntime
import com.vueo.tv.ui.TvDesign
import com.vueo.tv.ui.TvNetworkImage
import com.vueo.tv.ui.TvPosterActionDialog
import com.vueo.tv.ui.motion.TvMotion
import com.vueo.tv.ui.TvPrimaryDestinations
import com.vueo.tv.ui.TvSidebar
import com.vueo.tv.ui.tvPosterActivation
import com.vueo.tv.ui.tvSidebarIsPillMode
import com.vueo.tv.ui.tvSidebarIsHiddenClassic
import com.vueo.tv.ui.tvSidebarContentStartPadding
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

private const val LIBRARY_UI_PREFS = "vueo_library_ui"
private const val LIBRARY_GRID_VIEW_KEY = "grid_view"
private const val LIBRARY_HEADER_ITEMS = 1

/**
 * TV-only ephemeral focus/scroll memory.
 *
 * This deliberately stores no library data. Favorites continues to come from the
 * shared LibraryStore used by Mobile. The memory only lets the manual TV route
 * switch return to the same Library item after Detail without creating another
 * source of truth.
 */
private object TvLibraryFocusMemory {
    var historySelected: Boolean = false
    var lastTarget: String = "section"
    var lastMediaKey: String? = null
    var firstVisibleItemIndex: Int = 0
    var firstVisibleItemScrollOffset: Int = 0
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun TvLibraryScreen(
    runtime: TvRuntime,
    refreshToken: Int,
    active: Boolean = true,
    onNavigate: (String) -> Unit,
    onProfile: () -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    onResume: (LibraryPlaybackEntry) -> Unit,
    onBack: () -> Unit,
) {
    val profileId = runtime.profileStore.activeProfileId()
    val kidsLimit = runtime.profileStore.kidsAgeLimit()
    val context = LocalContext.current
    val hideHistory by remember(context) { WatchHistoryVisibility.observe(context.applicationContext) }
        .collectAsState(initial = WatchHistoryVisibility.isHidden(context))
    var historySelected by remember(profileId, hideHistory) {
        mutableStateOf(!hideHistory && TvLibraryFocusMemory.historySelected)
    }
    var libraryRevision by remember { mutableStateOf(0) }
    var actionMedia by remember { mutableStateOf<MediaItem?>(null) }
    var favorites by remember(profileId, kidsLimit) { mutableStateOf(emptyList<MediaItem>()) }
    var history by remember(profileId, kidsLimit) { mutableStateOf(emptyList<LibraryPlaybackEntry>()) }
    var loading by remember(profileId, kidsLimit) { mutableStateOf(true) }
    var loadFailed by remember(profileId, kidsLimit) { mutableStateOf(false) }
    LaunchedEffect(refreshToken, libraryRevision, profileId, kidsLimit) {
        loading = true
        loadFailed = false
        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                if (runtime.profileStore.activeProfileId() != profileId) return@runCatching null
                (runtime.libraryStore.watchlist() to LibraryHistoryPresentation.latestTitles(runtime.libraryStore.history()))
                    .takeIf { runtime.profileStore.activeProfileId() == profileId }
            }
        }
        result.onSuccess { fresh -> if (fresh != null) { favorites = fresh.first; history = fresh.second } }
            .onFailure { loadFailed = true }
        loading = false
    }
    val watchlist = remember(historySelected, history, favorites) {
        if (historySelected) history.map { it.media } else favorites
    }
    val historyCaptions = remember(history) {
        history.associate { libraryMediaKey(it.media) to LibraryHistoryPresentation.caption(it) }
    }
    val historyScope = rememberCoroutineScope()
    var deleteHistoryError by remember(profileId) { mutableStateOf(false) }
    var deletingHistory by remember(profileId) { mutableStateOf(false) }
    var historyDeleteIndex by remember(profileId) { mutableStateOf<Int?>(null) }
    val libraryUiPreferences = remember {
        context.getSharedPreferences(LIBRARY_UI_PREFS, Context.MODE_PRIVATE)
    }

    var gridView by remember {
        mutableStateOf(libraryUiPreferences.getBoolean(LIBRARY_GRID_VIEW_KEY, true))
    }

    val navRequesters = remember { TvPrimaryDestinations.associateWith { FocusRequester() } }
    val profileRequester = remember { FocusRequester() }
    val viewModeRequester = remember { FocusRequester() }
    val favoritesRequester = remember { FocusRequester() }
    val historyRequester = remember { FocusRequester() }

    val mediaKeys = remember(watchlist) {
        watchlist.map(::libraryMediaKey)
    }
    val mediaRequesters = remember(mediaKeys) {
        mediaKeys.associateWith { FocusRequester() }
    }

    val initialMaxIndex = if (watchlist.isEmpty()) {
        LIBRARY_HEADER_ITEMS
    } else {
        watchlist.size + LIBRARY_HEADER_ITEMS - 1
    }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex =
            TvLibraryFocusMemory.firstVisibleItemIndex.coerceIn(0, initialMaxIndex),
        initialFirstVisibleItemScrollOffset =
            TvLibraryFocusMemory.firstVisibleItemScrollOffset.coerceAtLeast(0),
    )

    var navExpanded by remember { mutableStateOf(false) }
    var lastTarget by remember { mutableStateOf(TvLibraryFocusMemory.lastTarget) }
    var lastMediaKey by remember { mutableStateOf(TvLibraryFocusMemory.lastMediaKey) }

    fun rememberTarget(target: String, mediaKey: String? = lastMediaKey) {
        lastTarget = target
        lastMediaKey = mediaKey
        TvLibraryFocusMemory.lastTarget = target
        TvLibraryFocusMemory.lastMediaKey = mediaKey
    }

    fun focusSidebar() {
        // TvSidebar owns the request after the expanded destination is attached.
        navExpanded = true
    }

    BackHandler(enabled = active && actionMedia == null) {
        PerformanceDiagnostics.captureRuntimeEvent(
            "TV_TAB_BACK tab=Library action=${if (navExpanded) "home" else "open_navigation"}"
        )
        if (navExpanded) onBack() else focusSidebar()
    }

    fun requestHeaderFocus(): Boolean =
        runCatching {
            (if (historySelected) historyRequester else favoritesRequester).requestFocus()
            true
        }.getOrDefault(false)

    fun requestFirstMediaFocus(): Boolean {
        if (watchlist.isEmpty()) return false
        val key = mediaKeys.firstOrNull() ?: return false
        val requester = mediaRequesters.getValue(key)
        if (runCatching { requester.requestFocus() }.getOrDefault(false)) return true
        historyScope.launch {
            gridState.scrollToItem(LIBRARY_HEADER_ITEMS)
            repeat(3) {
                withFrameNanos { }
                if (!active) return@launch
                if (runCatching { requester.requestFocus() }.getOrDefault(false)) return@launch
            }
        }
        return true
    }

    fun restoreContentFocus(): Boolean {
        navExpanded = false
        return when {
            lastTarget == "section" -> requestHeaderFocus()
            lastTarget == "view" ->
                runCatching {
                    viewModeRequester.requestFocus()
                    true
                }.getOrDefault(false)

            lastTarget == "item" && lastMediaKey != null && mediaRequesters.containsKey(lastMediaKey) ->
                runCatching {
                    mediaRequesters.getValue(requireNotNull(lastMediaKey)).requestFocus()
                    true
                }.getOrDefault(false)

            else -> requestHeaderFocus()
        }
    }

    LaunchedEffect(historySelected) {
        TvLibraryFocusMemory.historySelected = historySelected
    }

    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .collect { (index, offset) ->
                TvLibraryFocusMemory.firstVisibleItemIndex = index
                TvLibraryFocusMemory.firstVisibleItemScrollOffset = offset
            }
    }

    LaunchedEffect(active, actionMedia, deletingHistory, loading, historyDeleteIndex, mediaKeys) {
        val deletedIndex = historyDeleteIndex ?: return@LaunchedEffect
        if (!active) {
            historyDeleteIndex = null
            return@LaunchedEffect
        }
        if (actionMedia != null || deletingHistory || loading) return@LaunchedEffect

        // The next title takes the deleted title's slot. At the end, use the
        // preceding title, or the History tab if there are no titles left.
        val index = deletedIndex.coerceAtMost(mediaKeys.lastIndex)
        val key = mediaKeys.getOrNull(index)
        val requester = key?.let(mediaRequesters::get)
        if (requester != null) {
            val gridIndex = index + LIBRARY_HEADER_ITEMS
            if (gridState.layoutInfo.visibleItemsInfo.none { it.index == gridIndex }) {
                gridState.scrollToItem(gridIndex)
            }
            repeat(3) {
                withFrameNanos { }
                if (runCatching { requester.requestFocus() }.getOrDefault(false)) {
                    rememberTarget("item", key)
                    historyDeleteIndex = null
                    return@LaunchedEffect
                }
            }
        }

        gridState.scrollToItem(0)
        withFrameNanos { }
        runCatching { historyRequester.requestFocus() }
        rememberTarget("section", null)
        historyDeleteIndex = null
    }

    // Vueo-reference focus restoration: poster first when returning from
    // Detail, otherwise the primary Library selector owns initial focus.
    LaunchedEffect(active, mediaKeys, gridView, historySelected, navExpanded) {
        if (!active || navExpanded) return@LaunchedEffect
        if (historyDeleteIndex != null) return@LaunchedEffect
        delay(110)
        if (historyDeleteIndex != null) return@LaunchedEffect
        if (navExpanded) return@LaunchedEffect
        var restored = false
        if (lastTarget == "item") {
            val key = lastMediaKey
            val mediaIndex = key?.let(mediaKeys::indexOf)?.takeIf { it >= 0 }
            val requester = key?.let(mediaRequesters::get)
            if (mediaIndex != null && requester != null) {
                val gridIndex = mediaIndex + LIBRARY_HEADER_ITEMS
                if (gridState.layoutInfo.visibleItemsInfo.none { it.index == gridIndex }) {
                    gridState.scrollToItem(gridIndex)
                }
                if (navExpanded) return@LaunchedEffect
                restored = runCatching { requester.requestFocus() }.getOrDefault(false)
                if (!restored) {
                    delay(20)
                    if (navExpanded) return@LaunchedEffect
                    restored = runCatching { requester.requestFocus() }.getOrDefault(false)
                }
            }
        }

        if (!restored) {
            if (lastTarget == "section") gridState.scrollToItem(0)
            restored = restoreContentFocus()
        }
        if (!restored) {
            delay(20)
            if (navExpanded) return@LaunchedEffect
            requestHeaderFocus()
        }
    }

    val contentStartPadding = tvSidebarContentStartPadding(96.dp)
    val gridEndPadding = if (tvSidebarIsPillMode() || tvSidebarIsHiddenClassic()) 28.dp else 52.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvDesign.Black),
    ) {
        val gridColumns = TV_SEARCH_POSTER_COLUMNS

        TvPosterGridReveal {
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = contentStartPadding,
                    end = gridEndPadding,
                    // Match Search's title/header top position exactly.
                    top = 46.dp,
                    bottom = 48.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item(
                    key = "library-header",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            (if (hideHistory) listOf("Watchlist") else listOf("Watchlist", "History")).forEachIndexed { index, label ->
                                val selected = historySelected == (index == 1)
                                LibraryViewModeButton(
                                    gridView = gridView,
                                    label = label,
                                    selected = selected,
                                    requester = if (index == 0) favoritesRequester else historyRequester,
                                    onFocused = {
                                        if (!navExpanded) rememberTarget("section")
                                    },
                                    onToggle = {
                                        if (!selected && historyDeleteIndex == null) {
                                            historySelected = index == 1
                                            TvLibraryFocusMemory.firstVisibleItemIndex = 0
                                            TvLibraryFocusMemory.firstVisibleItemScrollOffset = 0
                                            rememberTarget("section")
                                        }
                                    },
                                    onLeft = {
                                        if (index == 0) focusSidebar() else favoritesRequester.requestFocus()
                                        true
                                    },
                                    onRight = {
                                        if (index == 0 && !hideHistory) historyRequester.requestFocus() else viewModeRequester.requestFocus()
                                        true
                                    },
                                    onDown = ::requestFirstMediaFocus,
                                )
                            }
                        }
                        LibraryViewModeButton(
                            gridView = gridView,
                            requester = viewModeRequester,
                            onFocused = {
                                if (!navExpanded) rememberTarget("view")
                            },
                            onToggle = {
                                val nextGridView = !gridView
                                gridView = nextGridView
                                libraryUiPreferences
                                    .edit()
                                    .putBoolean(LIBRARY_GRID_VIEW_KEY, nextGridView)
                                    .apply()
                                rememberTarget("view")
                            },
                            onLeft = {
                                (if (historySelected) historyRequester else favoritesRequester).requestFocus()
                                true
                            },
                            onDown = ::requestFirstMediaFocus,
                        )
                    }
                    if (deleteHistoryError) Text("Couldn't delete history. Try again.", color = TvDesign.Muted, fontSize = 12.sp)


                    }
                }

                when {
                    watchlist.isEmpty() -> {
                        item(
                            key = "library-saved-empty",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            LibraryEmptyState(
                                title = when {
                                    loading -> "Loading library…"
                                    loadFailed -> "Couldn't load library"
                                    historySelected -> "No watch history yet"
                                    else -> "Your library is empty"
                                },
                                body = when {
                                    loading -> "Please wait."
                                    loadFailed -> "Reopen Library to try again."
                                    historySelected -> "Titles you watch will appear here."
                                    else -> "Titles added to Watchlist will appear here."
                                },
                            )
                        }
                    }

                    gridView -> {
                        watchlist.forEachIndexed { index, media ->
                            val key = libraryMediaKey(media)
                            item(key = "library-grid:$key") {
                                LibraryPosterCard(
                                    media = media,
                                    historyCaption = if (historySelected) historyCaptions[key] else null,
                                    requester = mediaRequesters.getValue(key),
                                    onFocused = {
                                        if (!navExpanded) rememberTarget("item", key)
                                    },
                                    onClick = {
                                        TvLibraryFocusMemory.firstVisibleItemIndex =
                                            gridState.firstVisibleItemIndex
                                        TvLibraryFocusMemory.firstVisibleItemScrollOffset =
                                            gridState.firstVisibleItemScrollOffset
                                        rememberTarget("item", key)
                                        onOpenMedia(media)
                                    },
                                    onLongClick = { actionMedia = media },
                                    onUpFromFirstRow = if (index < gridColumns) {
                                        {
                                            requestHeaderFocus()
                                        }
                                    } else null,
                                    onLeftFromFirstColumn = if (index % gridColumns == 0) {
                                        ::focusSidebar
                                    } else null,
                                    blockRight =
                                        index % gridColumns == gridColumns - 1 ||
                                            index == watchlist.lastIndex,
                                )
                            }
                        }
                    }

                    else -> {
                        watchlist.forEachIndexed { index, media ->
                            val key = libraryMediaKey(media)
                            item(
                                key = "library-list:$key",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                LibraryListRow(
                                    media = media,
                                    historyCaption = if (historySelected) historyCaptions[key] else null,
                                    requester = mediaRequesters.getValue(key),
                                    onFocused = {
                                        if (!navExpanded) rememberTarget("item", key)
                                    },
                                    onClick = {
                                        TvLibraryFocusMemory.firstVisibleItemIndex =
                                            gridState.firstVisibleItemIndex
                                        TvLibraryFocusMemory.firstVisibleItemScrollOffset =
                                            gridState.firstVisibleItemScrollOffset
                                        rememberTarget("item", key)
                                        onOpenMedia(media)
                                    },
                                    onLongClick = { actionMedia = media },
                                    onLeft = ::focusSidebar,
                                    onUpFromFirst = if (index == 0) {
                                        { requestHeaderFocus() }
                                    } else null,
                                )
                            }
                        }
                    }
                }
            }
        }

        TvSidebar(
            selected = "Library",
            expanded = navExpanded,
            navRequesters = navRequesters,
            profileRequester = profileRequester,
            onFocused = {
                if (active && navExpanded) {
                    PerformanceDiagnostics.captureRuntimeEvent("TV_TAB_NAV_FOCUS tab=Library")
                }
            },
            onNavigate = onNavigate,
            onProfile = onProfile,
            onReturnToContent = ::restoreContentFocus,
            modifier = Modifier.align(Alignment.CenterStart),
        )
    }

    actionMedia?.let { media ->
        TvPosterActionDialog(
            media = media,
            libraryStore = runtime.libraryStore,
            allowWatchlistRemoval = !historySelected,
            onChanged = { libraryRevision += 1 },
            onDismiss = { actionMedia = null },
            onDeleteHistory = if (historySelected && historyDeleteIndex == null) ({
                historyDeleteIndex = mediaKeys.indexOf(libraryMediaKey(media)).coerceAtLeast(0)
                deletingHistory = true
                deleteHistoryError = false
                historyScope.launch {
                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { com.vueo.shared.core.storage.LibraryStore(context, profileIdOverride = profileId).resetTitleHistory(media) }
                    }
                    if (result.isSuccess) {
                        loading = true
                        libraryRevision += 1
                    } else {
                        deleteHistoryError = true
                    }
                    deletingHistory = false
                }
            }) else null,
        )
    }

    // `onResume` stays in the existing route contract for compatibility.
    // Both Library sections open details; player resume stays on the detail page.
}

@Composable
private fun LibraryViewModeButton(
    gridView: Boolean,
    requester: FocusRequester,
    onFocused: () -> Unit,
    onToggle: () -> Unit,
    onLeft: () -> Boolean,
    onDown: () -> Boolean,
    label: String? = null,
    selected: Boolean = false,
    onRight: () -> Boolean = { true },
    onUp: () -> Boolean = { true },
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) tvTunedFocusScale(1.02f) else 1f,
        animationSpec = tvTunedSpec(TvMotionGroup.FOCUS, focused, tween(
            durationMillis = if (focused) TvMotion.FOCUS_IN_MS else TvMotion.FOCUS_OUT_MS,
            easing = TvMotion.EaseOut,
        )),
        label = "libraryViewModeScale",
    )

    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(44.dp)
            .focusRequester(requester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                when {
                    event.type == KeyEventType.KeyDown && code == KeyEvent.KEYCODE_DPAD_LEFT -> onLeft()
                    event.type == KeyEventType.KeyDown && code == KeyEvent.KEYCODE_DPAD_RIGHT -> onRight()
                    event.type == KeyEventType.KeyDown && code == KeyEvent.KEYCODE_DPAD_DOWN -> onDown()
                    event.type == KeyEventType.KeyDown && code == KeyEvent.KEYCODE_DPAD_UP -> onUp()
                    event.isTvActivationKey() -> {
                        if (event.type == KeyEventType.KeyUp) onToggle()
                        true
                    }
                    else -> false
                }
            }
            .background(
                color = if (selected) {
                    TvDesign.Accent
                } else if (focused) {
                    TvDesign.Accent.copy(alpha = .18f)
                } else {
                    TvDesign.SurfaceRaised.copy(alpha = .82f)
                },
                shape = ControlShape,
            )
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = when {
                    !focused -> Color.Transparent
                    selected -> TvDesign.OnAccent
                    else -> TvDesign.Focus
                },
                shape = ControlShape,
            )
            .clickable(onClick = onToggle)
            .padding(horizontal = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label == null) LibraryModeGlyph(grid = gridView, focused = focused)
        Text(
            text = label ?: if (gridView) "Grid" else "List",
            color = if (selected) TvDesign.OnAccent else if (focused) TvDesign.White else TvDesign.Muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun LibraryModeGlyph(
    grid: Boolean,
    focused: Boolean,
) {
    val tint = if (focused) TvDesign.White else TvDesign.Muted
    if (grid) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .background(tint, RoundedCornerShape(1.dp)),
                        )
                    }
                }
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .width(13.dp)
                        .height(2.dp)
                        .background(tint, RoundedCornerShape(1.dp)),
                )
            }
        }
    }
}

@Composable
private fun LibraryPosterCard(
    media: MediaItem,
    historyCaption: String? = null,
    requester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onUpFromFirstRow: (() -> Unit)?,
    onLeftFromFirstColumn: (() -> Unit)?,
    blockRight: Boolean,
) {
    var focused by remember(media.id, media.type) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .focusRequester(requester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                when {
                    event.type == KeyEventType.KeyDown &&
                        code == KeyEvent.KEYCODE_DPAD_UP &&
                        onUpFromFirstRow != null -> {
                        onUpFromFirstRow()
                        true
                    }

                    event.type == KeyEventType.KeyDown &&
                        code == KeyEvent.KEYCODE_DPAD_LEFT &&
                        onLeftFromFirstColumn != null -> {
                        onLeftFromFirstColumn()
                        true
                    }

                    event.type == KeyEventType.KeyDown &&
                        code == KeyEvent.KEYCODE_DPAD_RIGHT &&
                        blockRight -> true

                    else -> false
                }
            }
            .tvPosterActivation(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .clickable(onClick = onClick),
    ) {
        TvNetworkImage(
            url = media.poster,
            contentDescription = media.name,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(PosterShape)
                .border(
                    width = if (focused) 2.dp else 0.dp,
                    color = if (focused) TvDesign.Accent.copy(alpha = .88f) else Color.Transparent,
                    shape = PosterShape,
                ),
            contentScale = ContentScale.Crop,
        )

        Spacer(Modifier.height(9.dp))
        Text(
            text = media.name,
            color = TvDesign.White,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = historyCaption ?: listOfNotNull(
                media.releaseInfo,
                libraryTypeLabel(media),
            ).joinToString(" • "),
            color = TvDesign.Muted,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LibraryListRow(
    media: MediaItem,
    historyCaption: String? = null,
    requester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onLeft: () -> Unit,
    onUpFromFirst: (() -> Unit)?,
) {
    var focused by remember(media.id, media.type) { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) tvTunedFocusScale(1.01f) else 1f,
        animationSpec = tvTunedSpec(TvMotionGroup.FOCUS, focused, tween(
            durationMillis = if (focused) TvMotion.FOCUS_IN_MS else TvMotion.FOCUS_OUT_MS,
            easing = TvMotion.EaseOut,
        )),
        label = "libraryListScale",
    )

    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .fillMaxWidth()
            .height(112.dp)
            .focusRequester(requester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                when {
                    event.type == KeyEventType.KeyDown && code == KeyEvent.KEYCODE_DPAD_LEFT -> {
                        onLeft()
                        true
                    }
                    event.type == KeyEventType.KeyDown &&
                        code == KeyEvent.KEYCODE_DPAD_UP &&
                        onUpFromFirst != null -> {
                        onUpFromFirst()
                        true
                    }
                    event.type == KeyEventType.KeyDown && code == KeyEvent.KEYCODE_DPAD_RIGHT -> true
                    else -> false
                }
            }
            .tvPosterActivation(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .background(
                color = if (focused) {
                    TvDesign.Accent.copy(alpha = .11f)
                } else {
                    TvDesign.SurfaceRaised.copy(alpha = .46f)
                },
                shape = ListRowShape,
            )
            .border(
                width = if (focused) 1.dp else 0.dp,
                color = if (focused) TvDesign.Accent.copy(alpha = .34f) else Color.Transparent,
                shape = ListRowShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvNetworkImage(
            url = media.background?.takeIf { it.isNotBlank() } ?: media.poster,
            contentDescription = media.name,
            modifier = Modifier
                .width(136.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop,
        )

        Spacer(Modifier.width(16.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = media.name,
                color = TvDesign.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = historyCaption ?: listOfNotNull(
                    media.releaseInfo,
                    libraryTypeLabel(media),
                ).joinToString(" • "),
                color = TvDesign.Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Text(
            text = "›",
            color = if (focused) TvDesign.White else TvDesign.Muted,
            fontSize = 24.sp,
            fontWeight = FontWeight.Light,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

@Composable
private fun LibraryEmptyState(
    title: String,
    body: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
            .background(
                color = TvDesign.SurfaceRaised.copy(alpha = .58f),
                shape = EmptyShape,
            )
            .border(
                width = 1.dp,
                color = TvDesign.White.copy(alpha = .07f),
                shape = EmptyShape,
            )
            .padding(horizontal = 26.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            color = TvDesign.White,
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            color = TvDesign.Muted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            maxLines = 3,
        )
    }
}

private val ControlShape = RoundedCornerShape(999.dp)
private val PosterShape = RoundedCornerShape(12.dp)
private val ListRowShape = RoundedCornerShape(14.dp)
private val EmptyShape = RoundedCornerShape(18.dp)

private fun libraryMediaKey(media: MediaItem): String =
    "${media.type}:${media.id}"

private fun libraryTypeLabel(media: MediaItem): String =
    when (media.type.lowercase()) {
        "movie" -> "Movie"
        "series", "tv" -> "Series"
        "anime" -> "Anime"
        else -> media.type.replaceFirstChar { it.uppercase() }
    }

private fun androidx.compose.ui.input.key.KeyEvent.isTvActivationKey(): Boolean =
    nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
        nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER ||
        nativeKeyEvent.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
