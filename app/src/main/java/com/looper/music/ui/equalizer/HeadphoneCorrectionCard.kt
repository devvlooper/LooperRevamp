package com.looper.music.ui.equalizer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import com.looper.music.playback.dsp.AutoEqIndexEntry

/**
 * Headphone Correction (AutoEQ) card:
 * - Search & select AutoEQ profile
 * - Bass (-12..+12 dB) & Tilt (-1.5..+1.5 dB/oct) sliders
 * - Per-device save badge
 * - "Disabled on phone speaker" banner when `isSpeaker` is true
 */
@Composable
fun HeadphoneCorrectionCard(
    autoEqResults: List<AutoEqIndexEntry>,
    selectedAutoEqName: String?,
    autoEqBassDb: Double = 0.0,
    autoEqTiltDbPerOct: Double = 0.0,
    isSpeaker: Boolean = false,
    activeDeviceKey: String = "headphones",
    onSearchAutoEq: (String) -> Unit,
    onSelectAutoEq: (AutoEqIndexEntry) -> Unit,
    onBassChanged: (Double) -> Unit = {},
    onTiltChanged: (Double) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.xxxl))
            .background(Color(0xFF101010))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Headphones,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Headphone Correction",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(AppRadius.md))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "Saved per device · $activeDeviceKey",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }

        if (isSpeaker) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppRadius.md))
                    .background(Color(0xFFFFB74D).copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speaker,
                    contentDescription = null,
                    tint = Color(0xFFFFB74D),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Disabled on phone speaker",
                    color = Color(0xFFFFB74D),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        selectedAutoEqName?.let { name ->
            Text(
                text = "Active profile: $name",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search headphones (e.g. HD650)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    TouchHaptics.light(context)
                    onSearchAutoEq(query)
                },
            ) {
                Text("Find")
            }
        }

        if (autoEqResults.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(autoEqResults.take(20), key = { it.path }) { entry ->
                    val selected = entry.name == selectedAutoEqName
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.xl))
                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.08f))
                            .clickable {
                                TouchHaptics.selection(context)
                                onSelectAutoEq(entry)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = entry.name,
                            color = if (selected) Color.Black else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(2.dp))
        Text(
            text = "AutoEQ Bass (${"%.1f".format(autoEqBassDb)} dB)",
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 12.sp,
        )
        Slider(
            value = autoEqBassDb.toFloat().coerceIn(-12f, 12f),
            onValueChange = { onBassChanged(it.toDouble()) },
            valueRange = -12f..12f,
        )

        Text(
            text = "AutoEQ Tilt (${"%.2f".format(autoEqTiltDbPerOct)} dB/oct)",
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 12.sp,
        )
        Slider(
            value = autoEqTiltDbPerOct.toFloat().coerceIn(-1.5f, 1.5f),
            onValueChange = { onTiltChanged(it.toDouble()) },
            valueRange = -1.5f..1.5f,
        )
    }
}
