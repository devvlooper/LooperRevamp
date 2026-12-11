package com.looper.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.platform.TouchHaptics
import com.looper.music.playback.dsp.AutoEqIndexEntry
import com.looper.music.playback.dsp.BuiltInEqPresets
import com.looper.music.playback.dsp.CustomEqPreset
import com.looper.music.playback.dsp.DspConfig
import com.looper.music.playback.dsp.EqSlot
import com.looper.music.ui.equalizer.AudioCapabilitiesSheet
import com.looper.music.ui.equalizer.CustomFilterInput
import com.looper.music.ui.equalizer.DspCard
import com.looper.music.ui.equalizer.EqualizerBandsRow
import com.looper.music.ui.equalizer.EqualizerModeDialog
import com.looper.music.ui.equalizer.EqualizerScopeMode
import com.looper.music.ui.equalizer.HeadphoneCorrectionCard
import com.looper.music.ui.equalizer.InteractiveEqualizerGraph
import com.looper.music.ui.equalizer.PresetChips

/**
 * 1:1 port of `EqualizerViewMode` (`lib/ui/android/player/equalizer/android_equalizer_screen.dart`).
 */
enum class EqualizerViewMode {
    Graph,
    Sliders,
}

@Composable
fun AndroidEqualizerScreen(
    dspConfig: DspConfig,
    autoEqResults: List<AutoEqIndexEntry>,
    selectedAutoEqName: String?,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onBandChanged: (Int, Double) -> Unit,
    onPreampChanged: (Double) -> Unit,
    onBassChanged: (Double) -> Unit,
    onTrebleChanged: (Double) -> Unit,
    onResetFlat: () -> Unit,
    onSearchAutoEq: (String) -> Unit,
    onSelectAutoEq: (AutoEqIndexEntry) -> Unit,
    onUpdateSlot: (Int, Double) -> Unit = { _, _ -> },
    monoEnabled: Boolean = false,
    onToggleMono: (Boolean) -> Unit = {},
    customPresets: List<CustomEqPreset> = emptyList(),
    onSaveCustomPreset: (String) -> Unit = {},
    onDeleteCustomPreset: (String) -> Unit = {},
    autoEqBassDb: Double = 0.0,
    autoEqTiltDbPerOct: Double = 0.0,
    onAutoEqBassChanged: (Double) -> Unit = {},
    onAutoEqTiltChanged: (Double) -> Unit = {},
    isSpeaker: Boolean = false,
    activeDeviceKey: String = "headphones",
) {
    EqualizerScreen(
        dspConfig = dspConfig,
        autoEqResults = autoEqResults,
        selectedAutoEqName = selectedAutoEqName,
        onBack = onBack,
        onToggleEnabled = onToggleEnabled,
        onBandChanged = onBandChanged,
        onPreampChanged = onPreampChanged,
        onBassChanged = onBassChanged,
        onTrebleChanged = onTrebleChanged,
        onResetFlat = onResetFlat,
        onSearchAutoEq = onSearchAutoEq,
        onSelectAutoEq = onSelectAutoEq,
        onUpdateSlot = onUpdateSlot,
        monoEnabled = monoEnabled,
        onToggleMono = onToggleMono,
        customPresets = customPresets,
        onSaveCustomPreset = onSaveCustomPreset,
        onDeleteCustomPreset = onDeleteCustomPreset,
        autoEqBassDb = autoEqBassDb,
        autoEqTiltDbPerOct = autoEqTiltDbPerOct,
        onAutoEqBassChanged = onAutoEqBassChanged,
        onAutoEqTiltChanged = onAutoEqTiltChanged,
        isSpeaker = isSpeaker,
        activeDeviceKey = activeDeviceKey,
    )
}

