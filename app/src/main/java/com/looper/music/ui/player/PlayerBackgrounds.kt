package com.looper.music.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.looper.music.core.theme.AppCurves
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.OptimizedImage

/**
 * 1:1 port of `CoverSwipe` (`lib/ui/android/player/expanded/player_backgrounds.dart`).
 */
typealias CoverSwipe = (deltaX: Float) -> Unit

/**
 * 1:1 port of `PlayerGradientBackground` (`lib/ui/android/player/expanded/player_backgrounds.dart`).
 */
@Composable
fun PlayerGradientBackground(
    darkness: Float,
    animated: Boolean = false,
    paletteColors: List<Color> = emptyList(),
    modifier: Modifier = Modifier,
) {
    if (animated) {
        AnimatedPlayerGradient(
            primaryColor = paletteColors.getOrElse(0) { MaterialTheme.colorScheme.primary },
            secondaryColor = paletteColors.getOrElse(1) { MaterialTheme.colorScheme.secondary },
            darkness = darkness,
            modifier = modifier,
        )
        return
    }
    val scheme = MaterialTheme.colorScheme
    val topColor by animateColorAsState(
        targetValue = scheme.primary.copy(alpha = 0.62f).compositeOver(scheme.surface),
        animationSpec = tween(600, easing = AppCurves.standard),
        label = "playerGradTop",
    )
    val midColor by animateColorAsState(
        targetValue = scheme.primary.copy(alpha = 0.38f).compositeOver(scheme.surface),
        animationSpec = tween(600, easing = AppCurves.standard),
        label = "playerGradMid",
    )
    val endColor by animateColorAsState(
        targetValue = scheme.primary.copy(alpha = 0.22f).compositeOver(scheme.surface),
        animationSpec = tween(600, easing = AppCurves.standard),
        label = "playerGradEnd",
    )

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to topColor,
                            0.5f to midColor,
                            1.0f to endColor,
                        ),
                    ),
                ),
        )
        if (darkness > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = darkness.coerceIn(0f, 1f))),
            )
        }
    }
}

/**
 * 1:1 port of `ForegroundAlbumArt` (`lib/ui/android/player/expanded/player_backgrounds.dart`).
 */
@Composable
fun ForegroundAlbumArt(
    song: SongEntity?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f),
    ) {
        OptimizedImage(
            imagePath = song?.artPath,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * 1:1 port of `ImmersiveHeroArt` (`lib/ui/android/player/expanded/player_backgrounds.dart`).
 */
@Composable
fun ImmersiveHeroArt(
    song: SongEntity?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        OptimizedImage(
            imagePath = song?.artPath,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * 1:1 port of `CoverSwipeCarousel` (`lib/ui/android/player/expanded/player_backgrounds.dart`).
 */
@Composable
fun CoverSwipeCarousel(
    song: SongEntity?,
    onSwipe: CoverSwipe? = null,
    modifier: Modifier = Modifier,
    content: @Composable (SongEntity?) -> Unit = { ForegroundAlbumArt(song = it) },
) {
    Box(modifier = modifier) {
        content(song)
    }
}
