package com.vueo.shared.core.storage

import android.content.Context

enum class RecommendationEngine(val label: String) {
    TRAKT("Trakt"),
    TMDB("TMDB"),
}

enum class PlayerOrientation(
    val label: String,
) {
    AUTO("Auto"),
    LANDSCAPE("Landscape"),
    PORTRAIT("Portrait"),
    FOLLOW_DEVICE("Follow device"),
}

enum class PreferredQuality(
    val label: String,
    val rankKey: String?,
) {
    AUTO(
        label = "Auto",
        rankKey = null,
    ),
    FOUR_K(
        label = "4K",
        rankKey = "4K",
    ),
    FULL_HD(
        label = "1080p",
        rankKey = "1080p",
    ),
    HD(
        label = "720p",
        rankKey = "720p",
    ),
}

enum class PlayerContentAdvisory(
    val label: String,
    val showWarnings: Boolean,
    val showAgeRating: Boolean,
) {
    BOTH("Both", true, true),
    WARNINGS_ONLY("Warnings only", true, false),
    AGE_RATING_ONLY("Age rating only", false, true),
    OFF("Off", false, false),
}

enum class PlayerVideoFit(
    val label: String,
) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom"),
}

enum class SubtitleLanguage(
    val label: String,
    val languageCode: String?,
) {
    AUTO("Auto", null),
    ENGLISH("English", "en"),
    MALAY("Malay", "ms"),
    INDONESIAN("Indonesian", "id"),
    CHINESE("Chinese", "zh"),
    TAMIL("Tamil", "ta"),
    HINDI("Hindi", "hi"),
    ARABIC("Arabic", "ar"),
    JAPANESE("Japanese", "ja"),
    KOREAN("Korean", "ko"),
}

enum class SubtitleSize(
    val label: String,
) {
    SMALL("Small"),
    MEDIUM("Medium"),
    LARGE("Large"),
}

enum class SubtitleVisibility(
    val label: String,
) {
    PREFERRED_ONLY("Preferred language only"),
    SHOW_ALL("Show all languages"),
}


enum class AppTheme(
    val label: String,
) {
    CHARCOAL("Charcoal"),
    MIDNIGHT("Midnight"),
    DEEP_TEAL("Deep Teal"),
}

enum class AppAccent(
    val label: String,
    val argb: Long,
) {
    WHITE(
        label = "White",
        argb = 0xFFF2F3F5,
    ),
    LIME(
        label = "Lime Green",
        argb = 0xFF8CE66A,
    ),
    OCEAN(
        label = "Ocean",
        argb = 0xFF63A6FF,
    ),
    VIOLET(
        label = "Violet",
        argb = 0xFFA78BFA,
    ),
    AMBER(
        label = "Amber",
        argb = 0xFFFFC857,
    ),
    CORAL(
        label = "Coral",
        argb = 0xFFFF7A7A,
    ),
}

