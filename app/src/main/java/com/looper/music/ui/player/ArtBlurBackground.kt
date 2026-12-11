package com.looper.music.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.core.navigation.RootTab
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.shell.BlurredBackgroundArt

/**
 * 1:1 port of `ArtBlurStyle` (`lib/ui/android/player/expanded/art_blur_background.dart`).
 */
enum class ArtBlurStyle {
    Classic,
    Studio,
    Vista,
    Expressive;

    companion object {
        fun fromSetting(value: String?): ArtBlurStyle? = when (value?.lowercase()) {
            "classic" -> Classic
            "studio" -> Studio
            "vista" -> Vista
            "expressive" -> Expressive
            else -> null
        }

        fun nativeFor(style: PlayerStyle): ArtBlurStyle = when {
            style == PlayerStyle.Vista -> Vista
            style == PlayerStyle.M3Wavy ||
                style == PlayerStyle.M3Scallop ||
                style == PlayerStyle.M3Clover ||
                style == PlayerStyle.M3Burst -> Expressive
            style == PlayerStyle.Classic -> Classic
            else -> Studio
        }
    }
}

/**
 * 1:1 port of `ArtBlurBackground` (`lib/ui/android/player/expanded/art_blur_background.dart`).
 */
@Composable
fun ArtBlurBackground(
    song: SongEntity?,
    style: ArtBlurStyle,
    darkness: Float = 0f,
    classicZoom: Float = 1.08f,
    accent: Color = Color(0xFF9E7BFF),
    useAccent: Boolean = true,
    modifier: Modifier = Modifier,
) {
    when (style) {
        ArtBlurStyle.Classic -> Box(modifier = modifier.fillMaxSize()) {
            BlurredBackgroundArt(
                artworkModel = song?.artPath,
                activeTab = RootTab.Home,
                zoom = classicZoom,
            )
            if (darkness > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = darkness.coerceIn(0f, 1f))),
                )
            }
        }
        ArtBlurStyle.Studio -> Box(modifier = modifier.fillMaxSize()) {
            BlurredBackgroundArt(
                artworkModel = song?.artPath,
                activeTab = RootTab.Home,
                blurRadius = 50.dp,
            )
        }
        ArtBlurStyle.Vista -> Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            if (!song?.artPath.isNullOrBlank()) {
                BlurredBackgroundArt(
                    artworkModel = song?.artPath,
                    activeTab = RootTab.Home,
                    saturation = 0.35f,
                )
            }
        }
        ArtBlurStyle.Expressive -> {
            val palette = M3StylePalette.fromAccent(accent, useAccent = useAccent)
            val glowColor by animateColorAsState(
                targetValue = palette.glow,
                animationSpec = tween(durationMillis = 600, easing = AppCurves.standard),
                label = "artBlurExpressiveGlow",
            )
            val surfaceColor by animateColorAsState(
                targetValue = palette.surface,
                animationSpec = tween(durationMillis = 600, easing = AppCurves.standard),
                label = "artBlurExpressiveSurface",
            )
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(AppColors.Grey08),
            ) {
                BlurredBackgroundArt(
                    artworkModel = song?.artPath,
                    activeTab = RootTab.Home,
                    blurRadius = 50.dp,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(glowColor, Color.Transparent),
                                center = Offset(0.5f, 0.24f),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.05f),
                                    0.74f to surfaceColor,
                                    1.0f to surfaceColor,
                                ),
                            ),
                        ),
                )
            }
        }
    }
}
