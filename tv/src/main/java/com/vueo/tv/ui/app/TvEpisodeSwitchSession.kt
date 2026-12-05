package com.vueo.tv

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vueo.shared.core.diagnostics.RuntimeDiagnostics
import com.vueo.shared.core.media.EpisodeItem
import com.vueo.shared.core.media.StreamSource
import com.vueo.shared.core.media.SubtitleTrack
import com.vueo.shared.core.player.NextEpisodePrefetchValidator
import com.vueo.shared.core.player.PrefetchedSourceValidation
import com.vueo.shared.core.source.SourceDiscoveryBundle
import com.vueo.shared.core.source.SourceDiscoveryControl
import com.vueo.shared.core.source.SourceDiscoverySnapshot
import com.vueo.tv.core.TvRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/** Coordinates TV episode changes using the active source scan and navigation state. */
internal class TvEpisodeSwitchSession(
    private val runtime: TvRuntime,
    navigation: TvNavigation,
    private val sourceDiscoveryScope: CoroutineScope,
    private val sourceDiscovery: TvSourceDiscoverySession,
    playerSessionIdState: MutableIntState,
) {
    private var episodePrefetch by mutableStateOf<TvEpisodePrefetch?>(null)
    private var playingEpisodePrefetch by mutableStateOf<TvEpisodePrefetch?>(null)

    var switchingEpisode by mutableStateOf<EpisodeItem?>(null)
        private set
    var switchingBundle by mutableStateOf<SourceDiscoveryBundle?>(null)
        private set
    var switchingError by mutableStateOf<String?>(null)
        private set
    var switchingShowSources by mutableStateOf(false)
        private set
    private var switchingPreferredSource by mutableStateOf<StreamSource?>(null)
    private var switchingCommitted by mutableStateOf(false)

    private val route by navigation.routeState
    private val selectedMedia by navigation.selectedMediaState
    private var selectedEpisode by navigation.selectedEpisodeState
    private var initialPositionMs by navigation.initialPositionMsState
    private var playerSessionId by playerSessionIdState
    private var sourceBundle by sourceDiscovery.sourceBundleState
    private var selectedSource by sourceDiscovery.selectedSourceState
    private var sourceDiscoverySnapshot by sourceDiscovery.sourceDiscoverySnapshotState
    private var sourceDiscoveryError by sourceDiscovery.sourceDiscoveryErrorState
    private var sourceDiscoveryKey by sourceDiscovery.sourceDiscoveryKeyState
    private var sourceDiscoveryJob by sourceDiscovery.sourceDiscoveryJobState
    private var sourceDiscoveryGeneration by sourceDiscovery.sourceDiscoveryGenerationState
    private var sourceDiscoveryControl by sourceDiscovery.sourceDiscoveryControlState
    private var failedSourceKeys by sourceDiscovery.failedSourceKeysState

    fun startEpisodePrefetch(
        target: EpisodeItem,
        current: StreamSource,
        seedSubtitles: List<SubtitleTrack> = emptyList(),
    ) {
        val media = selectedMedia ?: return
        if (route != TvRoute.PLAYER || switchingEpisode != null) return
        if (episodePrefetch?.originSession == playerSessionId) return
        if (episodePrefetch?.claimed == true) {
            // A short episode can reach its prefetch window while its own
            // subtitle retries are still finishing. Keep those retries alive.
            playingEpisodePrefetch?.cancel()
            playingEpisodePrefetch = episodePrefetch
            episodePrefetch = null
        } else {
            episodePrefetch?.cancel()
        }
        val pending = TvEpisodePrefetch(
            mediaKey = "${media.type}:${media.id}",
            originSession = playerSessionId,
            target = target,
            preferredSource = current,
            seedSubtitles = seedSubtitles,
        )
        episodePrefetch = pending
        RuntimeDiagnostics.recordPlayerEvent("TV", "NEXT_PREFETCH_START",
            "episode=S${target.season}E${target.episode} provider=${current.providerName}")
        pending.job = sourceDiscoveryScope.launch {
            try {
                runtime.discover(
                    item = media, episode = target, forceRefresh = true,
                    sourceProviderName = current.providerName,
                    discoverSubtitles = seedSubtitles.isEmpty(),
                    discoveryControl = pending.control,
                    onUpdate = { snapshot ->
                        if (episodePrefetch === pending || playingEpisodePrefetch === pending) {
                            pending.subtitlesResolved = snapshot.subtitlesResolved
                            val previous = pending.bundle
                            pending.bundle = snapshot.bundle.copy(subtitles =
                                (pending.seedSubtitles + previous?.subtitles.orEmpty() + snapshot.bundle.subtitles)
                                    .distinctBy { it.url })
                            if (pending.matchedSource == null) {
                                pending.matchedSource = com.vueo.shared.core.player.NextEpisodeSourcePolicy.matchingServer(
                                    snapshot.bundle.sources, current,
                                    runtime.settingsStore.preferredQuality().rankKey, media.originalLanguage,
                                )
                                if (pending.matchedSource != null) {
                                    pending.matchedAtMs = android.os.SystemClock.elapsedRealtime()
                                    pending.control.stopSources()
                                    pending.sourcesReady.complete(Unit)
                                    RuntimeDiagnostics.recordPlayerEvent("TV", "NEXT_PREFETCH_READY",
                                        "episode=S${target.season}E${target.episode} server=${com.vueo.shared.core.player.PlayerSourceDisplay.title(requireNotNull(pending.matchedSource))}")
                                }
                            }
                            // Standby retains only the exact server; other returned servers
                            // do not become background fallback candidates.
                            pending.bundle = pending.bundle?.copy(sources = listOfNotNull(pending.matchedSource))
                            if (!snapshot.searching) pending.sourcesReady.complete(Unit)
                            pending.onSubtitles?.invoke()
                        }
                    },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                pending.failed = true
            } finally {
                pending.sourcesReady.complete(Unit)
            }
        }
    }

    suspend fun validateEpisodePrefetch(
        target: EpisodeItem,
        current: StreamSource,
        checkpointSeconds: Int,
    ) {
        repeat(2) {
            val pending = episodePrefetch
            if (pending == null) {
                startEpisodePrefetch(target, current)
                return
            }

            var restart = false
            var restartSubtitles = emptyList<SubtitleTrack>()
            var handled = false

            pending.validationMutex.withLock {
                if (episodePrefetch !== pending || pending.claimed) {
                    return@withLock
                }
                if (
                    pending.target.id != target.id ||
                    !com.vueo.shared.core.player.NextEpisodeSourcePolicy.sameServer(
                        pending.preferredSource,
                        current,
                    )
                ) {
                    return@withLock
                }

                handled = true
                val matched = pending.matchedSource
                if (matched == null) {
                    if (pending.job?.isActive != true) {
                        restart = true
                        restartSubtitles = pending.bundle?.subtitles.orEmpty()
                    }
                    RuntimeDiagnostics.recordPlayerEvent(
                        "TV",
                        "NEXT_PREFETCH_VALIDATE",
                        "checkpoint=${checkpointSeconds}s state=${if (restart) "missing" else "pending"}",
                    )
                    return@withLock
                }

                val result = NextEpisodePrefetchValidator.validate(matched)
                RuntimeDiagnostics.recordPlayerEvent(
                    "TV",
                    "NEXT_PREFETCH_VALIDATE",
                    "checkpoint=${checkpointSeconds}s result=${result.name.lowercase()} " +
                        "server=${com.vueo.shared.core.player.PlayerSourceDisplay.title(matched)}",
                )
                if (result != PrefetchedSourceValidation.VALID) {
                    restart = true
                    restartSubtitles = pending.bundle?.subtitles.orEmpty()
                }
            }

            if (!handled) return@repeat
            if (!restart) return
            if (episodePrefetch === pending) {
                pending.cancel()
                episodePrefetch = null
                RuntimeDiagnostics.recordPlayerEvent(
                    "TV",
                    "NEXT_PREFETCH_REFRESH",
                    "checkpoint=${checkpointSeconds}s provider=${current.providerName}",
                )
                startEpisodePrefetch(
                    target = target,
                    current = current,
                    seedSubtitles = restartSubtitles,
                )
            }
            return
        }
    }

    fun onActiveSourceChanged(current: StreamSource) {
        episodePrefetch?.takeIf {
            !it.claimed && !com.vueo.shared.core.player.NextEpisodeSourcePolicy.sameServer(it.preferredSource, current)
        }?.let { cancelEpisodePrefetch() }
    }

    fun cancelEpisodePrefetch() {
        playingEpisodePrefetch?.cancel()
        playingEpisodePrefetch = null
        episodePrefetch?.cancel()
        episodePrefetch = null
    }

    fun cancelEpisodeSwitch() {
        cancelEpisodePrefetch()
        sourceDiscovery.stopSourceDiscovery(markStopped = true)
        switchingEpisode = null
        switchingPreferredSource = null
        switchingBundle = null
        switchingError = null
        switchingShowSources = false
        switchingCommitted = false
    }

    private fun commitEpisodeSwitch(target: EpisodeItem, nextBundle: SourceDiscoveryBundle, candidate: StreamSource) {
        if (route != TvRoute.PLAYER || switchingEpisode?.id != target.id) return
        switchingCommitted = true
        switchingError = null
        switchingShowSources = false
        selectedEpisode = target
        initialPositionMs = 0L
        sourceBundle = nextBundle
        sourceDiscoveryControl?.stopPlugins()
        selectedSource = candidate
        playerSessionId += 1
    }

    fun startEpisodeSwitch(target: EpisodeItem, force: Boolean = false, preferredSource: StreamSource? = selectedSource) {
        val media = selectedMedia ?: return
        if (route != TvRoute.PLAYER) return
        if (!force && switchingEpisode != null) return
        val prefetched = episodePrefetch?.takeIf {
            !force && it.reusable("${media.type}:${media.id}", playerSessionId, target,
                preferredSource, android.os.SystemClock.elapsedRealtime())
        }
        playingEpisodePrefetch?.cancel()
        playingEpisodePrefetch = null
        if (prefetched == null) cancelEpisodePrefetch()
        else prefetched.claimed = true
        sourceDiscoveryGeneration += 1
        val generation = sourceDiscoveryGeneration
        sourceDiscoveryJob?.cancel()
        val discoveryControl = SourceDiscoveryControl()
        sourceDiscoveryControl = prefetched?.control ?: discoveryControl
        switchingEpisode = target
        switchingPreferredSource = preferredSource
        switchingBundle = null
        switchingError = null
        switchingShowSources = false
        switchingCommitted = false
        val targetKey = sourceDiscovery.sourceSessionKey(media, target)
        sourceDiscoveryKey = targetKey
        sourceDiscoverySnapshot = null
        sourceDiscoveryError = null
        var committed = false
        val preferredQuality = runtime.settingsStore.preferredQuality().rankKey
        var lastSubtitleCount = -1
        var waitLogged = false

        fun publishCommittedSubtitles(nextBundle: SourceDiscoveryBundle) {
            if (
                sourceDiscoveryGeneration != generation ||
                route != TvRoute.PLAYER ||
                selectedEpisode?.id != target.id ||
                sourceBundle?.videoId != nextBundle.videoId
            ) return
            val previous = sourceBundle ?: return
            val mergedSubtitles = (previous.subtitles + nextBundle.subtitles).distinctBy { it.url }
            if (mergedSubtitles != previous.subtitles) {
                sourceBundle = previous.copy(subtitles = mergedSubtitles)
                RuntimeDiagnostics.recordPlayerEvent(
                    "TV",
                    "NEXT_SUBTITLES_HANDOFF",
                    "episode=S${target.season}E${target.episode} tracks=${mergedSubtitles.size}",
                )
            }
        }

        RuntimeDiagnostics.recordPlayerEvent("TV", "NEXT_START",
            "episode=S${target.season}E${target.episode} provider=${preferredSource?.providerName.orEmpty()} server=${preferredSource?.let(com.vueo.shared.core.player.PlayerSourceDisplay::title).orEmpty()}")

        fun accept(nextBundle: SourceDiscoveryBundle, completed: Boolean) {
            if (sourceDiscoveryGeneration != generation || route != TvRoute.PLAYER) return
            switchingBundle = nextBundle
            if (nextBundle.subtitles.size != lastSubtitleCount) {
                lastSubtitleCount = nextBundle.subtitles.size
                RuntimeDiagnostics.recordPlayerEvent("TV", "NEXT_SUBTITLES_RECEIVED",
                    "episode=S${target.season}E${target.episode} tracks=$lastSubtitleCount committed=$committed")
            }
            if (committed || (switchingCommitted && selectedEpisode?.id == target.id)) {
                // Late subtitle results belong to the committed episode even after the
                // source was selected and the new Player composable already started.
                publishCommittedSubtitles(nextBundle)
                return
            }
            val preferredProviderDone = preferredSource == null ||
                sourceDiscoverySnapshot?.completedSourceProviders.orEmpty().any {
                    it.trim().equals(preferredSource.providerName.trim(), true)
                } || sourceDiscoverySnapshot?.let { snapshot ->
                    snapshot.plannedSourceProviders.none {
                        it.trim().equals(preferredSource?.providerName?.trim(), true)
                    }
                } == true
            val candidate = com.vueo.shared.core.player.NextEpisodeSourcePolicy.select(
                sources = nextBundle.sources, current = preferredSource,
                preferredProviderDone = preferredProviderDone, completed = completed,
                preferredQuality = preferredQuality, originalLanguage = media.originalLanguage,
            )
            if (candidate == null && !preferredProviderDone && !waitLogged && nextBundle.sources.isNotEmpty()) {
                waitLogged = true
                RuntimeDiagnostics.recordPlayerEvent("TV", "NEXT_WAIT_CURRENT_PROVIDER",
                    "episode=S${target.season}E${target.episode} fallbackSources=${nextBundle.sources.size}")
            }
            if (candidate != null) {
                RuntimeDiagnostics.recordPlayerEvent("TV", "NEXT_SOURCE_SELECTED",
                    "episode=S${target.season}E${target.episode} provider=${candidate.providerName} server=${com.vueo.shared.core.player.PlayerSourceDisplay.title(candidate)} preferredProviderDone=$preferredProviderDone")
                committed = true
                failedSourceKeys = failedSourceKeys - targetKey
                commitEpisodeSwitch(target, nextBundle, candidate)
            } else if (completed) {
                failedSourceKeys = failedSourceKeys + targetKey
                switchingError = "No playable source found for this episode."
            }
        }

        fun withPrefetchedSubtitles(next: SourceDiscoveryBundle): SourceDiscoveryBundle = next.copy(
            subtitles = (prefetched?.bundle?.subtitles.orEmpty() + next.subtitles).distinctBy { it.url },
        )
        prefetched?.onSubtitles = {
            if (sourceDiscoveryGeneration == generation && route == TvRoute.PLAYER) {
                switchingBundle = switchingBundle?.let(::withPrefetchedSubtitles)
                sourceDiscoverySnapshot = sourceDiscoverySnapshot?.let {
                    it.copy(bundle = withPrefetchedSubtitles(it.bundle),
                        subtitlesResolved = prefetched?.subtitlesResolved == true)
                }
                prefetched?.bundle?.let(::publishCommittedSubtitles)
            }
        }
        sourceDiscoveryJob = sourceDiscoveryScope.launch {
            try {
                if (prefetched != null) {
                    // Await the existing filtered scan, never start a duplicate.
                    prefetched.sourcesReady.await()
                    if (sourceDiscoveryGeneration != generation || route != TvRoute.PLAYER) return@launch
                    val standby = prefetched.bundle
                    val matched = prefetched.matchedSource
                    if (!prefetched.failed && standby != null && matched != null) {
                        sourceDiscoveryControl = prefetched.control
                        sourceDiscoverySnapshot = SourceDiscoverySnapshot(
                            bundle = standby, rawCount = standby.sources.size, notice = null,
                            searching = false, progress = "Next episode ready", firstResultMs = null,
                            providerOrder = listOf(matched.providerName), fromCache = false,
                            subtitlesResolved = prefetched.subtitlesResolved, sourcesStopped = true, pluginsStopped = true,
                            completedSourceProviders = listOf(matched.providerName),
                            plannedSourceProviders = listOf(matched.providerName),
                        )
                        accept(standby, completed = true)
                        prefetched.job?.join()
                        prefetched.bundle?.let(::publishCommittedSubtitles)
                        return@launch
                    }
                    RuntimeDiagnostics.recordPlayerEvent("TV", "NEXT_PREFETCH_FALLBACK",
                        "episode=S${target.season}E${target.episode} matchingServer=false")
                }
                sourceDiscoveryControl = discoveryControl
                val result = runtime.discover(
                    item = media,
                    episode = target,
                    forceRefresh = force || targetKey in failedSourceKeys,
                    discoveryControl = discoveryControl,
                    // The prefetch subtitle worker remains the owner during fallback.
                    discoverSubtitles = prefetched == null || prefetched.failed,
                    onUpdate = { snapshot ->
                        if (sourceDiscoveryGeneration == generation && route == TvRoute.PLAYER) {
                            val merged = snapshot.copy(bundle = withPrefetchedSubtitles(snapshot.bundle))
                            sourceDiscoverySnapshot = merged
                            accept(merged.bundle, completed = !merged.searching)
                        }
                    },
                )
                accept(withPrefetchedSubtitles(result), completed = true)
                prefetched?.job?.join()
                RuntimeDiagnostics.recordPlayerEvent("TV", "NEXT_DISCOVERY_FINISHED",
                    "episode=S${target.season}E${target.episode} sources=${result.sources.size} subtitleTracks=${result.subtitles.size}")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (sourceDiscoveryGeneration == generation && route == TvRoute.PLAYER && !committed) {
                    failedSourceKeys = failedSourceKeys + targetKey
                    switchingError = error.message ?: "Episode source discovery failed."
                }
            } finally {
                if (sourceDiscoveryGeneration == generation) sourceDiscoveryJob = null
            }
        }
    }

    fun onEpisodeFrameReady(playbackSession: Int, videoId: String) {
        if (playerSessionId == playbackSession && switchingCommitted && switchingEpisode?.id == videoId) {
            switchingEpisode = null
            switchingError = null
            switchingShowSources = false
        }
    }

    fun onEpisodePlaybackFailed(playbackSession: Int, videoId: String, message: String) {
        if (playerSessionId == playbackSession && switchingCommitted && switchingEpisode?.id == videoId) {
            switchingError = message
        }
    }

    fun retryEpisodeSwitch(target: EpisodeItem) {
        startEpisodeSwitch(target, force = true, preferredSource = switchingPreferredSource)
    }

    fun showEpisodeSources() {
        switchingShowSources = true
    }

    fun selectEpisodeSource(target: EpisodeItem, candidate: StreamSource) {
        switchingBundle?.let { commitEpisodeSwitch(target, it, candidate) }
    }
}
