package com.looper.music.ui.lyrics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.ui.sheets.AppMenuActionRow
import com.looper.music.ui.sheets.AppMenuCard
import com.looper.music.ui.sheets.AppMenuDivider
import com.looper.music.ui.sheets.AppMenuPill
import com.looper.music.ui.sheets.AppMenuSheet
import com.looper.music.ui.sheets.AppMenuStepper
import com.looper.music.ui.sheets.AppMenuTheme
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
    AppMenuStepper(
        valueText = "${(fontScale * 100).roundToInt()}%",
        onDecrement = { onScaleChange((fontScale - 0.1f).coerceIn(0.7f, 1.8f)) },
        onIncrement = { onScaleChange((fontScale + 0.1f).coerceIn(0.7f, 1.8f)) },
        onReset = { onScaleChange(1.0f) },
        modifier = modifier,
    )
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

    AppMenuSheet(onDismissRequest = onDismiss) {
        AppMenuCard(onClick = { showProviders = !showProviders }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Lyrics Source", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppMenuTheme.PrimaryText)
                Text(
                    text = activeProvider ?: "Auto",
                    fontSize = 13.sp,
                    color = AppMenuTheme.SecondaryText,
                )
            }
            Text(
                text = "Tap to switch among 21 providers",
                fontSize = (20f * fontScale).coerceIn(15f, 30f).sp,
                fontWeight = FontWeight.Bold,
                color = AppMenuTheme.PrimaryText,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.White,
                                0.72f to Color.White,
                                1f to Color.White.copy(alpha = 0.10f),
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            )
            if (showProviders) {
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

        AppMenuCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Text Size", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppMenuTheme.PrimaryText)
                LyricsSizeControl(fontScale = fontScale, onScaleChange = onScaleChange)
            }
        }

        AppMenuDivider()

        AppMenuCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Sync Mode", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppMenuTheme.PrimaryText)
                Text(
                    text = syncStyle.replaceFirstChar { it.uppercase() },
                    fontSize = 13.sp,
                    color = AppMenuTheme.SecondaryText,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("line" to "Line", "word" to "Word", "char" to "Char Wipe").forEach { (id, label) ->
                    AppMenuPill(
                        label = label,
                        selected = syncStyle == id,
                        onClick = { onSyncStyleChange(id) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show Translation", fontSize = 14.sp, color = AppMenuTheme.PrimaryText.copy(alpha = 0.80f))
                Switch(checked = showTranslation, onCheckedChange = { onToggleTranslation() })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show Romanization", fontSize = 14.sp, color = AppMenuTheme.PrimaryText.copy(alpha = 0.80f))
                Switch(checked = showRomanization, onCheckedChange = { onToggleRomanization() })
            }
        }

        AppMenuDivider()

        AppMenuActionRow(
            icon = Icons.Rounded.Palette,
            title = "Lyrics Style Picker",
            subtitle = "Choose from 12 visual styles",
            onClick = {
                onDismiss()
                onOpenStylePicker()
            },
        )
        AppMenuActionRow(
            icon = Icons.Rounded.Search,
            title = "Search in Lyrics",
            subtitle = "Jump to matching lines",
            onClick = {
                onDismiss()
                onOpenSearch()
            },
        )
        AppMenuActionRow(
            icon = Icons.Rounded.SelectAll,
            title = "Select & Share Lines",
            subtitle = "Create a PNG lyric card",
            onClick = {
                onDismiss()
                onSelectLines()
            },
        )
        AppMenuActionRow(
            icon = Icons.Rounded.Edit,
            title = "Lyrics Timing & LRC Editor",
            subtitle = "Nudge offset, tap-to-stamp, or edit LRC",
            onClick = {
                onDismiss()
                onOpenEditor()
            },
        )
        AppMenuActionRow(
            icon = Icons.Rounded.DeleteOutline,
            title = "Mark Wrong / Clear Cache",
            subtitle = "Discard cached lyrics and re-fetch",
            onClick = {
                onClearWrong()
                onDismiss()
            },
        )
        AppMenuActionRow(
            icon = Icons.Rounded.HelpOutline,
            title = "Gesture Tips",
            subtitle = "Tap, long-press, and scroll shortcuts",
            onClick = {
                onDismiss()
                onOpenGesturesTutorial()
            },
        )
    }
}
