package com.looper.music.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppRadius
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.features.online.OnlineTrack
import com.looper.music.ui.components.ArtworkBox
import com.looper.music.ui.components.GenreCard
import com.looper.music.ui.components.SongRow

enum class SearchKind(val label: String) {
    All("All"),
    Songs("Songs"),
    Artists("Artists"),
    Albums("Albums"),
    Playlists("Playlists"),
    Genres("Genres"),
}

fun songSearchScore(song: SongEntity, query: String): Int {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return 0
    val title = song.title.lowercase()
    val artist = song.artist?.lowercase().orEmpty()
    val album = song.album?.lowercase().orEmpty()
    return when {
        title == q -> 100
        title.startsWith(q) -> 90
        title.contains(q) -> 80
        artist.contains(q) || album.contains(q) -> 30
        else -> 0
    }
}

fun highlightMatch(text: String, query: String, accent: Color): AnnotatedString {
    val q = query.trim()
    if (q.isEmpty()) return AnnotatedString(text)
    val idx = text.indexOf(q, ignoreCase = true)
    if (idx < 0) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text.substring(0, idx))
        pushStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold))
        append(text.substring(idx, idx + q.length))
        pop()
        append(text.substring(idx + q.length))
    }
}

@Composable
fun SearchResults(
    query: String,
    songs: List<SongEntity>,
    artists: List<ArtistEntity>,
    albums: List<AlbumEntity>,
    playlists: List<PlaylistEntity>,
    onlineTracks: List<OnlineTrack>,
    currentSongId: Long?,
    isPlaying: Boolean,
    onSongClick: (SongEntity) -> Unit,
    onFavoriteClick: (SongEntity) -> Unit,
    onArtistClick: (ArtistEntity) -> Unit,
    onAlbumClick: (AlbumEntity) -> Unit,
    onOnlineTrackClick: (OnlineTrack) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    var selectedKind by remember { mutableStateOf(SearchKind.All) }

    val scoredSongs = remember(query, songs) {
        songs.map { it to songSearchScore(it, query) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
    }
    val matchedArtists = remember(query, artists) {
        artists.filter { it.name.contains(query, ignoreCase = true) }
    }
    val matchedAlbums = remember(query, albums) {
        albums.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.artist?.contains(query, ignoreCase = true) == true
        }
    }
    val matchedPlaylists = remember(query, playlists) {
        playlists.filter { it.name.contains(query, ignoreCase = true) }
    }
    val matchedGenres = remember(query, songs) {
        songs.groupBy { it.genre?.takeIf { g -> g.isNotBlank() } ?: "Other" }
            .entries
            .filter { it.key.contains(query, ignoreCase = true) }
            .map { it.key to it.value }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // _KindChips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchKind.entries.forEach { kind ->
                val isSelected = kind == selectedKind
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(AppRadius.full))
                        .background(if (isSelected) accent else Color.White.copy(alpha = 0.08f))
                        .clickable { selectedKind = kind }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = kind.label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) Color.Black else Color.White.copy(alpha = 0.80f),
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 140.dp),
        ) {
            if (selectedKind == SearchKind.All) {
                scoredSongs.firstOrNull()?.let { topSong ->
                    item(key = "top_result") {
                        TopResultCard(
                            song = topSong,
                            query = query,
                            accent = accent,
                            onClick = { onSongClick(topSong) },
                        )
                    }
                }
            }

            if (selectedKind == SearchKind.All || selectedKind == SearchKind.Songs) {
                val displaySongs = if (selectedKind == SearchKind.All) scoredSongs.take(5) else scoredSongs
                items(displaySongs, key = { "song_${it.id}" }) { song ->
                    SongRow(
                        song = song,
                        isCurrent = song.id == currentSongId,
                        isPlaying = isPlaying && song.id == currentSongId,
                        highlightedTitle = highlightMatch(song.title, query, accent),
                        onClick = { onSongClick(song) },
                        onFavoriteClick = { onFavoriteClick(song) },
                    )
                }
            }

            if ((selectedKind == SearchKind.All || selectedKind == SearchKind.Artists) && matchedArtists.isNotEmpty()) {
                item(key = "artists_strip") {
                    Text(
                        text = "Artists",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(matchedArtists, key = { it.name }) { artist ->
                            Column(
                                modifier = Modifier
                                    .width(84.dp)
                                    .clickable { onArtistClick(artist) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                ArtworkBox(
                                    artPath = artist.artPath,
                                    contentDescription = artist.name,
                                    size = 80.dp,
                                    cornerRadius = 40.dp,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = artist.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }

            if ((selectedKind == SearchKind.All || selectedKind == SearchKind.Albums) && matchedAlbums.isNotEmpty()) {
                item(key = "albums_strip") {
                    Text(
                        text = "Albums",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(matchedAlbums, key = { it.id }) { album ->
                            Column(
                                modifier = Modifier
                                    .width(124.dp)
                                    .clickable { onAlbumClick(album) },
                            ) {
                                ArtworkBox(
                                    artPath = album.artPath,
                                    contentDescription = album.name,
                                    size = 124.dp,
                                    cornerRadius = 24.8.dp,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = album.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            if ((selectedKind == SearchKind.All || selectedKind == SearchKind.Genres) && matchedGenres.isNotEmpty()) {
                item(key = "genres_strip") {
                    Text(
                        text = "Genres",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(matchedGenres, key = { it.first }) { (genre, gSongs) ->
                            GenreCard(
                                genre = genre,
                                songCount = gSongs.size,
                                artPath = gSongs.firstOrNull { !it.artPath.isNullOrBlank() }?.artPath,
                                onClick = {},
                            )
                        }
                    }
                }
            }

            if (selectedKind == SearchKind.All || selectedKind == SearchKind.Songs) {
                item(key = "online_sliver") {
                    OnlineSearchSliver(
                        tracks = onlineTracks,
                        onTrackClick = onOnlineTrackClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopResultCard(
    song: SongEntity,
    query: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.8.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkBox(
            artPath = song.artPath,
            contentDescription = song.title,
            size = 76.dp,
            cornerRadius = 15.2.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "TOP RESULT",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                letterSpacing = 1.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = highlightMatch(song.title, query, accent),
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist ?: "Unknown Artist",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.60f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Play",
                tint = Color.Black,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * 1:1 port of `SearchView` (`lib/features/search/presentation/screens/search_view.dart`).
 */
@Composable
fun SearchView(
    query: String,
    songs: List<SongEntity>,
    artists: List<ArtistEntity>,
    albums: List<AlbumEntity>,
    playlists: List<PlaylistEntity>,
    onlineTracks: List<OnlineTrack>,
    recentLocal: List<String>,
    recentOnline: List<String>,
    currentSongId: Long?,
    isPlaying: Boolean,
    onSelectQuery: (String) -> Unit,
    onRemoveQuery: (String) -> Unit,
    onClearAllQueries: () -> Unit,
    onSongClick: (SongEntity) -> Unit,
    onFavoriteClick: (SongEntity) -> Unit,
    onArtistClick: (ArtistEntity) -> Unit,
    onAlbumClick: (AlbumEntity) -> Unit,
    onOnlineTrackClick: (OnlineTrack) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (query.isBlank()) {
        SearchIdle(
            recentLocal = recentLocal,
            recentOnline = recentOnline,
            onSelectQuery = onSelectQuery,
            onRemoveQuery = onRemoveQuery,
            onClearAll = onClearAllQueries,
            modifier = modifier,
        )
    } else {
        SearchResults(
            query = query,
            songs = songs,
            artists = artists,
            albums = albums,
            playlists = playlists,
            onlineTracks = onlineTracks,
            currentSongId = currentSongId,
            isPlaying = isPlaying,
            onSongClick = onSongClick,
            onFavoriteClick = onFavoriteClick,
            onArtistClick = onArtistClick,
            onAlbumClick = onAlbumClick,
            onOnlineTrackClick = onOnlineTrackClick,
            modifier = modifier,
        )
    }
}