class SettingsStore(
    context: Context,
    prefsName: String = PREFS_NAME,
    profileStore: ProfileStore? = null,
) {
    private val appContext =
        context.applicationContext

    private val prefs =
        appContext
            .getSharedPreferences(
                prefsName,
                Context.MODE_PRIVATE,
            )

    private val profileStore =
        profileStore ?: ProfileStore(appContext)

    init {
        // Remove credentials/preferences from the retired AI integration.
        if (prefs.contains("gemini_api_key") || prefs.contains("gemini_ai_insights")) {
            prefs.edit()
                .remove("gemini_api_key")
                .remove("gemini_ai_insights")
                .apply()
        }
    }

    private fun profileKey(
        key: String,
    ): String =
        ProfileStore.scopedPreferenceKey(
            profileStore.activeProfileId(),
            key,
        )

    fun resumePlaybackEnabled(): Boolean =
        prefs.getBoolean(
            profileKey(KEY_RESUME_PLAYBACK),
            true,
        )

    fun setResumePlaybackEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                profileKey(KEY_RESUME_PLAYBACK),
                enabled,
            )
            .apply()
    }

    fun preferredQuality(): PreferredQuality =
        enumValue(
            key = profileKey(KEY_PREFERRED_QUALITY),
            default = PreferredQuality.AUTO,
        )

    fun playerOrientation(): PlayerOrientation =
        enumValue(
            key = profileKey(KEY_PLAYER_ORIENTATION),
            default = PlayerOrientation.AUTO,
        )

    fun playerPlaybackSpeed(): Float =
        prefs.getFloat(
            profileKey(KEY_PLAYER_PLAYBACK_SPEED),
            1f,
        ).coerceIn(0.5f, 2f)

    fun setPlayerPlaybackSpeed(
        speed: Float,
    ) {
        prefs.edit()
            .putFloat(
                profileKey(KEY_PLAYER_PLAYBACK_SPEED),
                speed.coerceIn(0.5f, 2f),
            )
            .apply()
    }

    fun playerVideoFit(): PlayerVideoFit =
        enumValue(
            key = profileKey(KEY_PLAYER_VIDEO_FIT),
            default = PlayerVideoFit.FIT,
        )

    fun setPlayerVideoFit(
        value: PlayerVideoFit,
    ) {
        prefs.edit()
            .putString(
                profileKey(KEY_PLAYER_VIDEO_FIT),
                value.name,
            )
            .apply()
    }

    fun setPlayerOrientation(
        value: PlayerOrientation,
    ) {
        prefs.edit()
            .putString(
                profileKey(KEY_PLAYER_ORIENTATION),
                value.name,
            )
            .apply()
    }

    fun autoSourceRecoveryEnabled(): Boolean =
        prefs.getBoolean(
            profileKey(KEY_AUTO_SOURCE_RECOVERY),
            true,
        )

    fun setAutoSourceRecoveryEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                profileKey(KEY_AUTO_SOURCE_RECOVERY),
                enabled,
            )
            .apply()
    }

    fun autoPlayNextEpisodeEnabled(): Boolean =
        prefs.getBoolean(
            profileKey(KEY_AUTO_PLAY_NEXT_EPISODE),
            true,
        )

    fun setAutoPlayNextEpisodeEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                profileKey(KEY_AUTO_PLAY_NEXT_EPISODE),
                enabled,
            )
            .apply()
    }

    fun manualSkipEnabled(): Boolean =
        prefs.getBoolean(profileKey(KEY_MANUAL_SKIP), false)

    fun setManualSkipEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(profileKey(KEY_MANUAL_SKIP), enabled).apply()
    }

    fun skipSegmentsEnabled(): Boolean =
        prefs.getBoolean(
            profileKey(KEY_SKIP_SEGMENTS),
            true,
        )

    fun setSkipSegmentsEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                profileKey(KEY_SKIP_SEGMENTS),
                enabled,
            )
            .apply()
    }

    fun setPreferredQuality(
        value: PreferredQuality,
    ) {
        prefs.edit()
            .putString(
                profileKey(KEY_PREFERRED_QUALITY),
                value.name,
            )
            .apply()
    }

    fun showSourceTechnicalDetails(): Boolean =
        prefs.getBoolean(
            KEY_SOURCE_TECHNICAL_DETAILS,
            true,
        )

    fun setShowSourceTechnicalDetails(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_SOURCE_TECHNICAL_DETAILS,
                enabled,
            )
            .apply()
    }

    fun preferredSubtitleLanguage(): SubtitleLanguage =
        enumValue(
            key = profileKey(KEY_SUBTITLE_LANGUAGE),
            default = SubtitleLanguage.ENGLISH,
        )

    fun setPreferredSubtitleLanguage(
        value: SubtitleLanguage,
    ) {
        prefs.edit()
            .putString(
                profileKey(KEY_SUBTITLE_LANGUAGE),
                value.name,
            )
            .apply()
    }

    fun secondarySubtitleLanguage(): SubtitleLanguage =
        enumValue(
            key = profileKey(KEY_SECONDARY_SUBTITLE_LANGUAGE),
            default = SubtitleLanguage.AUTO,
        )

    fun setSecondarySubtitleLanguage(
        value: SubtitleLanguage,
    ) {
        prefs.edit()
            .putString(
                profileKey(KEY_SECONDARY_SUBTITLE_LANGUAGE),
                value.name,
            )
            .apply()
    }

    fun subtitleVisibility(): SubtitleVisibility =
        enumValue(
            key = profileKey(KEY_SUBTITLE_VISIBILITY),
            default = SubtitleVisibility.SHOW_ALL,
        )

    fun setSubtitleVisibility(
        value: SubtitleVisibility,
    ) {
        prefs.edit()
            .putString(
                profileKey(KEY_SUBTITLE_VISIBILITY),
                value.name,
            )
            .apply()
    }

    fun subtitlesOnByDefault(): Boolean =
        prefs.getBoolean(
            profileKey(KEY_SUBTITLES_ON_BY_DEFAULT),
            true,
        )

    fun setSubtitlesOnByDefault(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                profileKey(KEY_SUBTITLES_ON_BY_DEFAULT),
                enabled,
            )
            .apply()
    }

    fun autoSelectPreferredSubtitle(): Boolean =
        prefs.getBoolean(
            profileKey(KEY_AUTO_SELECT_SUBTITLE),
            true,
        )

    fun setAutoSelectPreferredSubtitle(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                profileKey(KEY_AUTO_SELECT_SUBTITLE),
                enabled,
            )
            .apply()
    }

    fun embeddedSubtitlePriority(): Boolean =
        prefs.getBoolean(
            profileKey(KEY_EMBEDDED_SUBTITLE_PRIORITY),
            true,
        )

    fun setEmbeddedSubtitlePriority(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                profileKey(KEY_EMBEDDED_SUBTITLE_PRIORITY),
                enabled,
            )
            .apply()
    }

    fun subtitleSize(): SubtitleSize =
        enumValue(
            key = profileKey(KEY_SUBTITLE_SIZE),
            default = SubtitleSize.MEDIUM,
        )

    fun setSubtitleSize(
        value: SubtitleSize,
    ) {
        val fontSizeSp = when (value) {
            SubtitleSize.SMALL -> 16
            SubtitleSize.MEDIUM -> 20
            SubtitleSize.LARGE -> 24
        }
        prefs.edit()
            .putString(
                profileKey(KEY_SUBTITLE_SIZE),
                value.name,
            )
            .putInt(
                profileKey(KEY_SUBTITLE_FONT_SIZE_SP),
                fontSizeSp,
            )
            .apply()
    }

    fun subtitleFontSizeSp(): Int {
        val key = profileKey(KEY_SUBTITLE_FONT_SIZE_SP)
        if (prefs.contains(key)) {
            return prefs.getInt(key, 26).coerceIn(12, 40)
        }

        if (!prefs.contains(profileKey(KEY_SUBTITLE_SIZE))) return 26
        return when (subtitleSize()) {
            SubtitleSize.SMALL -> 16
            SubtitleSize.MEDIUM -> 20
            SubtitleSize.LARGE -> 24
        }
    }

    fun setSubtitleFontSizeSp(value: Int) {
        prefs.edit()
            .putInt(
                profileKey(KEY_SUBTITLE_FONT_SIZE_SP),
                value.coerceIn(12, 40),
            )
            .apply()
    }

    fun subtitleCommentaryFontSizeSp(): Int {
        val key = profileKey(KEY_SUBTITLE_COMMENTARY_FONT_SIZE_SP)
        return if (prefs.contains(key)) {
            prefs.getInt(key, subtitleFontSizeSp()).coerceIn(12, 40)
        } else {
            subtitleFontSizeSp()
        }
    }

    fun setSubtitleCommentaryFontSizeSp(value: Int) {
        prefs.edit()
            .putInt(
                profileKey(KEY_SUBTITLE_COMMENTARY_FONT_SIZE_SP),
                value.coerceIn(12, 40),
            )
            .apply()
    }

    /**
     * One-time migration for the TV player subtitle presentation refresh.
     * Called by TV; missing values use the shared defaults without replacing saved choices.
     */
    fun migrateTvSubtitlePresentationDefaults() {
        val markerKey = profileKey(KEY_TV_SUBTITLE_PRESENTATION_V2)
        if (prefs.getBoolean(markerKey, false)) return

        val fontSizeKey = profileKey(KEY_SUBTITLE_FONT_SIZE_SP)
        val bottomPaddingKey = profileKey(KEY_SUBTITLE_BOTTOM_PADDING_PERCENT)
        prefs.edit().apply {
            // Initialize missing settings only; preserve existing profile choices.
            if (!prefs.contains(fontSizeKey) && !prefs.contains(profileKey(KEY_SUBTITLE_SIZE))) {
                putInt(fontSizeKey, 26)
            }
            // Shared baseline is 8% for new profiles.
            if (!prefs.contains(bottomPaddingKey)) {
                putInt(bottomPaddingKey, 8)
            }
            putBoolean(markerKey, true)
        }.apply()
    }

    fun subtitleCommentaryEnabled(): Boolean =
        prefs.getBoolean(profileKey(KEY_TV_SUBTITLE_COMMENTARY), true)

    fun setSubtitleCommentaryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(profileKey(KEY_TV_SUBTITLE_COMMENTARY), enabled).apply()
    }

    // Keep the TV-named accessors as compatibility aliases for older player code.
    fun tvSubtitleCommentaryEnabled(): Boolean = subtitleCommentaryEnabled()

    fun setTvSubtitleCommentaryEnabled(enabled: Boolean) {
        setSubtitleCommentaryEnabled(enabled)
    }

    fun subtitleFontFamily(): String = com.vueo.shared.core.player.SubtitleFonts.normalize(
        prefs.getString(profileKey("subtitle_font_family"), "default") ?: "default"
    )

    fun setSubtitleFontFamily(id: String) {
        prefs.edit().putString(profileKey("subtitle_font_family"),
            com.vueo.shared.core.player.SubtitleFonts.normalize(id)).apply()
    }

    fun subtitleBold(): Boolean =
        prefs.getBoolean(
            profileKey(KEY_SUBTITLE_BOLD),
            false,
        )

    fun setSubtitleBold(enabled: Boolean) {
        prefs.edit()
            .putBoolean(
                profileKey(KEY_SUBTITLE_BOLD),
                enabled,
            )
            .apply()
    }

    fun subtitleTextColor(): Int =
        prefs.getInt(
            profileKey(KEY_SUBTITLE_TEXT_COLOR),
            0xFFFFFFFF.toInt(),
        )

    fun setSubtitleTextColor(value: Int) {
        prefs.edit()
            .putInt(
                profileKey(KEY_SUBTITLE_TEXT_COLOR),
                value,
            )
            .apply()
    }

    fun subtitleOutlineEnabled(): Boolean =
        prefs.getBoolean(
            profileKey(KEY_SUBTITLE_OUTLINE_ENABLED),
            true,
        )

    fun setSubtitleOutlineEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(
                profileKey(KEY_SUBTITLE_OUTLINE_ENABLED),
                enabled,
            )
            .apply()
    }

    fun subtitleOutlineColor(): Int =
        prefs.getInt(
            profileKey(KEY_SUBTITLE_OUTLINE_COLOR),
            0xFF000000.toInt(),
        )

    fun setSubtitleOutlineColor(value: Int) {
        prefs.edit()
            .putInt(
                profileKey(KEY_SUBTITLE_OUTLINE_COLOR),
                value,
            )
            .apply()
    }

    fun subtitleBottomPaddingPercent(): Int =
        prefs.getInt(
            profileKey(KEY_SUBTITLE_BOTTOM_PADDING_PERCENT),
            8,
        ).coerceIn(5, 40)

    fun setSubtitleBottomPaddingPercent(value: Int) {
        prefs.edit()
            .putInt(
                profileKey(KEY_SUBTITLE_BOTTOM_PADDING_PERCENT),
                value.coerceIn(5, 40),
            )
            .apply()
    }


    fun hasContentWarningsPreference(): Boolean =
        prefs.contains(profileKey(KEY_CONTENT_WARNINGS))

    fun contentWarningsEnabled(): Boolean =
        prefs.getBoolean(
            profileKey(KEY_CONTENT_WARNINGS),
            true,
        )

    fun playerContentAdvisory(): PlayerContentAdvisory {
        val saved = prefs.getString(profileKey(KEY_PLAYER_CONTENT_ADVISORY), null)
        return PlayerContentAdvisory.entries.firstOrNull { it.name == saved }
            ?: if (contentWarningsEnabled()) PlayerContentAdvisory.BOTH else PlayerContentAdvisory.OFF
    }

    fun setPlayerContentAdvisory(mode: PlayerContentAdvisory) {
        prefs.edit()
            .putString(profileKey(KEY_PLAYER_CONTENT_ADVISORY), mode.name)
            .putBoolean(profileKey(KEY_CONTENT_WARNINGS), mode != PlayerContentAdvisory.OFF)
            .apply()
    }

    fun setContentWarningsEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .remove(profileKey(KEY_PLAYER_CONTENT_ADVISORY))
            .putBoolean(
                profileKey(KEY_CONTENT_WARNINGS),
                enabled,
            )
            .apply()
    }

    fun subtitleTextOpacityPercent(): Int =
        prefs.getInt(
            profileKey(KEY_SUBTITLE_TEXT_OPACITY_PERCENT),
            100,
        ).coerceIn(20, 100)

    fun setSubtitleTextOpacityPercent(value: Int) {
        prefs.edit()
            .putInt(
                profileKey(KEY_SUBTITLE_TEXT_OPACITY_PERCENT),
                value.coerceIn(20, 100),
            )
            .apply()
    }

    fun subtitleBackgroundEnabled(): Boolean =
        prefs.getBoolean(
            profileKey(KEY_SUBTITLE_BACKGROUND_ENABLED),
            false,
        )

    fun setSubtitleBackgroundEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(
                profileKey(KEY_SUBTITLE_BACKGROUND_ENABLED),
                enabled,
            )
            .apply()
    }

    fun subtitleBackgroundColor(): Int =
        prefs.getInt(
            profileKey(KEY_SUBTITLE_BACKGROUND_COLOR),
            0xFF000000.toInt(),
        )

    fun setSubtitleBackgroundColor(value: Int) {
        prefs.edit()
            .putInt(
                profileKey(KEY_SUBTITLE_BACKGROUND_COLOR),
                value or 0xFF000000.toInt(),
            )
            .apply()
    }

    fun subtitleBackgroundOpacityPercent(): Int =
        prefs.getInt(
            profileKey(KEY_SUBTITLE_BACKGROUND_OPACITY_PERCENT),
            60,
        ).coerceIn(10, 100)

    fun setSubtitleBackgroundOpacityPercent(value: Int) {
        prefs.edit()
            .putInt(
                profileKey(KEY_SUBTITLE_BACKGROUND_OPACITY_PERCENT),
                value.coerceIn(10, 100),
            )
            .apply()
    }

    fun subtitleDelayMs(contentId: String): Int =
        prefs.getInt(
            profileKey("$KEY_SUBTITLE_DELAY_MS|${contentId.trim()}"),
            0,
        ).coerceIn(-60_000, 60_000)

    fun setSubtitleDelayMs(
        contentId: String,
        delayMs: Int,
    ) {
        val normalized = contentId.trim()
        if (normalized.isBlank()) return
        prefs.edit()
            .putInt(
                profileKey("$KEY_SUBTITLE_DELAY_MS|$normalized"),
                delayMs.coerceIn(-60_000, 60_000),
            )
            .apply()
    }

    fun subtitleSelection(contentId: String): String? =
        contentId
            .trim()
            .takeIf { it.isNotBlank() }
            ?.let { normalizedId ->
                prefs.getString(
                    profileKey(
                        "$KEY_SUBTITLE_SELECTION|$normalizedId"
                    ),
                    null,
                )
            }

    fun setSubtitleSelection(
        contentId: String,
        selectionId: String,
    ) {
        val normalizedId =
            contentId.trim().takeIf { it.isNotBlank() }
                ?: return
        prefs.edit()
            .putString(
                profileKey(
                    "$KEY_SUBTITLE_SELECTION|$normalizedId"
                ),
                selectionId,
            )
            .apply()
    }

    fun audioSelection(contentId: String): String? =
        contentId
            .trim()
            .takeIf { it.isNotBlank() }
            ?.let { normalizedId ->
                prefs.getString(
                    profileKey(
                        "$KEY_AUDIO_SELECTION|$normalizedId"
                    ),
                    null,
                )
            }

    fun setAudioSelection(
        contentId: String,
        selectionId: String,
    ) {
        val normalizedId =
            contentId.trim().takeIf { it.isNotBlank() }
                ?: return
        prefs.edit()
            .putString(
                profileKey(
                    "$KEY_AUDIO_SELECTION|$normalizedId"
                ),
                selectionId,
            )
            .apply()
    }

    fun lastSubtitleSelection(): String? =
        prefs.getString(
            profileKey(KEY_LAST_SUBTITLE_SELECTION),
            null,
        )

    fun setLastSubtitleSelection(
        selection: String,
    ) {
        prefs.edit()
            .putString(
                profileKey(KEY_LAST_SUBTITLE_SELECTION),
                selection,
            )
            .apply()
    }

    fun lastSubtitleProviderId(): String? = prefs.getString(
        profileKey("last_subtitle_provider_id"), null,
    )?.trim()?.takeIf { it.isNotBlank() }

    /** Called only after a manual track choice is confirmed. Automatic fallback must not replace it. */
    fun rememberSubtitlePreference(language: String?, providerId: String?) {
        val editor = prefs.edit().putString(
            profileKey(KEY_LAST_SUBTITLE_SELECTION),
            com.vueo.shared.core.player.PlayerTrackPolicy.subtitleLanguageSelectionId(language),
        )
        val provider = providerId?.trim()?.takeIf { it.isNotBlank() }
        if (provider == null) editor.remove(profileKey("last_subtitle_provider_id"))
        else editor.putString(profileKey("last_subtitle_provider_id"), provider)
        editor.apply()
    }

    fun lastAudioSelection(): String? =
        prefs.getString(
            profileKey(KEY_LAST_AUDIO_SELECTION),
            null,
        )

    fun setLastAudioSelection(
        selection: String,
    ) {
        prefs.edit()
            .putString(
                profileKey(KEY_LAST_AUDIO_SELECTION),
                selection,
            )
            .apply()
    }

    fun tmdbMetadataEnrichmentEnabled(): Boolean =
        prefs.getBoolean(
            KEY_TMDB_METADATA,
            true,
        )

    fun setTmdbMetadataEnrichmentEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_TMDB_METADATA,
                enabled,
            )
            .apply()
    }

    fun traktClientId(): String = com.vueo.shared.core.trakt.TraktConfig.CLIENT_ID

    fun setTraktClientId(value: String) {
        prefs.edit().putString("trakt_client_id", value.trim()).apply()
    }

    fun recommendationEngine(): RecommendationEngine =
        RecommendationEngine.entries.firstOrNull { it.name == prefs.getString(KEY_RECOMMENDATION_ENGINE, null) }
            ?: RecommendationEngine.TRAKT

    fun setRecommendationEngine(engine: RecommendationEngine) {
        prefs.edit().putString(KEY_RECOMMENDATION_ENGINE, engine.name).apply()
    }

    fun tmdbRecommendationsEnabled(): Boolean =
        prefs.getBoolean(
            KEY_TMDB_RECOMMENDATIONS,
            true,
        )

    fun setTmdbRecommendationsEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_TMDB_RECOMMENDATIONS,
                enabled,
            )
            .apply()
    }

    fun tmdbSimilarTitlesEnabled(): Boolean =
        prefs.getBoolean(
            KEY_TMDB_SIMILAR,
            true,
        )

    fun setTmdbSimilarTitlesEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_TMDB_SIMILAR,
                enabled,
            )
            .apply()
    }

    fun tmdbArtworkEnrichmentEnabled(): Boolean =
        prefs.getBoolean(
            KEY_TMDB_ARTWORK,
            true,
        )

    fun setTmdbArtworkEnrichmentEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_TMDB_ARTWORK,
                enabled,
            )
            .apply()
    }

    fun mdblistApiKey(): String =
        prefs.getString(
            KEY_MDBLIST_API_KEY,
            "",
        ).orEmpty().trim()

    fun setMdblistApiKey(
        apiKey: String,
    ) {
        prefs.edit()
            .putString(
                KEY_MDBLIST_API_KEY,
                apiKey.trim(),
            )
            .apply()
    }

    fun mdblistRatingsEnabled(): Boolean =
        prefs.getBoolean(
            KEY_MDBLIST_RATINGS,
            true,
        )

    fun setMdblistRatingsEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_MDBLIST_RATINGS,
                enabled,
            )
            .apply()
    }

    fun mdblistImdbEnabled(): Boolean =
        prefs.getBoolean(
            KEY_MDBLIST_IMDB,
            true,
        )

    fun setMdblistImdbEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_MDBLIST_IMDB,
                enabled,
            )
            .apply()
    }

    fun mdblistRottenTomatoesEnabled(): Boolean =
        prefs.getBoolean(
            KEY_MDBLIST_RT,
            true,
        )

    fun setMdblistRottenTomatoesEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_MDBLIST_RT,
                enabled,
            )
            .apply()
    }

    fun mdblistMetacriticEnabled(): Boolean =
        prefs.getBoolean(
            KEY_MDBLIST_METACRITIC,
            true,
        )

    fun setMdblistMetacriticEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_MDBLIST_METACRITIC,
                enabled,
            )
            .apply()
    }

    fun mdblistTmdbRatingEnabled(): Boolean =
        prefs.getBoolean(
            KEY_MDBLIST_TMDB,
            true,
        )

    fun setMdblistTmdbRatingEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_MDBLIST_TMDB,
                enabled,
            )
            .apply()
    }

    fun mdblistTraktEnabled(): Boolean =
        prefs.getBoolean(
            KEY_MDBLIST_TRAKT,
            true,
        )

    fun setMdblistTraktEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_MDBLIST_TRAKT,
                enabled,
            )
            .apply()
    }


    fun appTheme(): AppTheme =
        enumValue(
            key = KEY_APP_THEME,
            default = AppTheme.CHARCOAL,
        )

    fun setAppTheme(
        value: AppTheme,
    ) {
        prefs.edit()
            .putString(
                KEY_APP_THEME,
                value.name,
            )
            .apply()
    }

    fun appAccent(): AppAccent =
        enumValue(
            key = KEY_APP_ACCENT,
            default = AppAccent.WHITE,
        )

    fun setAppAccent(
        value: AppAccent,
    ) {
        prefs.edit()
            .putString(
                KEY_APP_ACCENT,
                value.name,
            )
            .apply()
    }

    /** Apply saved appearance immediately and after any preference restore. */
    fun observeAppearance(onChanged: (AppTheme, AppAccent) -> Unit): AutoCloseable {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == KEY_APP_THEME || key == KEY_APP_ACCENT) {
                onChanged(appTheme(), appAccent())
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onChanged(appTheme(), appAccent())
        return AutoCloseable { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun automaticUpdateChecksEnabled(): Boolean =
        prefs.getBoolean(
            KEY_AUTO_UPDATE_CHECKS,
            true,
        )

    fun setAutomaticUpdateChecksEnabled(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_AUTO_UPDATE_CHECKS,
                enabled,
            )
            .apply()
    }

    fun includeCredentialsInBackup(): Boolean =
        prefs.getBoolean(
            KEY_INCLUDE_CREDENTIALS_IN_BACKUP,
            false,
        )

    fun setIncludeCredentialsInBackup(
        enabled: Boolean,
    ) {
        prefs.edit()
            .putBoolean(
                KEY_INCLUDE_CREDENTIALS_IN_BACKUP,
                enabled,
            )
            .apply()
    }

    private inline fun <reified T : Enum<T>> enumValue(
        key: String,
        default: T,
    ): T {
        val stored =
            prefs.getString(
                key,
                default.name,
            )

        return runCatching {
            enumValueOf<T>(
                stored ?: default.name
            )
        }.getOrDefault(default)
    }

    companion object {
        private const val PREFS_NAME =
            "vueo_settings"

        private const val KEY_RESUME_PLAYBACK =
            "resume_playback"

        private const val KEY_PREFERRED_QUALITY =
            "preferred_quality"

        private const val KEY_PLAYER_ORIENTATION =
            "player_orientation"

        private const val KEY_PLAYER_PLAYBACK_SPEED =
            "player_playback_speed"

        private const val KEY_PLAYER_VIDEO_FIT =
            "player_video_fit"

        private const val KEY_AUTO_SOURCE_RECOVERY =
            "auto_source_recovery"

        private const val KEY_AUTO_PLAY_NEXT_EPISODE =
            "auto_play_next_episode"

        private const val KEY_MANUAL_SKIP = "manual_skip"

        private const val KEY_SKIP_SEGMENTS =
            "skip_segments"

        private const val KEY_SOURCE_TECHNICAL_DETAILS =
            "source_technical_details"

        private const val KEY_SUBTITLE_LANGUAGE =
            "subtitle_language"

        private const val KEY_SECONDARY_SUBTITLE_LANGUAGE =
            "secondary_subtitle_language"

        private const val KEY_SUBTITLE_VISIBILITY =
            "subtitle_visibility"

        private const val KEY_SUBTITLES_ON_BY_DEFAULT =
            "subtitles_on_by_default"

        private const val KEY_AUTO_SELECT_SUBTITLE =
            "auto_select_preferred_subtitle"

        private const val KEY_EMBEDDED_SUBTITLE_PRIORITY =
            "embedded_subtitle_priority"

        private const val KEY_SUBTITLE_SIZE =
            "subtitle_size"

        private const val KEY_SUBTITLE_FONT_SIZE_SP =
            "subtitle_font_size_sp"

        private const val KEY_SUBTITLE_COMMENTARY_FONT_SIZE_SP =
            "subtitle_commentary_font_size_sp"

        private const val KEY_TV_SUBTITLE_PRESENTATION_V2 =
            "tv_subtitle_presentation_v2"

        private const val KEY_TV_SUBTITLE_COMMENTARY =
            "tv_subtitle_commentary_enabled"

        private const val KEY_SUBTITLE_BOLD =
            "subtitle_bold"

        private const val KEY_SUBTITLE_TEXT_COLOR =
            "subtitle_text_color"

        private const val KEY_SUBTITLE_OUTLINE_ENABLED =
            "subtitle_outline_enabled"

        private const val KEY_SUBTITLE_OUTLINE_COLOR =
            "subtitle_outline_color"

        private const val KEY_SUBTITLE_BOTTOM_PADDING_PERCENT =
            "subtitle_bottom_padding_percent"


        private const val KEY_PLAYER_CONTENT_ADVISORY = "player_content_advisory"
        private const val KEY_CONTENT_WARNINGS =
            "content_warnings"

        private const val KEY_SUBTITLE_TEXT_OPACITY_PERCENT =
            "subtitle_text_opacity_percent"

        private const val KEY_SUBTITLE_BACKGROUND_ENABLED =
            "subtitle_background_enabled"

        private const val KEY_SUBTITLE_BACKGROUND_COLOR =
            "subtitle_background_color"

        private const val KEY_SUBTITLE_BACKGROUND_OPACITY_PERCENT =
            "subtitle_background_opacity_percent"

        private const val KEY_SUBTITLE_DELAY_MS =
            "subtitle_delay_ms"

        private const val KEY_SUBTITLE_SELECTION =
            "subtitle_selection"

        private const val KEY_AUDIO_SELECTION =
            "audio_selection"

        private const val KEY_LAST_SUBTITLE_SELECTION =
            "last_subtitle_selection"

        private const val KEY_LAST_AUDIO_SELECTION =
            "last_audio_selection"

        private const val KEY_TMDB_METADATA =
            "tmdb_metadata_enrichment"

        private const val KEY_RECOMMENDATION_ENGINE = "recommendation_engine"

        private const val KEY_TMDB_RECOMMENDATIONS =
            "tmdb_recommendations"

        private const val KEY_TMDB_SIMILAR =
            "tmdb_similar_titles"

        private const val KEY_TMDB_ARTWORK =
            "tmdb_artwork_enrichment"

        private const val KEY_MDBLIST_API_KEY =
            "mdblist_api_key"

        private const val KEY_MDBLIST_RATINGS =
            "mdblist_ratings"

        private const val KEY_MDBLIST_IMDB =
            "mdblist_imdb"

        private const val KEY_MDBLIST_RT =
            "mdblist_rotten_tomatoes"

        private const val KEY_MDBLIST_METACRITIC =
            "mdblist_metacritic"

        private const val KEY_MDBLIST_TMDB =
            "mdblist_tmdb"

        private const val KEY_MDBLIST_TRAKT =
            "mdblist_trakt"


        private const val KEY_APP_THEME =
            "app_theme"

        private const val KEY_APP_ACCENT =
            "app_accent"

        private const val KEY_AUTO_UPDATE_CHECKS =
            "automatic_update_checks"

        private const val KEY_INCLUDE_CREDENTIALS_IN_BACKUP =
            "include_credentials_in_backup"
    }
}
