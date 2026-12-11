package com.looper.music.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppRadius

/**
 * Coordinates modal bottom sheet progress `t` (0f..1f) with the underlying [RecedingPage].
 */
class SheetBackdropState {
    var progress by mutableFloatStateOf(0f)
        internal set

    var sheetShouldBlur by mutableStateOf(true)
        internal set

    fun update(t: Float, isAnimating: Boolean = false) {
        progress = t.coerceIn(0f, 1f)
        sheetShouldBlur = !isAnimating && progress > 0.02f
    }
}

val LocalSheetBackdropState = compositionLocalOf { SheetBackdropState() }

typealias SheetBackdropBlurState = SheetBackdropState

class SheetProgress(val progress: Float = 0f)

@Composable
fun SheetBackdropBlur(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (0.55f * progress).coerceIn(0f, 0.55f))),
    )
}

@Composable
fun SheetBackdrop(
    progress: Float,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SheetBackdropBlur(progress = progress, modifier = modifier)
}

@Composable
fun AppBottomSheetContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        content()
    }
}

/**
 * Wraps the main page content and applies the `1 - 0.08 * t` receding scale
 * when a modal bottom sheet is presented.
 */
@Composable
fun RecedingPage(
    backdropState: SheetBackdropState = LocalSheetBackdropState.current,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scale = 1f - 0.08f * backdropState.progress
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor: Color = AppMenuTheme.SheetBackground,
    dragFraction: Float = 0f,
    showDragHandle: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = LocalSheetBackdropState.current
    val config = LocalConfiguration.current
    val isLandscape = config.screenWidthDp > config.screenHeightDp

    LaunchedEffect(sheetState.targetValue, sheetState.currentValue) {
        val targetT = if (sheetState.targetValue == SheetValue.Hidden) 0f else 1f
        val animating = sheetState.currentValue != sheetState.targetValue
        backdrop.update(targetT, isAnimating = animating)
    }

    DisposableEffect(Unit) {
        backdrop.update(1f, isAnimating = false)
        onDispose {
            backdrop.update(0f, isAnimating = false)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        modifier = modifier,
        shape = RoundedCornerShape(topStart = AppMenuTheme.SheetTopRadius, topEnd = AppMenuTheme.SheetTopRadius),
        containerColor = containerColor,
        scrimColor = AppMenuTheme.ScrimColor,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = if (showDragHandle) {
            { SheetDragHandle(dragFraction = dragFraction) }
        } else {
            null
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = if (isLandscape) {
                    Modifier.widthIn(max = 480.dp).fillMaxWidth()
                } else {
                    Modifier.fillMaxWidth()
                },
                content = content,
            )
        }
    }
}
