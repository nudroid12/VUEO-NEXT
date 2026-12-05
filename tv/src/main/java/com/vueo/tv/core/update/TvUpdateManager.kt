package com.vueo.tv.update

import com.vueo.tv.BuildConfig
import com.vueo.shared.core.update.UpdateManager

internal val TvUpdateManager = UpdateManager(
    manifestUrl = "https://github.com/nudroid12/VUEO-NEXT/releases/download/vueo-dev/tv-update.json",
    preferencesName = "vueo_tv_update_state",
    userAgent = "VUEO-TV/${BuildConfig.VERSION_NAME}",
    filePrefix = "VUEO-TV-update-",
    legacyFileName = "VUEO-TV-update.apk",
)
