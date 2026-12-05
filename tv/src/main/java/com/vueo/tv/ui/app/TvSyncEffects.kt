package com.vueo.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.vueo.shared.core.diagnostics.RuntimeDiagnostics
import com.vueo.tv.core.TvRuntime
import com.vueo.tv.watchnext.TvWatchNextPublisher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

@Composable
internal fun TvSyncEffects(
    runtime: TvRuntime,
    navigation: TvNavigation,
    refreshTokenState: MutableIntState,
    watchNextSyncTokenState: MutableIntState,
) {
    val context = LocalContext.current
    val route by navigation.routeState
    var refreshToken by refreshTokenState
    var watchNextSyncToken by watchNextSyncTokenState

    val vueoSync = remember { com.vueo.shared.core.sync.VueoSyncService.get(context) }
    DisposableEffect(vueoSync) { vueoSync.setForeground(true); onDispose { vueoSync.setForeground(false) } }
    LaunchedEffect(vueoSync) {
        vueoSync.dataRevision.collect { revision ->
            if (revision > 0) { refreshToken++; watchNextSyncToken++ }
        }
    }
    LaunchedEffect(vueoSync) {
        vueoSync.profileRevision.collect { revision -> if (revision > 0) refreshToken++ }
    }
    LaunchedEffect(vueoSync) {
        vueoSync.integrationRevision.collect { revision ->
            if (revision > 0) {
                withContext(Dispatchers.IO) {
                    com.vueo.shared.core.extensions.CatalogDiscoveryCache.clearAll(context.applicationContext)
                    com.vueo.shared.core.source.SourceDiscoveryCache.clearAll()
                }
                refreshToken++
            }
        }
    }
    LaunchedEffect(vueoSync) {
        vueoSync.configurationRevision.collect { revision ->
            if (revision > 0) {
                withContext(Dispatchers.IO) { runtime.reloadPersistentConfiguration() }
                refreshToken++
            }
        }
    }
    LaunchedEffect(route) { vueoSync.setPlayerActive(route == TvRoute.PLAYER) }

    LaunchedEffect(route) {
        RuntimeDiagnostics.recordScreen("TV ${route.name}")
    }

    val channelProfileId = runtime.profileStore.activeProfileId()
    LaunchedEffect(channelProfileId, refreshToken, route == TvRoute.STARTUP || route == TvRoute.PROFILE) {
        if (route != TvRoute.STARTUP && route != TvRoute.PROFILE) {
            com.vueo.tv.channels.TvHomeChannels.schedule(context.applicationContext)
        }
    }

    LaunchedEffect(watchNextSyncToken) {
        if (watchNextSyncToken <= 0) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            TvWatchNextPublisher(context.applicationContext).sync()
        }
    }
}
