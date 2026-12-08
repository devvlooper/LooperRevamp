package com.looper.music.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportUsSheet(
    title: String = "Enjoying Looper?",
    body: String = "Looper is built independently. If it makes your music sound better, consider supporting development.",
    primaryLabel: String = "Support Looper",
    onSupportClick: () -> Unit,
    onLaterClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s20, vertical = AppSpacing.s12),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s12),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = AppColors.textSub)
            Button(onClick = onSupportClick, modifier = Modifier.fillMaxWidth()) {
                Text(primaryLabel)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s10),
            ) {
                OutlinedButton(onClick = onLaterClick, modifier = Modifier.weight(1f)) {
                    Text("Maybe Later")
                }
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Dismiss")
                }
            }
            Spacer(Modifier.height(AppSpacing.s8))
        }
    }
}
