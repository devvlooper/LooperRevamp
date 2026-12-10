package com.looper.music.ui.shell.musicbar

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Rect
import com.looper.music.core.utils.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Progress at which the morphing art hands over to the real artwork (and the mini-bar
 * layers leave). Settling springs land exactly on 1.0, so the handoff always happens.
 */
const val kFluidHandoff: Float = 0.999f

/**
 * Drops keyboard focus the moment the slide-gesture player starts expanding from
 * fully collapsed (`previous <= 0f && next > 0f`), matching `player_expand_focus.dart`.
 */
fun dismissFocusWhenPlayerExpands(
    previous: Float?,
    next: Float,
    focusManager: FocusManager,
) {
    val startedExpanding = (previous ?: 0f) <= 0f && next > 0f
    if (startedExpanding) {
        focusManager.clearFocus(force = true)
    }
}

/**
 * Holds the expanded artwork's real, measured rect (relative to the player's root),
 * mirroring `PlayerArtworkRect` in `player_expand_provider.dart`.
 */
@Stable
class PlayerArtworkRect {
    var value by mutableStateOf<Rect?>(null)
        private set

    fun set(rect: Rect?) {
        value = rect
    }
}

/**
 * Monotonic trigger counter for programmatically collapsing the Fluid Player (e.g. system back),
 * mirroring `PlayerCollapseTrigger` in `player_expand_provider.dart`.
 */
@Stable
class PlayerCollapseTrigger {
    var count by mutableIntStateOf(0)
        private set

    fun bump() {
        count++
    }
}

@Stable
class FluidPlayerState(
    initialExpanded: Boolean = false,
) {
    /**
     * Unbounded animatable progress: `0f = mini bar`, `1f = full player`, `< 0f` and `> 1f`
     * represent finger or spring overshoot rendered through [FluidPlayerGeometry.stretchOf].
     */
    val expandProgress = Animatable(if (initialExpanded) 1f else 0f)

    var artworkAnchorRect by mutableStateOf<Rect?>(null)
    val playerArtworkRect = PlayerArtworkRect()
    var expandedArtworkRect: Rect?
        get() = playerArtworkRect.value
        set(value) {
            playerArtworkRect.set(value)
        }

    var miniBarBounds by mutableStateOf<Rect?>(null)
    var isDragging by mutableStateOf(false)
    val collapseTrigger = PlayerCollapseTrigger()

    val clampedProgress: Float
        get() = expandProgress.value.coerceIn(0f, 1f)

    val isExpanded: Boolean
        get() = expandProgress.value >= kFluidHandoff

    val isFluidMoving: Boolean
        get() = isDragging || (expandProgress.value > 0.001f && expandProgress.value < kFluidHandoff)

    fun bumpCollapseTrigger() {
        collapseTrigger.bump()
    }

    suspend fun settle(
        target: Float,
        velocity: Float = 0f,
        allowBounce: Boolean = true,
        fromTap: Boolean = false,
        reducedMotion: Boolean = Motion.reduced,
    ) {
        val r = expandProgress.value
        val v = velocity.coerceIn(-8f, 8f)
        val bounce = allowBounce && r in 0f..1f && r != target && !reducedMotion
        val spec = when {
            !bounce -> fluidPlayerSpring
            target >= 0.5f -> if (fromTap) fluidPlayerTapOpenSpring else fluidPlayerOpenBounceSpring
            else -> fluidPlayerCloseBounceSpring
        }
        expandProgress.animateTo(
            targetValue = target,
            initialVelocity = v,
            animationSpec = spec,
        )
    }

    suspend fun expand(
        fromTap: Boolean = false,
        velocity: Float = 0f,
        allowBounce: Boolean = true,
        reducedMotion: Boolean = Motion.reduced,
    ) {
        settle(
            target = 1f,
            velocity = velocity,
            allowBounce = allowBounce,
            fromTap = fromTap,
            reducedMotion = reducedMotion,
        )
    }

    suspend fun collapse(
        velocity: Float = 0f,
        allowBounce: Boolean = true,
        reducedMotion: Boolean = Motion.reduced,
    ) {
        settle(
            target = 0f,
            velocity = velocity,
            allowBounce = allowBounce,
            fromTap = false,
            reducedMotion = reducedMotion,
        )
    }

    fun expandAsync(
        scope: CoroutineScope,
        fromTap: Boolean = true,
        reducedMotion: Boolean = Motion.reduced,
    ) {
        scope.launch { expand(fromTap = fromTap, reducedMotion = reducedMotion) }
    }

    fun collapseAsync(
        scope: CoroutineScope,
        allowBounce: Boolean = true,
        reducedMotion: Boolean = Motion.reduced,
    ) {
        scope.launch { collapse(allowBounce = allowBounce, reducedMotion = reducedMotion) }
    }
}

@Composable
fun rememberFluidPlayerState(initialExpanded: Boolean = false): FluidPlayerState {
    return remember { FluidPlayerState(initialExpanded) }
}
