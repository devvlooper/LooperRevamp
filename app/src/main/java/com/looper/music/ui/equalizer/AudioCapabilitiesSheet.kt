package com.looper.music.ui.equalizer

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import com.looper.music.ui.sheets.AppMenuInfoRow
import com.looper.music.ui.sheets.AppMenuSheet

/**
 * Live Android Audio HAL capabilities bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioCapabilitiesSheet(
    deviceName: String,
    sampleRateHz: Int,
    bitDepth: Int,
    channelCount: Int,
    isSpeaker: Boolean,
    isBitPerfect: Boolean,
    onDismiss: () -> Unit,
) {
    AppMenuSheet(
        onDismissRequest = onDismiss,
        title = "Audio Output Capabilities",
    ) {
        AppMenuInfoRow("Output Device", deviceName.ifBlank { if (isSpeaker) "Phone Speaker" else "External Audio" })
        AppMenuInfoRow("Sample Rate", "${sampleRateHz} Hz")
        AppMenuInfoRow("Bit Depth", "$bitDepth-bit")
        AppMenuInfoRow("Channels", "$channelCount ch")
        AppMenuInfoRow("Bit-Perfect Path", if (isBitPerfect) "Active (DSP Bypassed)" else "DSP Active")
    }
}
