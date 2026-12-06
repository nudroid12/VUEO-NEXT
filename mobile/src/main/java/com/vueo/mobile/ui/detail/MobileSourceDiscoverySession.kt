package com.vueo.mobile.ui

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vueo.shared.core.diagnostics.RuntimeDiagnostics
import com.vueo.shared.core.extensions.UnifiedMediaEngine
import com.vueo.shared.core.media.EpisodeItem
import com.vueo.shared.core.media.MediaItem
import com.vueo.shared.core.media.MediaTypePolicy
import com.vueo.shared.core.media.StreamSource
import com.vueo.shared.core.media.SubtitleTrack
import com.vueo.shared.core.player.NextEpisodeSourcePolicy
import com.vueo.shared.core.player.PlayerSourceDisplay
import com.vueo.shared.core.player.PlayerSourcePolicy
import com.vueo.shared.core.source.SourceDiscoveryActivity
import com.vueo.shared.core.source.SourceDiscoveryBundle
import com.vueo.shared.core.source.SourceDiscoveryControl
import com.vueo.shared.core.source.SourceDiscoveryEngine
import com.vueo.shared.core.source.SourceDiscoveryRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class MobileSourceDiscoverySession(
    selectedSeasonState: MutableState<Int?>,
    selectedEpisodeState: MutableState<EpisodeItem?>,
    selectedPlaybackSourceState: MutableState<StreamSource?>,
    returnToSourcesOnPlayerExitState: MutableState<Boolean>,
    selectedPlaybackVideoIdState: MutableState<String?>,
    selectedPlaybackStartPositionMsState: MutableState<Long>,
) {
    private var selectedSeason by selectedSeasonState
    private var selectedEpisode by selectedEpisodeState
    private var selectedPlaybackSource by selectedPlaybackSourceState
    private var returnToSourcesOnPlayerExit by returnToSourcesOnPlayerExitState
    private var selectedPlaybackVideoId by selectedPlaybackVideoIdState
    private var selectedPlaybackStartPositionMs by selectedPlaybackStartPositionMsState

    val loadingStreamsState = mutableStateOf(false)
    val sourceStatusState = mutableStateOf<String?>(null)
    val sourcePickerStreamsState = mutableStateOf<List<StreamSource>?>(null)
    val sourcePickerSubtitlesState = mutableStateOf<List<SubtitleTrack>>(emptyList())
    val sourcePickerNoticeState = mutableStateOf<String?>(null)
    val sourcePickerRawCountState = mutableIntStateOf(0)
    val sourcePickerSearchingState = mutableStateOf(false)
    val sourcePickerProgressState = mutableStateOf("Ready")
    val sourcePickerActivityLogState = mutableStateOf<List<SourceDiscoveryActivity>>(emptyList())
    val sourcePickerFirstResultMsState = mutableStateOf<Long?>(null)
    val sourcePickerProviderOrderState = mutableStateOf<List<String>>(emptyList())
    val sourceDiscoveryJobState = mutableStateOf<Job?>(null)
    val sourceDiscoveryControlState = mutableStateOf<SourceDiscoveryControl?>(null)
    val sourcePickerPluginsStoppedState = mutableStateOf(false)
    val sourcePickerSourcesStoppedState = mutableStateOf(false)
    val sourceDiscoveryGenerationState = mutableIntStateOf(0)
    var subtitleVideoId by mutableStateOf<String?>(null)
        private set
    val failedSourceVideoIdsState = mutableStateOf<Set<String>>(emptySet())

    private var loadingStreams by loadingStreamsState
    private var sourceStatus by sourceStatusState
    private var sourcePickerStreams by sourcePickerStreamsState
    private var sourcePickerSubtitles by sourcePickerSubtitlesState
    private var sourcePickerNotice by sourcePickerNoticeState
    private var sourcePickerRawCount by sourcePickerRawCountState
    private var sourcePickerSearching by sourcePickerSearchingState
    private var sourcePickerProgress by sourcePickerProgressState
    private var sourcePickerActivityLog by sourcePickerActivityLogState
    private var sourcePickerFirstResultMs by sourcePickerFirstResultMsState
    private var sourcePickerProviderOrder by sourcePickerProviderOrderState
    private var sourceDiscoveryJob by sourceDiscoveryJobState
    private var sourceDiscoveryControl by sourceDiscoveryControlState
    private var sourcePickerPluginsStopped by sourcePickerPluginsStoppedState
    private var sourcePickerSourcesStopped by sourcePickerSourcesStoppedState
    private var sourceDiscoveryGeneration by sourceDiscoveryGenerationState
    private var failedSourceVideoIds by failedSourceVideoIdsState

    fun startSourceDiscovery(
        itemState: State<MediaItem>,
        context: Context,
        engine: UnifiedMediaEngine,
        sourceDiscoveryEngine: SourceDiscoveryEngine,
        scope: CoroutineScope,
        preferredSourceQuality: String?,
        subtitleLanguageCodesForDiscovery: () -> Set<String>?,
        targetEpisode: EpisodeItem?,
        startPositionMs: Long = 0L,
        autoPlayFirst: Boolean = false,
        forceRefresh: Boolean = false,
        preferredSource: StreamSource? = null,
        prefetched: MobileEpisodePrefetch? = null,
    ) {
        val item by itemState
        if (!engine.allowsContent(item)) {
            android.widget.Toast.makeText(context, "This title is unavailable for this Kids profile.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        selectedPlaybackStartPositionMs = startPositionMs.coerceAtLeast(0L)
        if (autoPlayFirst) returnToSourcesOnPlayerExit = false

        val targetVideoId = MediaTypePolicy.playbackVideoId(
            media = item,
            episode = targetEpisode,
        ) ?: return
        val effectiveForceRefresh =
            forceRefresh || targetVideoId in failedSourceVideoIds
        val retainPlaybackSources =
            selectedPlaybackSource != null &&
                selectedPlaybackVideoId == targetVideoId
        val retainedStreams =
            sourcePickerStreams.orEmpty().takeIf { retainPlaybackSources }.orEmpty()
        val retainedSubtitles =
            sourcePickerSubtitles.takeIf { retainPlaybackSources }.orEmpty()
        val retainedProviderOrder =
            sourcePickerProviderOrder.takeIf { retainPlaybackSources }.orEmpty()

        subtitleVideoId = targetVideoId
        sourceDiscoveryGeneration += 1
        val discoveryGeneration = sourceDiscoveryGeneration
        sourceDiscoveryJob?.cancel()
        val discoveryControl = SourceDiscoveryControl()
        sourceDiscoveryControl = discoveryControl

        var autoPlayCommitted = false
        var sourceDiscoveryCompleted = false
        var latestAutoPlayCandidates = emptyList<StreamSource>()

        fun withPrefetchedSubtitles(
            bundle: SourceDiscoveryBundle,
        ): SourceDiscoveryBundle =
            bundle.copy(
                subtitles =
                    (
                        prefetched?.bundle?.subtitles.orEmpty() +
                            bundle.subtitles
                    ).distinctBy { it.url },
            )

        fun commitAutoPlayIfReady(
            candidates: List<StreamSource>,
            completed: Boolean = false,
            preferredProviderDone: Boolean = true,
        ) {
            latestAutoPlayCandidates = candidates
            if (!autoPlayFirst || autoPlayCommitted) return

            val candidate =
                if (preferredSource != null) {
                    NextEpisodeSourcePolicy.select(
                        sources = candidates,
                        current = preferredSource,
                        preferredProviderDone = preferredProviderDone,
                        completed = completed,
                        preferredQuality = preferredSourceQuality,
                        originalLanguage = item.originalLanguage,
                    )
                } else {
                    val directCandidates =
                        candidates
                            .filter { it.isDirectPlayable }
                            .sortedWith(
                                PlayerSourcePolicy.comparator(
                                    preferredQuality = preferredSourceQuality,
                                    originalLanguage = item.originalLanguage,
                                )
                            )
                    directCandidates.firstOrNull { source ->
                        PlayerSourcePolicy.assess(
                            source = source,
                            preferredQuality = preferredSourceQuality,
                            originalLanguage = item.originalLanguage,
                        ).let { assessment ->
                            assessment.quality.automaticRecoveryEligible &&
                                assessment.audioMatch.recommendationEligible
                        }
                    } ?: directCandidates
                        .firstOrNull()
                        ?.takeIf { completed }
                } ?: return

            autoPlayCommitted = true
            discoveryControl.stopPlugins()
            sourcePickerPluginsStopped = discoveryControl.pluginsStopped
            selectedSeason = targetEpisode?.season ?: selectedSeason
            selectedEpisode = targetEpisode
            selectedPlaybackVideoId = targetVideoId
            returnToSourcesOnPlayerExit = false
            selectedPlaybackSource = candidate
        }

        sourcePickerStreams = if (retainPlaybackSources) retainedStreams else emptyList()
        sourcePickerProviderOrder = if (retainPlaybackSources) retainedProviderOrder else emptyList()
        sourcePickerSubtitles =
            (retainedSubtitles + prefetched?.bundle?.subtitles.orEmpty()).distinctBy { it.url }
        if (!retainPlaybackSources) sourcePickerRawCount = 0
        sourcePickerNotice = if (retainPlaybackSources) sourcePickerNotice else null
        sourcePickerSearching = true
        sourcePickerPluginsStopped = false
        sourcePickerSourcesStopped = false
        sourcePickerFirstResultMs = if (retainPlaybackSources) sourcePickerFirstResultMs else null
        sourcePickerProgress =
            when {
                retainPlaybackSources -> "Refreshing sources…"
                prefetched != null -> "Preparing prefetched next episode…"
                else -> "Starting source discovery…"
            }
        sourcePickerActivityLog = emptyList()
        loadingStreams = true
        sourceStatus = null

        prefetched?.onSubtitles = {
            if (sourceDiscoveryGeneration == discoveryGeneration) {
                sourcePickerSubtitles =
                    (
                        prefetched.bundle?.subtitles.orEmpty() +
                            sourcePickerSubtitles
                    ).distinctBy { it.url }
            }
        }

        sourceDiscoveryJob = scope.launch {
            try {
                if (prefetched != null) {
                    prefetched.sourcesReady.await()
                    if (sourceDiscoveryGeneration != discoveryGeneration) {
                        return@launch
                    }

                    val standby = prefetched.bundle
                    val matched = prefetched.matchedSource
                    if (
                        !prefetched.failed &&
                        standby != null &&
                        matched != null
                    ) {
                        val readyBundle = standby.copy(
                            sources = listOf(matched),
                        )
                        sourcePickerStreams = readyBundle.sources
                        sourcePickerProviderOrder = listOf(matched.providerName)
                        sourcePickerSubtitles = (sourcePickerSubtitles + readyBundle.subtitles).distinctBy { it.url }
                        sourcePickerRawCount = readyBundle.sources.size
                        sourcePickerNotice = null
                        sourcePickerSearching = false
                        sourcePickerPluginsStopped = true
                        sourcePickerSourcesStopped = true
                        sourcePickerFirstResultMs = 0L
                        sourcePickerProgress = "Next episode ready"
                        sourcePickerActivityLog = emptyList()
                        loadingStreams = false
                        sourceDiscoveryCompleted = true
                        failedSourceVideoIds = failedSourceVideoIds - targetVideoId
                        commitAutoPlayIfReady(
                            candidates = readyBundle.sources,
                            completed = true,
                            preferredProviderDone = true,
                        )
                        RuntimeDiagnostics.recordPlayerEvent(
                            "Mobile",
                            "NEXT_PREFETCH_USED",
                            "episode=S${targetEpisode?.season ?: 0}E${targetEpisode?.episode ?: 0} " +
                                "server=${PlayerSourceDisplay.title(matched)}",
                        )
                        // Subtitle discovery is independent of the stopped source
                        // branch. Keep accepting late tracks for the new episode.
                        prefetched.job?.join()
                        return@launch
                    }

                    RuntimeDiagnostics.recordPlayerEvent(
                        "Mobile",
                        "NEXT_PREFETCH_FALLBACK",
                        "episode=S${targetEpisode?.season ?: 0}E${targetEpisode?.episode ?: 0} matchingServer=false",
                    )
                }

                val result = sourceDiscoveryEngine.discover(
                    request = SourceDiscoveryRequest(
                        item = item,
                        episode = targetEpisode,
                        videoId = targetVideoId,
                        preferredQuality = preferredSourceQuality,
                        forceRefresh = effectiveForceRefresh,
                        subtitleLanguageCodes = subtitleLanguageCodesForDiscovery(),
                        discoverSubtitles = prefetched == null || prefetched.failed,
                    ),
                    control = discoveryControl,
                    onUpdate = sourceUpdate@ { snapshot ->
                        if (sourceDiscoveryGeneration != discoveryGeneration) {
                            return@sourceUpdate
                        }

                        val mergedBundle = withPrefetchedSubtitles(snapshot.bundle)
                        val visibleStreams =
                            (retainedStreams + mergedBundle.sources).distinctBy { it.url }
                        val visibleSubtitles =
                            (sourcePickerSubtitles + mergedBundle.subtitles).distinctBy { it.url }
                        sourcePickerStreams = visibleStreams
                        sourcePickerProviderOrder =
                            (retainedProviderOrder + snapshot.providerOrder +
                                visibleStreams.map { it.providerName }).distinct()
                        sourcePickerSubtitles = visibleSubtitles
                        sourcePickerRawCount = maxOf(sourcePickerRawCount, snapshot.rawCount)
                        sourcePickerNotice = snapshot.notice ?: sourcePickerNotice
                        sourcePickerSearching = snapshot.searching
                        sourcePickerPluginsStopped = snapshot.pluginsStopped
                        sourcePickerSourcesStopped = snapshot.sourcesStopped
                        sourcePickerFirstResultMs = snapshot.firstResultMs ?: sourcePickerFirstResultMs
                        sourcePickerProgress = snapshot.progress
                        sourcePickerActivityLog = snapshot.activityLog
                        loadingStreams = snapshot.searching

                        sourceDiscoveryCompleted = !snapshot.searching
                        if (sourceDiscoveryCompleted) {
                            failedSourceVideoIds =
                                if (visibleStreams.any { it.isDirectPlayable }) {
                                    failedSourceVideoIds - targetVideoId
                                } else {
                                    failedSourceVideoIds + targetVideoId
                                }
                        }

                        val preferredProviderFinished =
                            preferredSource == null ||
                                snapshot.completedSourceProviders.any {
                                    it.trim().equals(
                                        preferredSource.providerName.trim(),
                                        ignoreCase = true,
                                    )
                                } ||
                                snapshot.plannedSourceProviders.none {
                                    it.trim().equals(
                                        preferredSource.providerName.trim(),
                                        ignoreCase = true,
                                    )
                                }

                        commitAutoPlayIfReady(
                            candidates = mergedBundle.sources,
                            completed = sourceDiscoveryCompleted,
                            preferredProviderDone = preferredProviderFinished,
                        )
                    },
                )

                if (sourceDiscoveryGeneration != discoveryGeneration) {
                    return@launch
                }
                val mergedResult = withPrefetchedSubtitles(result)
                sourcePickerStreams =
                    (retainedStreams + mergedResult.sources).distinctBy { it.url }
                sourcePickerProviderOrder =
                    (retainedProviderOrder + sourcePickerProviderOrder +
                        sourcePickerStreams.orEmpty().map { it.providerName }).distinct()
                sourcePickerSubtitles =
                    (sourcePickerSubtitles + mergedResult.subtitles).distinctBy { it.url }
                sourcePickerSearching = false
                sourcePickerPluginsStopped = discoveryControl.pluginsStopped
                sourcePickerSourcesStopped = discoveryControl.sourcesStopped
                loadingStreams = false
                sourceDiscoveryCompleted = true
                failedSourceVideoIds =
                    if (sourcePickerStreams.orEmpty().any { it.isDirectPlayable }) {
                        failedSourceVideoIds - targetVideoId
                    } else {
                        failedSourceVideoIds + targetVideoId
                    }
                commitAutoPlayIfReady(
                    candidates = mergedResult.sources,
                    completed = true,
                    preferredProviderDone = true,
                )
                prefetched?.job?.join()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                if (sourceDiscoveryGeneration != discoveryGeneration) return@launch
                sourceDiscoveryCompleted = true
                failedSourceVideoIds = failedSourceVideoIds + targetVideoId
                sourcePickerSearching = false
                sourcePickerPluginsStopped = discoveryControl.pluginsStopped
                sourcePickerSourcesStopped = discoveryControl.sourcesStopped
                loadingStreams = false
                sourcePickerProgress =
                    if (latestAutoPlayCandidates.isEmpty()) {
                        "Search complete • no sources found"
                    } else {
                        "Search complete • ${latestAutoPlayCandidates.size} unique sources"
                    }
                commitAutoPlayIfReady(
                    candidates = latestAutoPlayCandidates,
                    completed = true,
                    preferredProviderDone = true,
                )
            } finally {
                if (sourceDiscoveryGeneration == discoveryGeneration) {
                    sourceDiscoveryJob = null
                }
            }
        }
    }
}
