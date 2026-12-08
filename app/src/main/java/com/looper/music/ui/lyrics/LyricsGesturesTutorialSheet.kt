package com.looper.music.ui.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsGesturesTutorialSheet(
    accentColor: Color,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141519),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Lyrics Gestures",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )

            GestureTipRow(
                icon = Icons.Rounded.TouchApp,
                title = "Tap any line",
                subtitle = "Jump playback directly to that lyric timestamp and resume sync.",
                accentColor = accentColor,
            )
            GestureTipRow(
                icon = Icons.Rounded.AdsClick,
                title = "Long-press a line",
                subtitle = "Enter multi-line selection to copy text or share a PNG lyric card.",
                accentColor = accentColor,
            )
            GestureTipRow(
                icon = Icons.Rounded.SwipeVertical,
                title = "Scroll freely",
                subtitle = "Auto-scroll pauses while you browse; tap \"Resume sync\" to snap back.",
                accentColor = accentColor,
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun GestureTipRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.68f),
            )
        }
    }
}
