package com.vueo.mobile.core.update

import com.vueo.mobile.BuildConfig
import com.vueo.shared.core.update.UpdateManager

internal val VueoUpdateManager = UpdateManager(
    manifestUrl = "https://github.com/nudroid12/VUEO-NEXT/releases/download/vueo-dev/update.json",
    preferencesName = "vueo_update_state",
    userAgent = "VUEO/${BuildConfig.VERSION_NAME}",
    filePrefix = "VUEO-update-",
    legacyFileName = "VUEO-update.apk",
)
