package com.looper.music.ui.screens.songinfo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.ArtworkBox
import com.looper.music.ui.components.formatDuration
import java.io.File

@Composable
fun SongInfoScreen(
    song: SongEntity,
    lyricsLines: List<String> = emptyList(),
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    var expandLyrics by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (!song.artPath.isNullOrBlank()) {
            AsyncImage(
                model = if (song.artPath!!.startsWith("http")) song.artPath else File(song.artPath!!),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(20.dp)
                    .alpha(0.35f),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f)),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    text = "Song Info",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 700.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ArtworkBox(
                    artPath = song.artPath,
                    contentDescription = song.title,
                    size = 120.dp,
                    cornerRadius = 20.dp,
                )

                Text(
                    text = song.title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artist ?: "Unknown Artist",
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.65f),
                )

                // 1. Metadata Details
                InfoGlassCard(title = "Metadata Details") {
                    InfoRow("Title", song.title)
                    InfoRow("Artist", song.artist ?: "Unknown")
                    InfoRow("Album", song.album ?: "Unknown")
                    InfoRow("Genre", song.genre ?: "—")
                    InfoRow("Year", song.year?.toString() ?: "—")
                    InfoRow("Duration", formatDuration(song.durationMs ?: 0L))
                }

                // 2. File Information
                InfoGlassCard(title = "File Information") {
                    val file = File(song.path)
                    InfoRow("File Name", file.name)
                    InfoRow("Format", song.codec ?: file.extension.uppercase())
                    InfoRow("Size", "${(file.length() / (1024f * 1024f)).let { "%.2f MB".format(it) }}")
                    InfoRow("Path", song.path)
                }

                // 3. Lyrics Preview
                if (lyricsLines.isNotEmpty()) {
                    InfoGlassCard(title = "Lyrics Preview") {
                        val shown = if (expandLyrics) lyricsLines else lyricsLines.take(5)
                        shown.forEach { line ->
                            Text(
                                text = line,
                                fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.80f),
                            )
                        }
                        if (lyricsLines.size > 5) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (expandLyrics) "Show Less" else "Show More",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent,
                                modifier = Modifier.clickable { expandLyrics = !expandLyrics },
                            )
                        }
                    }
                }

                // 4. Acoustic Spectral Analysis
                AudioAnalysisCard(
                    filePath = song.path,
                    durationMs = song.durationMs ?: 0L,
                    bitrateKbps = song.bitrateKbps ?: 0,
                )

                Spacer(Modifier.height(80.dp))
            }
        }
    }
}

@Composable
private fun InfoGlassCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        content()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = Color.White.copy(alpha = 0.50f),
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            text = value,
            fontSize = 13.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
