package com.looper.music.ui.components

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.looper.music.core.utils.Motion

/**
 * Single-line text that scrolls horizontally when it overflows (or stays ellipsized under
 * Reduce Motion), with an optional [fadeEnd] linear gradient mask (`28.dp` default) and
 * `40.dp` gap + `3000ms` initial delay matching `scrolling_text.dart`.
 */
@Composable
fun ScrollingText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
    fadeEnd: Boolean = false,
    fadeWidth: Dp = 28.dp,
) {
    val reduced = Motion.reducedOf()
    val marqueeModifier = if (reduced) {
        Modifier
    } else {
        Modifier.basicMarquee(
            iterations = Int.MAX_VALUE,
            initialDelayMillis = 3000,
            repeatDelayMillis = 3000,
            velocity = 35.dp,
        )
    }

    val fadeModifier = if (fadeEnd && !reduced) {
        Modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val fw = fadeWidth.toPx()
                val w = size.width
                if (w > fw && fw > 0f) {
                    val stop = ((w - fw) / w).coerceIn(0f, 1f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to Color.White,
                            stop to Color.White,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
    } else {
        Modifier
    }

    Box(modifier = modifier.then(fadeModifier)) {
        Text(
            text = text,
            style = style,
            textAlign = textAlign,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .then(marqueeModifier),
        )
    }
}
