package com.looper.music.ui.equalizer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppRadius
import com.looper.music.platform.TouchHaptics

enum class EqualizerScopeMode(val title: String, val description: String) {
    GLOBAL("Global", "Apply one EQ curve across all songs."),
    PER_SONG("Per-Song", "Save and recall a custom EQ curve for each song."),
}

/**
 * Dialog to choose between Global vs Per-Song equalizer scope.
 */
@Composable
fun EqualizerModeDialog(
    currentMode: EqualizerScopeMode,
    onSelectMode: (EqualizerScopeMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF181818),
        title = {
            Text("Equalizer Scope", color = Color.White, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EqualizerScopeMode.entries.forEach { mode ->
                    val selected = mode == currentMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.lg))
                            .background(if (selected) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.04f))
                            .border(
                                width = 1.dp,
                                color = if (selected) Color.White.copy(alpha = 0.35f) else Color.Transparent,
                                shape = RoundedCornerShape(AppRadius.lg),
                            )
                            .clickable {
                                TouchHaptics.selection(context)
                                onSelectMode(mode)
                                onDismiss()
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = {
                                TouchHaptics.selection(context)
                                onSelectMode(mode)
                                onDismiss()
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.title,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = mode.description,
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color.White)
            }
        },
    )
}
