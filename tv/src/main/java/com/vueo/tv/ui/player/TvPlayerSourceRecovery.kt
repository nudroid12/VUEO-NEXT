package com.vueo.tv.player

import com.vueo.shared.core.media.StreamSource
import com.vueo.shared.core.source.SourceRecoverySession
import com.vueo.shared.core.source.SourceCandidate
import com.vueo.shared.core.source.SourceSelector

internal fun selectTvRecoverySource(
    sourceRecoverySession: SourceRecoverySession,
    activeSource: StreamSource,
    latestSources: List<StreamSource>,
    originalLanguage: String?,
    automaticRecoveryEnabled: Boolean,
): StreamSource? {
    val alternateCandidate = if (automaticRecoveryEnabled) {
        val rankedCandidates = latestSources.map { it.toSourceCandidateForPlayer() }
        val activeKey = SourceSelector.identityKey(activeSource.toSourceCandidateForPlayer())
        val nextIndex = rankedCandidates.indexOfFirst { SourceSelector.identityKey(it) == activeKey } + 1
        sourceRecoverySession.next(
            rankedSources = rankedCandidates.drop(nextIndex) + rankedCandidates.take(nextIndex),
            originalLanguage = originalLanguage,
        )
    } else {
        null
    }
    val alternateKey = alternateCandidate?.let(SourceSelector::identityKey)
    return alternateKey?.let { key ->
        latestSources.firstOrNull {
            SourceSelector.identityKey(it.toSourceCandidateForPlayer()) == key
        }
    }
}

internal fun StreamSource.toSourceCandidateForPlayer(): SourceCandidate =
    SourceCandidate(
        id = buildString {
            append(providerId)
            append(':')
            append(url ?: infoHash ?: name)
            fileIndex?.let {
                append(':')
                append(it)
            }
        },
        name = name,
        url = url,
        infoHash = infoHash,
        fileIndex = fileIndex,
        quality = quality,
        codec = codec,
        hdr = hdr,
        audio = audio,
        language = language,
        sizeBytes = sizeBytes,
        headers = headers,
        rankBoost = rankBoost,
        providerId = providerId,
        providerName = providerName,
        serverName = serverName,
        mimeType = mimeType,
    )
