package com.looper.music.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing

/**
 * Helper dialog & result formatting for manual folder path entry / SAF folder picking
 * matching `folder_picker_helper.dart`.
 */
object FolderPickerHelper {
    val snackSuccessGreen = Color(0xFF2E7D32)
    val snackDurationShortMs = 3_000L
    val snackDurationLongMs = 4_000L
}

@Composable
fun ManualFolderPathDialog(
    onDismiss: () -> Unit,
    onAddPath: (String) -> Unit,
) {
    var pathText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.Grey1F,
        shape = RoundedCornerShape(AppRadius.xxl),
        title = {
            Text(
                text = stringResource(R.string.enterFolderPathManually),
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s12)) {
                Text(
                    text = stringResource(R.string.folderPickerManualHint),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                )
                OutlinedTextField(
                    value = pathText,
                    onValueChange = { pathText = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "/storage/emulated/0/Music",
                            color = Color.White.copy(alpha = 0.3f),
                        )
                    },
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color.White.copy(alpha = 0.05f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.05f),
                        focusedBorderColor = Color.White.copy(alpha = 0.25f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = pathText.trim()
                    if (trimmed.isNotEmpty()) onAddPath(trimmed)
                },
                shape = RoundedCornerShape(AppRadius.ml),
                colors = ButtonDefaults.buttonColors(
                    contentColor = Color.White,
                ),
            ) {
                Text(text = stringResource(R.string.add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.cancel),
                    color = Color.White.copy(alpha = 0.54f),
                )
            }
        },
    )
}
