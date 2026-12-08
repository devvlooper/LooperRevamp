package com.looper.music.ui.screens.settings.pickers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.looper.music.ui.sheets.AppBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.features.online.ContentRegions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppIconSheet(
    currentIconId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    val icons = remember {
        listOf(
            "default" to "Looper",
            "neon" to "Neon",
            "mono" to "Monochrome",
            "midnight" to "Midnight",
            "sunset" to "Sunset",
            "aurora" to "Aurora",
            "vinyl" to "Vinyl",
            "minimal" to "Minimal",
            "glass" to "Glass",
            "retro" to "Retro",
            "gold" to "Gold",
            "ocean" to "Ocean",
            "crimson" to "Crimson",
        )
    }
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        ) {
            Text(
                text = "App Icon",
                style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                items(icons) { (id, label) ->
                    val selected = id == currentIconId
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.md))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            )
                            .border(
                                width = if (selected) 1.5.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(AppRadius.md),
                            )
                            .clickable {
                                onSelect(id)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label.take(2).uppercase(),
                                style = AppFonts.settingsTextStyle(
                                    assets,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = label,
                            style = AppFonts.settingsTextStyle(assets, fontSize = 11.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.lg))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccentColorSheet(
    currentColorArgb: Int,
    onSelectColor: (Int) -> Unit,
    onOpenCustomPicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    val presets = remember {
        listOf(
            0xFF6C5CE7.toInt(),
            0xFF00CEC9.toInt(),
            0xFFFF7675.toInt(),
            0xFFFD79A8.toInt(),
            0xFF0984E3.toInt(),
            0xFF00B894.toInt(),
            0xFFFDCB6E.toInt(),
            0xFFE17055.toInt(),
            0xFFA29BFE.toInt(),
            0xFF55EFC4.toInt(),
            0xFFE84393.toInt(),
            0xFF74B9FF.toInt(),
        )
    }
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        ) {
            Text(
                text = "Accent Color",
                style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(AppSpacing.md))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                presets.forEach { argb ->
                    val selected = argb == currentColorArgb
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (selected) 3.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape,
                            )
                            .clickable {
                                onSelectColor(argb)
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.md))
            Button(
                onClick = {
                    onDismiss()
                    onOpenCustomPicker()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.ColorLens, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Custom HSV Color",
                    style = AppFonts.settingsTextStyle(assets, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                )
            }
            Spacer(modifier = Modifier.height(AppSpacing.lg))
        }
    }
}

