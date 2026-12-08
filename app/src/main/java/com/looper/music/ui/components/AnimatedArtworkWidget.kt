package com.looper.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import com.looper.music.features.artwork.AnimatedArtwork

/**
 * Displays static artwork via [ArtworkBox] and seamlessly crossfades to
 * [MotionArtworkHost] when [animatedArtwork] has motion media available.
 */
@Composable
fun AnimatedArtworkWidget(
    artPath: String?,
    modifier: Modifier = Modifier,
    animatedArtwork: AnimatedArtwork? = null,
    preferTall: Boolean = false,
    enabled: Boolean = true,
    isPlaying: Boolean = true,
    audioPositionMs: Long = -1L,
    shape: Shape = RectangleShape,
    contentDescription: String? = null,
) {
    val motionUrl = if (enabled && animatedArtwork?.hasMotion == true) {
        if (preferTall) animatedArtwork.bestTallMedia else animatedArtwork.bestSquareMedia
    } else {
        null
    }
    val isYoutubeVideo = animatedArtwork?.key?.startsWith("ytv:") == true
    var firstFrameReady by remember(motionUrl) { mutableStateOf(false) }

    Box(modifier = modifier.clip(shape)) {
        ArtworkBox(
            artPath = artPath ?: animatedArtwork?.stillUrl,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
        )

        if (!motionUrl.isNullOrBlank()) {
            AnimatedVisibility(
                visible = firstFrameReady,
                enter = fadeIn(animationSpec = tween(durationMillis = 360)),
                exit = fadeOut(animationSpec = tween(durationMillis = 220)),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Kept inside AnimatedVisibility so alpha fades smoothly once first frame is ready
            }
            MotionArtworkHost(
                mediaUrl = motionUrl,
                modifier = Modifier.fillMaxSize(),
                isPlaying = isPlaying,
                isYoutubeVideo = isYoutubeVideo,
                audioPositionMs = audioPositionMs,
                onFirstFrameRendered = { firstFrameReady = true },
            )
        }
    }
}
