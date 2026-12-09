package com.looper.music.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.looper.music.ui.sheets.AppMenuCard
import com.looper.music.ui.sheets.AppMenuPill
import com.looper.music.ui.sheets.AppMenuSheet
import com.looper.music.ui.sheets.AppMenuTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppColors

@Composable
fun SleepTimerClock(
    remainingMs: Long,
    totalMs: Long,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = remainingMs > 0L
    val sweep = if (active && totalMs > 0L) {
        (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) * 360f
    } else {
        0f
    }

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (active) {
            Canvas(modifier = Modifier.size(34.dp)) {
                drawArc(
                    color = Color.White.copy(alpha = 0.18f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = accentColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            val mins = ((remainingMs + 59_999L) / 60_000L).toInt()
            Text(
                text = "${mins}m",
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Bedtime,
                contentDescription = "Sleep Timer",
                tint = Color.White.copy(alpha = 0.80f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    remainingMs: Long,
    accentColor: Color,
    onSetMinutes: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var customMinutes by remember { mutableFloatStateOf(25f) }

    AppMenuSheet(
        onDismissRequest = onDismiss,
        title = "Sleep Timer",
    ) {
        if (remainingMs > 0L) {
            val mins = (remainingMs / 60_000L).toInt()
            val secs = ((remainingMs % 60_000L) / 1000L).toInt()
            Text(
                text = "Remaining: %02d:%02d".format(mins, secs),
                color = accentColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        AppMenuCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(15, 30, 45, 60).forEach { mins ->
                    AppMenuPill(
                        label = "${mins}m",
                        selected = false,
                        onClick = {
                            onSetMinutes(mins)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Text(
                text = "Custom: ${customMinutes.toInt()} minutes",
                color = AppMenuTheme.SecondaryText,
                fontSize = 13.sp,
            )
            Slider(
                value = customMinutes,
                onValueChange = { customMinutes = it },
                valueRange = 5f..120f,
            )
        }

        Button(
            onClick = {
                onSetMinutes(customMinutes.toInt())
                onDismiss()
            },
            colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Start ${customMinutes.toInt()} min timer", fontWeight = FontWeight.SemiBold)
        }

        if (remainingMs > 0L) {
            TextButton(
                onClick = {
                    onSetMinutes(0)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Turn off timer", color = AppColors.Red)
            }
        }
    }
}