@Composable
fun CustomAccentColorDialog(
    initialColorArgb: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    val hsv = remember(initialColorArgb) {
        FloatArray(3).apply {
            android.graphics.Color.colorToHSV(initialColorArgb, this)
        }
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    val previewColor = Color.hsv(hue, saturation, value)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Custom Accent Color",
                style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(AppRadius.md))
                        .background(previewColor),
                )
                Text("Hue (${hue.toInt()}°)", style = AppFonts.settingsTextStyle(assets, fontSize = 12.sp))
                Slider(value = hue, onValueChange = { hue = it }, valueRange = 0f..360f)
                Text("Saturation (${(saturation * 100).toInt()}%)", style = AppFonts.settingsTextStyle(assets, fontSize = 12.sp))
                Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0f..1f)
                Text("Brightness (${(value * 100).toInt()}%)", style = AppFonts.settingsTextStyle(assets, fontSize = 12.sp))
                Slider(value = value, onValueChange = { value = it }, valueRange = 0.1f..1f)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(previewColor.toArgb()) }) {
                Text("Apply", style = AppFonts.settingsTextStyle(assets, fontWeight = FontWeight.SemiBold))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = AppFonts.settingsTextStyle(assets))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontFamilySheet(
    currentFont: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    val families = remember {
        listOf(
            AppFonts.STACK_SANS,
            AppFonts.DM_SANS,
            AppFonts.INTER,
            AppFonts.POPPINS,
            AppFonts.SPACE_GROTESK,
            AppFonts.PLUS_JAKARTA,
            AppFonts.OUTFIT,
            AppFonts.SYSTEM_DEFAULT,
        )
    }
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md)) {
            Text(
                text = "Font Family",
                style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            families.forEach { family ->
                val selected = family == currentFont
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.md))
                        .clickable {
                            onSelect(family)
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = family,
                        style = AppFonts.settingsTextStyle(
                            assets,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        ),
                    )
                    if (selected) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.lg))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AvatarPickerSheet(
    currentAvatarId: String,
    avatarDynamicColor: Boolean,
    onSelectAvatar: (String) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    val avatars = remember { (1..10).map { "avatar_$it" } }
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md)) {
            Text(
                text = "Choose Avatar",
                style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Dynamic Accent Color",
                    style = AppFonts.settingsTextStyle(assets, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                )
                Switch(checked = avatarDynamicColor, onCheckedChange = onToggleDynamicColor)
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(avatars) { id ->
                    val selected = id == currentAvatarId
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                            )
                            .border(
                                width = if (selected) 2.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = CircleShape,
                            )
                            .clickable {
                                onSelectAvatar(id)
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = id,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.lg))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsServicesSheet(
    enabledServices: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    val allProviders = remember {
        listOf(
            "LrcLib", "Musixmatch", "Apple Music", "Spotify", "NetEase",
            "QQ Music", "Genius", "LyricsOvh", "SimpMusic", "Kugou",
            "PetitLyrics", "Megalobiz", "ChartLyrics", "AZLyrics", "LyricFind",
            "JioSaavn", "Deezer", "Tidal", "YouTube", "Embedded", "Local LRC",
        )
    }
    val ordered = remember(enabledServices) {
        mutableStateListOf<String>().apply {
            addAll(enabledServices.filter { it in allProviders })
            addAll(allProviders.filter { it !in this })
        }
    }
    val enabledSet = remember(enabledServices) {
        mutableStateListOf<String>().apply { addAll(enabledServices) }
    }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Lyrics Providers (${enabledSet.size}/21)",
                    style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                )
                TextButton(onClick = {
                    onSave(ordered.filter { it in enabledSet })
                    onDismiss()
                }) {
                    Text("Save", style = AppFonts.settingsTextStyle(assets, fontWeight = FontWeight.SemiBold))
                }
            }
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                itemsIndexed(ordered) { index, provider ->
                    val isEnabled = provider in enabledSet
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { checked ->
                                if (checked && provider !in enabledSet) enabledSet.add(provider)
                                else if (!checked) enabledSet.remove(provider)
                            },
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = provider,
                            style = AppFonts.settingsTextStyle(assets, fontSize = 14.sp),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                if (index > 0) {
                                    val item = ordered.removeAt(index)
                                    ordered.add(index - 1, item)
                                }
                            },
                            enabled = index > 0,
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                        }
                        IconButton(
                            onClick = {
                                if (index < ordered.lastIndex) {
                                    val item = ordered.removeAt(index)
                                    ordered.add(index + 1, item)
                                }
                            },
                            enabled = index < ordered.lastIndex,
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.md))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressBarStyleSheet(
    currentStyle: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val styles = remember { listOf("Wavy", "Classic", "Thick", "Minimal", "Segmented", "Glow") }
    SimpleOptionSheet(
        title = "Progress Bar Style",
        options = styles,
        currentValue = currentStyle,
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualityBadgeSheet(
    showBadge: Boolean,
    currentLook: String,
    onToggleShow: (Boolean) -> Unit,
    onSelectLook: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    val looks = remember { listOf("Pill", "Outlined", "Minimal", "Technical") }
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md)) {
            Text("Quality Badge", style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show Quality Badge", style = AppFonts.settingsTextStyle(assets, fontSize = 15.sp))
                Switch(checked = showBadge, onCheckedChange = onToggleShow)
            }
            Spacer(modifier = Modifier.height(8.dp))
            looks.forEach { look ->
                val selected = look.equals(currentLook, ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.md))
                        .clickable { onSelectLook(look) }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(look, style = AppFonts.settingsTextStyle(assets, fontSize = 14.sp))
                    if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.lg))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtworkVisualizerSheet(
    enabled: Boolean,
    intensity: Float,
    syncMs: Int,
    onToggle: (Boolean) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onSyncMsChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md)) {
            Text("Artwork Visualizer", style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Enable Visualizer", style = AppFonts.settingsTextStyle(assets, fontSize = 15.sp))
                Switch(checked = enabled, onCheckedChange = onToggle)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Intensity (${(intensity * 100).toInt()}%)", style = AppFonts.settingsTextStyle(assets, fontSize = 13.sp))
            Slider(value = intensity, onValueChange = onIntensityChange, valueRange = 0.1f..1.0f)
            Text("Audio Sync Offset (${syncMs}ms)", style = AppFonts.settingsTextStyle(assets, fontSize = 13.sp))
            Slider(value = syncMs.toFloat(), onValueChange = { onSyncMsChange(it.toInt()) }, valueRange = 0f..600f)
            Spacer(modifier = Modifier.height(AppSpacing.lg))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentRegionsSheet(
    currentRegionCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        ContentRegions.all.filter {
            query.isBlank() || it.name.contains(query, ignoreCase = true) || it.code.contains(query, ignoreCase = true)
        }
    }
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md)) {
            Text("Content Region (${ContentRegions.all.size})", style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search country...", style = AppFonts.settingsTextStyle(assets, fontSize = 13.sp)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                items(filtered) { region ->
                    val selected = region.code.equals(currentRegionCode, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.md))
                            .clickable {
                                onSelect(region.code)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${region.name} (${region.code})", style = AppFonts.settingsTextStyle(assets, fontSize = 14.sp))
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.md))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSheet(
    currentLocale: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val locales = remember {
        listOf(
            "" to "System Default",
            "en" to "English",
            "es" to "Español",
            "fr" to "Français",
            "de" to "Deutsch",
            "it" to "Italiano",
            "pt" to "Português",
            "ru" to "Русский",
            "ja" to "日本語",
            "ko" to "한국어",
            "zh" to "中文",
            "hi" to "हिन्दी",
            "ar" to "العربية",
            "tr" to "Türkçe",
            "id" to "Bahasa Indonesia",
        )
    }
    val assets = LocalContext.current.assets
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md)) {
            Text("Language", style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                items(locales) { (code, name) ->
                    val selected = code == currentLocale
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.md))
                            .clickable {
                                onSelect(code)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(name, style = AppFonts.settingsTextStyle(assets, fontSize = 14.sp))
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.md))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistImportSheet(
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    val formats = remember {
        listOf("M3U", "M3U8", "PLS", "XSPF", "ASX", "WPL", "B4S", "CUE", "JSON", "CSV", "TXT")
    }
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md)) {
            Text("Import Playlist", style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Supported formats: ${formats.joinToString(", ")}",
                style = AppFonts.settingsTextStyle(assets, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp),
            )
            Spacer(modifier = Modifier.height(AppSpacing.md))
            Button(
                onClick = {
                    onDismiss()
                    onPickFile()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Choose Playlist File", style = AppFonts.settingsTextStyle(assets, fontWeight = FontWeight.SemiBold))
            }
            Spacer(modifier = Modifier.height(AppSpacing.lg))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimpleOptionSheet(
    title: String,
    options: List<String>,
    currentValue: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md)) {
            Text(title, style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))
            options.forEach { option ->
                val selected = option.equals(currentValue, ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.md))
                        .clickable {
                            onSelect(option)
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(option, style = AppFonts.settingsTextStyle(assets, fontSize = 14.sp))
                    if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.lg))
        }
    }
}
