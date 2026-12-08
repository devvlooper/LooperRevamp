package com.looper.music.ui.player

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

@Immutable
data class PlayerPortraitMetrics(
    val widthDp: Float,
    val heightDp: Float,
) {
    val scale: Float = min(widthDp / REFERENCE_WIDTH, heightDp / REFERENCE_HEIGHT).coerceIn(1f, 1.6f)
    val maxLayoutWidth: Dp = (480f * scale).dp

    fun scaled(dp: Float): Dp = (dp * scale).dp

    companion object {
        const val REFERENCE_WIDTH = 411.43f
        const val REFERENCE_HEIGHT = 891.43f
    }
}

@Immutable
data class PlayerLandscapeMetrics(
    val widthDp: Float,
    val heightDp: Float,
) {
    val compact: Boolean = heightDp < 640f
    val artWidthFraction: Float = 0.42f
    val maxArtSize: Dp = 640.dp
    val maxControlsWidth: Dp = 520.dp
}

@Immutable
data class FigmaFrameMetrics(
    val widthDp: Float,
    val heightDp: Float,
    val bottomInsetDp: Float = 0f,
) {
    val isLandscape: Boolean = widthDp > heightDp
    val sx: Float = widthDp / if (isLandscape) 874f else 402f
    val sy: Float = heightDp / if (isLandscape) 402f else 874f
    val s: Float = min(sx, sy)

    fun fromBottom(designY: Float): Dp = ((designY - DESIGN_BOTTOM_INSET) * s + bottomInsetDp).dp

    companion object {
        const val DESIGN_WIDTH = 402f
        const val DESIGN_HEIGHT = 874f
        const val DESIGN_BOTTOM_INSET = 34f
        const val CONTROLS_X = 352f
    }
}

@Immutable
data class ExpressiveFrameMetrics(
    val widthDp: Float,
    val heightDp: Float,
) {
    val s: Float = min(widthDp / 390f, heightDp / 844f)
}
