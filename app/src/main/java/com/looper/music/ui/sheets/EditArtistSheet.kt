package com.looper.music.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.looper.music.core.theme.AppSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditArtistSheet(
    artistName: String,
    portraitPath: String?,
    onPickLocalPortrait: (String) -> Unit,
    onRemovePortrait: () -> Unit,
    onFetchOnline: () -> Unit,
    onDismiss: () -> Unit,
) {
    var currentPath by remember(portraitPath) { mutableStateOf(portraitPath) }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s20, vertical = AppSpacing.s8),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s12),
        ) {
            Text("Edit Artist • $artistName", style = MaterialTheme.typography.titleMedium, color = Color.White)

            EditArtworkPickerRow(
                artPath = currentPath,
                onPickImageUri = { uri ->
                    currentPath = uri
                    onPickLocalPortrait(uri)
                },
                onRemoveArtwork = {
                    currentPath = null
                    onRemovePortrait()
                },
                removeLabel = "Remove Portrait",
            )

            OutlinedButton(
                onClick = {
                    onFetchOnline()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Fetch Online")
            }

            EditSheetActions(
                onCancel = onDismiss,
                onSave = onDismiss,
                saveLabel = "Done",
            )
        }
    }
}
