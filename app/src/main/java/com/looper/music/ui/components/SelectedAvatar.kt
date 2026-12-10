package com.looper.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.LooperAssetIcon
import java.io.File

@Composable
fun AvatarIcon(
    isOnlineMode: Boolean,
    avatarPath: String? = null,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    if (!avatarPath.isNullOrBlank()) {
        val model: Any = if (avatarPath.startsWith("http")) avatarPath else File(avatarPath)
        AsyncImage(
            model = model,
            contentDescription = "Avatar",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape),
        )
    } else {
        LooperAssetIcon(
            assetPath = if (isOnlineMode) AppIcons.songs else AppIcons.play,
            contentDescription = if (isOnlineMode) "Online Mode" else "Offline Mode",
            tint = if (isOnlineMode) accent else Color.White,
            size = size * 0.48f,
            modifier = modifier,
        )
    }
}

@Composable
fun SelectedAvatar(
    isOnlineMode: Boolean,
    avatarPath: String? = null,
    size: Dp = 42.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.20f))
            .border(
                width = 1.dp,
                color = if (isOnlineMode) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarPath.isNullOrBlank()) {
            val model: Any = if (avatarPath.startsWith("http")) avatarPath else File(avatarPath)
            AsyncImage(
                model = model,
                contentDescription = "Avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape),
            )
        } else {
            LooperAssetIcon(
                assetPath = if (isOnlineMode) AppIcons.songs else AppIcons.play,
                contentDescription = if (isOnlineMode) "Online Mode" else "Offline Mode",
                tint = if (isOnlineMode) accent else Color.White,
                size = size * 0.48f,
            )
        }
    }
}
