package com.looper.music.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Page / inline loader keeping the 120.dp default footprint and drawing [LooperLoader]
 * inside it — full size when small (<= 56.dp), or clamped 40..72.dp when used as a page loader.
 */
@Composable
fun AppLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp? = null,
) {
    val resolvedSize = size ?: 120.dp
    val mark = if (resolvedSize <= 56.dp) {
        resolvedSize
    } else {
        (resolvedSize * 0.38f).coerceIn(40.dp, 72.dp)
    }
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(resolvedSize),
            contentAlignment = Alignment.Center,
        ) {
            LooperLoader(size = mark)
        }
    }
}
