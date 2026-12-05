package com.vueo.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.vueo.shared.core.extensions.CatalogDiscoveryCache
import com.vueo.shared.core.source.SourceDiscoveryCache
import com.vueo.shared.core.sync.VueoSyncService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

@Composable
internal fun MobileSyncEffects(
    onLibraryChanged: () -> Unit,
    onProfileChanged: () -> Unit,
    onContentChanged: () -> Unit,
    reloadConfiguration: suspend () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val currentOnLibraryChanged by rememberUpdatedState(onLibraryChanged)
    val currentOnProfileChanged by rememberUpdatedState(onProfileChanged)
    val currentOnContentChanged by rememberUpdatedState(onContentChanged)
    val currentReloadConfiguration by rememberUpdatedState(reloadConfiguration)
    val vueoSync = remember { VueoSyncService.get(context) }
    DisposableEffect(vueoSync) {
        vueoSync.setForeground(true)
        onDispose { vueoSync.setForeground(false) }
    }
    LaunchedEffect(vueoSync) {
        vueoSync.dataRevision.collect { revision ->
            if (revision > 0) currentOnLibraryChanged()
        }
    }
    LaunchedEffect(vueoSync) {
        vueoSync.profileRevision.collect { revision ->
            if (revision > 0) currentOnProfileChanged()
        }
    }
    LaunchedEffect(vueoSync) {
        vueoSync.integrationRevision.collect { revision ->
            if (revision > 0) {
                withContext(Dispatchers.IO) {
                    CatalogDiscoveryCache.clearAll(context)
                    SourceDiscoveryCache.clearAll()
                }
                currentOnContentChanged()
            }
        }
    }
    LaunchedEffect(vueoSync) {
        vueoSync.configurationRevision.collect { revision ->
            if (revision > 0) {
                withContext(Dispatchers.IO) {
                    currentReloadConfiguration()
                    CatalogDiscoveryCache.clearAll(context)
                    SourceDiscoveryCache.clearAll()
                }
                currentOnContentChanged()
            }
        }
    }
}
