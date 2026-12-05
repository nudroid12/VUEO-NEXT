package com.vueo.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.vueo.shared.core.update.UpdateRelease
import com.vueo.tv.core.TvRuntime
import com.vueo.tv.ui.TvDesign
import com.vueo.tv.update.TvUpdateManager
import com.vueo.tv.watchnext.TvWatchNextPublisher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun TvStartupEffect(
    runtime: TvRuntime,
    onDestinationReady: (TvRoute) -> Unit,
    onHomeCacheRestored: () -> Unit,
    onUpdateAvailable: (UpdateRelease?) -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(runtime) {
        TvDesign.applyTheme(runtime.settingsStore.appTheme())
        TvDesign.applyAccent(runtime.settingsStore.appAccent())

        // Resolve the first destination using local state only. Network addon
        // manifests must never keep the TV app parked on its startup artwork.
        val showProfilePicker = withContext(Dispatchers.IO) {
            runtime.boot()
            runtime.profileStore.shouldShowPickerOnStartup()
        }
        onDestinationReady(if (showProfilePicker) TvRoute.PROFILE else TvRoute.HOME)

        if (!showProfilePicker) {
            launch(Dispatchers.IO) {
                TvWatchNextPublisher(context.applicationContext).sync()
            }
        }

        // Cache first, then prepare addons. Home can render the restored rows as
        // soon as disk IO completes, while the network refresh remains off the
        // startup critical path.
        launch {
            try {
                runtime.restoreHomeCache()
                onHomeCacheRestored()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                // A broken cache must not block startup or addon preparation.
            }

            try {
                runtime.prepareAddonsInBackground()
                // Home observes installed addons progressively; keep fresh cache valid.
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                // Keep cached/local Home usable if addon preparation fails.
            }
        }

        launch { runtime.prepareProvidersInBackground() }
        if (runtime.settingsStore.automaticUpdateChecksEnabled()) {
            launch {
                val result = TvUpdateManager.check(context.applicationContext, force = true)
                onUpdateAvailable(
                    result.release?.takeIf {
                        result.error == null && it.isNewerThan(BuildConfig.VERSION_CODE)
                    },
                )
            }
        }
    }
}
