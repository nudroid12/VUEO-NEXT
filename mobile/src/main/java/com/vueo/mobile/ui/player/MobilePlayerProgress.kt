package com.vueo.mobile.ui

import com.vueo.shared.core.media.EpisodeItem
import com.vueo.shared.core.media.MediaItem
import com.vueo.shared.core.storage.LibraryPlaybackEntry
import com.vueo.shared.core.storage.LibraryStore
import com.vueo.shared.core.storage.PlaybackStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// Player persistence is serialized off the UI thread so progress/history JSON
// work cannot stall player navigation or race older snapshots over newer ones.
private val mobilePlayerPersistenceScope =
    CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val mobilePlayerPersistenceMutex = Mutex()

internal fun enqueueMobilePlayerPersistence(
    block: () -> Unit,
    afterPersist: (() -> Unit)? = null,
) {
    mobilePlayerPersistenceScope.launch {
        mobilePlayerPersistenceMutex.withLock {
            block()
        }
        afterPersist?.let { callback ->
            withContext(Dispatchers.Main.immediate) {
                callback()
            }
        }
    }
}

internal fun enqueueMobilePlaybackProgress(
    playbackStore: PlaybackStore,
    libraryStore: LibraryStore,
    mediaKey: String,
    media: MediaItem,
    videoId: String,
    episode: EpisodeItem?,
    positionMs: Long,
    durationMs: Long,
    clearPlaybackPosition: Boolean,
    afterPersist: (() -> Unit)?,
) {
    // Capture on the caller thread before dispatch. This immediately publishes
    // the newest cursor for a rapid Back -> reopen, while persistence remains
    // off Main. Completion naturally normalizes resumePositionMs to 0.
    val playbackSnapshot =
        if (clearPlaybackPosition) {
            playbackStore.capturePosition(
                mediaKey = mediaKey,
                positionMs = durationMs.coerceAtLeast(positionMs),
                durationMs = durationMs,
            )
        } else {
            playbackStore.capturePosition(
                mediaKey = mediaKey,
                positionMs = positionMs,
                durationMs = durationMs,
            )
        }

    enqueueMobilePlayerPersistence(
        block = {
            playbackStore.persistSnapshot(playbackSnapshot)
            libraryStore.recordPlayback(
                media = media,
                videoId = videoId,
                episodeTitle = episode?.title,
                season = episode?.season,
                episode = episode?.episode,
                positionMs = positionMs,
                durationMs = durationMs,
                lastWatchedEpochMs = playbackSnapshot.updatedAtEpochMs,
            )
        },
        afterPersist = afterPersist,
    )
}

internal suspend fun loadMobilePlayerEpisodeHistory(
    libraryStore: LibraryStore,
    media: MediaItem,
): List<LibraryPlaybackEntry> = withContext(Dispatchers.IO) {
    mobilePlayerPersistenceMutex.withLock {
        libraryStore.history()
            .filter { entry ->
                entry.media.type == media.type &&
                    entry.media.id == media.id
            }
    }
}
