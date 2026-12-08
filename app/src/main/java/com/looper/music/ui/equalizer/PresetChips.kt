package com.looper.music.ui.equalizer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.platform.TouchHaptics
import com.looper.music.playback.dsp.BuiltInEqPresets
import com.looper.music.playback.dsp.CustomEqPreset
import kotlin.math.abs

/**
 * Horizontal preset chips row:
 * - 8 built-in presets (`Flat`, `Bass Booster`, `Treble Booster`, `Vocal Booster`, `Electronic`, `Rock`, `Pop`, `Jazz`)
 * - User-saved `CustomEqPreset` chips with delete button
 * - `+ Save` chip opening Save Preset dialog
 */
@Composable
fun PresetChips(
    currentBands: List<Double>,
    customPresets: List<CustomEqPreset> = emptyList(),
    onSelectBuiltInPreset: (String) -> Unit,
    onSelectCustomPreset: (CustomEqPreset) -> Unit = {},
    onSaveCustomPreset: (String) -> Unit = {},
    onDeleteCustomPreset: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }

    fun matchesBands(target: List<Double>): Boolean {
        if (currentBands.size < 18 || target.size < 18) return false
        for (i in 0 until 18) {
            if (abs(currentBands[i] - target[i]) > 0.5) return false
        }
        return true
    }

    val jost = AppFonts.family(AppFonts.JOST)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Save Preset chip (matches preset_chips.dart: height 40, r 20, px 16, white@0.08)
        Box(
            modifier = Modifier
                .height(40.dp)
                .clip(RoundedCornerShape(AppRadius.xxl))
                .background(Color.White.copy(alpha = 0.08f))
                .clickable {
                    TouchHaptics.light(context)
                    presetNameInput = ""
                    showSaveDialog = true
                }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Save preset",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Save",
                    color = Color.White,
                    fontFamily = jost,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                )
            }
        }

        // Custom user presets
        customPresets.forEach { preset ->
            val isSelected = matchesBands(preset.gains)
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(AppRadius.xxl))
                    .background(if (isSelected) Color.White else Color.White.copy(alpha = 0.08f))
                    .clickable {
                        TouchHaptics.selection(context)
                        onSelectCustomPreset(preset)
                    }
                    .padding(start = 16.dp, end = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = preset.name,
                        color = if (isSelected) Color.Black else Color.White,
                        fontFamily = jost,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Delete preset",
                        tint = if (isSelected) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.5f),
                        modifier = Modifier
                            .size(14.dp)
                            .clickable {
                                TouchHaptics.light(context)
                                onDeleteCustomPreset(preset.name)
                            },
                    )
                }
            }
        }

        // 8 Built-in presets
        BuiltInEqPresets.all.forEach { (name, bands) ->
            val isSelected = matchesBands(bands)
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(AppRadius.xxl))
                    .background(if (isSelected) Color.White else Color.White.copy(alpha = 0.08f))
                    .clickable {
                        TouchHaptics.selection(context)
                        onSelectBuiltInPreset(name)
                    }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name,
                    color = if (isSelected) Color.Black else Color.White,
                    fontFamily = jost,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = Color(0xFF181818),
            title = {
                Text("Save EQ Preset", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    Text(
                        "Save your current 18-band curve and tone settings.",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = presetNameInput,
                        onValueChange = { presetNameInput = it },
                        singleLine = true,
                        label = { Text("Preset name") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = presetNameInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onSaveCustomPreset(trimmed)
                            showSaveDialog = false
                        }
                    },
                ) {
                    Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                }
            },
        )
    }
}
