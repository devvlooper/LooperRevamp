package com.looper.music.ui.screens.online

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 1:1 port of `ContentRegionTile` (`lib/features/online/presentation/online_settings_tiles.dart`).
 */
@Composable
fun ContentRegionTile(
    currentRegion: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Public, contentDescription = null, tint = Color.White)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Content Region", color = Color.White, fontSize = 15.sp)
            Text(currentRegion, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        }
    }
}

/**
 * 1:1 port of `OnlineAccountTile` (`lib/features/online/presentation/online_settings_tiles.dart`).
 */
@Composable
fun OnlineAccountTile(
    accountName: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = Color.White)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("YouTube Music Account", color = Color.White, fontSize = 15.sp)
            Text(accountName ?: "Not signed in", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        }
    }
}

/**
 * 1:1 port of `ImmersiveBackgroundTile` (`lib/features/online/presentation/online_settings_tiles.dart`).
 */
@Composable
fun ImmersiveBackgroundTile(
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!enabled) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = Color.White)
        Spacer(Modifier.width(12.dp))
        Text("Immersive Background", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(checked = enabled, onCheckedChange = onCheckedChange)
    }
}
