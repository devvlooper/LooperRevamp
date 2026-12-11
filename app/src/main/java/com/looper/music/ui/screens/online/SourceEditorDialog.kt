package com.looper.music.ui.screens.online

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ExternalSourceKind(val label: String) {
    ADDON("Addon"),
    JELLYFIN("Jellyfin"),
    SUBSONIC("Subsonic"),
}

data class SourceEditorInput(
    val id: String? = null,
    val kind: ExternalSourceKind = ExternalSourceKind.JELLYFIN,
    val name: String = "",
    val baseUrl: String = "",
    val username: String = "",
    val secret: String = "",
)

@Composable
fun SourceEditorSheet(
    initial: SourceEditorInput = SourceEditorInput(),
    testStatus: String? = null,
    onTestConnection: (SourceEditorInput) -> Unit = {},
    onSave: (SourceEditorInput) -> Unit,
    onDismiss: () -> Unit,
) {
    SourceEditorDialog(
        initial = initial,
        testStatus = testStatus,
        onTestConnection = onTestConnection,
        onSave = onSave,
        onDismiss = onDismiss,
    )
}

@Composable
fun SourceEditorDialog(
    initial: SourceEditorInput = SourceEditorInput(),
    testStatus: String? = null,
    onTestConnection: (SourceEditorInput) -> Unit,
    onSave: (SourceEditorInput) -> Unit,
    onDismiss: () -> Unit,
) {
    var kind by remember { mutableStateOf(initial.kind) }
    var name by remember { mutableStateOf(initial.name) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var username by remember { mutableStateOf(initial.username) }
    var secret by remember { mutableStateOf(initial.secret) }

    val currentInput = SourceEditorInput(
        id = initial.id,
        kind = kind,
        name = name.trim(),
        baseUrl = baseUrl.trim(),
        username = username.trim(),
        secret = secret,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial.id == null) "Add Music Source" else "Edit Music Source",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExternalSourceKind.entries.forEach { entry ->
                        FilterChip(
                            selected = kind == entry,
                            onClick = { kind = entry },
                            label = { Text(entry.label, fontSize = 12.sp) },
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Server / Manifest URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (kind != ExternalSourceKind.ADDON) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = secret,
                        onValueChange = { secret = it },
                        label = { Text(if (kind == ExternalSourceKind.JELLYFIN) "API Key / Password" else "Password / Token") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedButton(
                    onClick = { onTestConnection(currentInput) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Test Connection")
                }
                if (!testStatus.isNullOrBlank()) {
                    Text(testStatus, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(currentInput) },
                enabled = currentInput.name.isNotBlank() && currentInput.baseUrl.isNotBlank(),
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
