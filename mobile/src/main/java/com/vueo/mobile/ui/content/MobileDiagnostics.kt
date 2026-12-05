package com.vueo.mobile.ui

import com.vueo.shared.core.player.SubtitleFlowDiagnostics
import com.vueo.shared.core.plugin.ProviderDiagnosticSummary
import com.vueo.shared.core.plugin.ProviderDiagnosticProgress

import android.app.Activity
import android.net.Uri
import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.graphics.Typeface
import android.util.TypedValue
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.common.C
import androidx.media3.common.AudioAttributes
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.MediaItem as Media3MediaItem
import com.vueo.shared.core.extensions.AddonCategory
import com.vueo.shared.core.extensions.ExtensionInstaller
import com.vueo.shared.core.extensions.primaryAddonCategory
import com.vueo.shared.core.extensions.ExtensionKind
import com.vueo.shared.core.extensions.MediaExtension
import com.vueo.shared.core.extensions.UnifiedMediaEngine
import com.vueo.shared.core.extensions.SourceRanker
import com.vueo.shared.core.extensions.SourceCleaner
import com.vueo.shared.core.source.SourceDiscoveryCache
import com.vueo.shared.core.extensions.CatalogDiscoveryCache
import com.vueo.shared.core.enrichment.MdblistClient
import com.vueo.shared.core.enrichment.MediaRating
import com.vueo.shared.core.enrichment.RichDetailsClient
import com.vueo.shared.core.enrichment.TmdbEnhancementClient
import com.vueo.shared.core.diagnostics.RuntimeDiagnostics
import com.vueo.shared.core.diagnostics.DiagnosticsViewer
import com.vueo.shared.core.plugin.providerHealthSortKey
import com.vueo.shared.core.enrichment.ContentWarning
import com.vueo.shared.core.enrichment.ContentWarningRepository
import com.vueo.shared.core.dna.UserDnaEngine
import com.vueo.shared.core.dna.UserDnaPreferences
import com.vueo.shared.core.media.CatalogRow
import com.vueo.mobile.BuildConfig
import com.vueo.mobile.R
import com.vueo.shared.core.storage.PlaybackStore
import com.vueo.shared.core.storage.LibraryStore
import com.vueo.shared.core.storage.ProfileStore
import com.vueo.shared.core.storage.VueoProfile
import com.vueo.shared.core.storage.LibraryPlaybackEntry
import com.vueo.shared.core.storage.PreferredQuality
import com.vueo.shared.core.storage.PlayerOrientation
import com.vueo.shared.core.storage.PlayerVideoFit
import com.vueo.shared.core.storage.SettingsStore
import com.vueo.shared.core.player.PlayerSkipKind
import com.vueo.shared.core.player.PlayerSkipRepository
import com.vueo.shared.core.player.PlayerSkipSegment
import com.vueo.shared.core.player.PlayerPlaybackPhase
import com.vueo.shared.core.player.PlayerSourceAssessment
import com.vueo.shared.core.player.PlayerSourceAudioMatch
import com.vueo.shared.core.player.PlayerSourcePolicy
import com.vueo.shared.core.player.PlayerSourceRecoverySession
import com.vueo.shared.core.player.PLAYER_REBUFFER_TIMEOUT_MS
import com.vueo.shared.core.player.PLAYER_RECOVERY_SOURCE_TIMEOUT_MS
import com.vueo.shared.core.player.PLAYER_STARTUP_TIMEOUT_MS
import com.vueo.mobile.core.storage.VueoDataMigration
import com.vueo.mobile.core.update.VueoUpdateManager
import com.vueo.shared.core.media.SubtitleTrack
import com.vueo.shared.core.plugin.PluginStore
import com.vueo.shared.core.plugin.ProviderCodeSyncManager
import com.vueo.shared.core.plugin.ProviderCodeStore
import com.vueo.shared.core.plugin.ProviderHealthStatus
import com.vueo.shared.core.plugin.ProviderHealthRecord
import com.vueo.shared.core.plugin.PluginHealthStore
import com.vueo.shared.core.plugin.TmdbResolver
import com.vueo.shared.core.plugin.PluginSourceEngine
import com.vueo.shared.core.plugin.PluginRepositoryDescriptor
import com.vueo.shared.core.plugin.PluginRepositoryClient
import com.vueo.shared.core.media.EpisodeItem
import com.vueo.shared.core.media.MediaCompany
import com.vueo.shared.core.media.MediaItem
import com.vueo.shared.core.media.MediaPerson
import com.vueo.shared.core.media.StreamSource
import com.vueo.shared.core.storage.ContentManagerStore as AddonStore
import com.vueo.mobile.ui.components.NetworkImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt


