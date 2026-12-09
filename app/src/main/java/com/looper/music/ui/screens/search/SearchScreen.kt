package com.looper.music.ui.screens.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.motion.SubtleZoomSwap
import com.looper.music.core.motion.subtlePressScale
import com.looper.music.core.navigation.CollectionType
import com.looper.music.core.theme.AppDurations
import com.looper.music.ui.MainViewModel

@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    onOpenCollection: (CollectionType, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val query by viewModel.searchQuery.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val songs by viewModel.songs.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val onlineTracks by viewModel.onlineSearchResults.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()

    var recentLocal by remember { mutableStateOf(listOf<String>()) }

    val prompts = remember(artists, songs) {
        buildList {
            add("Search songs")
            artists.firstOrNull()?.let { add("Find ${it.name}") }
            songs.firstOrNull()?.let { add("Play ${it.title}") }
            add("Explore albums")
        }
    }

    val tabBg = if (settings.enableDynamicTheming || settings.keepBackgroundGradient) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tabBg)
            .statusBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            TypingTitle(prompts = prompts)
        }

        // 58.dp pill TextField
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .height(58.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White.copy(alpha = 0.055f))
                .border(0.8.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(28.dp))
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "Songs, artists, albums, lyrics...",
                        fontSize = 15.sp,
                        color = Color.White.copy(alpha = 0.38f),
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.8f),
                exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.8f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier
                        .size(20.dp)
                        .subtlePressScale(pressedScale = 0.88f)
                        .clickable { viewModel.updateSearchQuery("") },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        SubtleZoomSwap(
            targetState = query.isBlank(),
            durationMs = AppDurations.Short4,
            enterScale = 0.978f,
            exitScale = 1.015f,
            label = "searchResultsSwap",
        ) { isBlank ->
            if (isBlank) {
                SearchIdle(
                    recentLocal = recentLocal,
                    recentOnline = emptyList(),
                    onSelectQuery = { viewModel.updateSearchQuery(it) },
                    onRemoveQuery = { q -> recentLocal = recentLocal - q },
                    onClearAll = { recentLocal = emptyList() },
                )
            } else {
                SearchResults(
                    query = query,
                    songs = songs,
                    artists = artists,
                    albums = albums,
                    playlists = playlists,
                    onlineTracks = onlineTracks,
                    currentSongId = playbackState.currentSong?.id,
                    isPlaying = playbackState.isPlaying,
                    onSongClick = { song ->
                        val trimmed = query.trim()
                        if (trimmed.isNotEmpty() && trimmed !in recentLocal) {
                            recentLocal = (listOf(trimmed) + recentLocal).take(10)
                        }
                        viewModel.playSong(song, songs)
                    },
                    onFavoriteClick = { viewModel.toggleFavorite(it) },
                    onArtistClick = { onOpenCollection(CollectionType.ARTIST, it.name) },
                    onAlbumClick = { onOpenCollection(CollectionType.ALBUM, it.name) },
                    onOnlineTrackClick = { viewModel.playOnlineTrack(it) },
                )
            }
        }
    }
}
