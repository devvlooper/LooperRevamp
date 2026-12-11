package com.looper.music.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.looper.music.ui.shaders.AmbientFluidBackground

/**
 * 1:1 port of `FluidFallbackMode` (`lib/ui/widgets/player/fluid_background.dart`).
 */
enum class FluidFallbackMode {
    Dark,
    Light,
    Auto,
}

/**
 * 1:1 port of `FluidBackground` (`lib/ui/widgets/player/fluid_background.dart`).
 * Renders the AGSL ambient noise-blur background and overlays [content].
 */
@Composable
fun FluidBackground(
    paletteColors: List<Color>,
    overlayDarken: Float = 0.10f,
    animate: Boolean = false,
    fallbackMode: FluidFallbackMode = FluidFallbackMode.Auto,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val fallback = when (fallbackMode) {
        FluidFallbackMode.Light -> listOf(Color(0xFFE0E0E8), Color(0xFFC8C8D6))
        FluidFallbackMode.Dark, FluidFallbackMode.Auto -> listOf(Color(0xFF141418), Color(0xFF0A0A0D))
    }
    val primaryColor = paletteColors.getOrElse(0) { fallback[0] }
    val secondaryColor = paletteColors.getOrElse(1) { fallback[1] }

    Box(modifier = modifier.fillMaxSize()) {
        AmbientFluidBackground(
            primaryColor = primaryColor,
            secondaryColor = secondaryColor,
            animate = animate,
            darkness = overlayDarken,
            modifier = Modifier.fillMaxSize(),
        )
        content()
    }
}
