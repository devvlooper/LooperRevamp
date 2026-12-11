package com.looper.music.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 1:1 port of `PremiumLoadingView` (`lib/ui/android/widgets/premium_loading_view.dart`).
 */
@Composable
fun PremiumLoadingView(
    message: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppLoadingIndicator()
        if (!message.isNullOrBlank()) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = message,
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 14.sp,
            )
        }
    }
}
