package com.looper.music.core.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import com.looper.music.core.utils.Motion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign

/** Resistance constant of [rubberBand] (iOS rubber-band value). */
const val kRubberBandC: Float = 0.55f

/** Default maximum stretch as a fraction of the viewport dimension (12%). */
const val kLooperMaxStretchFraction: Float = 0.12f

/**
 * Computes rubber-band displacement when the finger has moved [x] px past an edge:
 * `f(x) = (x * dimension * c) / (dimension + c * x)`.
 * Initial slope is [c] at the edge, approaching [dimension] asymptotically.
 */
fun rubberBand(x: Float, dimension: Float, c: Float = kRubberBandC): Float =
    if (x <= 0f || dimension <= 0f || c <= 0f) 0f else (x * dimension * c) / (dimension + c * x)

/**
 * Inverse of [rubberBand]: returns the finger overshoot producing displayed displacement [y],
 * `x = (dimension * y) / (c * (dimension - y))`, for `0 <= y < dimension`.
 */
fun inverseRubberBand(y: Float, dimension: Float, c: Float = kRubberBandC): Float {
    if (y <= 0f || dimension <= 0f || c <= 0f) return 0f
    val capped = min(y, dimension * 0.999f)
    return (dimension * capped) / (c * (dimension - capped))
}

/**
 * Derivative of [rubberBand] at finger offset [x]: `(c * dimension^2) / (dimension + c * x)^2`.
 */
fun rubberBandSlope(x: Float, dimension: Float, c: Float = kRubberBandC): Float {
    if (dimension <= 0f || c <= 0f) return 0f
    if (x <= 0f) return c
    val denom = dimension + c * x
    return (c * dimension * dimension) / (denom * denom)
}

/**
 * Looper scroll physics constants and finger/display mapping helpers matching Dart's
 * `LooperScrollPhysics` (`maxStretchFraction = 0.12f`, `c = 0.55f`, spring settle
 * `stiffness = 380f`, `dampingRatio = 0.92f`).
 */
object LooperScrollPhysics {
    const val RUBBER_BAND_C: Float = kRubberBandC
    const val MAX_STRETCH_FRACTION: Float = kLooperMaxStretchFraction
    const val SETTLE_STIFFNESS: Float = 380f
    const val SETTLE_DAMPING_RATIO: Float = 0.92f

    fun rubberBand(x: Float, dimension: Float, c: Float = RUBBER_BAND_C): Float =
        com.looper.music.core.motion.rubberBand(x, dimension, c)

    fun inverseRubberBand(y: Float, dimension: Float, c: Float = RUBBER_BAND_C): Float =
        com.looper.music.core.motion.inverseRubberBand(y, dimension, c)

    fun rubberBandSlope(x: Float, dimension: Float, c: Float = RUBBER_BAND_C): Float =
        com.looper.music.core.motion.rubberBandSlope(x, dimension, c)

    fun toFinger(pixels: Float, min: Float, max: Float, maxStretchPx: Float): Float = when {
        pixels < min -> min - inverseRubberBand(min - pixels, maxStretchPx)
        pixels > max -> max + inverseRubberBand(pixels - max, maxStretchPx)
        else -> pixels
    }

    fun toDisplay(finger: Float, min: Float, max: Float, maxStretchPx: Float): Float = when {
        finger < min -> min - rubberBand(min - finger, maxStretchPx)
        finger > max -> max + rubberBand(finger - max, maxStretchPx)
        else -> finger
    }

    fun slopeAt(finger: Float, min: Float, max: Float, maxStretchPx: Float): Float = when {
        finger < min -> rubberBandSlope(min - finger, maxStretchPx)
        finger > max -> rubberBandSlope(finger - max, maxStretchPx)
        else -> 1f
    }
}

/**
 * Custom Compose [OverscrollEffect] providing Looper's 12% rubber-band overscroll curve
 * and spring settle (`stiffness = 380f`, `dampingRatio = 0.92f`), replacing Android's
 * default glow/stretch overscroll.
 */
