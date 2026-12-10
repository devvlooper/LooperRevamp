package com.looper.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.looper.music.R
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.utils.Motion

@Composable
fun SongFavoriteButton(
    isFavorite: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = Motion.reducedOf()
    val durationMs = if (reduced) AppDurations.short2 else 160
    val label = stringResource(R.string.toggleFavorite)

    IconButton(
        onClick = onToggle,
        modifier = modifier.size(width = 32.dp, height = 36.dp),
    ) {
        AnimatedContent(
            targetState = isFavorite,
            transitionSpec = {
                val enter = if (targetState) {
                    if (reduced) {
                        fadeIn(tween(durationMs, easing = AppCurves.emphasized))
                    } else {
                        scaleIn(
                            initialScale = 0.85f,
                            animationSpec = tween(durationMs, easing = AppCurves.emphasized),
                        ) + fadeIn(tween(durationMs))
                    }
                } else {
                    fadeIn(tween(0))
                }
                enter togetherWith fadeOut(tween(0))
            },
            label = "songFavoriteStar",
        ) { fav ->
            Icon(
                imageVector = if (fav) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = label,
                modifier = Modifier.size(18.dp),
                tint = if (fav) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.5f),
            )
        }
    }
}
