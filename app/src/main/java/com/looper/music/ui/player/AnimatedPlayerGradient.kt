package com.looper.music.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.looper.music.ui.shaders.DitheredPlayerGradientBackground
import com.looper.music.ui.shaders.GradientAudioEnergy

/**
 * 1:1 port of `AnimatedPlayerGradient` (`lib/ui/widgets/player/player_gradient/animated_player_gradient.dart`).
 */
@Composable
fun AnimatedPlayerGradient(
    primaryColor: Color,
    secondaryColor: Color,
    darkness: Float = 0f,
    audioEnergy: GradientAudioEnergy = GradientAudioEnergy(),
    animate: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        DitheredPlayerGradientBackground(
            primaryColor = primaryColor,
            secondaryColor = secondaryColor,
            darkness = darkness,
            animate = animate,
            audioEnergy = audioEnergy,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
