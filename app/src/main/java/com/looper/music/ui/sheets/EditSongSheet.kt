package com.looper.music.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity

data class SongEditResult(
    val title: String,
    val artist: String,
    val album: String,
    val year: String,
    val genre: String,
    val lyrics: String,
    val lyricsEdited: Boolean,
    val newArtworkUri: String?,
    val removeArtwork: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSongSheet(
    song: SongEntity,
    initialLyrics: String = "",
    onSave: (SongEditResult) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(song.id) { mutableStateOf(song.title) }
    var artist by remember(song.id) { mutableStateOf(song.artist ?: "") }
    var album by remember(song.id) { mutableStateOf(song.album ?: "") }
    var year by remember(song.id) { mutableStateOf(song.year?.toString() ?: "") }
    var genre by remember(song.id) { mutableStateOf(song.genre ?: "") }
    var lyrics by remember(song.id, initialLyrics) { mutableStateOf(initialLyrics) }
    var lyricsEdited by remember(song.id) { mutableStateOf(false) }
    var newArtUri by remember(song.id) { mutableStateOf<String?>(null) }
    var removeArt by remember(song.id) { mutableStateOf(false) }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.s20, vertical = AppSpacing.s8),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s12),
        ) {
            Text("Edit Song Info", style = MaterialTheme.typography.titleMedium, color = Color.White)

            EditArtworkPickerRow(
                artPath = if (removeArt) null else (newArtUri ?: song.artPath),
                onPickImageUri = {
                    newArtUri = it
                    removeArt = false
                },
                onRemoveArtwork = {
                    newArtUri = null
                    removeArt = true
                },
            )

            EditField("Title", title, { title = it })
            EditField("Artist", artist, { artist = it })
            EditField("Album", album, { album = it })
            EditField("Year", year, { year = it })
            EditField("Genre", genre, { genre = it })
            EditField(
                label = "Lyrics",
                value = lyrics,
                onValueChange = {
                    lyrics = it
                    lyricsEdited = true
                },
                singleLine = false,
                minLines = 4,
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.r12),
                color = AppColors.glassTile,
            ) {
                Column(modifier = Modifier.padding(AppSpacing.s12)) {
                    Text("Filename", style = MaterialTheme.typography.labelSmall, color = AppColors.textMuted)
                    Text(
                        song.path.substringAfterLast('/').ifBlank { song.title },
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.textSub,
                    )
                }
            }

            EditSheetActions(
                onCancel = onDismiss,
                onSave = {
                    onSave(
                        SongEditResult(
                            title = title.trim(),
                            artist = artist.trim(),
                            album = album.trim(),
                            year = year.trim(),
                            genre = genre.trim(),
                            lyrics = lyrics,
                            lyricsEdited = lyricsEdited,
                            newArtworkUri = newArtUri,
                            removeArtwork = removeArt,
                        ),
                    )
                    onDismiss()
                },
                saveEnabled = title.isNotBlank(),
            )
        }
    }
}
