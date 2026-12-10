package com.looper.music.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Scroll controller wrapper matching `momentum_scroll_controller.dart` (Compose's
 * `LazyListState` already tracks scroll state without carrying residual fling velocity).
 */
class MomentumScrollController(
    val listState: LazyListState = LazyListState(),
)

@Composable
fun rememberMomentumScrollController(
    listState: LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
): MomentumScrollController = remember(listState) { MomentumScrollController(listState) }
