package com.vueo.tv.ui.motion

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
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

/** Follow the leading anchor until the final cards run out of scroll room. */
internal fun Modifier.tvCatalogFocusFrame(
    state: LazyListState,
    focusedItemKey: () -> Any?,
    keepCurrentPosition: () -> Boolean,
    anchor: Dp,
    width: Dp,
    height: Dp,
): Modifier = drawWithContent {
    drawContent()
    val key = focusedItemKey() ?: return@drawWithContent
    val layout = state.layoutInfo
    val focused = layout.visibleItemsInfo.firstOrNull { it.key == key } ?: return@drawWithContent
    val last = layout.visibleItemsInfo.lastOrNull() ?: return@drawWithContent

    val border = TvCatalogMotion.focusFrameWidth.toPx()
    val frameWidth = width.toPx()
    val frameHeight = height.toPx()
    val inset = anchor.toPx()
    val position = when {
        keepCurrentPosition() -> focused.offset.toFloat()
        last.index == layout.totalItemsCount - 1 -> {
            val remaining = (last.offset + last.size - layout.viewportEndOffset + layout.afterContentPadding)
                .coerceAtLeast(0)
            maxOf(inset, focused.offset.toFloat() - remaining)
        }
        else -> inset
    }
    val leading = if (layoutDirection == LayoutDirection.Rtl) size.width - position - frameWidth else position
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(leading + border / 2f, inset + border / 2f),
        size = Size(frameWidth - border, frameHeight - border),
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
    blockFocusReveal: () -> Boolean = { false },
    content: LazyListScope.() -> Unit,
) {
    val direction = LocalLayoutDirection.current
    val reveal = tvRowHorizontalReveal(
        insetPx = with(LocalDensity.current) { focusInset.toPx() },
        reversed = direction == LayoutDirection.Rtl,
        blockScroll = blockFocusReveal,
    )
    CompositionLocalProvider(LocalBringIntoViewSpec provides reveal) {
        LazyRow(modifier, state, contentPadding, horizontalArrangement = horizontalArrangement, content = content)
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
    LazyColumn(modifier, state, contentPadding, verticalArrangement = verticalArrangement, content = content)
}

/** Keep an already visible target in place before handing off D-pad focus. */
internal suspend fun LazyListState.revealFocusItem(index: Int) {
    val layout = layoutInfo
    if (layout.visibleItemsInfo.none {
            it.index == index && it.offset >= layout.viewportStartOffset &&
                it.offset + it.size <= layout.viewportEndOffset
        }
    ) {
        animateScrollToItem(index)
    }
}
