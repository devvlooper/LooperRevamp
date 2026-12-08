package com.looper.music.ui.screens.songs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.LooperAssetIcon

@Composable
fun MultiSelectBar(
    selectedCount: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onFavoriteSelected: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF141414))
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            LooperAssetIcon(AppIcons.close, contentDescription = "Close selection", tint = Color.White, size = AppIcons.sizeSmall)
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = "$selectedCount selected",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            IconButton(onClick = onSelectAll) {
                Icon(Icons.Rounded.SelectAll, contentDescription = "Select all", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onFavoriteSelected) {
                LooperAssetIcon(AppIcons.heart, contentDescription = "Favorite selected", tint = accent, size = AppIcons.miniPlayerIcon)
            }
            IconButton(onClick = onAddToPlaylist) {
                LooperAssetIcon(AppIcons.menuPlaylist, contentDescription = "Add to playlist", tint = Color.White, size = AppIcons.miniPlayerIcon)
            }
            IconButton(onClick = onShareSelected) {
                LooperAssetIcon(AppIcons.menuShare, contentDescription = "Share selected", tint = Color.White, size = AppIcons.miniPlayerIcon)
            }
            IconButton(onClick = { showDeleteConfirm = true }) {
                LooperAssetIcon(AppIcons.menuDelete, contentDescription = "Delete selected", tint = Color(0xFFFF5252), size = AppIcons.miniPlayerIcon)
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete $selectedCount songs?") },
            text = { Text("This will remove the selected audio files from your device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteSelected()
                    },
                ) {
                    Text("Delete", color = Color(0xFFFF5252))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
