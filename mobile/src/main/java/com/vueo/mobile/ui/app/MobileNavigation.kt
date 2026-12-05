package com.vueo.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import com.vueo.shared.core.media.MediaItem
import com.vueo.shared.core.search.MediaEntityKind
import com.vueo.shared.core.search.MediaEntityTarget
import com.vueo.shared.core.storage.LibraryPlaybackEntry

// Persist only detail identity and lightweight artwork; playback state stays transient.
internal val MobileDetailSaver = Saver<MediaItem?, ArrayList<String>>(
    save = { ArrayList(MobileNavigationSnapshot.media(it)) },
    restore = { MobileNavigationSnapshot.restoreMedia(it) },
)
internal val MobileDetailStackSaver = Saver<List<MediaItem>, ArrayList<String>>(
    save = { ArrayList(MobileNavigationSnapshot.stack(it)) },
    restore = { MobileNavigationSnapshot.restoreStack(it) },
)
internal val MobileEntitySaver = Saver<MediaEntityTarget?, ArrayList<String>>(
    save = { target ->
        arrayListOf(target?.kind?.name.orEmpty(), target?.name?.take(512).orEmpty(),
            target?.tmdbId?.toString().orEmpty())
    },
    restore = { fields ->
        if (fields.size != 3 || fields[1].isBlank() || fields[1].length > 512) null
        else MediaEntityKind.entries.firstOrNull { it.name == fields[0] }?.let {
            MediaEntityTarget(it, fields[1], fields[2].toLongOrNull())
        }
    },
)

internal class MobileNavigation(
    mediaState: MutableState<MediaItem?>,
    entityState: MutableState<MediaEntityTarget?>,
    libraryEntryState: MutableState<LibraryPlaybackEntry?>,
    backStackState: MutableState<List<MediaItem>>,
) {
    private var media by mediaState
    private var entity by entityState
    var selectedLibraryEntry by libraryEntryState
        private set
    private var backStack by backStackState

    fun openDetails(item: MediaItem) {
        backStack = emptyList()
        selectedLibraryEntry = null
        media = item
    }

    fun openPlaybackDetails(entry: LibraryPlaybackEntry) {
        backStack = emptyList()
        selectedLibraryEntry = entry
        media = entry.media
    }

    fun openRelated(item: MediaItem) {
        media?.let { backStack = backStack + it }
        selectedLibraryEntry = null
        media = item
    }

    fun openEntityResults(target: MediaEntityTarget) { entity = target }

    fun closeEntityResults() { entity = null }

    fun openEntityResult(item: MediaItem) {
        openRelated(item)
        closeEntityResults()
    }

    fun closeDetails() {
        val previous = backStack.lastOrNull()
        media = previous
        if (previous == null) selectedLibraryEntry = null
        else backStack = backStack.dropLast(1)
    }

    fun clearDetails() {
        media = null
        entity = null
        selectedLibraryEntry = null
        backStack = emptyList()
    }

    fun clearPlaybackEntry() { selectedLibraryEntry = null }
}

@Composable
internal fun MobileNavigationBackHandlers(
    booting: Boolean,
    showProfilePicker: Boolean,
    profilePickerOpenedFromApp: Boolean,
    hasDetails: Boolean,
    hasCatalog: Boolean,
    selectedTab: AppTab,
    settingsPage: SettingsPage,
    onCloseProfilePicker: () -> Unit,
    onCloseCatalog: () -> Unit,
    onSettingsPageChanged: (SettingsPage) -> Unit,
    onReturnHome: () -> Unit,
) {
    BackHandler(
        enabled =
            !booting &&
                showProfilePicker &&
                profilePickerOpenedFromApp,
    ) {
        onCloseProfilePicker()
    }

    BackHandler(
        enabled =
            !booting &&
                !showProfilePicker &&
                !hasDetails &&
                hasCatalog,
    ) {
        onCloseCatalog()
    }

    BackHandler(
        enabled =
            !booting &&
                !showProfilePicker &&
                !hasDetails &&
                !hasCatalog &&
                (
                    selectedTab != AppTab.HOME ||
                        settingsPage != SettingsPage.ROOT
                ),
    ) {
        if (
            selectedTab == AppTab.SETTINGS &&
            settingsPage != SettingsPage.ROOT
        ) {
            onSettingsPageChanged(parentSettingsPage(settingsPage))
        } else {
            onReturnHome()
        }
    }
}
