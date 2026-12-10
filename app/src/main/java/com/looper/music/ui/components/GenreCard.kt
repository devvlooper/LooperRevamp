package com.looper.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.motion.subtlePressScale
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.platform.TouchHaptics
import kotlin.math.abs

@Composable
fun GenreCard(
    genre: String,
    songCount: Int,
    artPath: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hapticOnTap: Boolean = false,
) {
    val view = LocalView.current
    val hue = (abs(genre.hashCode()) % 360).toFloat()
    val startColor = Color.hsl(hue, 0.70f, 0.35f)
    val endColor = Color.hsl((hue + 45f) % 360f, 0.80f, 0.18f)
    val shape = RoundedCornerShape(AppRadius.xxxl)
    val artShape = RoundedCornerShape(AppRadius.md)

    Box(
        modifier = modifier
            .width(172.dp)
            .height(127.4.dp)
            .subtlePressScale(pressedScale = 0.95f)
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.15f),
                spotColor = Color.Black.copy(alpha = 0.15f),
            )
            .clip(shape)
            .background(Brush.linearGradient(listOf(startColor, endColor)))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .clickable {
                if (hapticOnTap) TouchHaptics.light(view)
                onClick()
            },
    ) {
        if (!artPath.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 12.dp, y = 12.dp)
                    .rotate(14.32f)
                    .size(60.dp)
                    .shadow(
                        elevation = 8.dp,
                        shape = artShape,
                        ambientColor = Color.Black.copy(alpha = 0.40f),
                        spotColor = Color.Black.copy(alpha = 0.40f),
                    )
                    .clip(artShape),
            ) {
                OptimizedImage(
                    imagePath = artPath,
                    width = 60.dp,
                    height = 60.dp,
                    borderRadius = artShape,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 10.dp, y = 10.dp)
                    .rotate(14.32f)
                    .size(60.dp)
                    .clip(artShape)
                    .background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.70f),
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 56.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = genre,
                fontFamily = AppFonts.family(AppFonts.JOST),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$songCount ${stringResource(R.string.songs)}",
                fontFamily = AppFonts.family(AppFonts.JOST),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
