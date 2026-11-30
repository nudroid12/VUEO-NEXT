package com.vueo.tv.ui.motion

import com.vueo.tv.home.TvHomeFocusPreferences
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Home Catalog's original focus-scroll rules, shared by other TV screens. */
@OptIn(ExperimentalFoundationApi::class)
internal object TvCatalogMotion {
    val verticalInset = 40.dp
    val focusFrameWidth = 2.dp
    val focusFrameRadius = 11.dp
    const val heldScrollVelocityDpPerSecond = 3200f
    const val heldScrollEndTimeoutMs = 160L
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

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    fun verticalReveal(
        topInsetPx: Float,
        parentReveal: BringIntoViewSpec,
        blockScroll: (Float) -> Boolean = { false },
    ): BringIntoViewSpec =
        object : BringIntoViewSpec {
            override val scrollAnimationSpec = parentReveal.scrollAnimationSpec

            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val distance = offset - topInsetPx
                return if (abs(distance) < 1f || blockScroll(distance)) 0f else distance
            }
        }
}

@Composable
internal fun tvFixedRowFocus(): Boolean =
    TvHomeFocusPreferences.isFixed(LocalContext.current)

@Composable
internal fun tvRowFocusScale(scale: Float): Float =
    if (tvFixedRowFocus()) 1f else tvTunedFocusScale(scale)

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

@Composable
@OptIn(ExperimentalFoundationApi::class)
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
internal fun tvCatalogFocusScroll(): ProvidedValue<BringIntoViewSpec> {
    val parent = LocalBringIntoViewSpec.current
    val fixed = tvFixedRowFocus()
    val reveal = remember(parent, fixed) {
        if (!fixed) return@remember parent
        val leading = TvCatalogMotion.horizontalReveal()
        object : BringIntoViewSpec by leading {
            override val scrollAnimationSpec = parent.scrollAnimationSpec
        }
    }
    return LocalBringIntoViewSpec provides reveal
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun TvCatalogVerticalScroll(content: @Composable () -> Unit) {
    val parent = LocalBringIntoViewSpec.current
    val topInset = with(LocalDensity.current) { TvCatalogMotion.verticalInset.toPx() }
    val reveal = remember(parent, topInset) { TvCatalogMotion.verticalReveal(topInset, parent) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides reveal, content = content)
}
