package com.looper.music.ui.sheets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongDetailsBottomSheet(
    song: SongEntity,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    AppBottomSheet(
        onDismissRequest = onDismiss,
        showDragHandle = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.s24),
        ) {
            Text(
                text = "Song Details",
                style = AppFonts.familyStyle(
                    assets = assets,
                    familyName = AppFonts.JOST,
                    weightDelta = 0,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp,
                ),
            )
            Spacer(Modifier.height(AppSpacing.s24))

            DetailRow("Title", song.title)
            DetailRow("Artist", song.artist?.takeIf { it.isNotBlank() } ?: "Unknown")
            DetailRow("Album", song.album?.takeIf { it.isNotBlank() } ?: "Unknown")
            DetailRow("Duration", formatDurationMs(song.durationMs))
            DetailRow("Play Count", "${song.playCount} times")
            song.lastPlayed?.let { lastPlayed ->
                DetailRow(
                    "Last Played",
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(lastPlayed)),
                )
            }
            DetailRow("File Path", song.path.ifBlank { "Online Stream" })

            Spacer(Modifier.height(AppSpacing.s24))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.lg),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(vertical = AppSpacing.s16),
            ) {
                Text(
                    text = "Close",
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        weightDelta = 0,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp,
                    ),
                )
            }
            Spacer(Modifier.height(AppSpacing.s16))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val assets = LocalContext.current.assets
    Column(modifier = Modifier.padding(bottom = AppSpacing.s16)) {
        Text(
            text = label,
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                weightDelta = 0,
                color = Color.Gray,
                fontSize = 12.sp,
                letterSpacing = 0.sp,
            ),
        )
        Spacer(Modifier.height(AppSpacing.s4))
        Text(
            text = value,
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                weightDelta = 0,
                color = Color.White,
                fontSize = 14.sp,
                letterSpacing = 0.sp,
            ),
        )
    }
}

private fun formatDurationMs(ms: Long?): String {
    if (ms == null) return "Unknown"
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}
