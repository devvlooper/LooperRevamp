package com.looper.music.ui.sheets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.ui.components.ArtworkBox

@Composable
fun EditSheetScaffold(
    title: String,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        content()
        EditSheetActions(onCancel = onCancel, onSave = onSave)
    }
}

@Composable
fun EditSheetArtwork(
    artPath: String?,
    onPickImageUri: (String) -> Unit,
    onRemoveArtwork: (() -> Unit)? = null,
) {
    EditArtworkPickerRow(
        artPath = artPath,
        onPickImageUri = onPickImageUri,
        onRemoveArtwork = onRemoveArtwork,
    )
}

@Composable
fun EditSheetRemoveArtworkButton(
    onRemove: () -> Unit,
) {
    androidx.compose.material3.TextButton(onClick = onRemove) {
        Text("Remove Artwork")
    }
}

@Composable
fun EditSheetField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    EditField(
        label = label,
        value = value,
        onValueChange = onValueChange,
    )
}

@Composable
fun EditArtworkPickerRow(
    artPath: String?,
    onPickImageUri: (String) -> Unit,
    onRemoveArtwork: (() -> Unit)? = null,
    removeLabel: String = "Remove Artwork",
) {
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri?.toString()?.let(onPickImageUri)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s14),
    ) {
        ArtworkBox(
            artPath = artPath,
            contentDescription = "Artwork preview",
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(AppRadius.r14)),
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            ) {
                Text("Choose Cover")
            }
            if (onRemoveArtwork != null) {
                OutlinedButton(onClick = onRemoveArtwork) {
                    Text(removeLabel)
                }
            }
        }
    }
}

@Composable
fun EditField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = true,
    minLines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = minLines,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun EditSheetActions(
    onCancel: () -> Unit,
    onSave: () -> Unit,
    saveEnabled: Boolean = true,
    saveLabel: String = "Save",
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(top = AppSpacing.s8),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
    ) {
        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
            Text("Cancel")
        }
        Button(onClick = onSave, enabled = saveEnabled, modifier = Modifier.weight(1f)) {
            Text(saveLabel)
        }
    }
    Spacer(Modifier.height(AppSpacing.s12))
}
