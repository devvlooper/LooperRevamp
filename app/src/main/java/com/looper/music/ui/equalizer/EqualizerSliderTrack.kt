package com.looper.music.ui.equalizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.platform.TouchHaptics
import kotlin.math.abs
import kotlin.math.min

private val BandLabels = listOf(
    "65", "92", "131", "185", "262", "370", "523", "740", "1k",
    "1.4k", "2k", "2.9k", "4.1k", "5.9k", "8.3k", "11.7k", "16.6k", "20k",
)

/**
 * Single vertical custom-drawn band slider (-20..+20 dB) with 18x18 white thumb & 6.dp active track.
 */
@Composable
fun EqualizerSliderTrack(
    gain: Double,
    enabled: Boolean,
    onChanged: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val padPx = with(LocalDensity.current) { 8.dp.toPx() }
    val clamped = gain.coerceIn(-20.0, 20.0)
    val percent = ((clamped + 20.0) / 40.0).toFloat().coerceIn(0f, 1f)

    fun handleY(y: Float, height: Float) {
        if (!enabled || height <= padPx * 2f) return
        val trackHeight = (height - padPx * 2f).coerceAtLeast(1f)
        val dragY = (y - padPx).coerceIn(0f, trackHeight)
        val newPercent = (1f - (dragY / trackHeight)).coerceIn(0f, 1f)
        var newGain = (newPercent * 40.0) - 20.0
        if (abs(newGain) < 0.8) {
            newGain = 0.0
        }
        onChanged(newGain)
    }

    Box(
        modifier = modifier
            .width(32.dp)
            .fillMaxHeight()
            .alpha(if (enabled) 1f else 0.35f)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    TouchHaptics.tick(context)
                    handleY(offset.y, size.height.toFloat())
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        TouchHaptics.selection(context)
                        handleY(offset.y, size.height.toFloat())
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        handleY(change.position.y, size.height.toFloat())
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.width(32.dp).fillMaxHeight()) {
            val pad = 8.dp.toPx()
            val trackHeight = (size.height - pad * 2f).coerceAtLeast(1f)
            val centerX = size.width / 2f
            val centerY = pad + trackHeight * 0.5f
            val thumbY = pad + (1f - percent) * trackHeight

            // Background pill (4.dp wide)
            val bgWidth = 4.dp.toPx()
            drawRoundRect(
                color = Color.White.copy(alpha = 0.08f),
                topLeft = Offset(centerX - bgWidth / 2f, pad),
                size = Size(bgWidth, trackHeight),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )

            // Center zero line
            drawLine(
                color = Color.White.copy(alpha = 0.30f),
                start = Offset(centerX - 7.dp.toPx(), centerY),
                end = Offset(centerX + 7.dp.toPx(), centerY),
                strokeWidth = 1.5.dp.toPx(),
            )

            // Active fill from center (6.dp wide)
            val activeWidth = 6.dp.toPx()
            val topY = min(thumbY, centerY)
            val fillHeight = abs(thumbY - centerY).coerceAtLeast(1.dp.toPx())
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(centerX - activeWidth / 2f, topY),
                size = Size(activeWidth, fillHeight),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )

            // 18x18 white thumb
            drawCircle(
                color = Color.White,
                radius = 9.dp.toPx(),
                center = Offset(centerX, thumbY),
            )
        }
    }
}

/**
 * Horizontal scrollable row of 18 vertical band sliders (18 * 44.dp = 792.dp wide x 260.dp tall)
 * with frequency labels (`65..20k`) and live dB badges.
 */
@Composable
fun EqualizerBandsRow(
    gains: List<Double>,
    enabled: Boolean,
    onBandChanged: (Int, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(260.dp)
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.Start,
    ) {
        for (i in 0 until 18) {
            val gain = gains.getOrElse(i) { 0.0 }.coerceIn(-20.0, 20.0)
            Column(
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            color = if (abs(gain) >= 0.05) Color.White.copy(alpha = 0.12f) else Color.Transparent,
                            shape = RoundedCornerShape(AppRadius.xs),
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = if (gain >= 0) "+${"%.1f".format(gain)}" else "%.1f".format(gain),
                        color = if (abs(gain) >= 0.05) Color.White else Color.White.copy(alpha = 0.45f),
                        fontFamily = AppFonts.family(AppFonts.JOST),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(4.dp))
                EqualizerSliderTrack(
                    gain = gain,
                    enabled = enabled,
                    onChanged = { onBandChanged(i, it) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = BandLabels[i],
                    color = Color.White.copy(alpha = 0.55f),
                    fontFamily = AppFonts.family(AppFonts.JOST),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}
