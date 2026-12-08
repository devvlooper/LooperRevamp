package com.looper.music.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.LooperAssetIcon
import com.looper.music.data.db.PlaylistEntity

@Composable
fun LibraryPinsPanel(
    pinnedIds: List<String>,
    playlists: List<PlaylistEntity>,
    favoritesCount: Int,
    downloadsCount: Int,
    onPinClick: (String) -> Unit,
    onOpenCustomize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (pinnedIds.isEmpty()) return
    val accent = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(AppRadius.xl))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        pinnedIds.forEach { pinId ->
            val (assetIcon, title, subtitle) = when {
                pinId == "favorites" -> Triple(AppIcons.libraryStar, "Favorites", "$favoritesCount songs")
                pinId == "downloads" -> Triple(AppIcons.appDownload, "Downloads", "$downloadsCount songs")
                pinId.startsWith("playlist:") -> {
                    val id = pinId.removePrefix("playlist:").toLongOrNull()
                    val pl = playlists.firstOrNull { it.id == id }
                    Triple(AppIcons.libraryPlaylist, pl?.name ?: "Playlist", "${pl?.songIds?.size ?: 0} songs")
                }
                else -> Triple(null, pinId, "")
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onPinClick(pinId) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (assetIcon != null) {
                    LooperAssetIcon(
                        assetPath = assetIcon,
                        contentDescription = null,
                        tint = accent,
                        size = AppIcons.miniPlayerIcon,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                    }
                }
                LooperAssetIcon(
                    assetPath = AppIcons.settingsChevron,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.40f),
                    size = AppIcons.sizeSmall,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizeLibrarySheet(
    pinnedIds: List<String>,
    playlists: List<PlaylistEntity>,
    onTogglePin: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141414),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(
                text = "Customize Library",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Spacer(Modifier.height(12.dp))

            val candidates = buildList {
                add("favorites" to "Favorites")
                add("downloads" to "Downloads")
                playlists.forEach { add("playlist:${it.id}" to it.name) }
            }

            candidates.forEach { (id, label) ->
                val isPinned = id in pinnedIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onTogglePin(id) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = label,
                        fontSize = 15.sp,
                        color = Color.White,
                    )
                    Switch(
                        checked = isPinned,
                        onCheckedChange = { onTogglePin(id) },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
