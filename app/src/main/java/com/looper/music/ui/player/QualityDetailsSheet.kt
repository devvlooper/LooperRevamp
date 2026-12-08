package com.looper.music.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppColors
import com.looper.music.data.db.SongEntity
import com.looper.music.playback.analyze.AudioHeaderAnalyzer
import com.looper.music.playback.analyze.AudioTechnicalInfo
import com.looper.music.platform.AudioOutputInfo
import com.looper.music.platform.AudioSystemInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File

private data class QualityInfoCardModel(
    val title: String,
    val primary: String,
    val rows: List<Pair<String, String>>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualityDetailsSheet(
    song: SongEntity,
    accentColor: Color,
    onBypassDsp: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var techInfo by remember(song.filePath) { mutableStateOf<AudioTechnicalInfo?>(null) }
    var sysInfo by remember { mutableStateOf<AudioSystemInfo?>(null) }

    LaunchedEffect(song.filePath) {
        val file = File(song.filePath)
        if (file.exists()) {
            techInfo = AudioHeaderAnalyzer.inspect(file, song.durationMs ?: 0L, song.bitrate ?: 0)
        }
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            sysInfo = AudioOutputInfo.collect(context)
            delay(2500L)
        }
    }

    val tier = resolveQualityTier(song)
    val device = sysInfo?.activeDevice
    val cards = listOf(
        QualityInfoCardModel(
            title = "Format",
            primary = techInfo?.codec ?: song.filePath.substringAfterLast('.', "AUDIO").uppercase(),
            rows = listOf(
                "Tier" to tier.label,
                "Bit Depth" to "${techInfo?.bitsPerSample ?: song.bitDepth ?: 16}-bit",
                "Sample Rate" to "${(techInfo?.sampleRateHz ?: song.sampleRate ?: 44100)} Hz",
                "Bitrate" to "${techInfo?.bitrateKbps ?: song.bitrate ?: 0} kbps",
            ),
        ),
        QualityInfoCardModel(
            title = "Decoder",
            primary = "Media3 ExoPlayer",
            rows = listOf(
                "Mode" to if (techInfo?.isLossless == true) "Lossless PCM" else "Compressed",
                "Channels" to "${techInfo?.channels ?: 2} ch",
                "ReplayGain" to "Auto",
            ),
        ),
        QualityInfoCardModel(
            title = "Output",
            primary = "${sysInfo?.nativeSampleRate ?: 48000} Hz",
            rows = listOf(
                "Frames/Buffer" to "${sysInfo?.framesPerBuffer ?: 256}",
                "Low Latency" to if (sysInfo?.lowLatency == true) "Yes" else "No",
                "Pro Audio" to if (sysInfo?.proAudio == true) "Yes" else "No",
            ),
        ),
        QualityInfoCardModel(
            title = "Device",
            primary = device?.name ?: "Speaker",
            rows = listOf(
                "Route" to (device?.kind ?: "Built-in"),
                "BT Codec" to (device?.bluetoothCodec ?: "N/A"),
                "Bit-Perfect" to if (device?.bitPerfect == true) "Ready" else "Resampled",
            ),
        ),
        QualityInfoCardModel(
            title = "DSP",
            primary = if (device?.bitPerfect == true) "Bypassed" else "Active Pipeline",
            rows = listOf(
                "Spatializer" to if (sysInfo?.spatialEnabled == true) "Enabled" else "Off",
                "Float Output" to if (device?.supportsFloat == true) "32-bit Float" else "16/24-bit",
            ),
        ),
        QualityInfoCardModel(
            title = "Phone HAL",
            primary = "${sysInfo?.manufacturer ?: "Android"} ${sysInfo?.model ?: ""}".trim(),
            rows = listOf(
                "Android" to "API ${sysInfo?.sdkInt ?: 0}",
                "Max Bits" to "${device?.maxBits ?: 24}-bit",
                "Max Channels" to "${device?.maxChannels ?: 2}",
            ),
        ),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AppColors.Grey14,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Audio Signal Path",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(cards) { card ->
                    Column(
                        modifier = Modifier
                            .width(220.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(card.title, color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(card.primary, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(2.dp))
                        card.rows.forEach { (k, v) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(k, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                                Text(v, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            if (onBypassDsp != null) {
                Button(
                    onClick = onBypassDsp,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    Text("Bypass all DSP for Bit-Perfect", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
