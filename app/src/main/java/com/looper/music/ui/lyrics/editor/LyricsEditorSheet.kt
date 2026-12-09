package com.looper.music.ui.lyrics.editor

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.looper.music.ui.sheets.AppBottomSheet
import com.looper.music.ui.sheets.AppMenuTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.looper.music.playback.lyrics.TimedLrcWriter
import com.looper.music.playback.lyrics.TimedLyricLine
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsEditorSheet(
    title: String,
    lines: List<TimedLyricLine>,
    currentOffsetMs: Long,
    currentPositionMs: Long,
    accentColor: Color,
    onOffsetChange: (Long) -> Unit,
    onSaveRawLrc: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var offsetMs by remember(currentOffsetMs) { mutableLongStateOf(currentOffsetMs) }
    var rawLrc by remember(lines) {
        mutableStateOf(
            if (lines.isEmpty()) "" else TimedLrcWriter.write(lines),
        )
    }
    var stampIndex by remember { mutableIntStateOf(0) }
    var stampedLines by remember(lines) { mutableStateOf(lines) }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AppMenuTheme.SheetBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Lyrics Editor", fontSize = 18.sp, fontWeight = FontWeight.Bold)

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = accentColor,
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Offset") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Tap-to-Stamp") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Raw LRC") })
            }

            when (selectedTab) {
                0 -> {
                    Text(
                        text = "Timing Offset: ${if (offsetMs >= 0) "+$offsetMs" else "$offsetMs"} ms",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(-100L to "-100ms", -50L to "-50ms", 50L to "+50ms", 100L to "+100ms").forEach { (delta, label) ->
                            OutlinedButton(
                                onClick = {
                                    offsetMs += delta
                                    onOffsetChange(offsetMs)
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(label, fontSize = 12.sp, color = Color.White)
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            offsetMs = 0L
                            onOffsetChange(0L)
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("Reset Offset", color = Color.White.copy(alpha = 0.78f))
                    }
                }

                1 -> {
                    val nextLine = stampedLines.getOrNull(stampIndex)
                    Text(
                        text = nextLine?.text ?: "All lines stamped!",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Line ${stampIndex + 1} of ${stampedLines.size.coerceAtLeast(1)} • Current: ${currentPositionMs}ms",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (stampIndex in stampedLines.indices) {
                                    val updated = stampedLines.toMutableList()
                                    val target = updated[stampIndex]
                                    updated[stampIndex] = target.copy(
                                        startMs = currentPositionMs,
                                        endMs = (currentPositionMs + 3000L),
                                    )
                                    stampedLines = updated
                                    rawLrc = TimedLrcWriter.write(updated)
                                    stampIndex = (stampIndex + 1).coerceAtMost(stampedLines.size)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color.Black,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.TouchApp, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stamp Next Line")
                        }
                        OutlinedButton(
                            onClick = {
                                onSaveRawLrc("[picked:user]\n$rawLrc")
                                onDismiss()
                            },
                        ) {
                            Text("Save", color = Color.White)
                        }
                    }
                }

                2 -> {
                    OutlinedTextField(
                        value = rawLrc,
                        onValueChange = { rawLrc = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = Color.White,
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { exportLrcFile(context, title, rawLrc) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export .lrc")
                        }
                        Button(
                            onClick = {
                                onSaveRawLrc("[picked:user]\n$rawLrc")
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color.Black,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

private fun exportLrcFile(context: Context, title: String, lrcContent: String) {
    val safeName = title.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "lyrics" }
    val dir = File(context.cacheDir, "exported_lrc").apply { mkdirs() }
    val file = File(dir, "$safeName.lrc")
    file.writeText(lrcContent)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "$safeName.lrc")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Export LRC"))
}
