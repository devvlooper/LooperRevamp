package com.looper.music.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.PlaylistArtwork

/**
 * Compatibility state holder matching `PlaylistList` (`playlist_view.dart`).
 */
data class PlaylistList(
    val playlists: List<PlaylistEntity> = emptyList(),
)

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistEntity>,
    songsById: Map<Long, SongEntity>,
    onPlaylistClick: (PlaylistEntity) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onBack: () -> Unit,
    onImportPlaylist: (() -> Unit)? = null,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    PlaylistView(
        playlists = playlists,
        songsById = songsById,
        onPlaylistClick = onPlaylistClick,
        onCreatePlaylist = onCreatePlaylist,
        onBack = onBack,
        onImportPlaylist = onImportPlaylist,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    )
}

/**
 * 1:1 port of `PlaylistView` (`lib/features/playlists/presentation/screens/playlist_view.dart`).
 */
@Composable
fun PlaylistView(
    playlists: List<PlaylistEntity>,
    songsById: Map<Long, SongEntity>,
    onPlaylistClick: (PlaylistEntity) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onBack: () -> Unit,
    onImportPlaylist: (() -> Unit)? = null,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
    var showCreateDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    val songsByPath = remember(songsById) {
        songsById.values.associateBy { it.path }
    }

    CategoryDetailWrapper(
        title = "Playlists",
        stats = "${playlists.size} ${stringResource(R.string.playlists)}",
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    ) {
        val q = CategorySearch.query()
        val filtered = remember(playlists, q) {
            playlists.filter { CategorySearch.matches(q, it.name) }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // _PlaylistActions (playlist_view.dart:L566-L597)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.s24,
                        top = AppSpacing.s12,
                        end = AppSpacing.s24,
                    ),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s10),
            ) {
                PlaylistActionButton(
                    icon = Icons.Rounded.Add,
                    label = stringResource(R.string.newPlaylist),
                    onClick = {
                        TouchHaptics.light(view)
                        showCreateDialog = true
                    },
                    modifier = Modifier.weight(1f),
                )
                if (onImportPlaylist != null) {
                    PlaylistActionButton(
                        icon = Icons.Rounded.FileUpload,
                        label = stringResource(R.string.importLabel),
                        onClick = {
                            TouchHaptics.light(view)
                            onImportPlaylist()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.s32),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = null,
                            tint = Color.Gray.copy(alpha = 0.2f),
                            modifier = Modifier.size(64.dp),
                        )
                        Spacer(Modifier.height(AppSpacing.s12))
                        Text(
                            text = stringResource(R.string.noPlaylistsYet),
                            style = AppFonts.familyStyle(
                                assets = assets,
                                familyName = AppFonts.JOST,
                                color = Color.Gray,
                                fontSize = 15.sp,
                            ),
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(
                        start = AppSpacing.s24,
                        top = AppSpacing.s20,
                        end = AppSpacing.s24,
                        bottom = 180.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s20),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s20),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    items(filtered, key = { it.id }) { playlist ->
                        val artPaths = remember(playlist.songPaths, songsByPath) {
                            playlist.songPaths.mapNotNull { path -> songsByPath[path]?.artPath }
                        }
                        PlaylistCard(
                            playlist = playlist,
                            artPaths = artPaths,
                            onClick = {
                                TouchHaptics.light(view)
                                onPlaylistClick(playlist)
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = AppColors.Grey14,
            title = { Text(stringResource(R.string.newPlaylist), color = Color.White) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text(stringResource(R.string.playlistNameHint)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreatePlaylist(trimmed)
                            newName = ""
                            showCreateDialog = false
                        }
                    },
                ) {
                    Text(stringResource(R.string.create))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun PlaylistActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val assets = LocalContext.current.assets
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(AppRadius.xl))
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.s14),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(AppSpacing.s8))
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.92f),
            ),
        )
    }
}

/**
 * 1:1 port of `PlaylistCard` (`playlist_view.dart:L430`).
 */
@Composable
fun PlaylistCard(
    playlist: PlaylistEntity,
    artPaths: List<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val assets = LocalContext.current.assets
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.lg))
            .clickable(onClick = onClick),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            PlaylistArtwork(
                artPaths = artPaths,
                customCoverPath = playlist.coverPath,
                size = maxWidth,
                cornerRadius = AppRadius.lg,
            )
        }
        Spacer(Modifier.height(AppSpacing.s8))
        Text(
            text = playlist.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                fontWeight = FontWeight.Normal,
                fontSize = 15.sp,
                color = Color.White,
            ),
        )
        Text(
            text = "${playlist.songPaths.size} ${stringResource(R.string.songs).lowercase()}",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                color = Color.Gray,
                fontSize = 12.sp,
            ),
        )
    }
}
