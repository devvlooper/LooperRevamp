package com.looper.music.ui.sheets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppColors
import kotlin.math.tan

/**
 * 85.dp x 7.dp drag handle pill in #4D4D4D (nearly square on top: 1.17.dp,
 * rounded below: 5.83.dp) that bends smoothly into a ±14° chevron as
 * [dragFraction] (0f..1f) increases during a downward drag.
 */
@Composable
fun SheetDragHandle(
    dragFraction: Float = 0f,
    modifier: Modifier = Modifier,
    color: Color = AppColors.Grey4D,
) {
    val animatedBend by animateFloatAsState(
        targetValue = dragFraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 480f, dampingRatio = 0.8f),
        label = "dragHandleBend",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 15.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (animatedBend < 0.001f) {
            Box(
                modifier = Modifier
                    .width(85.dp)
                    .height(7.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 1.17.dp,
                            topEnd = 1.17.dp,
                            bottomStart = 5.83.dp,
                            bottomEnd = 5.83.dp,
                        ),
                    )
                    .background(color),
            )
        } else {
            Canvas(
                modifier = Modifier
                    .width(85.dp)
                    .height(14.dp),
            ) {
                val strokePx = 7.dp.toPx()
                val halfW = size.width / 2f
                val centerY = size.height / 2f
                // ±14° chevron angle at full drag
                val maxAngleRad = Math.toRadians(14.0).toFloat()
                val dy = halfW * tan(maxAngleRad) * animatedBend

                drawLine(
                    color = color,
                    start = Offset(0f, centerY - dy * 0.5f),
                    end = Offset(halfW, centerY + dy * 0.5f),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(halfW, centerY + dy * 0.5f),
                    end = Offset(size.width, centerY - dy * 0.5f),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
