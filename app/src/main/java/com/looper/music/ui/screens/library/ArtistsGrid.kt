package com.looper.music.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.EmptyStateCard
import com.looper.music.ui.components.FilterPill
import com.looper.music.ui.components.LibrarySourceFilter
import com.looper.music.ui.components.OptimizedImage

@Composable
fun ArtistsGrid(
    artists: List<ArtistEntity>,
    songs: List<SongEntity> = emptyList(),
    onArtistClick: (ArtistEntity) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    ArtistsGridView(
        artists = artists,
        songs = songs,
        onArtistClick = onArtistClick,
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    )
}

/**
 * 1:1 port of `ArtistsGridView` (`lib/ui/android/tabs/library/categories/artists_grid_view.dart`).
 */
@Composable
fun ArtistsGridView(
    artists: List<ArtistEntity>,
    songs: List<SongEntity> = emptyList(),
    onArtistClick: (ArtistEntity) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
    var filter by remember { mutableStateOf(LibrarySourceFilter.All) }
    var listMode by remember { mutableStateOf(false) }

    val (songCounts, playCounts) = remember(songs) {
        val sc = HashMap<String, Int>()
        val pc = HashMap<String, Int>()
        for (s in songs) {
            val key = (s.artist ?: "").trim().lowercase()
            if (key.isEmpty()) continue
            sc[key] = (sc[key] ?: 0) + 1
            if (s.playCount > 0) {
                pc[key] = (pc[key] ?: 0) + s.playCount
            }
        }
        sc to pc
    }

    CategoryDetailWrapper(
        title = "Artists",
        stats = "${artists.size} ${stringResource(R.string.artists)}",
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    ) {
        val q = CategorySearch.query()
        val displayLocal = remember(artists, q, filter) {
            if (filter == LibrarySourceFilter.Online) {
                emptyList()
            } else {
                artists.filter { CategorySearch.matches(q, it.name) }
            }
        }

        val topSpotlight = remember(artists, playCounts, filter, q) {
            if (filter != LibrarySourceFilter.All || q.isNotEmpty()) {
                emptyList()
            } else {
                artists
                    .filter { (playCounts[it.name.trim().lowercase()] ?: 0) > 0 }
                    .sortedByDescending { playCounts[it.name.trim().lowercase()] ?: 0 }
                    .take(8)
            }
        }

        if (artists.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.Person,
                title = stringResource(R.string.noArtistsFound),
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 180.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "controls") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = AppSpacing.s18,
                                top = AppSpacing.s10,
                                end = AppSpacing.s18,
                                bottom = AppSpacing.s12,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (songs.any { it.isOnline }) {
                                FilterPill(
                                    selected = filter,
                                    onSelect = { filter = it },
                                )
                            } else {
                                Text(
                                    text = "${displayLocal.size} ${stringResource(R.string.artists).lowercase()}",
                                    style = AppFonts.familyStyle(
                                        assets = assets,
                                        familyName = AppFonts.JOST,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White.copy(alpha = 0.5f),
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.width(AppSpacing.s10))
                        Box(
                            modifier = Modifier
                                .size(AppSpacing.s40)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable {
                                    TouchHaptics.selection(view)
                                    listMode = !listMode
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (listMode) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.FormatListBulleted,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                if (topSpotlight.size >= 2) {
                    item(key = "spotlight_header") {
                        Text(
                            text = stringResource(R.string.mostPlayed).uppercase(),
                            style = AppFonts.familyStyle(
                                assets = assets,
                                familyName = AppFonts.JOST,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.0.sp,
                                color = Color.White.copy(alpha = 0.48f),
                            ),
                            modifier = Modifier.padding(
                                start = AppSpacing.s20,
                                top = AppSpacing.s4,
                                end = AppSpacing.s20,
                                bottom = AppSpacing.s10,
                            ),
                        )
                    }
                    item(key = "spotlight_strip") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.s18),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s10),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp),
                        ) {
                            items(topSpotlight, key = { "spot_${it.id}" }) { artist ->
                                val count = songCounts[artist.name.trim().lowercase()] ?: 0
                                SpotlightArtistCard(
                                    artist = artist,
                                    subtitle = "$count ${stringResource(R.string.songs)}",
                                    onClick = {
                                        TouchHaptics.light(view)
                                        onArtistClick(artist)
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(AppSpacing.s18))
                    }
                }

                if (displayLocal.isNotEmpty()) {
                    item(key = "section_label") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = AppSpacing.s20,
                                    end = AppSpacing.s20,
                                    bottom = AppSpacing.s12,
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.artists).uppercase(),
                                style = AppFonts.familyStyle(
                                    assets = assets,
                                    familyName = AppFonts.JOST,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.0.sp,
                                    color = Color.White.copy(alpha = 0.48f),
                                ),
                            )
                            Text(
                                text = "${displayLocal.size}",
                                style = AppFonts.familyStyle(
                                    assets = assets,
                                    familyName = AppFonts.JOST,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.36f),
                                ),
                            )
                        }
                    }
                }

                if (displayLocal.isEmpty()) {
                    item(key = "empty_search") {
                        EmptyStateCard(
                            icon = Icons.Rounded.Person,
                            title = stringResource(R.string.noArtistsFound),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 40.dp),
                        )
                    }
                } else if (listMode) {
                    item(key = "list_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s16)
                                .clip(RoundedCornerShape(AppRadius.xl))
                                .background(Color.White.copy(alpha = 0.055f))
                                .border(
                                    1.dp,
                                    Color.White.copy(alpha = 0.04f),
                                    RoundedCornerShape(AppRadius.xl),
                                )
                                .padding(AppSpacing.s6),
                        ) {
                            displayLocal.forEach { artist ->
                                val count = songCounts[artist.name.trim().lowercase()] ?: 0
                                ArtistListRow(
                                    artist = artist,
                                    subtitle = "$count ${stringResource(R.string.songs)}",
                                    onClick = {
                                        TouchHaptics.light(view)
                                        onArtistClick(artist)
                                    },
                                )
                            }
                        }
                    }
                } else {
                    val rows = displayLocal.chunked(3)
                    items(rows.size, key = { "row_$it" }) { rowIdx ->
                        val rowItems = rows[rowIdx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = AppSpacing.s18,
                                    end = AppSpacing.s18,
                                    bottom = 18.dp,
                                ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            for (artist in rowItems) {
                                val count = songCounts[artist.name.trim().lowercase()] ?: 0
                                ArtistGridTile(
                                    artist = artist,
                                    subtitle = "$count ${stringResource(R.string.songs)}",
                                    onClick = {
                                        TouchHaptics.light(view)
                                        onArtistClick(artist)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightArtistCard(
    artist: ArtistEntity,
    subtitle: String,
    onClick: () -> Unit,
) {
    val assets = LocalContext.current.assets
    Row(
        modifier = Modifier
            .width(168.dp)
            .height(68.dp)
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(Color.White.copy(alpha = 0.055f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(AppRadius.xl))
            .clickable(onClick = onClick)
            .padding(AppSpacing.s10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtistAvatarCircle(artist = artist, size = 44.dp)
        Spacer(Modifier.width(AppSpacing.s10))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppFonts.familyStyle(
                    assets = assets,
                    familyName = AppFonts.JOST,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                ),
            )
            Spacer(Modifier.height(AppSpacing.s2))
            Text(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppFonts.familyStyle(
                    assets = assets,
                    familyName = AppFonts.JOST,
                    fontSize = 11.5.sp,
                    color = Color.White.copy(alpha = 0.5f),
                ),
            )
        }
    }
}

@Composable
private fun ArtistGridTile(
    artist: ArtistEntity,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val assets = LocalContext.current.assets
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(AppRadius.xl))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .border(1.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                .padding(AppSpacing.s2),
        ) {
            ArtistAvatarCircle(artist = artist, size = null, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(AppSpacing.s8))
        Text(
            text = artist.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                color = Color.White,
            ),
        )
        Spacer(Modifier.height(AppSpacing.s2))
        Text(
            text = subtitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                fontSize = 11.5.sp,
                color = Color.White.copy(alpha = 0.5f),
            ),
        )
    }
}

@Composable
private fun ArtistListRow(
    artist: ArtistEntity,
    subtitle: String,
    onClick: () -> Unit,
) {
    val assets = LocalContext.current.assets
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.lg))
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.s10, vertical = AppSpacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtistAvatarCircle(artist = artist, size = 48.dp)
        Spacer(Modifier.width(AppSpacing.s12))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppFonts.familyStyle(
                    assets = assets,
                    familyName = AppFonts.JOST,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                ),
            )
            Text(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppFonts.familyStyle(
                    assets = assets,
                    familyName = AppFonts.JOST,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.5f),
                ),
            )
        }
    }
}

@Composable
private fun ArtistAvatarCircle(
    artist: ArtistEntity,
    size: Dp?,
    modifier: Modifier = Modifier,
) {
    val sizedModifier = if (size != null) modifier.size(size) else modifier
    val imagePath = artist.artPath ?: artist.artistImageUrl
    Box(
        modifier = sizedModifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center,
    ) {
        if (!imagePath.isNullOrBlank()) {
            OptimizedImage(
                imagePath = imagePath,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.35f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
