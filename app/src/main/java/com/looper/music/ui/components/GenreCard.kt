package com.looper.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.LooperAssetIcon
import kotlin.math.abs

@Composable
fun GenreCard(
    genre: String,
    songCount: Int,
    artPath: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hue = (abs(genre.hashCode()) % 360).toFloat()
    val c1 = Color.hsl(hue, 0.70f, 0.35f)
    val c2 = Color.hsl((hue + 45f) % 360f, 0.80f, 0.18f)
    val shape = RoundedCornerShape(AppRadius.xxxl)

    Box(
        modifier = modifier
            .width(172.dp)
            .height(127.4.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(c1, c2)))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Text(
            text = genre,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(end = 36.dp),
        )
        Text(
            text = "$songCount songs",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.align(Alignment.BottomStart),
        )
        if (!artPath.isNullOrBlank()) {
            ArtworkBox(
                artPath = artPath,
                contentDescription = genre,
                size = 60.dp,
                cornerRadius = AppRadius.md,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 12.dp, y = 12.dp)
                    .rotate(14.32f),
            )
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 10.dp, y = 10.dp)
                    .rotate(14.32f)
                    .size(60.dp)
                    .clip(RoundedCornerShape(AppRadius.md))
                    .background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                LooperAssetIcon(
                    assetPath = AppIcons.songs,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.40f),
                    size = 28.dp,
                )
            }
        }
    }
}
