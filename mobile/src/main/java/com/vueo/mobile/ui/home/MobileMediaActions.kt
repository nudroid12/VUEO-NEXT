package com.vueo.mobile.ui

import android.app.Activity
import android.net.Uri
import android.content.Context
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.vueo.shared.core.source.SourceDiscoveryCache
import com.vueo.shared.core.extensions.CatalogDiscoveryCache
import com.vueo.shared.core.enrichment.MdblistClient
import com.vueo.shared.core.enrichment.MediaRating
import com.vueo.shared.core.enrichment.TmdbEnhancementClient
import com.vueo.shared.core.enrichment.ContentWarning
import com.vueo.shared.core.enrichment.ContentWarningRepository
import com.vueo.shared.core.detail.DetailPeoplePolicy
import com.vueo.shared.core.detail.DetailUpstreamPolicy
import com.vueo.shared.core.home.HomeCatalogPolicy
import com.vueo.shared.core.home.HomeRecommendationPolicy
import com.vueo.shared.core.search.DiscoverCatalogPolicy
import com.vueo.shared.core.search.DiscoverSortMode
import com.vueo.shared.core.search.SearchResultOrderPolicy
import com.vueo.shared.core.search.SearchMediaFilter
import com.vueo.shared.core.recommendation.RelatedContentOrchestrator
import com.vueo.shared.core.search.SearchOrchestrator
import com.vueo.shared.core.search.MediaEntityKind
import com.vueo.shared.core.search.MediaEntityTarget
import com.vueo.shared.core.source.SourceDiscoveryEngine
import com.vueo.shared.core.source.SourceDiscoveryRequest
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
import com.vueo.shared.core.player.PlayerTrackPolicy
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
import com.vueo.shared.core.plugin.PluginSourceEngine
import com.vueo.shared.core.plugin.PluginRepositoryDescriptor
import com.vueo.shared.core.plugin.PluginRepositoryClient
import com.vueo.shared.core.media.EpisodeItem
import com.vueo.shared.core.media.MediaCompany
import com.vueo.shared.core.media.MediaItem
import com.vueo.shared.core.media.MediaTypePolicy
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
internal fun Modifier.clickOrHoldForMenu(
    onClick: () -> Unit,
    onHold: (IntOffset) -> Unit,
): Modifier =
    composed {
        val hapticFeedback =
            LocalHapticFeedback.current

        var windowOrigin by remember {
            mutableStateOf(
                IntOffset.Zero
            )
        }

        this
            .onGloballyPositioned {
                coordinates ->
                val position =
                    coordinates.positionInWindow()

                windowOrigin =
                    IntOffset(
                        x =
                            position.x
                                .roundToInt(),
                        y =
                            position.y
                                .roundToInt(),
                    )
            }
            .pointerInput(
                onClick,
                onHold,
            ) {
                detectTapGestures(
                    onPress = {
                        localPosition ->
                        var holdTriggered =
                            false

                        coroutineScope {
                            val holdJob =
                                launch {
                                    delay(
                                        MENU_HOLD_MS
                                    )

                                    holdTriggered =
                                        true

                                    hapticFeedback
                                        .performHapticFeedback(
                                            HapticFeedbackType
                                                .LongPress
                                        )

                                    onHold(
                                        IntOffset(
                                            x =
                                                windowOrigin.x +
                                                    localPosition.x
                                                        .roundToInt(),
                                            y =
                                                windowOrigin.y +
                                                    localPosition.y
                                                        .roundToInt(),
                                        )
                                    )
                                }

                            val released =
                                tryAwaitRelease()

                            holdJob.cancel()

                            if (
                                released &&
                                !holdTriggered
                            ) {
                                onClick()
                            }
                        }
                    },
                )
            }
    }

