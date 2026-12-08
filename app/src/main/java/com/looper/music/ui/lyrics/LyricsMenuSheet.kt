package com.looper.music.ui.lyrics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val ALL_21_PROVIDERS = listOf(
    "AMLL", "BETTERLYRICS", "MUSIXMATCH", "APPLE_MUSIC", "SPOTIFY",
    "TIDAL", "DEEZER", "QQ_MUSIC", "NETEASE", "KUGOU",
    "LRCLIB", "PAXSENIX", "SIMPMUSIC", "YOUTUBEMUSIC", "GENIUS",
    "LYRICFIND", "AZLYRICS", "MEGALOBIZ", "PETITLYRICS", "SYAIR", "EMBEDDED",
)

@Composable
fun LyricsSizeControl(
    fontScale: Float,
    onScaleChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.06f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OutlinedButton(
                onClick = { onScaleChange((fontScale - 0.1f).coerceIn(0.7f, 1.8f)) },
            ) {
                Text("A-", fontWeight = FontWeight.Bold, color = Color.White)
            }
            Text(
                text = "${(fontScale * 100).roundToInt()}%",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { onScaleChange(1.0f) },
            )
            OutlinedButton(
                onClick = { onScaleChange((fontScale + 0.1f).coerceIn(0.7f, 1.8f)) },
            ) {
                Text("A+", fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LyricsMenuSheet(
    fontScale: Float,
    syncStyle: String,
    showTranslation: Boolean,
    showRomanization: Boolean,
    activeProvider: String?,
    accentColor: Color,
    onScaleChange: (Float) -> Unit,
    onSyncStyleChange: (String) -> Unit,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onOpenSearch: () -> Unit,
    onSelectLines: () -> Unit,
    onOpenEditor: () -> Unit,
    onAuditionProvider: (String) -> Unit,
    onClearWrong: () -> Unit,
    onOpenGesturesTutorial: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showProviders by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141519),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Lyrics Options", fontSize = 18.sp, fontWeight = FontWeight.Bold)

            LyricsSizeControl(
                fontScale = fontScale,
                onScaleChange = onScaleChange,
            )

            Text("Sync Mode", fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("line" to "Line", "word" to "Word", "char" to "Char Wipe").forEach { (id, label) ->
                    FilterChip(
                        selected = syncStyle == id,
                        onClick = { onSyncStyleChange(id) },
                        label = { Text(label) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show Translation", fontSize = 15.sp)
                Switch(checked = showTranslation, onCheckedChange = { onToggleTranslation() })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show Romanization", fontSize = 15.sp)
                Switch(checked = showRomanization, onCheckedChange = { onToggleRomanization() })
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

            MenuActionRow(
                icon = Icons.Rounded.Palette,
                title = "Lyrics Style Picker",
                subtitle = "Choose from 12 visual styles",
                onClick = {
                    onDismiss()
                    onOpenStylePicker()
                },
            )
            MenuActionRow(
                icon = Icons.Rounded.Search,
                title = "Search in Lyrics",
                subtitle = "Jump to matching lines",
                onClick = {
                    onDismiss()
                    onOpenSearch()
                },
            )
            MenuActionRow(
                icon = Icons.Rounded.SelectAll,
                title = "Select & Share Lines",
                subtitle = "Create a PNG lyric card",
                onClick = {
                    onDismiss()
                    onSelectLines()
                },
            )
            MenuActionRow(
                icon = Icons.Rounded.Edit,
                title = "Lyrics Timing & LRC Editor",
                subtitle = "Nudge offset, tap-to-stamp, or edit LRC",
                onClick = {
                    onDismiss()
                    onOpenEditor()
                },
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.05f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showProviders = !showProviders },
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Switch Lyrics Source (21 Providers)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor,
                    )
                    Text(
                        text = "Active: ${activeProvider ?: "Auto"}",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                    if (showProviders) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ALL_21_PROVIDERS.forEach { provider ->
                                FilterChip(
                                    selected = activeProvider.equals(provider, ignoreCase = true),
                                    onClick = { onAuditionProvider(provider) },
                                    label = { Text(provider, fontSize = 11.sp) },
                                )
                            }
                        }
                    }
                }
            }

            MenuActionRow(
                icon = Icons.Rounded.DeleteOutline,
                title = "Mark Wrong / Clear Cache",
                subtitle = "Discard cached lyrics and re-fetch",
                onClick = {
                    onClearWrong()
                    onDismiss()
                },
            )
            MenuActionRow(
                icon = Icons.Rounded.HelpOutline,
                title = "Gesture Tips",
                subtitle = "Tap, long-press, and scroll shortcuts",
                onClick = {
                    onDismiss()
                    onOpenGesturesTutorial()
                },
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MenuActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title, color = Color.White, fontSize = 15.sp) },
        supportingContent = { Text(subtitle, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp) },
        leadingContent = { Icon(icon, contentDescription = null, tint = Color.White) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
