package com.looper.music.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppRadius
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.ArtworkBox

private fun sectionDisplayName(id: String): String = when (id) {
    "quick_picks" -> "Quick Picks"
    "online_feed" -> "Online Feed"
    "online_artists" -> "Online Artists"
    "online_more" -> "Online More"
    "playlists" -> "Playlists"
    "songs" -> "Songs"
    "albums" -> "Albums"
    "artists" -> "Artists"
    "genres" -> "Genres"
    "recent" -> "Recently Played"
    else -> id.replaceFirstChar { it.uppercase() }
}

@Composable
fun HomeReorderScreen(
    initialOrder: List<String>,
    songs: List<SongEntity>,
    onCancel: () -> Unit,
    onDone: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var order by remember(initialOrder) { mutableStateOf(initialOrder) }
    val accent = MaterialTheme.colorScheme.primary
    val thumbs = remember(songs) { songs.mapNotNull { it.artPath }.distinct().take(4) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()),
    ) {
        // Cancel / Done bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Cancel",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.72f),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
            Text(
                text = "Reorder Home",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Text(
                text = "Done",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onDone(order) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(order, key = { _, item -> item }) { index, sectionId ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.card))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(0.8.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(AppRadius.card))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    if (thumbs.isNotEmpty()) {
                        Box(modifier = Modifier.width(64.dp).height(40.dp)) {
                            thumbs.take(4).forEachIndexed { i, path ->
                                ArtworkBox(
                                    artPath = path,
                                    contentDescription = null,
                                    size = 40.dp,
                                    cornerRadius = 8.dp,
                                    modifier = Modifier.offset(x = (i * 8).dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        text = sectionDisplayName(sectionId),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        enabled = index > 0,
                        onClick = {
                            if (index > 0) {
                                val mutable = order.toMutableList()
                                val item = mutable.removeAt(index)
                                mutable.add(index - 1, item)
                                order = mutable
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = "Move up",
                            tint = if (index > 0) Color.White else Color.White.copy(alpha = 0.25f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        enabled = index < order.lastIndex,
                        onClick = {
                            if (index < order.lastIndex) {
                                val mutable = order.toMutableList()
                                val item = mutable.removeAt(index)
                                mutable.add(index + 1, item)
                                order = mutable
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDownward,
                            contentDescription = "Move down",
                            tint = if (index < order.lastIndex) Color.White else Color.White.copy(alpha = 0.25f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(120.dp)) }
        }
    }
}
