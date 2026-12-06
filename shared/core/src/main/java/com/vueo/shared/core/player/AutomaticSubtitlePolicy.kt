package com.vueo.shared.core.player

import com.vueo.shared.core.language.LanguagePolicy
import com.vueo.shared.core.media.SubtitleTrack
import com.vueo.shared.core.smartsubs.SmartSubsPlaybackBridge

/** Metadata-only decision. Never touches a subtitle endpoint. */
object AutomaticSubtitlePolicy {
    private val aiMarker = Regex("(?:^|[^a-z0-9])ai(?:$|[^a-z0-9])", RegexOption.IGNORE_CASE)

    fun isAi(name: String?, id: String?): Boolean =
        aiMarker.containsMatchIn(name.orEmpty()) || aiMarker.containsMatchIn(id.orEmpty())

    fun isAi(track: SubtitleTrack): Boolean =
        track.providerId == SmartSubsPlaybackBridge.PROVIDER_ID || isAi(track.name, track.id)

    fun preferredCodes(primary: String?, secondary: String?): Set<String> =
        listOf(primary, secondary).mapNotNull { LanguagePolicy.canonicalCode(it)?.takeUnless { code -> code == "und" } }.toSet()

    fun allowsLanguage(language: String?, restrictedCodes: Set<String>): Boolean =
        restrictedCodes.isEmpty() || LanguagePolicy.canonicalCode(language) in restrictedCodes

    fun <T> choose(tracks: List<T>, languages: List<String?>, languageOf: (T) -> String?, eligible: (T) -> Boolean): T? {
        val candidates = tracks.filter(eligible)
        languages.mapNotNull { LanguagePolicy.canonicalCode(it)?.takeUnless { code -> code == "und" } }.distinct().forEach { language ->
            candidates.firstOrNull { LanguagePolicy.canonicalCode(languageOf(it)) == language }?.let { return it }
        }
        return null
    }
}
