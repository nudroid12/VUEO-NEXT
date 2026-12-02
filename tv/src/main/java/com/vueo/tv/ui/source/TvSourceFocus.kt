package com.vueo.tv.source

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester

/** Focus an attached tab immediately. Compose a clipped or offscreen tab only if needed. */
internal suspend fun focusSourceTab(
    state: LazyListState,
    index: Int,
    requester: FocusRequester,
    stillCurrent: () -> Boolean = { true },
): Boolean {
    if (index < 0 || !stillCurrent()) return false
    if (runCatching { requester.requestFocus() }.getOrDefault(false)) return true
    if (index >= state.layoutInfo.totalItemsCount) withFrameNanos { }
    if (!stillCurrent() || index >= state.layoutInfo.totalItemsCount) return false
    state.scrollToItem(index)
    repeat(4) {
        withFrameNanos { }
        if (!stillCurrent()) return false
        if (runCatching { requester.requestFocus() }.getOrDefault(false)) return true
    }
    return false
}