@Composable
fun EqualizerScreen(
    dspConfig: DspConfig,
    autoEqResults: List<AutoEqIndexEntry>,
    selectedAutoEqName: String?,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onBandChanged: (Int, Double) -> Unit,
    onPreampChanged: (Double) -> Unit,
    onBassChanged: (Double) -> Unit,
    onTrebleChanged: (Double) -> Unit,
    onResetFlat: () -> Unit,
    onSearchAutoEq: (String) -> Unit,
    onSelectAutoEq: (AutoEqIndexEntry) -> Unit,
    onUpdateSlot: (Int, Double) -> Unit = { _, _ -> },
    monoEnabled: Boolean = false,
    onToggleMono: (Boolean) -> Unit = {},
    customPresets: List<CustomEqPreset> = emptyList(),
    onSaveCustomPreset: (String) -> Unit = {},
    onDeleteCustomPreset: (String) -> Unit = {},
    autoEqBassDb: Double = 0.0,
    autoEqTiltDbPerOct: Double = 0.0,
    onAutoEqBassChanged: (Double) -> Unit = {},
    onAutoEqTiltChanged: (Double) -> Unit = {},
    isSpeaker: Boolean = false,
    activeDeviceKey: String = "headphones",
    customFilterString: String = "",
    onApplyCustomFilter: (String) -> Unit = {},
    scopeMode: EqualizerScopeMode = EqualizerScopeMode.GLOBAL,
    onScopeModeChanged: (EqualizerScopeMode) -> Unit = {},
    deviceName: String = "",
    sampleRateHz: Int = 48000,
    bitDepth: Int = 24,
    channelCount: Int = 2,
) {
    val context = LocalContext.current
    val accentColor = MaterialTheme.colorScheme.primary
    var showCapabilities by remember { mutableStateOf(false) }
    var showModeDialog by remember { mutableStateOf(false) }

    val bands0To17 = remember(dspConfig.gains) {
        List(18) { i -> dspConfig.bandGain(i) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentPadding = PaddingValues(bottom = AppSpacing.s32),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s14),
    ) {
        // Header with 48x48 back circle, title, scope pill, capabilities info, and master switch
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable {
                            TouchHaptics.light(context)
                            onBack()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Equalizer",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${scopeMode.title} · Tap to switch",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 12.sp,
                        modifier = Modifier.clickable { showModeDialog = true },
                    )
                }
                IconButton(onClick = { showCapabilities = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "Audio capabilities",
                        tint = Color.White.copy(alpha = 0.7f),
                    )
                }
                Switch(
                    checked = dspConfig.enabled,
                    onCheckedChange = {
                        TouchHaptics.light(context)
                        onToggleEnabled(it)
                    },
                )
            }
        }

        // Interactive 3-curve Equalizer Graph
        item {
            Box(modifier = Modifier.padding(horizontal = AppSpacing.s16)) {
                InteractiveEqualizerGraph(
                    gains = bands0To17,
                    enabled = dspConfig.enabled,
                    accentColor = accentColor,
                    autoEqGains = dspConfig.autoEqBandsDb,
                    onBandChanged = onBandChanged,
                )
            }
        }

        // Preset Chips (8 built-in + custom + Save)
        item {
            PresetChips(
                currentBands = bands0To17,
                customPresets = customPresets,
                onSelectBuiltInPreset = { name ->
                    val next = BuiltInEqPresets.applyPresetToGains(name, dspConfig.gains)
                    for (i in 0 until 18) {
                        onBandChanged(i, next[i])
                    }
                    onBassChanged(next[EqSlot.BASS_BOOST_DB])
                    onTrebleChanged(next[EqSlot.TREBLE_BOOST_DB])
                },
                onSelectCustomPreset = { preset ->
                    for (i in 0 until 18) {
                        onBandChanged(i, preset.gains.getOrElse(i) { 0.0 })
                    }
                },
                onSaveCustomPreset = onSaveCustomPreset,
                onDeleteCustomPreset = onDeleteCustomPreset,
                modifier = Modifier.padding(horizontal = AppSpacing.s16),
            )
        }

        // 18-Band Vertical Custom-Drawn Sliders + Preamp
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s16)
                    .clip(RoundedCornerShape(AppRadius.card))
                    .background(Color(0xFF101010))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Preamp (${"%.1f".format(dspConfig.preampDb)} dB)",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Reset Flat",
                        color = accentColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable {
                            TouchHaptics.light(context)
                            onResetFlat()
                        },
                    )
                }
                Slider(
                    value = dspConfig.preampDb.toFloat(),
                    onValueChange = { onPreampChanged(it.toDouble()) },
                    valueRange = -12f..12f,
                )
                Spacer(Modifier.height(4.dp))
                EqualizerBandsRow(
                    gains = bands0To17,
                    enabled = dspConfig.enabled,
                    onBandChanged = onBandChanged,
                )
            }
        }

        // 10-Module DSP Suite Card
        item {
            DspCard(
                dspConfig = dspConfig,
                monoEnabled = monoEnabled,
                onUpdateSlot = onUpdateSlot,
                onToggleMono = onToggleMono,
                onBassChanged = onBassChanged,
                onTrebleChanged = onTrebleChanged,
                modifier = Modifier.padding(horizontal = AppSpacing.s16),
            )
        }

        // Headphone Correction (AutoEQ) Card
        item {
            HeadphoneCorrectionCard(
                autoEqResults = autoEqResults,
                selectedAutoEqName = selectedAutoEqName,
                autoEqBassDb = autoEqBassDb,
                autoEqTiltDbPerOct = autoEqTiltDbPerOct,
                isSpeaker = isSpeaker,
                activeDeviceKey = activeDeviceKey,
                onSearchAutoEq = onSearchAutoEq,
                onSelectAutoEq = onSelectAutoEq,
                onBassChanged = onAutoEqBassChanged,
                onTiltChanged = onAutoEqTiltChanged,
                modifier = Modifier.padding(horizontal = AppSpacing.s16),
            )
        }

        // Custom Filter Chain Input
        item {
            CustomFilterInput(
                filterString = customFilterString,
                onApplyFilter = onApplyCustomFilter,
                modifier = Modifier.padding(horizontal = AppSpacing.s16),
            )
        }
    }

    if (showCapabilities) {
        AudioCapabilitiesSheet(
            deviceName = deviceName,
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth,
            channelCount = channelCount,
            isSpeaker = isSpeaker,
            isBitPerfect = !dspConfig.enabled,
            onDismiss = { showCapabilities = false },
        )
    }

    if (showModeDialog) {
        EqualizerModeDialog(
            currentMode = scopeMode,
            onSelectMode = onScopeModeChanged,
            onDismiss = { showModeDialog = false },
        )
    }
}
