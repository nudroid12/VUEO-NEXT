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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VueoPlayerSourcesPanel(
    title: String,
    options: List<TvPlayerOption>,
    allOptions: List<TvPlayerOption>,
    active: Boolean,
    searching: Boolean,
    pluginsStopped: Boolean,
    onRefresh: () -> Unit,
    sourcesStopped: Boolean,
    onStop: () -> Unit,
    onInteraction: () -> Unit,
    onDismiss: () -> Unit,
    onSelected: (TvPlayerOption) -> Unit,
    panelModifier: Modifier = Modifier,
) {
    val listEntryRequester = remember { FocusRequester() }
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
    val tabListState = rememberLazyListState()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var tabMoveRequest by remember { mutableStateOf<Pair<Int, String?>?>(null) }
    var contentMovePending by remember { mutableStateOf(false) }
    val refreshRequester = remember { FocusRequester() }
    var selectedProvider by remember { mutableStateOf<String?>(null) }
    var initialSourceFocus by remember { mutableStateOf(true) }
    var enterListRequest by remember { mutableIntStateOf(0) }
    val providers = options.mapNotNull { it.providerName }.distinct()
    val privateSources = tvPrivateSourcesEnabled()
    val groupLabels = remember { TvPrivateSourceLabels("Group") }
    val privateProviderLabels = if (privateSources) providers.associateWith(groupLabels::label) else emptyMap()
    val tabs = listOf<String?>(null) + providers
    val tabRequesters = remember { mutableMapOf<String?, FocusRequester>() }
    fun tabRequester(provider: String?) = tabRequesters.getOrPut(provider) { FocusRequester() }
    val filteredOptions = if (selectedProvider == null) allOptions
        else options.filter { it.providerName == selectedProvider }
    LaunchedEffect(providers) {
        if (selectedProvider != null && selectedProvider !in providers) {
            selectedProvider = null
            if (active) tabRequester(null).requestTvFocus()
        }
    }
    val hasEnabledSource = filteredOptions.any { it.enabled }
    fun moveProvider(delta: Int, fromContent: Boolean): Boolean {
        if (!active) return false
        val current = tabs.indexOf(if (!fromContent && tabMoveRequest != null) tabMoveRequest?.second else selectedProvider)
        val index = current + delta
        if (current < 0 || index !in tabs.indices) return true
        val provider = tabs[index]
        initialSourceFocus = false
        onInteraction()
        if (fromContent) {
            if (!parkSourceFocus()) return true
            tabMoveRequest = null
            contentMovePending = true
            selectedProvider = provider
        } else {
            tabMoveRequest = index to provider
        }
        return true
    }
    LaunchedEffect(tabMoveRequest, active, tabs) {
        val (index, provider) = tabMoveRequest ?: return@LaunchedEffect
        if (active && index in tabs.indices && tabs[index] == provider) {
            focusSourceTab(tabListState, index, tabRequester(provider))
        }
        tabMoveRequest = null
    }
    LaunchedEffect(active, selectedProvider, contentMovePending, hasEnabledSource) {
        if (!active || !contentMovePending) return@LaunchedEffect
        if (hasEnabledSource) {
            enterListRequest++
        } else {
            focusSourceTab(tabListState, tabs.indexOf(selectedProvider), tabRequester(selectedProvider))
        }
        contentMovePending = false
    }
    LaunchedEffect(active, hasEnabledSource, searching) {
        if (active && initialSourceFocus && !searching && !hasEnabledSource && refreshRequester.requestTvFocus()) {
            initialSourceFocus = false
        }
    }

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
            Box(
                Modifier.size(1.dp)
                    .focusProperties { onEnter = { if (!handoffEntry[0]) cancelFocusChange() } }
                    .focusGroup(),
            ) {
                Box(Modifier.fillMaxSize().focusRequester(handoffRequester)
                    .focusable(enabled = active && providers.isNotEmpty()))
            }
            val status = when {
                sourcesStopped -> "Scan stopped"
                searching && pluginsStopped -> "Add-ons loading · Plugins stopped"
                searching -> "Scanning"
                pluginsStopped -> "Scan stopped"
                else -> null
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Sources",
                            modifier = Modifier.alignByBaseline(),
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (status != null) {
                            Text(
                                status,
                                modifier = Modifier.alignByBaseline(),
                                color = Color.White.copy(alpha = .60f),
                                fontSize = 11.sp,
                            )
                        }
                        if (searching) CircularProgressIndicator(Modifier.size(18.dp), color = TvDesign.Accent, strokeWidth = 2.dp)
                    }
                    VueoPanelContext(title)
                }
                VueoPlayerTopAction(
                    icon = if (searching) Icons.Default.Stop else Icons.Default.Refresh,
                    label = if (searching) "Stop source scan" else "Refresh sources",
                    requester = refreshRequester,
                    downRequester = tabRequester(selectedProvider),
                    leftRequester = tabRequester(tabs.last()),
                    rightRequester = FocusRequester.Cancel,
                    onInteraction = onInteraction,
                    onClick = { if (searching) onStop() else onRefresh() },
                )
            }
            Spacer(Modifier.height(12.dp))
            TvFocusLazyRow(
                state = tabListState,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(tabs, key = { _, provider -> provider?.let { "provider:$it" } ?: "all" }) { index, provider ->
                    var focused by remember { mutableStateOf(false) }
                    val selected = provider == selectedProvider
                    val shape = RoundedCornerShape(50)
                    Text(
                        text = when {
                            provider == null -> "All"
                            privateSources -> privateProviderLabels[provider] ?: "Group"
                            else -> provider.substringAfterLast(" / ")
                        },
                        color = if (selected) TvDesign.OnAccent else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.focusRequester(tabRequester(provider))
                            .focusProperties {
                                up = refreshRequester
                                if (index == 0) left = FocusRequester.Cancel
                                if (index == tabs.lastIndex) right = FocusRequester.Cancel
                            }
                            .onFocusChanged {
                                focused = it.isFocused
                                if (it.isFocused) {
                                    initialSourceFocus = false
                                    selectedProvider = provider
                                    onInteraction()
                                }
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown) {
                                    when (event.nativeKeyEvent.keyCode) {
                                        KeyEvent.KEYCODE_DPAD_LEFT -> return@onPreviewKeyEvent moveProvider(if (rtl) 1 else -1, false)
                                        KeyEvent.KEYCODE_DPAD_RIGHT -> return@onPreviewKeyEvent moveProvider(if (rtl) -1 else 1, false)
                                        else -> tabMoveRequest = null
                                    }
                                }
                                if (event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                                    if (event.type == KeyEventType.KeyDown) {
                                        onInteraction()
                                        if (hasEnabledSource && event.nativeKeyEvent.repeatCount == 0) enterListRequest++
                                    }
                                    true
                                } else false
                            }
                            .clip(shape)
                            .background(if (selected) TvDesign.Accent else if (focused) TvDesign.FocusSurface else TvDesign.SurfaceRaised)
                            .border(if (focused) 2.dp else 1.dp, if (focused) TvDesign.Accent else Color.White.copy(alpha = .22f), shape)
                            .clickable {
                                initialSourceFocus = false
                                selectedProvider = provider
                                onInteraction()
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))


            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                VueoOptionList(
                    options = filteredOptions,
                    maxHeightFraction = 1f,
                    onInteraction = onInteraction,
                    onSelected = onSelected,
                    topRequester = tabRequester(selectedProvider),
                    entryFocusRequester = listEntryRequester,
                    assignInitialFocus = active && initialSourceFocus,
                    entryRequest = enterListRequest.takeIf { active },
                    sourceRows = true,
                    onHorizontal = { delta -> moveProvider(if (rtl) -delta else delta, true) },
                    onEntryFocusFailed = {
                        focusSourceTab(tabListState, tabs.indexOf(selectedProvider), tabRequester(selectedProvider))
                    },
                    onFocused = { initialSourceFocus = false },
                )
            }

        }
    }
}
