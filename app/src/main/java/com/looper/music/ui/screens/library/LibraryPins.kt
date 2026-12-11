package com.looper.music.ui.screens.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

private data class LibraryPinCandidate(
    val key: String,
    val title: String,
    val playlist: PlaylistEntity? = null,
)

@Composable
private fun PinLeading(
    candidate: LibraryPinCandidate,
    songsByPath: Map<String, SongEntity>,
) {
    when {
        candidate.key == "downloads" -> Box(
            modifier = Modifier.size(AppSpacing.s40),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(20.dp),
            )
        }
        candidate.key == "favorites" -> Box(
            modifier = Modifier.size(AppSpacing.s40),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Bookmark,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(20.dp),
            )
        }
        candidate.playlist != null -> {
            val artPaths = candidate.playlist.songPaths.mapNotNull { songsByPath[it]?.artPath }
            PlaylistArtwork(
                artPaths = artPaths,
                customCoverPath = candidate.playlist.coverPath,
                size = 40.dp,
                cornerRadius = AppRadius.md,
            )
        }
        else -> Box(
            modifier = Modifier.size(AppSpacing.s40),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryPinsPanel(
    pinnedIds: List<String>,
    playlists: List<PlaylistEntity>,
    songsByPath: Map<String, SongEntity>,
    hasDownloads: Boolean,
    onPinClick: (String) -> Unit,
    onOpenCustomize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val downloadsLabel = stringResource(R.string.downloads)
    val favoritesLabel = stringResource(R.string.favorites)
    val candidates = buildMap {
        if (hasDownloads) {
            put("downloads", LibraryPinCandidate("downloads", downloadsLabel))
        }
        put("favorites", LibraryPinCandidate("favorites", favoritesLabel))
        playlists.forEach { p ->
            put("playlist:${p.id}", LibraryPinCandidate("playlist:${p.id}", p.name, p))
        }
    }

    val pins = pinnedIds.mapNotNull { candidates[it] }
    if (pins.isEmpty()) return

    val view = LocalView.current
    val assets = LocalContext.current.assets

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = AppSpacing.s22)
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(Color.White.copy(alpha = 0.06f)),
    ) {
        pins.forEach { pin ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            TouchHaptics.light(view)
                            onPinClick(pin.key)
                        },
                        onLongClick = {
                            TouchHaptics.light(view)
                            onOpenCustomize()
                        },
                    )
                    .padding(horizontal = AppSpacing.s12, vertical = AppSpacing.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PinLeading(candidate = pin, songsByPath = songsByPath)
                Spacer(Modifier.width(AppSpacing.s14))
                Text(
                    text = pin.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(14.dp),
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
    songsByPath: Map<String, SongEntity>,
    hasDownloads: Boolean,
    onTogglePin: (String) -> Unit,
    onReorderPins: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val downloadsLabel = stringResource(R.string.downloads)
    val favoritesLabel = stringResource(R.string.favorites)
    val candidates = buildMap {
        if (hasDownloads) {
            put("downloads", LibraryPinCandidate("downloads", downloadsLabel))
        }
        put("favorites", LibraryPinCandidate("favorites", favoritesLabel))
        playlists.forEach { p ->
            put("playlist:${p.id}", LibraryPinCandidate("playlist:${p.id}", p.name, p))
        }
    }

    val pins = pinnedIds.filter { it in candidates }
    val unpinned = candidates.keys.filter { it !in pins }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppColors.Grey14,
        shape = AppRadius.sheetTop,
        dragHandle = null,
    ) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = AppSpacing.s32),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item(key = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppSpacing.s20,
                            top = AppSpacing.s20,
                            end = AppSpacing.s20,
                            bottom = AppSpacing.s4,
                        ),
                ) {
                    Text(
                        text = stringResource(R.string.customizeLibrary),
                        style = AppFonts.familyStyle(
                            assets = assets,
                            familyName = AppFonts.JOST,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    Spacer(Modifier.height(AppSpacing.s4))
                    Text(
                        text = stringResource(R.string.customizeLibraryDesc),
                        style = AppFonts.familyStyle(
                            assets = assets,
                            familyName = AppFonts.JOST,
                            color = Color.White.copy(alpha = 0.54f),
                            fontSize = 13.sp,
                        ),
                    )
                }
            }

            if (pins.isNotEmpty()) {
                item(key = "pinned_header") {
                    SectionHeader(text = stringResource(R.string.pinned))
                }
                itemsIndexed(pins, key = { _, key -> "pin_$key" }) { index, key ->
                    val candidate = candidates[key] ?: return@itemsIndexed
                    PinConfigRow(
                        candidate = candidate,
                        songsByPath = songsByPath,
                        pinned = true,
                        canMoveUp = index > 0,
                        canMoveDown = index < pins.lastIndex,
                        onToggle = {
                            TouchHaptics.selection(view)
                            onTogglePin(key)
                        },
                        onMoveUp = {
                            TouchHaptics.selection(view)
                            val next = pins.toMutableList()
                            next.add(index - 1, next.removeAt(index))
                            onReorderPins(next)
                        },
                        onMoveDown = {
                            TouchHaptics.selection(view)
                            val next = pins.toMutableList()
                            next.add(index + 1, next.removeAt(index))
                            onReorderPins(next)
                        },
                    )
                }
            }

            if (unpinned.isNotEmpty()) {
                item(key = "unpinned_header") {
                    SectionHeader(text = stringResource(R.string.pinToLibrary))
                }
                itemsIndexed(unpinned, key = { _, key -> "unpin_$key" }) { _, key ->
                    val candidate = candidates[key] ?: return@itemsIndexed
                    PinConfigRow(
                        candidate = candidate,
                        songsByPath = songsByPath,
                        pinned = false,
                        canMoveUp = false,
                        canMoveDown = false,
                        onToggle = {
                            TouchHaptics.selection(view)
                            onTogglePin(key)
                        },
                        onMoveUp = {},
                        onMoveDown = {},
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    val assets = LocalContext.current.assets
    Text(
        text = text.uppercase(),
        style = AppFonts.familyStyle(
            assets = assets,
            familyName = AppFonts.JOST,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.5.sp,
            color = Color.White.copy(alpha = 0.38f),
        ),
        modifier = Modifier.padding(
            start = AppSpacing.s20,
            top = AppSpacing.s16,
            end = AppSpacing.s20,
            bottom = AppSpacing.s4,
        ),
    )
}

@Composable
private fun PinConfigRow(
    candidate: LibraryPinCandidate,
    songsByPath: Map<String, SongEntity>,
    pinned: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val assets = LocalContext.current.assets
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = AppSpacing.s20, vertical = AppSpacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PinLeading(candidate = candidate, songsByPath = songsByPath)
        Spacer(Modifier.width(AppSpacing.s14))
        Text(
            text = candidate.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                color = Color.White,
                fontSize = 15.sp,
            ),
            modifier = Modifier.weight(1f),
        )
        if (pinned) {
            if (canMoveUp) {
                IconButton(onClick = onMoveUp, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.54f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (canMoveDown) {
                IconButton(onClick = onMoveDown, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.54f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.38f),
                modifier = Modifier.padding(AppSpacing.s8).size(18.dp),
            )
        }
        IconButton(onClick = onToggle, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = stringResource(if (pinned) R.string.unpinFromLibrary else R.string.pinToLibrary),
                tint = if (pinned) Color.White else Color.White.copy(alpha = 0.54f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
