package com.looper.music.ui.equalizer

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.looper.music.platform.TouchHaptics
import com.looper.music.playback.dsp.DspConfig
import com.looper.music.playback.dsp.EqSlot

private enum class DspModule(val code: String, val label: String) {
    DRC("DRC", "Compressor"),
    LUF("LUF", "Loudness"),
    XF("XF", "Crossfeed"),
    ST("ST", "Stereo Width"),
    SIL("SIL", "Silence Trim"),
    VOX("VOX", "Vocal Filter"),
    LO("LO", "Lo-Fi"),
    REV("REV", "Reverb"),
    SURROUND("3D", "3D Surround"),
    MONO("M", "Mono"),
}

/**
 * Interactive DSP Suite Card with all 10 DSP modules (`DRC, LUF, XF, ST, SIL, VOX, LO, REV, 3D, M`),
 * Pitch/Tempo, Tone Bass/Treble, and ReplayGain controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DspCard(
    dspConfig: DspConfig,
    monoEnabled: Boolean,
    onUpdateSlot: (Int, Double) -> Unit,
    onToggleMono: (Boolean) -> Unit,
    onBassChanged: (Double) -> Unit,
    onTrebleChanged: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var expandedModule by remember { mutableStateOf<DspModule?>(null) }

    fun isModuleActive(module: DspModule): Boolean = when (module) {
        DspModule.DRC -> dspConfig.compressorEnabled
        DspModule.LUF -> dspConfig.loudnormEnabled
        DspModule.XF -> dspConfig.crossfeedEnabled
        DspModule.ST -> dspConfig.stereoWidthEnabled
        DspModule.SIL -> dspConfig.silenceTrimEnabled
        DspModule.VOX -> dspConfig.speechFilterEnabled
        DspModule.LO -> dspConfig.lofiEnabled
        DspModule.REV -> dspConfig.reverbEnabled
        DspModule.SURROUND -> dspConfig.surroundEnabled
        DspModule.MONO -> monoEnabled
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.xxxl))
            .background(Color(0xFF101010))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "DSP Suite",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )

        // 10 DSP module chips
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DspModule.entries.forEach { module ->
                val active = isModuleActive(module)
                val selected = expandedModule == module
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(AppRadius.md))
                        .background(
                            when {
                                active -> Color.White
                                selected -> Color.White.copy(alpha = 0.14f)
                                else -> Color.White.copy(alpha = 0.06f)
                            },
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected && !active) Color.White.copy(alpha = 0.35f) else Color.Transparent,
                            shape = RoundedCornerShape(AppRadius.md),
                        )
                        .clickable {
                            TouchHaptics.selection(context)
                            expandedModule = if (selected) null else module
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = module.code,
                        color = if (active) Color.Black else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Expanded module detail panel
        AnimatedVisibility(visible = expandedModule != null) {
            val module = expandedModule ?: return@AnimatedVisibility
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppRadius.lg))
                    .background(Color.White.copy(alpha = 0.04f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${module.code} · ${module.label}",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Switch(
                        checked = isModuleActive(module),
                        onCheckedChange = { checked ->
                            TouchHaptics.light(context)
                            val v = if (checked) 1.0 else 0.0
                            when (module) {
                                DspModule.DRC -> onUpdateSlot(EqSlot.COMPRESSOR_ENABLED, v)
                                DspModule.LUF -> onUpdateSlot(EqSlot.LOUDNORM_ENABLED, v)
                                DspModule.XF -> onUpdateSlot(EqSlot.CROSSFEED_ENABLED, v)
                                DspModule.ST -> onUpdateSlot(EqSlot.STEREO_WIDTH_ENABLED, v)
                                DspModule.SIL -> onUpdateSlot(EqSlot.SILENCE_TRIM_ENABLED, v)
                                DspModule.VOX -> onUpdateSlot(EqSlot.SPEECH_ENABLED, v)
                                DspModule.LO -> onUpdateSlot(EqSlot.LOFI_ENABLED, v)
                                DspModule.REV -> onUpdateSlot(EqSlot.REVERB_ENABLED, v)
                                DspModule.SURROUND -> onUpdateSlot(EqSlot.SURROUND_ENABLED, v)
                                DspModule.MONO -> onToggleMono(checked)
                            }
                        },
                    )
                }

                when (module) {
                    DspModule.DRC -> {
                        DspSliderRow(
                            label = "Threshold (${"%.1f".format(dspConfig.compressorThresholdDb)} dB)",
                            value = dspConfig.compressorThresholdDb.toFloat(),
                            range = -40f..0f,
                            onChange = { onUpdateSlot(EqSlot.COMPRESSOR_THRESHOLD_DB, it.toDouble()) },
                        )
                        DspSliderRow(
                            label = "Ratio (${"%.1f".format(dspConfig.compressorRatio)}:1)",
                            value = dspConfig.compressorRatio.toFloat(),
                            range = 1f..20f,
                            onChange = { onUpdateSlot(EqSlot.COMPRESSOR_RATIO, it.toDouble()) },
                        )
                    }
                    DspModule.LUF -> {
                        DspSliderRow(
                            label = "Target (${"%.1f".format(dspConfig.loudnormTargetLufs)} LUFS)",
                            value = dspConfig.loudnormTargetLufs.toFloat(),
                            range = -70f..-5f,
                            onChange = { onUpdateSlot(EqSlot.LOUDNORM_TARGET_LUFS, it.toDouble()) },
                        )
                    }
                    DspModule.XF -> {
                        DspSliderRow(
                            label = "Crossfeed (${(dspConfig.crossfeedStrength * 100).toInt()}%)",
                            value = dspConfig.crossfeedStrength.toFloat(),
                            range = 0f..1f,
                            onChange = { onUpdateSlot(EqSlot.CROSSFEED_STRENGTH, it.toDouble()) },
                        )
                    }
                    DspModule.ST -> {
                        DspSliderRow(
                            label = "Width (${"%.1f".format(dspConfig.stereoWidthFactor)})",
                            value = dspConfig.stereoWidthFactor.toFloat(),
                            range = -10f..10f,
                            onChange = { onUpdateSlot(EqSlot.STEREO_WIDTH_FACTOR, it.toDouble()) },
                        )
                    }
                    DspModule.SIL -> {
                        DspSliderRow(
                            label = "Silence Threshold (${"%.0f".format(dspConfig.silenceTrimThresholdDb)} dB)",
                            value = dspConfig.silenceTrimThresholdDb.toFloat(),
                            range = -60f..-30f,
                            onChange = { onUpdateSlot(EqSlot.SILENCE_TRIM_THRESHOLD_DB, it.toDouble()) },
                        )
                    }
                    DspModule.VOX -> {
                        DspSliderRow(
                            label = "Highpass (${dspConfig.speechHighpassHz.toInt()} Hz)",
                            value = dspConfig.speechHighpassHz.toFloat(),
                            range = 100f..300f,
                            onChange = { onUpdateSlot(EqSlot.SPEECH_HPF_HZ, it.toDouble()) },
                        )
                        DspSliderRow(
                            label = "Lowpass (${dspConfig.speechLowpassHz.toInt()} Hz)",
                            value = dspConfig.speechLowpassHz.toFloat(),
                            range = 3000f..6000f,
                            onChange = { onUpdateSlot(EqSlot.SPEECH_LPF_HZ, it.toDouble()) },
                        )
                    }
                    DspModule.LO, DspModule.REV, DspModule.SURROUND, DspModule.MONO -> {
                        Text(
                            text = "Toggle switch above to enable or bypass ${module.label}.",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        // Tone Shelving (Bass / Treble)
        DspSliderRow(
            label = "Bass Boost (${"%.1f".format(dspConfig.bassBoostDb)} dB)",
            value = dspConfig.bassBoostDb.toFloat(),
            range = -10f..15f,
            onChange = { onBassChanged(it.toDouble()) },
        )
        DspSliderRow(
            label = "Treble Boost (${"%.1f".format(dspConfig.trebleBoostDb)} dB)",
            value = dspConfig.trebleBoostDb.toFloat(),
            range = -10f..15f,
            onChange = { onTrebleChanged(it.toDouble()) },
        )

        // Pitch & Tempo
        DspSliderRow(
            label = "Pitch (${"%.2f".format(dspConfig.pitch)}x)",
            value = dspConfig.pitch,
            range = 0.5f..2.0f,
            onChange = { onUpdateSlot(EqSlot.PITCH, it.toDouble()) },
        )
        DspSliderRow(
            label = "Tempo (${"%.2f".format(dspConfig.tempo)}x)",
            value = dspConfig.tempo,
            range = 0.5f..3.0f,
            onChange = { onUpdateSlot(EqSlot.TEMPO, it.toDouble()) },
        )

        // ReplayGain Mode & Preamp
        Spacer(Modifier.height(2.dp))
        Text(
            text = "ReplayGain",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("Off", "Track", "Album").forEachIndexed { mode, label ->
                val selected = dspConfig.replayGainMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(AppRadius.md))
                        .background(if (selected) Color.White else Color.White.copy(alpha = 0.06f))
                        .clickable {
                            TouchHaptics.selection(context)
                            onUpdateSlot(EqSlot.REPLAYGAIN_MODE, mode.toDouble())
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.Black else Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (dspConfig.replayGainMode != 0) {
            DspSliderRow(
                label = "RG Preamp (${"%.1f".format(dspConfig.replayGainPreampDb)} dB)",
                value = dspConfig.replayGainPreampDb.toFloat(),
                range = -20f..20f,
                onChange = { onUpdateSlot(EqSlot.REPLAYGAIN_PREAMP_DB, it.toDouble()) },
            )
        }
    }
}

@Composable
private fun DspSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
        )
    }
}
