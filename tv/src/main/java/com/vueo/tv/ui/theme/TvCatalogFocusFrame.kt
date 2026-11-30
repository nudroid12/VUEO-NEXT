package com.vueo.tv.ui.motion

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Draws the Home focus frame at the position where the focused item will settle. */
internal fun Modifier.tvCatalogFocusFrame(
    state: LazyListState,
    focusedItemKey: () -> Any?,
    horizontal: Boolean,
    anchor: Dp,
    crossInset: Dp = 0.dp,
    crossSize: Dp? = null,
    crossEndInset: Dp = crossInset,
    homePositioning: Boolean = false,
    keepCurrentPosition: () -> Boolean = { false },
): Modifier = drawWithContent {
    drawContent()
    val key = focusedItemKey() ?: return@drawWithContent
    val layout = state.layoutInfo
    val item = layout.visibleItemsInfo.firstOrNull { it.key == key } ?: return@drawWithContent
    val anchorPx = anchor.toPx()
    val last = layout.visibleItemsInfo.lastOrNull()
    val remainingForward = if (last?.index == layout.totalItemsCount - 1) {
        (last.offset + last.size - layout.viewportEndOffset + layout.afterContentPadding).coerceAtLeast(0)
    } else Int.MAX_VALUE
    val first = layout.visibleItemsInfo.firstOrNull()
    val current = item.offset.toFloat() - if (homePositioning) 0 else layout.viewportStartOffset
    val desired = if (homePositioning) {
        if (keepCurrentPosition()) current else maxOf(anchorPx, current - remainingForward)
    } else {
        val remainingBackward = if (first?.index == 0) (-first.offset).coerceAtLeast(0) else Int.MAX_VALUE
        anchorPx.coerceIn(current - remainingForward, current + remainingBackward)
    }
    val cross = crossInset.toPx()
    val across = crossSize?.toPx() ?: (if (horizontal) size.height else size.width) - cross - crossEndInset.toPx()
    val border = TvCatalogMotion.focusFrameWidth.toPx()
    if (across <= border || item.size <= border) return@drawWithContent
    val leading = if (!homePositioning && horizontal && layoutDirection == LayoutDirection.Rtl) {
        size.width - desired - item.size
    } else desired
    val topLeft = if (horizontal) Offset(leading, cross) else Offset(cross, leading)
    val frameSize = if (horizontal) Size(item.size - border, across - border) else Size(across - border, item.size - border)
    drawRoundRect(
        color = Color.White,
        topLeft = topLeft + Offset(border / 2f, border / 2f),
        size = frameSize,
        cornerRadius = CornerRadius(TvCatalogMotion.focusFrameRadius.toPx()),
        style = Stroke(border),
    )
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun TvFocusLazyRow(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    focusInset: Dp = 0.dp,
    showFixedFrame: Boolean = true,
    blockFocusReveal: () -> Boolean = { false },
    content: LazyListScope.() -> Unit,
) {
    val fixed = showFixedFrame && tvFixedRowFocus()
    val direction = LocalLayoutDirection.current
    val reveal = tvRowHorizontalReveal(
        insetPx = with(LocalDensity.current) { focusInset.toPx() },
        reversed = direction == LayoutDirection.Rtl,
        blockScroll = blockFocusReveal,
    )
    val focus = remember(state, fixed) { LazyFocusFrameState() }
    val frame = if (fixed) Modifier.tvCatalogFocusFrame(state, { focus.key }, true, focusInset) else Modifier
    CompositionLocalProvider(LocalBringIntoViewSpec provides reveal) {
        LazyRow(modifier.then(frame), state, contentPadding, horizontalArrangement = horizontalArrangement) {
            if (fixed) FocusFrameListScope(this, focus, fullWidth = false).content() else content()
        }
    }
}

@Composable
internal fun TvFocusLazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) {
    val fixed = tvFixedRowFocus()
    val focus = remember(state, fixed) { LazyFocusFrameState() }
    val direction = LocalLayoutDirection.current
    val frame = if (fixed) Modifier.tvCatalogFocusFrame(
        state = state,
        focusedItemKey = { focus.key },
        horizontal = false,
        anchor = TvCatalogMotion.verticalInset,
        crossInset = contentPadding.calculateLeftPadding(direction),
        crossEndInset = contentPadding.calculateRightPadding(direction),
    ) else Modifier
    TvCatalogVerticalScroll {
        LazyColumn(modifier.then(frame), state, contentPadding, verticalArrangement = verticalArrangement) {
            if (fixed) FocusFrameListScope(this, focus, fullWidth = true).content() else content()
        }
    }
}

private class LazyFocusFrameState {
    var key by mutableStateOf<Any?>(null)
}

private class FocusFrameListScope(
    private val delegate: LazyListScope,
    private val focus: LazyFocusFrameState,
    private val fullWidth: Boolean,
) : LazyListScope by delegate {
    private var nextIndex = 0

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        val itemKey = key ?: nextIndex
        nextIndex++
        delegate.item(itemKey, contentType) { this@FocusFrameListScope.FrameItem(itemKey) { content() } }
    }

    override fun items(
        count: Int,
        key: ((Int) -> Any)?,
        contentType: (Int) -> Any?,
        itemContent: @Composable LazyItemScope.(Int) -> Unit,
    ) {
        val startIndex = nextIndex
        nextIndex += count
        val keyFor = key ?: { index: Int -> startIndex + index }
        delegate.items(count, keyFor, contentType) { index ->
            this@FocusFrameListScope.FrameItem(keyFor(index)) { itemContent(index) }
        }
    }

    @Composable
    private fun FrameItem(key: Any, content: @Composable () -> Unit) {
        val width = if (fullWidth) Modifier.fillMaxWidth() else Modifier
        Box(
            width.onFocusChanged {
                if (it.hasFocus) focus.key = key else if (focus.key == key) focus.key = null
            }.focusGroup(),
            propagateMinConstraints = true,
        ) {
            content()
        }
    }
}
