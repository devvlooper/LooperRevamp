package com.looper.music.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing

enum class ApkUpdatePhase {
    Available,
    Downloading,
    Verifying,
    Installing,
    Error,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkUpdateSheet(
    currentVersion: String,
    releaseVersion: String,
    changelog: String,
    sha256: String?,
    phase: ApkUpdatePhase = ApkUpdatePhase.Available,
    downloadProgress: Float = 0f,
    errorCategory: String? = null,
    onPrimaryAction: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showShaDialog by remember { mutableStateOf(false) }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s20, vertical = AppSpacing.s8),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s12),
        ) {
            Text("Update Available", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(
                "$currentVersion -> $releaseVersion",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                shape = RoundedCornerShape(AppRadius.r14),
                color = AppColors.glassTile,
            ) {
                Text(
                    text = changelog.ifBlank { "Bug fixes and performance improvements." },
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.textSub,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(AppSpacing.s12),
                )
            }

            if (phase == ApkUpdatePhase.Downloading || phase == ApkUpdatePhase.Verifying || phase == ApkUpdatePhase.Installing) {
                LinearProgressIndicator(
                    progress = { if (phase == ApkUpdatePhase.Downloading) downloadProgress.coerceIn(0f, 1f) else 1f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
                Text(
                    text = when (phase) {
                        ApkUpdatePhase.Downloading -> "Downloading ${(downloadProgress * 100).toInt()}%"
                        ApkUpdatePhase.Verifying -> "Verifying SHA-256..."
                        ApkUpdatePhase.Installing -> "Preparing installer..."
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = AppColors.textMuted,
                )
            }

            if (phase == ApkUpdatePhase.Error && !errorCategory.isNullOrBlank()) {
                Text(
                    text = "Update failed ($errorCategory)",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppColors.error,
                )
            }

            if (!sha256.isNullOrBlank()) {
                TextButton(onClick = { showShaDialog = true }) {
                    Text("View SHA-256")
                }
            }

            val ctaLabel = when (phase) {
                ApkUpdatePhase.Available -> "Download"
                ApkUpdatePhase.Downloading -> "Cancel"
                ApkUpdatePhase.Verifying -> "Verifying..."
                ApkUpdatePhase.Installing -> "Install"
                ApkUpdatePhase.Error -> "Retry"
            }

            Button(
                onClick = onPrimaryAction,
                enabled = phase != ApkUpdatePhase.Verifying,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(ctaLabel)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s10),
            ) {
                OutlinedButton(onClick = onOpenInBrowser, modifier = Modifier.weight(1f)) {
                    Text("Open in browser")
                }
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("No thanks")
                }
            }
            Spacer(Modifier.height(AppSpacing.s8))
        }
    }

    if (showShaDialog && !sha256.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { showShaDialog = false },
            title = { Text("SHA-256 Checksum") },
            text = { Text(sha256, style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                TextButton(onClick = { showShaDialog = false }) {
                    Text("Close")
                }
            },
        )
    }
}
