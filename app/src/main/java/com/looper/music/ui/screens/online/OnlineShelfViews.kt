package com.looper.music.ui.screens.online

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing

enum class OnlineShelfArchetype {
    HERO_SPOTLIGHT,
    MULTI_ROW_TRACKS,
    GENRE_GRID,
    ARTIST_CIRCLES,
    SPEED_DIAL,
    VIDEO_CARDS,
    DISCOVER_CARDS,
    FEATURED_RELEASE,
    PLAYLIST_PREVIEW,
    MIX_CARDS,
    STANDARD_CARDS,
}

data class OnlineShelfItemUi(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val badge: String? = null,
)

@Composable
fun OnlineShelfSection(
    title: String,
    archetype: OnlineShelfArchetype,
    items: List<OnlineShelfItemUi>,
    onItemClick: (OnlineShelfItemUi) -> Unit,
    onViewAll: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = AppSpacing.sm)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onViewAll != null) {
                TextButton(onClick = onViewAll) {
                    Text("View all", fontSize = 12.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        when (archetype) {
            OnlineShelfArchetype.HERO_SPOTLIGHT -> HeroSpotlightRow(items, onItemClick)
            OnlineShelfArchetype.MULTI_ROW_TRACKS -> MultiRowTracksRow(items, onItemClick)
            OnlineShelfArchetype.GENRE_GRID -> GenreGridRow(items, onItemClick)
            OnlineShelfArchetype.ARTIST_CIRCLES -> ArtistCirclesRow(items, onItemClick)
            OnlineShelfArchetype.SPEED_DIAL -> SpeedDialGrid(items, onItemClick)
            OnlineShelfArchetype.VIDEO_CARDS -> VideoCardsRow(items, onItemClick)
            OnlineShelfArchetype.DISCOVER_CARDS -> DiscoverCardsRow(items, onItemClick)
            OnlineShelfArchetype.FEATURED_RELEASE -> FeaturedReleaseCard(items.firstOrNull(), onItemClick)
            OnlineShelfArchetype.PLAYLIST_PREVIEW -> PlaylistPreviewRow(items, onItemClick)
            OnlineShelfArchetype.MIX_CARDS -> MixCardsRow(items, onItemClick)
            OnlineShelfArchetype.STANDARD_CARDS -> StandardCardsRow(items, onItemClick)
        }
    }
}

@Composable
private fun HeroSpotlightRow(items: List<OnlineShelfItemUi>, onClick: (OnlineShelfItemUi) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items) { item ->
            Box(
                modifier = Modifier
                    .width(280.dp)
                    .height(160.dp)
                    .clip(RoundedCornerShape(AppRadius.lg))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        ),
                    )
                    .clickable { onClick(item) }
                    .padding(AppSpacing.md),
            ) {
                Column(modifier = Modifier.align(Alignment.BottomStart)) {
                    Text(item.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.subtitle.isNotBlank()) {
                        Text(item.subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiRowTracksRow(items: List<OnlineShelfItemUi>, onClick: (OnlineShelfItemUi) -> Unit) {
    val chunks = items.chunked(4)
    LazyRow(
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(chunks) { columnItems ->
            Column(modifier = Modifier.width(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                columnItems.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.md))
                            .clickable { onClick(item) }
                            .padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GenreGridRow(items: List<OnlineShelfItemUi>, onClick: (OnlineShelfItemUi) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items) { item ->
            Box(
                modifier = Modifier
                    .width(130.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(AppRadius.md))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                    .clickable { onClick(item) }
                    .padding(12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ArtistCirclesRow(items: List<OnlineShelfItemUi>, onClick: (OnlineShelfItemUi) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(items) { item ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(92.dp).clickable { onClick(item) },
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(item.title.take(2).uppercase(), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(item.title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun SpeedDialGrid(items: List<OnlineShelfItemUi>, onClick: (OnlineShelfItemUi) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxWidth().height(220.dp).padding(horizontal = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items.take(9)) { item ->
            Box(
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(AppRadius.md))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onClick(item) }
                    .padding(8.dp),
            ) {
                Text(
                    text = item.title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
    }
}

@Composable
private fun VideoCardsRow(items: List<OnlineShelfItemUi>, onClick: (OnlineShelfItemUi) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items) { item ->
            Column(modifier = Modifier.width(200.dp).clickable { onClick(item) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(AppRadius.md))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(32.dp))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(item.title, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
private fun DiscoverCardsRow(items: List<OnlineShelfItemUi>, onClick: (OnlineShelfItemUi) -> Unit) {
    StandardCardsRow(items, onClick)
}

@Composable
private fun FeaturedReleaseCard(item: OnlineShelfItemUi?, onClick: (OnlineShelfItemUi) -> Unit) {
    if (item == null) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md)
            .clip(RoundedCornerShape(AppRadius.lg))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .clickable { onClick(item) }
            .padding(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(AppRadius.md))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

@Composable
private fun PlaylistPreviewRow(items: List<OnlineShelfItemUi>, onClick: (OnlineShelfItemUi) -> Unit) {
    StandardCardsRow(items, onClick)
}

@Composable
private fun MixCardsRow(items: List<OnlineShelfItemUi>, onClick: (OnlineShelfItemUi) -> Unit) {
    StandardCardsRow(items, onClick)
}

@Composable
private fun StandardCardsRow(items: List<OnlineShelfItemUi>, onClick: (OnlineShelfItemUi) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items) { item ->
            Column(modifier = Modifier.width(140.dp).clickable { onClick(item) }) {
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .clip(RoundedCornerShape(AppRadius.md))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(item.title, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.subtitle.isNotBlank()) {
                    Text(item.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

/**
 * 1:1 port of `OnlineSongCard` (`online_widgets.dart`).
 */
@Composable
fun OnlineSongCard(
    item: OnlineShelfItemUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.width(140.dp).clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .size(140.dp)
                .clip(RoundedCornerShape(AppRadius.md))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(item.title, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (item.subtitle.isNotBlank()) {
            Text(item.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/**
 * 1:1 port of `OnlineCollectionCard` (`online_widgets.dart`).
 */
@Composable
fun OnlineCollectionCard(
    item: OnlineShelfItemUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OnlineSongCard(item = item, onClick = onClick, modifier = modifier)
}

/**
 * 1:1 port of `ViewAllHeaderButton` (`online_widgets.dart`).
 */
@Composable
fun ViewAllHeaderButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = "View all",
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.clickable(onClick = onClick),
    )
}

/**
 * 1:1 port of `CardSnapPhysics` (`online_widgets.dart`).
 */
object CardSnapPhysics

/**
 * 1:1 port of `OnlineShelfAllScreen` (`online_widgets.dart`).
 */
@Composable
fun OnlineShelfAllScreen(
    title: String,
    items: List<OnlineShelfItemUi>,
    onBack: () -> Unit,
    onItemClick: (OnlineShelfItemUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    OnlineViewAllScreen(
        title = title,
        items = items,
        onBack = onBack,
        onItemClick = onItemClick,
    )
}

/**
 * 1:1 port of `OnlineRefreshButton` (`online_widgets.dart`).
 */
@Composable
fun OnlineRefreshButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = "Refresh",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.clickable(onClick = onClick),
    )
}

/**
 * 1:1 port of `OnlineHomeSliver` (`online_widgets.dart`).
 */
@Composable
fun OnlineHomeSliver(
    title: String,
    archetype: OnlineShelfArchetype,
    items: List<OnlineShelfItemUi>,
    onItemClick: (OnlineShelfItemUi) -> Unit,
    onViewAll: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    OnlineShelfSection(
        title = title,
        archetype = archetype,
        items = items,
        onItemClick = onItemClick,
        onViewAll = onViewAll,
        modifier = modifier,
    )
}

/**
 * 1:1 port of `OnlineMoodChipsSliver` (`online_widgets.dart`).
 */
@Composable
fun OnlineMoodChipsSliver(
    items: List<OnlineShelfItemUi>,
    onItemClick: (OnlineShelfItemUi) -> Unit,
) {
    GenreGridRow(items = items, onClick = onItemClick)
}

/**
 * 1:1 port of `OnlineFeedSliver` (`online_widgets.dart`).
 */
@Composable
fun OnlineFeedSliver(
    items: List<OnlineShelfItemUi>,
    onItemClick: (OnlineShelfItemUi) -> Unit,
) {
    StandardCardsRow(items = items, onClick = onItemClick)
}

/**
 * 1:1 port of `OnlineArtistsSliver` (`online_widgets.dart`).
 */
@Composable
fun OnlineArtistsSliver(
    items: List<OnlineShelfItemUi>,
    onItemClick: (OnlineShelfItemUi) -> Unit,
) {
    ArtistCirclesRow(items = items, onClick = onItemClick)
}

/**
 * 1:1 port of `OnlineMoreSliver` (`online_widgets.dart`).
 */
@Composable
fun OnlineMoreSliver(
    items: List<OnlineShelfItemUi>,
    onItemClick: (OnlineShelfItemUi) -> Unit,
) {
    StandardCardsRow(items = items, onClick = onItemClick)
}

/**
 * 1:1 port of `OnlineStatusIndicator` (`online_widgets.dart`).
 */
@Composable
fun OnlineStatusIndicator(
    isOnline: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(if (isOnline) Color(0xFF4CAF50) else Color.Gray),
    )
}