@Composable
private fun rememberDiagnosticVisibility(): Boolean {
    val owner = LocalContext.current as? LifecycleOwner
    var visible by remember(owner) {
        mutableStateOf(owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) ?: true)
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            visible = owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) ?: true
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    return visible
}

@Composable
private fun rememberStyledDiagnosticPreview(
    text: String,
    query: String,
    raw: Boolean,
    providerMode: Boolean = false,
): androidx.compose.ui.text.AnnotatedString {
    val preview by produceState(
        androidx.compose.ui.text.AnnotatedString("Loading diagnostics…"),
        text, query, raw, providerMode,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val display = if (providerMode && !raw) {
                val needle = query.trim()
                if (needle.isBlank()) text else text.split("\n\n")
                    .filter { it.contains(needle, ignoreCase = true) }
                    .joinToString("\n\n")
                    .ifBlank { "No provider summaries match \"$needle\"." }
            } else {
                com.vueo.shared.core.diagnostics.DiagnosticLogDisplay.preview(text, raw, query, maxChars = 24_000)
            }
            styledProviderDiagnosticText(display)
        }
    }
    return preview
}

@Composable
internal fun RuntimeDiagnosticsDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showRaw by remember { mutableStateOf(false) }
    var diagnosticText by remember { mutableStateOf("Loading diagnostics…") }
    var saving by remember { mutableStateOf(false) }
    var diagnosticsEnabled by remember {
        mutableStateOf(RuntimeDiagnostics.isEnabled(context.applicationContext))
    }
    var searchQuery by remember { mutableStateOf("") }
    val logScroll = rememberScrollState()
    val diagnosticsVisible = rememberDiagnosticVisibility()
    var refreshGeneration by remember { mutableIntStateOf(0) }

    suspend fun loadDiagnostics(raw: Boolean): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (raw) RuntimeDiagnostics.exportRaw(context.applicationContext)
        else RuntimeDiagnostics.exportSummary(context.applicationContext)
    }

    LaunchedEffect(showRaw, diagnosticsEnabled, diagnosticsVisible, refreshGeneration) {
        if (!diagnosticsVisible) return@LaunchedEffect
        diagnosticText = loadDiagnostics(showRaw)
        if (diagnosticsEnabled) {
            while (true) {
                kotlinx.coroutines.delay(1_250L)
                diagnosticText = loadDiagnostics(showRaw)
            }
        }
    }

    // Refreshing text must not drag the reader back to the log tail.
    LaunchedEffect(searchQuery, showRaw) { logScroll.scrollTo(0) }
    val styledLog = rememberStyledDiagnosticPreview(diagnosticText, searchQuery, showRaw)

    BackHandler(onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = VueoPalette.Background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            "Crash Diagnostics",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (diagnosticsEnabled) {
                                "ON • recording crash/stall evidence"
                            } else {
                                "OFF • diagnostics inactive"
                            },
                            color = VueoPalette.Muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        if (diagnosticsEnabled) "ON" else "OFF",
                        color = if (diagnosticsEnabled) VueoPalette.Accent else VueoPalette.Muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp, end = 4.dp),
                    )
                    Switch(
                        checked = diagnosticsEnabled,
                        onCheckedChange = { value ->
                            RuntimeDiagnostics.setEnabled(context.applicationContext, value)
                            diagnosticsEnabled = RuntimeDiagnostics.isEnabled(context.applicationContext)
                        },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(VueoPalette.SurfaceElevated)
                        .padding(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (!showRaw) VueoPalette.SurfaceStrong else Color.Transparent)
                            .clickable { showRaw = false }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (!showRaw) "✓  Summary" else "Summary",
                            fontSize = 12.sp,
                            fontWeight = if (!showRaw) FontWeight.Bold else FontWeight.Normal,
                            color = if (!showRaw) Color.White else VueoPalette.Muted,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (showRaw) VueoPalette.SurfaceStrong else Color.Transparent)
                            .clickable { showRaw = true }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (showRaw) "✓  Raw" else "Raw",
                            fontSize = 12.sp,
                            fontWeight = if (showRaw) FontWeight.Bold else FontWeight.Normal,
                            color = if (showRaw) Color.White else VueoPalette.Muted,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                        .height(40.dp)
                        .border(
                            width = 1.dp,
                            color = VueoPalette.Muted.copy(alpha = .35f),
                            shape = RoundedCornerShape(8.dp),
                        )
                        .padding(start = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = VueoPalette.Muted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = Color.White.copy(alpha = .90f),
                            fontSize = 13.sp,
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(VueoPalette.Accent),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isBlank()) {
                                    Text(
                                        "Search diagnostic…",
                                        color = VueoPalette.Muted,
                                        fontSize = 13.sp,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = VueoPalette.Surface,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(logScroll)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = styledLog,
                            color = Color.White.copy(alpha = .88f),
                            fontSize = if (!showRaw) 12.sp else 10.sp,
                            lineHeight = if (!showRaw) 17.sp else 14.sp,
                            fontFamily = if (!showRaw) FontFamily.SansSerif else FontFamily.Monospace,
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = VueoPalette.Nav,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        TextButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val copyRaw = showRaw
                                scope.launch {
                                    val fullText = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        if (copyRaw) {
                                            RuntimeDiagnostics.exportRaw(context.applicationContext)
                                        } else {
                                            RuntimeDiagnostics.exportSummary(context.applicationContext)
                                        }
                                    }
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(
                                        ClipData.newPlainText(
                                            if (copyRaw) "VUEO raw diagnostic" else "VUEO diagnostic summary",
                                            fullText,
                                        )
                                    )
                                    Toast.makeText(
                                        context,
                                        if (copyRaw) "Raw diagnostic copied" else "Diagnostic summary copied",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        ) { Text("Copy") }

                        TextButton(
                            modifier = Modifier.weight(1f),
                            enabled = !saving,
                            onClick = {
                                saving = true
                                scope.launch {
                                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        runCatching { RuntimeDiagnostics.saveBundle(context.applicationContext) }
                                    }
                                    saving = false
                                    result.onSuccess { saved ->
                                        Toast.makeText(
                                            context,
                                            "Saved ${saved.displayName} to ${saved.location}",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }.onFailure { error ->
                                        Toast.makeText(
                                            context,
                                            "Save failed: ${error.javaClass.simpleName}",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                            },
                        ) { Text(if (saving) "Saving…" else "Save") }

                        TextButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        RuntimeDiagnostics.clear(context.applicationContext)
                                    }
                                    refreshGeneration++
                                    logScroll.scrollTo(0)
                                }
                            },
                        ) { Text("Clear") }

                        TextButton(
                            modifier = Modifier.weight(1f),
                            onClick = onDismiss,
                        ) { Text("Close") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PerformanceDiagnosticsDialog(
    onDismiss: () -> Unit,
    providerMode: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val diagnostics = remember(providerMode) { DiagnosticsViewer(providerMode) }
    val tabs = diagnostics.tabs
    var selectedTab by remember { mutableStateOf(tabs.first()) }
    var showRaw by remember { mutableStateOf(false) }
    var diagnosticsEnabled by remember {
        mutableStateOf(diagnostics.isEnabled(context.applicationContext))
    }
    var diagnosticText by remember {
        mutableStateOf("Loading diagnostics…")
    }
    var searchQuery by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val logScroll = rememberScrollState()
    val diagnosticsVisible = rememberDiagnosticVisibility()
    var refreshGeneration by remember { mutableIntStateOf(0) }

    suspend fun refreshPreview(tab: DiagnosticsViewer.Tab, raw: Boolean): String =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            if (raw) diagnostics.previewRaw(tab) else diagnostics.previewSummary(tab)
        }

    LaunchedEffect(selectedTab, showRaw, diagnosticsEnabled, diagnosticsVisible, refreshGeneration) {
        if (!diagnosticsVisible) return@LaunchedEffect
        diagnosticText = refreshPreview(selectedTab, showRaw)
        if (diagnosticsEnabled) {
            while (true) {
                kotlinx.coroutines.delay(1_250L)
                diagnosticText = refreshPreview(selectedTab, showRaw)
            }
        }
    }

    LaunchedEffect(selectedTab, searchQuery, showRaw) { logScroll.scrollTo(0) }
    val styledLog = rememberStyledDiagnosticPreview(diagnosticText, searchQuery, showRaw, providerMode)

    BackHandler(onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = VueoPalette.Background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            diagnostics.title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (diagnosticsEnabled) {
                                if (providerMode) "ON • recording provider activity" else "ON • recording runtime activity"
                            } else {
                                "OFF • diagnostics inactive • recorded log retained"
                            },
                            color = VueoPalette.Muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        if (diagnosticsEnabled) "ON" else "OFF",
                        color = if (diagnosticsEnabled) VueoPalette.Accent else VueoPalette.Muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp, end = 4.dp),
                    )
                    Switch(
                        checked = diagnosticsEnabled,
                        onCheckedChange = { value ->
                            diagnostics.setEnabled(context.applicationContext, value)
                            diagnosticsEnabled = diagnostics.isCollecting()
                            refreshGeneration++
                        },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(VueoPalette.SurfaceElevated)
                        .padding(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (!showRaw) VueoPalette.SurfaceStrong else Color.Transparent)
                            .clickable { showRaw = false }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (!showRaw) "✓  Summary" else "Summary",
                            fontSize = 12.sp,
                            fontWeight = if (!showRaw) FontWeight.Bold else FontWeight.Normal,
                            color = if (!showRaw) Color.White else VueoPalette.Muted,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (showRaw) VueoPalette.SurfaceStrong else Color.Transparent)
                            .clickable { showRaw = true }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (showRaw) "✓  Raw" else "Raw",
                            fontSize = 12.sp,
                            fontWeight = if (showRaw) FontWeight.Bold else FontWeight.Normal,
                            color = if (showRaw) Color.White else VueoPalette.Muted,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tabs.forEach { tab ->
                        val selected = selectedTab == tab
                        Surface(
                            onClick = { selectedTab = tab },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) VueoPalette.SurfaceStrong else Color.Transparent,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (selected) VueoPalette.Accent.copy(alpha = .22f) else VueoPalette.Muted.copy(alpha = .28f),
                            ),
                        ) {
                            Text(
                                tab.label,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) VueoPalette.Accent else VueoPalette.Muted,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                        .height(40.dp)
                        .border(
                            width = 1.dp,
                            color = VueoPalette.Muted.copy(alpha = .35f),
                            shape = RoundedCornerShape(8.dp),
                        )
                        .padding(start = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = VueoPalette.Muted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = Color.White.copy(alpha = .90f),
                            fontSize = 13.sp,
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(VueoPalette.Accent),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isBlank()) {
                                    Text(
                                        "Search diagnostic…",
                                        color = VueoPalette.Muted,
                                        fontSize = 13.sp,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = VueoPalette.Surface,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(logScroll)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = styledLog,
                            color = Color.White.copy(alpha = .88f),
                            fontSize = if (!showRaw) 12.sp else 10.sp,
                            lineHeight = if (!showRaw) 17.sp else 14.sp,
                            fontFamily = if (!showRaw) FontFamily.SansSerif else FontFamily.Monospace,
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = VueoPalette.Nav,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        TextButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val copyRaw = showRaw
                                val copyTab = selectedTab
                                scope.launch {
                                    val fullText = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        if (copyRaw) {
                                            diagnostics.exportRaw(copyTab)
                                        } else {
                                            diagnostics.exportSummary(copyTab)
                                        }
                                    }
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(
                                        ClipData.newPlainText(
                                            "VUEO ${diagnostics.kind} ${if (copyRaw) "raw" else "summary"} ${copyTab.label}",
                                            fullText,
                                        )
                                    )
                                    Toast.makeText(
                                        context,
                                        "${if (copyRaw) "Raw" else "Summary"} ${copyTab.label} copied",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        ) { Text("Copy") }

                        TextButton(
                            modifier = Modifier.weight(1f),
                            enabled = !saving,
                            onClick = {
                                saving = true
                                scope.launch {
                                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        runCatching { diagnostics.saveBundle(context.applicationContext) }
                                    }
                                    saving = false
                                    result.onSuccess { saved ->
                                        Toast.makeText(
                                            context,
                                            "Saved ${saved.displayName} to ${saved.location}",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }.onFailure { error ->
                                        Toast.makeText(
                                            context,
                                            "Save failed: ${error.javaClass.simpleName}",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                            },
                        ) { Text(if (saving) "Saving…" else "Save") }

                        TextButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { diagnostics.clear() }
                                    refreshGeneration++
                                    logScroll.scrollTo(0)
                                }
                            },
                        ) { Text("Clear") }

                        TextButton(
                            modifier = Modifier.weight(1f),
                            onClick = onDismiss,
                        ) { Text("Close") }
                    }
                }
            }
        }
    }
}

