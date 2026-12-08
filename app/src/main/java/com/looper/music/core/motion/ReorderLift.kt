package com.looper.music.core.motion

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppMotion
import com.looper.music.core.theme.AppRadius

object ReorderLiftDefaults {
    const val LIFT_SCALE: Float = 1.02f
    val SHADOW_ELEVATION: Dp = 8.dp
    val SHAPE: Shape = RoundedCornerShape(AppRadius.tile)
    const val DURATION_MS: Int = AppDurations.Short4 // 200ms
}

/**
 * Drag proxy lift modifier for reorderable rows/cards:
 * smoothly lifts to `1.02f` scale ([AppCurves.emphasized]), `8.dp` shadow elevation,
 * and [RoundedCornerShape]`(AppRadius.tile)` while [isDragging] is true.
 */
fun Modifier.reorderLift(
    isDragging: Boolean,
    shape: Shape = ReorderLiftDefaults.SHAPE,
    shadowElevation: Dp = ReorderLiftDefaults.SHADOW_ELEVATION,
    liftScale: Float = ReorderLiftDefaults.LIFT_SCALE,
): Modifier = composed {
    val reducedMotion = AppMotion.isReducedMotion()
    val density = LocalDensity.current
    val maxElevationPx = with(density) { shadowElevation.toPx() }

    val t by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (reducedMotion) AppDurations.Short2 else ReorderLiftDefaults.DURATION_MS,
            easing = AppCurves.emphasized,
        ),
        label = "reorder_lift_progress",
    )

    val scale = if (reducedMotion) 1f else 1f + (liftScale - 1f) * t
    val elevationPx = maxElevationPx * t
    val shadowTint = Color.Black.copy(alpha = 0.5f)

    this
        .zIndex(if (isDragging || t > 0.01f) 1f else 0f)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.shadowElevation = elevationPx
            this.shape = shape
            clip = isDragging || t > 0.01f
            ambientShadowColor = shadowTint
            spotShadowColor = shadowTint
        }
}
