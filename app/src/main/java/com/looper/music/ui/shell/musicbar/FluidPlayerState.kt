package com.looper.music.ui.shell.musicbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

const val kFluidHandoff: Float = 0.999f

@Stable
class FluidPlayerState(
    initialExpanded: Boolean = false,
) {
    val expandProgress = Animatable(if (initialExpanded) 1f else 0f)
    var artworkAnchorRect by mutableStateOf<Rect?>(null)
    var miniBarBounds by mutableStateOf<Rect?>(null)
    var isDragging by mutableStateOf(false)

    val isExpanded: Boolean
        get() = expandProgress.value >= kFluidHandoff

    val isFluidMoving: Boolean
        get() = isDragging || (expandProgress.value > 0.001f && expandProgress.value < kFluidHandoff)

    suspend fun expand() {
        expandProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = 380f,
            ),
        )
    }

    suspend fun collapse() {
        expandProgress.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                dampingRatio = 0.90f,
                stiffness = 400f,
            ),
        )
    }

    fun expandAsync(scope: CoroutineScope) {
        scope.launch { expand() }
    }

    fun collapseAsync(scope: CoroutineScope) {
        scope.launch { collapse() }
    }
}

@Composable
fun rememberFluidPlayerState(initialExpanded: Boolean = false): FluidPlayerState {
    return remember { FluidPlayerState(initialExpanded) }
}
