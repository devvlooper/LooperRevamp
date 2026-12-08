package com.looper.music.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.looper.music.core.theme.AppSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheetContent(
    remainingMs: Long?,
    onSelectMinutes: (Int) -> Unit,
    onEndOfCurrentSong: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
    remainingSongs: Int? = null,
    onSelectSongCount: ((Int) -> Unit)? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    val assets = LocalContext.current.assets
    var customMinutes by remember { mutableIntStateOf(15) }
    var customSongs by remember { mutableIntStateOf(5) }
    val isActive = (remainingMs != null && remainingMs > 0L) || (remainingSongs != null && remainingSongs > 0)

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = AppSpacing.s24,
                    top = AppSpacing.s4,
                    end = AppSpacing.s24,
                    bottom = AppSpacing.s32,
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(AppSpacing.s12))
                Text(
                    text = "Sleep Timer",
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        weightDelta = 0,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp,
                    ),
                )
            }
            Spacer(Modifier.height(AppSpacing.s8))
            val statusText = when {
                remainingMs != null && remainingMs > 0L -> {
                    val mins = (remainingMs / 60_000L).coerceAtLeast(1L)
                    "Stopping in ${mins}m"
                }
                remainingSongs != null && remainingSongs > 0 -> {
                    "Stopping after $remainingSongs ${if (remainingSongs == 1) "song" else "songs"}"
                }
                else -> "Select when to pause playback"
            }
            Text(
                text = statusText,
                style = AppFonts.familyStyle(
                    assets = assets,
                    familyName = AppFonts.JOST,
                    weightDelta = 0,
                    color = if (isActive) accent else Color.White.copy(alpha = 0.54f),
                    fontSize = 14.sp,
                    letterSpacing = 0.sp,
                ),
            )

            Spacer(Modifier.height(AppSpacing.s24))

            TimerStepperSection(
                title = "STOP BY TIME",
                valueLabel = "${customMinutes}m",
                accent = accent,
                onMinus = { if (customMinutes > 1) customMinutes-- },
                onPlus = { customMinutes++ },
                onStart = {
                    onSelectMinutes(customMinutes)
                    onDismiss()
                },
                chips = listOf(1, 5, 10, 30, 45).map { m ->
                    "${m}m" to {
                        onSelectMinutes(m)
                        onDismiss()
                    }
                },
            )

            Spacer(Modifier.height(AppSpacing.s24))

            TimerStepperSection(
                title = "STOP BY SONG COUNT",
                valueLabel = "$customSongs ${if (customSongs == 1) "song" else "songs"}",
                accent = accent,
                onMinus = { if (customSongs > 1) customSongs-- },
                onPlus = { customSongs++ },
                onStart = {
                    if (customSongs == 1 && onSelectSongCount == null) {
                        onEndOfCurrentSong()
                    } else {
                        onSelectSongCount?.invoke(customSongs) ?: onEndOfCurrentSong()
                    }
                    onDismiss()
                },
                chips = listOf(1, 2, 3, 5, 10).map { count ->
                    val label = if (count == 1) "1 song" else "$count songs"
                    label to {
                        if (count == 1 && onSelectSongCount == null) {
                            onEndOfCurrentSong()
                        } else {
                            onSelectSongCount?.invoke(count) ?: onEndOfCurrentSong()
                        }
                        onDismiss()
                    }
                },
            )

            if (isActive) {
                Spacer(Modifier.height(AppSpacing.s24))
                Button(
                    onClick = {
                        onCancelTimer()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadius.xl),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFF5252).copy(alpha = 0.2f),
                        contentColor = Color(0xFFFF5252),
                    ),
                    border = BorderStroke(1.dp, Color(0xFFFF5252)),
                    contentPadding = PaddingValues(vertical = AppSpacing.s16),
                    elevation = ButtonDefaults.buttonElevation(0.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cancel,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(AppSpacing.s8))
                    Text(
                        text = "Cancel Sleep Timer",
                        style = AppFonts.familyStyle(
                            assets = assets,
                            familyName = AppFonts.JOST,
                            weightDelta = 0,
                            color = Color(0xFFFF5252),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.sp,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun TimerStepperSection(
    title: String,
    valueLabel: String,
    accent: Color,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onStart: () -> Unit,
    chips: List<Pair<String, () -> Unit>>,
) {
    val assets = LocalContext.current.assets
    Text(
        text = title,
        style = AppFonts.familyStyle(
            assets = assets,
            familyName = AppFonts.JOST,
            weightDelta = 0,
            color = Color.White.copy(alpha = 0.38f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp,
        ),
    )
    Spacer(Modifier.height(AppSpacing.s12))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.xl),
        color = Color.White.copy(alpha = 0.06f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s12),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onMinus,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.1f),
                        contentColor = Color.White.copy(alpha = 0.7f),
                    ),
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(AppRadius.lg)),
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                }
                Spacer(Modifier.width(AppSpacing.s16))
                Text(
                    text = valueLabel,
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        weightDelta = 0,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp,
                    ),
                )
                Spacer(Modifier.width(AppSpacing.s16))
                IconButton(
                    onClick = onPlus,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.1f),
                        contentColor = Color.White.copy(alpha = 0.7f),
                    ),
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(AppRadius.lg)),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase")
                }
            }
            Button(
                onClick = onStart,
                shape = RoundedCornerShape(AppRadius.lg),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color.Black,
                ),
                contentPadding = PaddingValues(horizontal = AppSpacing.s20, vertical = AppSpacing.s12),
            ) {
                Text(
                    text = "Start",
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        weightDelta = 0,
                        color = Color.Black,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp,
                    ),
                )
            }
        }
    }
    Spacer(Modifier.height(AppSpacing.s12))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s8),
    ) {
        chips.forEach { (label, onClick) ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(AppRadius.xl))
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable(onClick = onClick)
                    .padding(horizontal = AppSpacing.s14, vertical = AppSpacing.s8),
            ) {
                Text(
                    text = label,
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        weightDelta = 0,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp,
                    ),
                )
            }
        }
    }
}
