package com.looper.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.LooperAssetIcon

@Composable
fun PlaylistArtwork(
    artPaths: List<String?>,
    customCoverPath: String? = null,
    size: Dp = 128.dp,
    cornerRadius: Dp = AppRadius.lg,
    modifier: Modifier = Modifier,
) {
    val validPaths = artPaths.filterNotNull().filter { it.isNotBlank() }.distinct()
    val half = size / 2

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(AppColors.Grey1E),
        contentAlignment = Alignment.Center,
    ) {
        when {
            !customCoverPath.isNullOrBlank() -> {
                ArtworkBox(
                    artPath = customCoverPath,
                    contentDescription = "Playlist cover",
                    size = size,
                    cornerRadius = cornerRadius,
                )
            }
            validPaths.size >= 4 -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f)) {
                        ArtworkBox(validPaths[0], null, size = half, cornerRadius = 0.dp, modifier = Modifier.weight(1f))
                        ArtworkBox(validPaths[1], null, size = half, cornerRadius = 0.dp, modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.weight(1f)) {
                        ArtworkBox(validPaths[2], null, size = half, cornerRadius = 0.dp, modifier = Modifier.weight(1f))
                        ArtworkBox(validPaths[3], null, size = half, cornerRadius = 0.dp, modifier = Modifier.weight(1f))
                    }
                }
            }
            validPaths.isNotEmpty() -> {
                ArtworkBox(
                    artPath = validPaths.first(),
                    contentDescription = "Playlist cover",
                    size = size,
                    cornerRadius = cornerRadius,
                )
            }
            else -> {
                LooperAssetIcon(
                    assetPath = AppIcons.libraryPlaylist,
                    contentDescription = null,
                    tint = AppColors.Grey80,
                    size = size * 0.42f,
                )
            }
        }
    }
}
