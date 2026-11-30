package com.vueo.tv.ui.motion

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.ui.unit.dp

/** Shared focus-scroll settings, based on the Home Catalog. */
internal object TvCatalogMotion {
    val verticalInset = 40.dp
    const val heldScrollVelocityDpPerSecond = 3200f
    const val heldScrollEndTimeoutMs = 160L

    private val scrollSpring = spring<Float>(dampingRatio = .95f, stiffness = 180f)

    fun scrollAnimation(): FiniteAnimationSpec<Float> =
        tvTunedSpec(TvMotionGroup.FOCUS, true, scrollSpring)
}

/** Compose owns automatic reveal timing. This policy shares its destination. */
@OptIn(ExperimentalFoundationApi::class)
internal class TvCatalogRevealSpec(
    private val insetPx: Float = 0f,
    private val reversed: Boolean = false,
    private val blockScroll: (distance: Float) -> Boolean = { false },
) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        if (containerSize <= 0f || size <= 0f) return 0f
        val distance = if (size > containerSize) {
            when {
                offset > 0f -> offset
                offset + size < containerSize -> offset + size - containerSize
                else -> 0f
            }
        } else {
            val inset = insetPx.coerceIn(0f, containerSize - size)
            if (reversed) offset + size - (containerSize - inset) else offset - inset
        }
        return if (kotlin.math.abs(distance) < 1f || blockScroll(distance)) 0f else distance
    }
}

@OptIn(ExperimentalFoundationApi::class)
private val catalogReveal = TvCatalogRevealSpec()

@OptIn(ExperimentalFoundationApi::class)
internal fun tvCatalogFocusScroll() = LocalBringIntoViewSpec provides catalogReveal
