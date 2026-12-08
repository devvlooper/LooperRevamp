package com.looper.music.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.looper.music.core.theme.AppSpacing

data class AlbumEditResult(
    val albumName: String,
    val artistName: String,
    val year: String,
    val newArtworkUri: String?,
    val resetToDefault: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAlbumSheet(
    albumName: String,
    artistName: String,
    year: String,
    artPath: String?,
    onSave: (AlbumEditResult) -> Unit,
    onDismiss: () -> Unit,
) {
    var album by remember(albumName) { mutableStateOf(albumName) }
    var artist by remember(artistName) { mutableStateOf(artistName) }
    var albumYear by remember(year) { mutableStateOf(year) }
    var newArtUri by remember(albumName) { mutableStateOf<String?>(null) }
    var resetDefault by remember(albumName) { mutableStateOf(false) }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s20, vertical = AppSpacing.s8),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s12),
        ) {
            Text("Edit Album", style = MaterialTheme.typography.titleMedium, color = Color.White)

            EditArtworkPickerRow(
                artPath = if (resetDefault) null else (newArtUri ?: artPath),
                onPickImageUri = {
                    newArtUri = it
                    resetDefault = false
                },
                onRemoveArtwork = {
                    newArtUri = null
                    resetDefault = true
                },
                removeLabel = "Reset Artwork to Default",
            )

            EditField("Album Name", album, { album = it })
            EditField("Artist", artist, { artist = it })
            EditField("Year", albumYear, { albumYear = it })

            EditSheetActions(
                onCancel = onDismiss,
                onSave = {
                    onSave(
                        AlbumEditResult(
                            albumName = album.trim(),
                            artistName = artist.trim(),
                            year = albumYear.trim(),
                            newArtworkUri = newArtUri,
                            resetToDefault = resetDefault,
                        ),
                    )
                    onDismiss()
                },
                saveEnabled = album.isNotBlank(),
            )
        }
    }
}
