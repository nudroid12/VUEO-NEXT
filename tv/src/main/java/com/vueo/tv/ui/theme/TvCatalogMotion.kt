package com.vueo.tv.ui.motion

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.dp

/** Home Catalog's horizontal focus-scroll rules shared by other TV rows. */
@OptIn(ExperimentalFoundationApi::class)
internal object TvCatalogMotion {
    val focusFrameWidth = 2.dp
    val focusFrameRadius = 11.dp
    private val horizontalSpring = spring<Float>(dampingRatio = 0.95f, stiffness = 180f)

    fun scrollAnimation(): FiniteAnimationSpec<Float> = horizontalSpring

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    fun horizontalReveal(
        insetPx: Float = 0f,
        reversed: Boolean = false,
        blockScroll: () -> Boolean = { false },
    ): BringIntoViewSpec =
        object : BringIntoViewSpec {
            override val scrollAnimationSpec: AnimationSpec<Float> = horizontalSpring

            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                if (blockScroll()) return 0f
                val target = insetPx
                return if (reversed) offset + size - (containerSize - target) else offset - target
            }
        }

}

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun tvRowHorizontalReveal(
    insetPx: Float = 0f,
    reversed: Boolean = false,
    blockScroll: () -> Boolean = { false },
): BringIntoViewSpec {
    val currentBlock = rememberUpdatedState(blockScroll)
    return remember(insetPx, reversed) {
        TvCatalogMotion.horizontalReveal(insetPx, reversed) { currentBlock.value() }
    }
}
