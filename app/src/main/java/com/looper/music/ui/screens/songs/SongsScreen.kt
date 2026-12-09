package com.looper.music.ui.screens.songs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.looper.music.ui.sheets.AppMenuCard
import com.looper.music.ui.sheets.AppMenuSheet
import com.looper.music.ui.sheets.AppMenuTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.SongSortOption
import com.looper.music.core.motion.SubtleZoomSwap
import com.looper.music.core.motion.subtlePressScale
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.LooperAssetIcon
import com.looper.music.core.theme.AppRadius
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.MainViewModel
import com.looper.music.ui.components.EnrichmentIndicator
import com.looper.music.ui.components.FastScroller
import com.looper.music.ui.components.LargeTabHeader
import com.looper.music.ui.components.SongRow
import com.looper.music.ui.components.TabHeaderFade

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongsScreen(
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenSongInfo: (SongEntity) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val songs by viewModel.songs.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val scanProgress by viewModel.scanProgress.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val fabHideThresholdPx = with(density) { 50.dp.toPx() }
    val showShuffleFab by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= fabHideThresholdPx
        }
    }
    val showHeaderFade by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12
        }
    }

    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    val inSelectionMode = selectedIds.isNotEmpty()
    var showSortSheet by remember { mutableStateOf(false) }

    val accent = MaterialTheme.colorScheme.primary

    val tabBg = if (settings.enableDynamicTheming || settings.keepBackgroundGradient) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.surface
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tabBg),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SubtleZoomSwap(
                targetState = inSelectionMode,
                durationMs = AppDurations.Short4,
                enterScale = 0.975f,
                exitScale = 1.015f,
                label = "songsHeaderSelectionSwap",
            ) { selecting ->
                if (selecting) {
                    MultiSelectBar(
                        selectedCount = selectedIds.size,
                        onClose = { selectedIds = emptySet() },
                        onSelectAll = { selectedIds = songs.map { it.id }.toSet() },
                        onFavoriteSelected = {
                            songs.filter { it.id in selectedIds }.forEach { viewModel.toggleFavorite(it) }
                            selectedIds = emptySet()
                        },
                        onAddToPlaylist = {
                            val picked = songs.filter { it.id in selectedIds }
                            if (picked.isNotEmpty()) {
                                viewModel.createPlaylist("Mix (${picked.size})", picked)
                            }
                            selectedIds = emptySet()
                        },
                        onShareSelected = { selectedIds = emptySet() },
                        onDeleteSelected = { selectedIds = emptySet() },
                    )
                } else {
                    LargeTabHeader(
                        eyebrow = "All",
                        title = "Songs",
                        navbarStyle = settings.navbarStyle,
                        profilePhotoPath = null,
                        onSearchClick = onOpenSearch,
                        onProfileClick = onOpenSettings,
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 140.dp),
                ) {
                    item(key = "list_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${songs.size} Songs",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.65f),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .subtlePressScale(pressedScale = 0.92f)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .clickable { showSortSheet = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FilterList,
                                        contentDescription = "Sort",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            if (scanProgress.isScanning) {
                                Spacer(Modifier.height(8.dp))
                                EnrichmentIndicator(
                                    isActive = true,
                                    processed = scanProgress.scannedCount,
                                    total = scanProgress.totalCount,
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                )
                            }
                        }
                    }

                    items(songs, key = { it.id }) { song ->
                        val isSelected = song.id in selectedIds
                        SongRow(
                            song = song,
                            isCurrent = playbackState.currentSong?.id == song.id,
                            isPlaying = playbackState.isPlaying && playbackState.currentSong?.id == song.id,
                            isSelected = isSelected,
                            onClick = {
                                if (inSelectionMode) {
                                    selectedIds = if (isSelected) selectedIds - song.id else selectedIds + song.id
                                } else {
                                    viewModel.playSong(song, songs)
                                }
                            },
                            onLongClick = {
                                selectedIds = if (isSelected) selectedIds - song.id else selectedIds + song.id
                            },
                            onArtistClick = {
                                song.artist?.takeIf { it.isNotBlank() }?.let(onOpenArtist)
                            },
                            onFavoriteClick = { viewModel.toggleFavorite(song) },
                            onMoreClick = { onOpenSongInfo(song) },
                        )
                    }
                }

                TabHeaderFade(
                    visible = showHeaderFade,
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                FastScroller(
                    listState = listState,
                    itemCount = songs.size,
                    labelForIndex = { idx ->
                        val s = songs.getOrNull(idx)
                        when (settings.songSortOption) {
                            SongSortOption.MostPlayed -> s?.playCount?.toString() ?: "0"
                            SongSortOption.ArtistAZ -> s?.artist?.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                            SongSortOption.AlbumAZ -> s?.album?.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                            else -> s?.title?.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                        }
                    },
                )

                // 48x48 blurred Shuffle FAB
                androidx.compose.animation.AnimatedVisibility(
                    visible = showShuffleFab && songs.isNotEmpty() && !inSelectionMode,
                    enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 2 },
                    exit = fadeOut(tween(300)) + slideOutVertically(tween(300)) { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 40.dp, bottom = 128.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .subtlePressScale(pressedScale = 0.92f)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .clickable {
                                val shuffled = songs.shuffled()
                                if (shuffled.isNotEmpty()) {
                                    viewModel.playSong(shuffled.first(), shuffled)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        LooperAssetIcon(
                            assetPath = AppIcons.shuffleHome,
                            contentDescription = "Shuffle all",
                            tint = accent,
                            size = 22.dp,
                        )
                    }
                }
            }
        }
    }

    if (showSortSheet) {
        AppMenuSheet(
            onDismissRequest = { showSortSheet = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Sort Songs",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppMenuTheme.PrimaryText,
                )
                IconButton(
                    onClick = {
                        viewModel.setSongSort(settings.songSortOption, !settings.sortAscending)
                    },
                ) {
                    Icon(
                        imageVector = if (settings.sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = "Toggle ascending/descending",
                        tint = accent,
                    )
                }
            }
            SongSortOption.entries.forEach { option ->
                val isSelected = option == settings.songSortOption
                AppMenuCard(
                    onClick = {
                        viewModel.setSongSort(option, settings.sortAscending)
                        showSortSheet = false
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = option.name.replace(Regex("([A-Z])"), " $1").trim(),
                            fontSize = 15.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) accent else AppMenuTheme.PrimaryText,
                        )
                        if (isSelected) {
                            LooperAssetIcon(AppIcons.settingsCheck, contentDescription = null, tint = accent, size = AppIcons.sizeSmall)
                        }
                    }
                }
            }
        }
    }
}
