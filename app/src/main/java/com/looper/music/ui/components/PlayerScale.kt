package com.looper.music.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

val LocalPlayerScale = compositionLocalOf { 1.0f }

object PlayerScale {
    @Composable
    fun of(): Float = LocalPlayerScale.current

    @Composable
    fun Provide(
        scale: Float,
        content: @Composable () -> Unit,
    ) {
        CompositionLocalProvider(LocalPlayerScale provides scale) {
            content()
        }
    }
}

/**
 * Uniformly scales [content] by [LocalPlayerScale] (when != 1f), matching `PlayerScaled`
 * in `player_scale.dart`.
 */
@Composable
fun PlayerScaled(
    modifier: Modifier = Modifier,
    scale: Float = PlayerScale.of(),
    content: @Composable () -> Unit,
) {
    if (scale == 1f || !scale.isFinite() || scale <= 0f) {
        content()
        return
    }
    androidx.compose.foundation.layout.Box(
        modifier = modifier.layout { measurable, constraints ->
            val inv = 1f / scale
            val childConstraints = Constraints(
                minWidth = (constraints.minWidth * inv).roundToInt().coerceAtLeast(0),
                maxWidth = if (constraints.hasBoundedWidth) {
                    (constraints.maxWidth * inv).roundToInt().coerceAtLeast(0)
                } else {
                    Constraints.Infinity
                },
                minHeight = (constraints.minHeight * inv).roundToInt().coerceAtLeast(0),
                maxHeight = if (constraints.hasBoundedHeight) {
                    (constraints.maxHeight * inv).roundToInt().coerceAtLeast(0)
                } else {
                    Constraints.Infinity
                },
            )
            val placeable = measurable.measure(childConstraints)
            val scaledW = (placeable.width * scale).roundToInt()
            val scaledH = (placeable.height * scale).roundToInt()
            layout(scaledW, scaledH) {
                placeable.placeWithLayer(0, 0) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                }
            }
        },
    ) {
        content()
    }
}