private fun styledProviderDiagnosticText(text: String): androidx.compose.ui.text.AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        text.lineSequence().forEach { line ->
            val color = when {
                line.startsWith("Time:") || line.startsWith("Context:") -> Color(0xFF929BAA)
                line.startsWith("Event:") &&
                    ("ERROR" in line || "CRASH" in line) -> Color(0xFFE5A1A1)
                line.startsWith("Event:") -> Color(0xFFB8CBE0)
                " | CRASH " in line || " | PLAYBACK_ERROR " in line ||
                    " | SCAN_ERROR " in line || "outcome=failed" in line ||
                    "• Stored crash" in line || "• Native tombstone" in line -> Color(0xFFE5A1A1)
                "FRAME_JANK " in line || "UI_STALL " in line || "UI_STALL_LIVE " in line ||
                    "UI_STALL_RISK " in line || "• High frame gap:" in line ||
                    "• UI stalls:" in line -> Color(0xFFE0C28C)
                line == "FRAME / UI" || line == "RUNTIME" || line == "ACTIVE WORK" ||
                    line == "SIGNALS TO INSPECT" || line == "RECENT SIGNALS" ||
                    line.startsWith("PERFORMANCE SUMMARY") || line == "CRASH DIAGNOSTICS SUMMARY" ||
                    line == "RAW CRASH LOG" -> Color(0xFFB8CBE0)
                line.startsWith("INCOMPLETE RECORD:") || "Status: ERROR" in line ||
                    "status=FAILED " in line || "QJS_ABORT" in line || "ERROR: " in line -> Color(0xFFE5A1A1)
                "Status: TIMEOUT" in line || "status=TIMEOUT " in line || "QJS_TIMEOUT" in line -> Color(0xFFE0C28C)
                "Status: OK" in line || "status=ONLINE " in line || "status=SLOW " in line -> Color(0xFFA9D5B7)
                "Status: EMPTY" in line || "Status: CANCELLED" in line ||
                    "status=NO_RESULTS " in line || "status=CANCELLED " in line -> Color(0xFFB6BAC4)
                else -> null
            }
            if (color != null) pushStyle(androidx.compose.ui.text.SpanStyle(color = color))
            append(line)
            append('\n')
            if (color != null) pop()
        }
    }
