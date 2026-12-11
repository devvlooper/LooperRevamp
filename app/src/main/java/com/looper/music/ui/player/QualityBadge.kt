package com.looper.music.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.data.db.SongEntity
import kotlin.math.PI
import kotlin.math.sin

enum class QualityTier(val label: String) {
    DSD("DSD"),
    HI_RES("HI-RES"),
    LOSSLESS("LOSSLESS"),
    HIGH("HIGH"),
    STANDARD("AAC / MP3"),
}

fun resolveQualityTier(song: SongEntity): QualityTier {
    val ext = song.filePath.substringAfterLast('.', "").uppercase()
    if (ext in setOf("DSF", "DFF", "DSD")) return QualityTier.DSD
    val isLossless = ext in setOf("FLAC", "WAV", "AIFF", "AIF", "ALAC", "WV", "APE")
    if (isLossless) {
        return if ((song.sampleRate ?: 0) > 48_000 || (song.bitDepth ?: 0) >= 24) {
            QualityTier.HI_RES
        } else {
            QualityTier.LOSSLESS
        }
    }
    val br = song.bitrate ?: 0
    if ((ext == "OPUS" && br >= 128) || br >= 192) return QualityTier.HIGH
    return QualityTier.STANDARD
}

@Composable
fun QualityBadge(
    song: SongEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tier = resolveQualityTier(song)
    val badgeColor = when (tier) {
        QualityTier.DSD, QualityTier.HI_RES -> Color(0xFFF5C451)
        QualityTier.LOSSLESS -> Color(0xFFB9D7EA)
        QualityTier.HIGH -> MaterialTheme.colorScheme.primary
        QualityTier.STANDARD -> Color.White.copy(alpha = 0.72f)
    }

    val specParts = buildList {
        add(tier.label)
        song.bitDepth?.let { if (it > 0) add("${it}-bit") }
        song.sampleRate?.let { if (it > 0) add("${it / 1000f}kHz".replace(".0kHz", "kHz")) }
    }.joinToString(" · ")

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(100.dp))
            .background(badgeColor.copy(alpha = 0.14f))
            .border(0.8.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(100.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        QualityRibbonIcon(color = badgeColor, modifier = Modifier.size(14.dp))
        Text(
            text = specParts,
            color = badgeColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * 1:1 port of `QualityInfo` (`lib/ui/widgets/player/quality_badge.dart`).
 */
data class QualityInfo(
    val tier: QualityTier,
    val codec: String? = null,
    val bitsPerSample: Int = 0,
    val sampleRate: Int = 0,
    val bitrate: Int = 0,
    val channels: Int = 0,
)

@Composable
fun QualityRibbonIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
        listOf(0.28f, 0.50f, 0.72f).forEachIndexed { idx, yFrac ->
            val path = Path()
            val cy = h * yFrac
            val amp = h * 0.12f
            for (s in 0..16) {
                val u = s / 16f
                val x = u * w
                val y = cy + sin((u * 2f * PI + idx * 0.8).toFloat()) * amp
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = color, style = stroke)
        }
    }
}
