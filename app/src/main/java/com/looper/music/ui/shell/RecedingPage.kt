package com.looper.music.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Scales the underlying page `1f - 0.08f * t` with corner radius `28.dp * t`
 * when a modal bottom sheet opens (`t` in 0f..1f).
 */
@Composable
fun RecedingPage(
    sheetProgress: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val t = sheetProgress.coerceIn(0f, 1f)
    val scale = 1f - (0.08f * t)
    val radius = 28.dp * t

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(radius)),
    ) {
        content()
    }
}
