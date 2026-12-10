package com.looper.music.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Artwork that keeps identifying the loaded song when playback is paused.
 */
@Composable
fun SongArtwork(
    artPath: String?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    borderRadius: Shape = RectangleShape,
    placeholder: (@Composable () -> Unit)? = null,
    cacheWidth: Int? = null,
    cacheHeight: Int? = null,
    indicatorSize: Dp = 24.dp,
    showIndicator: Boolean = true,
) {
    Box(modifier = modifier.size(size)) {
        OptimizedImage(
            imagePath = artPath,
            width = size,
            height = size,
            borderRadius = borderRadius,
            placeholder = placeholder,
            cacheWidth = cacheWidth,
            cacheHeight = cacheHeight,
        )
        if (showIndicator && isCurrent) {
            SongPlaybackOverlay(
                isPlaying = isPlaying,
                indicatorSize = indicatorSize,
            )
        }
    }
}