private data class MediaMenuAction(
    val label: String,
    val icon: ImageVector,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
internal fun ContinueWatchingActionsDialog(
    entry: LibraryPlaybackEntry,
    anchor: IntOffset,
    onDismiss: () -> Unit,
    onResume: () -> Unit,
    onViewDetails: () -> Unit,
    onRemove: () -> Unit,
) {
    MediaActionsSheet(
        title = entry.media.name,
        subtitle =
            playbackEntrySubtitle(
                entry
            ),
        anchor = anchor,
        actions =
            listOf(
                MediaMenuAction(
                    label = "Resume",
                    icon =
                        Icons.Default.PlayArrow,
                    onClick = onResume,
                ),
                MediaMenuAction(
                    label = "View Details",
                    icon = Icons.Default.Info,
                    onClick = onViewDetails,
                ),
                MediaMenuAction(
                    label = "Remove from Continue Watching",
                    icon = Icons.Default.Delete,
                    destructive = true,
                    onClick = onRemove,
                ),
            ),
        onDismiss = onDismiss,
    )
}

@Composable
internal fun CatalogActionsDialog(
    item: MediaItem,
    isWatchlisted: Boolean,
    isMarkedWatched: Boolean,
    anchor: IntOffset,
    onDismiss: () -> Unit,
    onViewDetails: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onToggleWatched: () -> Unit,
) {
    MediaActionsSheet(
        anchor = anchor,
        title = item.name,
        subtitle = "Catalog options",
        actions =
            listOf(
                MediaMenuAction(
                    label =
                        if (isWatchlisted) {
                            "Remove from Watchlist"
                        } else {
                            "Add to Watchlist"
                        },
                    icon =
                        if (isWatchlisted) {
                            Icons.Default.Delete
                        } else {
                            Icons.Default.Add
                        },
                    onClick =
                        onToggleWatchlist,
                ),
                MediaMenuAction(
                    label = "View Details",
                    icon = Icons.Default.Info,
                    onClick = onViewDetails,
                ),
                MediaMenuAction(
                    label =
                        if (isMarkedWatched) {
                            "Mark as Unwatched"
                        } else {
                            "Mark as Watched"
                        },
                    icon =
                        Icons.Default.VideoLibrary,
                    onClick =
                        onToggleWatched,
                ),
            ),
        onDismiss = onDismiss,
    )
}

@Composable
private fun MediaActionsSheet(
    title: String,
    subtitle: String?,
    anchor: IntOffset,
    actions: List<MediaMenuAction>,
    onDismiss: () -> Unit,
) {
    Popup(
        alignment =
            Alignment.TopStart,
        offset =
            IntOffset(
                x =
                    (anchor.x - 28)
                        .coerceAtLeast(8),
                y =
                    (anchor.y - 28)
                        .coerceAtLeast(8),
            ),
        onDismissRequest =
            onDismiss,
        properties =
            PopupProperties(
                focusable = true,
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                clippingEnabled = true,
            ),
    ) {
        Surface(
            modifier =
                Modifier.widthIn(
                    min = 218.dp,
                    max = 246.dp,
                ),
            shape =
                RoundedCornerShape(
                    18.dp
                ),
            color =
                Color(
                    0xF5141619
                ),
            border =
                androidx.compose
                    .foundation
                    .BorderStroke(
                        width = 1.dp,
                        color =
                            Color.White
                                .copy(
                                    alpha = .10f
                                ),
                    ),
            shadowElevation =
                20.dp,
        ) {
            Column(
                modifier =
                    Modifier.padding(
                        horizontal = 10.dp,
                        vertical = 9.dp,
                    ),
                verticalArrangement =
                    Arrangement.spacedBy(
                        1.dp
                    ),
            ) {
                Row(
                    modifier =
                        Modifier.fillMaxWidth(),
                    verticalAlignment =
                        Alignment.CenterVertically,
                ) {
                    Column(
                        modifier =
                            Modifier.weight(
                                1f
                            ),
                    ) {
                        Text(
                            text = title,
                            color =
                                Color.White,
                            fontSize =
                                14.sp,
                            fontWeight =
                                FontWeight.Black,
                            maxLines = 1,
                            overflow =
                                TextOverflow.Ellipsis,
                        )

                        subtitle
                            ?.takeIf {
                                it.isNotBlank()
                            }
                            ?.let {
                                Text(
                                    text = it,
                                    color =
                                        VueoPalette.Muted,
                                    fontSize =
                                        9.sp,
                                    maxLines = 1,
                                    overflow =
                                        TextOverflow.Ellipsis,
                                )
                            }
                    }

                    Box(
                        modifier =
                            Modifier
                                .width(
                                    15.dp
                                )
                                .height(
                                    2.dp
                                )
                                .clip(
                                    CircleShape
                                )
                                .background(
                                    VueoPalette.Accent
                                        .copy(
                                            alpha = .82f
                                        )
                                ),
                    )
                }

                Spacer(
                    Modifier.height(
                        3.dp
                    )
                )

                actions.forEach {
                    action ->

                    val tint =
                        if (
                            action.destructive
                        ) {
                            MaterialTheme
                                .colorScheme
                                .error
                        } else {
                            VueoPalette.Accent
                        }

                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(
                                    RoundedCornerShape(
                                        12.dp
                                    )
                                )
                                .clickable(
                                    onClick =
                                        action.onClick
                                )
                                .padding(
                                    horizontal =
                                        6.dp,
                                    vertical =
                                        6.dp,
                                ),
                        horizontalArrangement =
                            Arrangement.spacedBy(
                                9.dp
                            ),
                        verticalAlignment =
                            Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier =
                                Modifier.size(
                                    31.dp
                                ),
                            shape =
                                CircleShape,
                            color =
                                tint.copy(
                                    alpha = .12f
                                ),
                        ) {
                            Icon(
                                imageVector =
                                    action.icon,
                                contentDescription =
                                    null,
                                modifier =
                                    Modifier.padding(
                                        7.dp
                                    ),
                                tint = tint,
                            )
                        }

                        Text(
                            text =
                                action.label,
                            modifier =
                                Modifier.weight(
                                    1f
                                ),
                            color =
                                if (
                                    action.destructive
                                ) {
                                    MaterialTheme
                                        .colorScheme
                                        .error
                                } else {
                                    Color.White
                                        .copy(
                                            alpha = .94f
                                        )
                                },
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight =
                                FontWeight.SemiBold,
                            maxLines = 2,
                            overflow =
                                TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private const val MENU_HOLD_MS =
    800L