@OptIn(ExperimentalFoundationApi::class)
@Stable
class LooperOverscrollEffect(
    private val scope: CoroutineScope,
    val orientation: Orientation = Orientation.Vertical,
    val maxStretchFraction: Float = kLooperMaxStretchFraction,
    val enabled: Boolean = true,
) : OverscrollEffect {

    private val settleSpec: SpringSpec<Float> = spring(
        dampingRatio = 0.92f,
        stiffness = 380f,
    )

    private var viewportSize by mutableStateOf(IntSize.Zero)
    private var fingerOffset by mutableFloatStateOf(0f)
    private var settleJob: Job? = null

    val currentStretchPx: Float
        get() {
            val dim = viewportAxisDimension() * maxStretchFraction
            if (fingerOffset == 0f || dim <= 0f) return 0f
            return sign(fingerOffset) * rubberBand(abs(fingerOffset), dim)
        }

    override val isInProgress: Boolean
        get() = abs(fingerOffset) > 0.5f || settleJob?.isActive == true

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        if (!enabled) return performScroll(delta)

        val deltaAxis = delta.axisValue()
        val currentFinger = fingerOffset

        // Unwind existing overscroll tension before allowing inner scroll to move.
        if (currentFinger != 0f && deltaAxis != 0f && sign(deltaAxis) != sign(currentFinger)) {
            cancelSettle()
            return if (abs(deltaAxis) <= abs(currentFinger)) {
                fingerOffset = currentFinger + deltaAxis
                performScroll(Offset.Zero)
                delta
            } else {
                fingerOffset = 0f
                val passAxis = deltaAxis + currentFinger
                val passThrough = delta.withAxisValue(passAxis)
                val consumedByScroll = performScroll(passThrough)
                val leftover = passThrough - consumedByScroll
                val leftoverAxis = leftover.axisValue()
                if (source == NestedScrollSource.UserInput && leftoverAxis != 0f) {
                    fingerOffset = leftoverAxis
                    delta
                } else {
                    delta - leftover
                }
            }
        }

        val consumedByScroll = performScroll(delta)
        val leftover = delta - consumedByScroll
        val leftoverAxis = leftover.axisValue()

        if (source == NestedScrollSource.UserInput && leftoverAxis != 0f) {
            cancelSettle()
            fingerOffset = currentFinger + leftoverAxis
            return delta
        }

        return consumedByScroll
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        if (!enabled) {
            performFling(velocity)
            return
        }

        val velAxis = velocity.axisValue()
        val startFinger = fingerOffset

        if (startFinger != 0f) {
            performFling(Velocity.Zero)
            animateSettle(startValue = startFinger, initialVelocity = velAxis)
            return
        }

        val consumed = performFling(velocity)
        val remaining = velocity - consumed
        val remAxis = remaining.axisValue()
        if (abs(remAxis) > 50f) {
            animateSettle(startValue = 0f, initialVelocity = remAxis)
        }
    }

    private suspend fun animateSettle(startValue: Float, initialVelocity: Float) {
        cancelSettle()
        val job = scope.launch {
            val anim = Animatable(startValue)
            try {
                anim.animateTo(
                    targetValue = 0f,
                    initialVelocity = initialVelocity,
                    animationSpec = settleSpec,
                ) {
                    fingerOffset = value
                }
                fingerOffset = 0f
            } catch (e: CancellationException) {
                throw e
            }
        }
        settleJob = job
        job.join()
    }

    private fun cancelSettle() {
        settleJob?.cancel()
        settleJob = null
    }

    override val effectModifier: Modifier = Modifier
        .onSizeChanged { viewportSize = it }
        .graphicsLayer {
            val stretch = currentStretchPx
            if (orientation == Orientation.Vertical) {
                translationY = stretch
            } else {
                translationX = stretch
            }
        }

    private fun viewportAxisDimension(): Float {
        val raw = if (orientation == Orientation.Vertical) {
            viewportSize.height.toFloat()
        } else {
            viewportSize.width.toFloat()
        }
        return if (raw > 0f) raw else 1000f
    }

    private fun Offset.axisValue(): Float =
        if (orientation == Orientation.Vertical) y else x

    private fun Offset.withAxisValue(value: Float): Offset =
        if (orientation == Orientation.Vertical) copy(y = value) else copy(x = value)

    private fun Velocity.axisValue(): Float =
        if (orientation == Orientation.Vertical) y else x
}

/**
 * Remembers a [LooperOverscrollEffect] with Looper's 12% rubber-band stretch and spring settle.
 * Automatically disables stretch when Android Reduced Motion is enabled unless [enabled] is forced.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberLooperOverscrollEffect(
    orientation: Orientation = Orientation.Vertical,
    maxStretchFraction: Float = kLooperMaxStretchFraction,
    enabled: Boolean = !Motion.reducedOf(),
): LooperOverscrollEffect {
    val scope = rememberCoroutineScope()
    return remember(scope, orientation, maxStretchFraction, enabled) {
        LooperOverscrollEffect(
            scope = scope,
            orientation = orientation,
            maxStretchFraction = maxStretchFraction,
            enabled = enabled,
        )
    }
}

/**
 * Disables Android's default stretch/glow overscroll indicator inside [content]
 * so [LooperOverscrollEffect] renders cleanly without double-stretching.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DisableSystemOverscroll(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalOverscrollConfiguration provides null, content = content)
}

/**
 * App scroll behavior wrapper matching Dart's `LooperScrollBehavior`: suppresses the
 * default Android stretch/glow indicator so [LooperOverscrollEffect] owns all overscroll.
 */
@Composable
fun LooperScrollBehavior(
    disableSystemOverscroll: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (disableSystemOverscroll) {
        DisableSystemOverscroll(content = content)
    } else {
        content()
    }
}
