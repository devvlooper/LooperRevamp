package com.looper.music.ui.lyrics

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsShareSheet(
    lines: List<String>,
    title: String,
    artist: String,
    artworkPath: String?,
    accentColor: Color,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var theme by remember { mutableStateOf(ShareCardTheme.Gradient) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141519),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Share Lyrics Card",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )

            LyricsShareCard(
                lines = lines,
                title = title,
                artist = artist,
                artworkPath = artworkPath,
                accentColor = accentColor,
                theme = theme,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShareCardTheme.entries.forEach { option ->
                    FilterChip(
                        selected = theme == option,
                        onClick = { theme = option },
                        label = { Text(option.label) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val bmp = LyricsShareCardExporter.renderBitmap(lines, title, artist, accentColor, theme)
                        val saved = LyricsShareCardExporter.saveToGallery(context, bmp, title)
                        Toast.makeText(
                            context,
                            if (saved) "Saved to Pictures/Looper" else "Could not save image",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save PNG")
                }

                Button(
                    onClick = {
                        val bmp = LyricsShareCardExporter.renderBitmap(lines, title, artist, accentColor, theme)
                        LyricsShareCardExporter.sharePng(context, bmp, title)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color.Black,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
