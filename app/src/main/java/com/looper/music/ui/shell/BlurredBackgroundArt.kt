package com.looper.music.ui.shell

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.looper.music.core.defaults.AppBackgroundMode
import com.looper.music.core.defaults.AppBlurStyle
import com.looper.music.core.navigation.RootTab
import com.looper.music.core.theme.AppDurations

fun activeDarknessForTab(tab: RootTab): Float = when (tab) {
    RootTab.Home -> 0.35f
    RootTab.Search -> 0.55f
    RootTab.Songs -> 0.72f
    RootTab.Library -> 0.72f
}

@Composable
fun BlurredBackgroundArt(
    artworkModel: Any?,
    activeTab: RootTab,
    backgroundMode: AppBackgroundMode = AppBackgroundMode.Blur,
    blurStyle: AppBlurStyle = AppBlurStyle.Classic,
    enableDynamicTheming: Boolean = true,
    keepBackgroundGradient: Boolean = true,
    blurRadius: Dp = 50.dp,
    zoom: Float = 1.04f,
    modifier: Modifier = Modifier,
) {
    if (!enableDynamicTheming && !keepBackgroundGradient) {
        Box(modifier = modifier.fillMaxSize().background(Color.Black))
        return
    }

    val primary = MaterialTheme.colorScheme.primary
    val targetDarkness = activeDarknessForTab(activeTab)
    val darkness by animateFloatAsState(
        targetValue = targetDarkness,
        animationSpec = tween(AppDurations.medium2),
        label = "bgDarkness",
    )

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(
            targetState = Pair(backgroundMode, artworkModel),
            animationSpec = tween(AppDurations.ExtraLong2), // 800ms
            label = "globalBgCrossfade",
        ) { (mode, model) ->
            when {
                mode == AppBackgroundMode.Blur && model != null -> {
                    val effectiveBlur = if (blurStyle == AppBlurStyle.Classic) blurRadius else blurRadius * 0.8f
                    AsyncImage(
                        model = model,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                            }
                            .blur(effectiveBlur),
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        primary.copy(alpha = 0.18f),
                                        Color.Black,
                                    ),
                                ),
                            ),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = darkness)),
        )
    }
}
