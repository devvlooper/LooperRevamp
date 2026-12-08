package com.looper.music.ui.screens.songinfo

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.playback.analyze.AudioHeaderAnalyzer
import com.looper.music.playback.analyze.SpectrogramEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun AudioAnalysisCard(
    filePath: String,
    durationMs: Long,
    bitrateKbps: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary

    val techInfo = remember(filePath) {
        AudioHeaderAnalyzer.inspect(File(filePath), durationMs, bitrateKbps)
    }
    var isAnalyzing by remember { mutableStateOf(false) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cutoffHz by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
            .padding(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Acoustic Spectral Analysis",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            if (isAnalyzing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = accent,
                )
            } else if (bitmap == null) {
                Text(
                    text = "Analyze",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            scope.launch {
                                isAnalyzing = true
                                withContext(Dispatchers.Default) {
                                    val engine = SpectrogramEngine(
                                        context,
                                        kotlinx.serialization.json.Json { ignoreUnknownKeys = true },
                                    )
                                    val result = engine.analyze(filePath)
                                    bitmap = null
                                    cutoffHz = null
                                }
                                isAnalyzing = false
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        if (techInfo != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "${techInfo.codec} • ${techInfo.sampleRateHz} Hz • ${techInfo.channels}ch • ${techInfo.bitrateKbps} kbps",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.65f),
            )
        }

        if (bitmap != null) {
            Spacer(Modifier.height(12.dp))
            SpectrogramView(
                bitmap = bitmap,
                sampleRateHz = techInfo?.sampleRateHz ?: 44100,
                spectralCutoffHz = cutoffHz,
            )
        }
    }
}
