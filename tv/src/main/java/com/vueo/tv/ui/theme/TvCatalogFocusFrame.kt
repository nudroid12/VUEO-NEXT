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
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import com.vueo.tv.home.TvHomeFocusPreferences
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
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

    val border = TvCatalogMotion.focusFrameWidth.toPx()
    val frameWidth = width.toPx()
    val frameHeight = height.toPx()
    val inset = anchor.toPx()
    val position = if (keepCurrentPosition()) focused.offset.toFloat()
        else fixedFramePosition(layout, focused.offset.toFloat(), inset)
    val leading = if (layoutDirection == LayoutDirection.Rtl) size.width - position - frameWidth else position
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(leading + border / 2f, inset + border / 2f),
        size = Size(frameWidth - border, frameHeight - border),
        cornerRadius = CornerRadius(TvCatalogMotion.focusFrameRadius.toPx()),
        style = Stroke(border),
    )
}

private fun fixedFramePosition(layout: LazyListLayoutInfo, leading: Float, anchor: Float): Float {
    val last = layout.visibleItemsInfo.lastOrNull() ?: return leading
    if (last.index != layout.totalItemsCount - 1) return anchor
    val remaining = (last.offset + last.size - layout.viewportEndOffset + layout.afterContentPadding)
        .coerceAtLeast(0)
    return (leading - remaining).coerceAtLeast(anchor)
}

private class RowFocusFrame {
    var row: LayoutCoordinates? = null
    val target = mutableStateOf<FrameTarget?>(null)
}

private data class FrameTarget(
    val owner: Any,
    val coordinates: LayoutCoordinates,
    val shape: Shape,
    val color: Color,
    val width: Dp,
)

private val LocalRowFocusFrame = compositionLocalOf<RowFocusFrame?> { null }

@Composable
internal fun isFixedRowFocus(): Boolean = LocalRowFocusFrame.current != null

/** Registers just the artwork or card that originally drew the focus border. */
@Composable
internal fun Modifier.tvFixedRowFrame(
    focused: Boolean,
    shape: Shape,
    color: Color,
    width: Dp = 2.dp,
): Modifier {
    val frame = LocalRowFocusFrame.current ?: return this
    if (!focused) return this
    val owner = remember { Any() }
    DisposableEffect(frame, owner) {
        onDispose { if (frame.target.value?.owner === owner) frame.target.value = null }
    }
    return onGloballyPositioned { coordinates ->
        frame.target.value = FrameTarget(owner, coordinates, shape, color, width)
    }
}

private fun Modifier.drawFixedRowFrame(
    frame: RowFocusFrame,
    state: LazyListState,
    anchor: Dp,
    blockFocusReveal: () -> Boolean,
): Modifier = onGloballyPositioned { frame.row = it }.drawWithContent {
    drawContent()
    val target = frame.target.value ?: return@drawWithContent
    val row = frame.row?.takeIf { it.isAttached } ?: return@drawWithContent
    val card = target.coordinates.takeIf { it.isAttached } ?: return@drawWithContent
    val layout = state.layoutInfo
    val position = row.localPositionOf(card, Offset.Zero)
    val width = card.size.width.toFloat()
    val height = card.size.height.toFloat()
    val rtl = layoutDirection == LayoutDirection.Rtl
    val leading = if (rtl) size.width - position.x - width else position.x
    val cardCenter = leading + width / 2f
    val item = layout.visibleItemsInfo.firstOrNull {
        val start = it.offset + layout.beforeContentPadding
        cardCenter >= start && cardCenter < start + it.size
    }
    val cardInset = item?.let { leading - it.offset - layout.beforeContentPadding } ?: 0f
    val anchored = if (blockFocusReveal()) leading
        else fixedFramePosition(layout, leading, anchor.toPx() + cardInset)
    val x = if (rtl) size.width - anchored - width else anchored
    val stroke = target.width.toPx()
    if (width <= stroke || height <= stroke) return@drawWithContent
    val outline = target.shape.createOutline(Size(width - stroke, height - stroke), layoutDirection, this)
    translate(x + stroke / 2f, position.y + stroke / 2f) {
        drawOutline(outline, color = target.color, style = Stroke(stroke))
    }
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
    framedFocus: Boolean = false,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    shareRevealInFollowMode: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    val direction = LocalLayoutDirection.current
    val fixed = framedFocus && TvHomeFocusPreferences.isFixed(LocalContext.current)
    val frame = remember { RowFocusFrame() }
    val anchor = if (fixed) maxOf(focusInset, contentPadding.calculateStartPadding(direction)) else focusInset
    val defaultReveal = LocalBringIntoViewSpec.current
    val reveal = tvRowHorizontalReveal(
        insetPx = with(LocalDensity.current) { anchor.toPx() },
        reversed = direction == LayoutDirection.Rtl,
        blockScroll = blockFocusReveal,
    )
    val rowModifier = if (fixed) modifier.drawFixedRowFrame(frame, state, anchor, blockFocusReveal) else modifier
    CompositionLocalProvider(
        LocalBringIntoViewSpec provides if (fixed || shareRevealInFollowMode) reveal else defaultReveal,
        LocalRowFocusFrame provides if (fixed) frame else null,
    ) {
        LazyRow(rowModifier, state, contentPadding, verticalAlignment = verticalAlignment,
            horizontalArrangement = horizontalArrangement, content = content)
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
