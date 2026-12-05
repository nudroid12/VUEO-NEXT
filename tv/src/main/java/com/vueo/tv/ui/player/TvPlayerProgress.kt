package com.vueo.tv.player

import com.vueo.shared.core.media.EpisodeItem
import com.vueo.shared.core.media.MediaItem
import com.vueo.tv.core.TvRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// Persistence launched from this scope survives the Player composable leaving the tree.
// That lets Back/navigation happen immediately instead of waiting for JSON history writes.
private val tvPlayerPersistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val tvPlayerPersistenceMutex = Mutex()

internal fun enqueueTvPlayerPersistence(
    block: () -> Unit,
    afterPersist: (() -> Unit)? = null,
    onFinished: (() -> Unit)? = null,
) {
    tvPlayerPersistenceScope.launch {
        try {
            tvPlayerPersistenceMutex.withLock { block() }
            afterPersist?.let { callback ->
                withContext(Dispatchers.Main.immediate) { callback() }
            }
        } finally {
            onFinished?.let { callback ->
                withContext(Dispatchers.Main.immediate) { callback() }
            }
        }
    }
}

internal fun saveTvPlaybackProgress(
    runtime: TvRuntime,
    mediaKey: String,
    media: MediaItem,
    videoId: String,
    episode: EpisodeItem?,
    position: Long,
    duration: Long,
    backgroundLibrary: Boolean,
    notifyPersisted: () -> Unit,
    onFinished: (() -> Unit)?,
) {
    // Capture before dispatch so Back -> reopen can resolve the newest cursor
    // immediately. The event stamp also makes older IO harmless if it finishes
    // after a newer rewind or episode interaction.
    val playbackSnapshot = runtime.playbackStore.capturePosition(
        mediaKey = mediaKey,
        positionMs = position,
        durationMs = duration,
    )
    val persistProgress = {
        runtime.playbackStore.persistSnapshot(playbackSnapshot)
        runtime.libraryStore.recordPlayback(
            media = media,
            videoId = videoId,
            episodeTitle = episode?.title,
            season = episode?.season,
            episode = episode?.episode,
            positionMs = position,
            durationMs = duration,
            lastWatchedEpochMs = playbackSnapshot.updatedAtEpochMs,
        )
    }
    if (backgroundLibrary) {
        enqueueTvPlayerPersistence(
            block = persistProgress,
            afterPersist = notifyPersisted,
            onFinished = onFinished,
        )
    } else {
        persistProgress()
        notifyPersisted()
    }
}
