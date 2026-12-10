package com.looper.music.ui.shell.musicbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import com.looper.music.R
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.motion.inverseRubberBand
import com.looper.music.core.motion.rubberBand
import com.looper.music.core.motion.rubberBandSlope
import com.looper.music.core.services.OrientationPolicyEffect
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.utils.Motion
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.shell.MusicBarMotionLog
import com.looper.music.ui.shell.isCompactShellHeight
import com.looper.music.ui.shell.supportsPlatformBlur
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private enum class FluidDragAxis {
    None,
    Vertical,
    Horizontal,
}

private val kBarColor = Color(0x80262626)
private val kTranslucentBarColor = Color(0x40262626)
private val kFrostBarColor = AppColors.White5
private const val kFrostBlurSigma = 3f
private val kBarBounceSpring: SpringSpec<Float> = spring(dampingRatio = 0.5f, stiffness = 420f)

private fun band(x: Float, d: Float): Float = if (x < 0f) -rubberBand(-x, d) else rubberBand(x, d)
private fun unband(y: Float, d: Float): Float = if (y < 0f) -inverseRubberBand(-y, d) else inverseRubberBand(y, d)

/**
 * Full-featured music bar host matching `PremiumMusicBar` (`premium_music_bar.dart`):
 * - Slide-gesture Fluid Player (`enableSlideGesture == true`): continuous panel morph from
 *   mini-bar rect to full screen, horizontal swipe-to-skip with queue-edge rubber-band,
 *   pull-down dismiss (`> 70.dp` or `> 700 dp/s`), open-end overshoot with `ThanksStrip`
 *   Easter egg + `TouchHaptics.giggle()`, `FluidBarBlur` handoff, and hero artwork morph.
 * - Classic mode (`enableSlideGesture == false`): rubber-band 3D tilt pan-to-skip, drag-down
 *   dismiss, and tap/drag-up to open expanded player.
 */
@Composable
fun FluidMusicBar(
    style: MusicBarStyle,
    data: MiniPlayerData,
    fluidState: FluidPlayerState,
    enableSlideGesture: Boolean = true,
    frostedMusicBar: Boolean = true,
    musicBarShouldBlur: Boolean = true,
    enableDynamicTheming: Boolean = true,
    musicBarBlurIntensity: Float = AppDefaults.MUSIC_BAR_BLUR_INTENSITY,
    restingBottom: Dp = 0.dp,
    hasNext: Boolean = true,
    hasPrev: Boolean = true,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onDismissMiniBar: () -> Unit = {},
    onOpenClassicExpanded: () -> Unit = {},
    expandedBackground: @Composable () -> Unit = {},
    expandedContent: @Composable (progress: Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val compact = isCompactShellHeight()
    val reducedMotion = Motion.reducedOf()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current

    val p = fluidState.clampedProgress
    OrientationPolicyEffect(playerExpandProgress = if (enableSlideGesture) p else 0f)

    var prevProgress by remember { mutableFloatStateOf(p) }
    LaunchedEffect(p, enableSlideGesture) {
        if (enableSlideGesture) {
            dismissFocusWhenPlayerExpands(prevProgress, p, focusManager)
        }
        prevProgress = p
    }

    val barBlurSigma = if (frostedMusicBar && musicBarBlurIntensity == AppDefaults.MUSIC_BAR_BLUR_INTENSITY) {
        kFrostBlurSigma
    } else {
        musicBarBlurIntensity
    }
    val isBlurActive = frostedMusicBar || musicBarShouldBlur

    // ---- Classic mode (enableSlideGesture == false) ----
    if (!enableSlideGesture) {
        val barX = remember { Animatable(0f) }
        val barY = remember { Animatable(0f) }
        val stretchXPx = with(density) { 120.dp.toPx() }
        val stretchYPx = with(density) { 60.dp.toPx() }
        val thresholdPx = with(density) { 70.dp.toPx() }
        val classicBgColor = when {
            frostedMusicBar -> kFrostBarColor
            musicBarShouldBlur && !enableDynamicTheming -> kTranslucentBarColor
            else -> null
        }

        val classicPanModifier = Modifier.pointerInput(hasNext, hasPrev, reducedMotion) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                var dragOffset = Offset(unband(barX.value, stretchXPx), unband(barY.value, stretchYPx))
                var movedBeyondSlop = false
                val slop = viewConfiguration.touchSlop

                scope.launch { barX.stop() }
                scope.launch { barY.stop() }
                MusicBarMotionLog.startAction(
                    kind = "classic_pan",
                    startProgress = 0f,
                    globalPosition = down.position,
                )

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        val vel = tracker.calculateVelocity()
                        if (!movedBeyondSlop) {
                            MusicBarMotionLog.endAction(outcome = "tap_open", endProgress = 0f)
                            TouchHaptics.light(view)
                            onOpenClassicExpanded()
                            break
                        }

                        val dx = dragOffset.x
                        val dy = dragOffset.y
                        var outcome = "noop"
                        if (dy > thresholdPx && abs(dy) > abs(dx)) {
                            outcome = "dismiss"
                            TouchHaptics.medium(view)
                            onDismissMiniBar()
                        } else if (dy < -thresholdPx && abs(dy) > abs(dx)) {
                            outcome = "expand"
                            TouchHaptics.light(view)
                            onOpenClassicExpanded()
                        } else if (abs(dx) > abs(dy)) {
                            if (dx > thresholdPx && hasPrev) {
                                outcome = "prev"
                                TouchHaptics.light(view)
                                onPrevious()
                            } else if (dx < -thresholdPx && hasNext) {
                                outcome = "next"
                                TouchHaptics.light(view)
                                onNext()
                            }
                        }

                        MusicBarMotionLog.endAction(
                            outcome = outcome,
                            endProgress = if (outcome == "expand") 1f else 0f,
                            endVx = vel.x,
                            endVy = vel.y,
                        )
                        val springSpec = if (reducedMotion) fluidPlayerSpring else kBarBounceSpring
                        val vx = vel.x * rubberBandSlope(abs(dx), stretchXPx)
                        val vy = vel.y * rubberBandSlope(abs(dy), stretchYPx)
                        scope.launch { barX.animateTo(0f, initialVelocity = vx, animationSpec = springSpec) }
                        scope.launch { barY.animateTo(0f, initialVelocity = vy, animationSpec = springSpec) }
                        break
                    }

                    val delta = change.positionChange()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    dragOffset += delta
                    if (!movedBeyondSlop && (dragOffset - Offset(unband(barX.value, stretchXPx), unband(barY.value, stretchYPx))).getDistance() > slop) {
                        movedBeyondSlop = true
                    }
                    if (movedBeyondSlop) {
                        change.consume()
                        scope.launch {
                            barX.snapTo(band(dragOffset.x, stretchXPx))
                            barY.snapTo(band(dragOffset.y, stretchYPx))
                        }
                        MusicBarMotionLog.recordSample(
                            dx = delta.x,
                            dy = delta.y,
                            progress = 0f,
                            globalPosition = change.position,
                        )
                    }
                }
            }
        }

        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .padding(bottom = restingBottom),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val isLandscape = maxWidth > maxHeight
            val ox = barX.value
            val oy = barY.value
            val oxDp = with(density) { ox.toDp().value }
            val oyDp = with(density) { oy.toDp().value }
            val tiltXDeg = (oxDp / 190f).coerceIn(-0.2f, 0.2f) * (180f / PI.toFloat())
            val tiltYDeg = (oyDp / 150f).coerceIn(-0.1f, 0.1f) * (180f / PI.toFloat())

            Box(
                modifier = Modifier
                    .then(if (isLandscape) Modifier.widthIn(max = 640.dp) else Modifier.fillMaxWidth())
                    .padding(horizontal = AppSpacing.s16)
                    .graphicsLayer {
                        if (ox != 0f || oy != 0f) {
                            translationX = ox
                            translationY = oy
                            rotationX = -tiltYDeg
                            rotationY = tiltXDeg
                            cameraDistance = 12f * density.density
                        }
                    }
                    .then(classicPanModifier),
            ) {
                MiniPlayerContent(
                    style = style,
                    data = data,
                    compact = compact,
                    frostedMusicBar = frostedMusicBar,
                    isFluidMoving = false,
                    useBlur = isBlurActive,
                    enableDynamicTheming = enableDynamicTheming,
                    cardBlurSigma = if (frostedMusicBar) kFrostBlurSigma else 16f,
                    applyHorizontalMargin = false,
                    enableInternalSwipe = false,
                    onTap = {
                        TouchHaptics.light(view)
                        onOpenClassicExpanded()
                    },
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onArtworkPositioned = { rect -> fluidState.artworkAnchorRect = rect },
                )
            }
        }
        return
    }

    // ---- Fluid Player (slide gesture) ----
    val isPillLike = style == MusicBarStyle.Pill || style == MusicBarStyle.ArtGlow
    val isRoundArt = style != MusicBarStyle.Bare
    val barGlass = isBlurActive && !enableDynamicTheming && style == MusicBarStyle.Pill
    val surfaceContainer = MaterialTheme.colorScheme.surfaceContainer
    val minimizedBgColor = when {
        style != MusicBarStyle.Pill -> Color.Transparent
        frostedMusicBar -> kFrostBarColor
        isBlurActive -> if (enableDynamicTheming) kBarColor else kTranslucentBarColor
        else -> surfaceContainer
    }

    val restingBottomTargetPx = with(density) { restingBottom.toPx() }
    val animatedRestingBottomPx by animateFloatAsState(
        targetValue = restingBottomTargetPx,
        animationSpec = tween(durationMillis = AppDurations.medium2, easing = AppCurves.inOut),
        label = "fluidRestingBottom",
    )

    val miniHorizontal = remember { Animatable(0f) }
    val dismissAnim = remember { Animatable(0f) }
    var dismissFromPx by remember { mutableFloatStateOf(0f) }
    var catchPointer by remember { mutableStateOf<PointerId?>(null) }

    LaunchedEffect(fluidState.collapseTrigger.count) {
        if (fluidState.collapseTrigger.count > 0 && fluidState.expandProgress.value > 0.01f) {
            fluidState.isDragging = false
            val seq = MusicBarMotionLog.logInstantAction(
                kind = "fluid_collapse_trigger",
                outcome = "collapse",
                startProgress = fluidState.expandProgress.value,
                settleTarget = 0f,
            )
            runCatching { fluidState.collapse(reducedMotion = reducedMotion) }
            MusicBarMotionLog.markActionCompleted(seq, fluidState.expandProgress.value, interrupted = false)
        }
    }

    fun releaseTarget(pixelsPerSecondDy: Float): Float {
        val r = fluidState.expandProgress.value
        if (r > 1f) return 1f
        if (r < 0f) return 0f
        val upThresholdPxPerSec = with(density) { (-200).dp.toPx() }
        val downThresholdPxPerSec = with(density) { 150.dp.toPx() }
        if (pixelsPerSecondDy < upThresholdPxPerSec) return 1f
        if (pixelsPerSecondDy > downThresholdPxPerSec) return 0f
        return if (r > 0.72f) 1f else 0f
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val screenW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val screenWDp = with(density) { screenW.toDp() }
        val screenHDp = with(density) { screenH.toDp() }

        val geometry = FluidPlayerGeometry(
            screenSize = Size(screenW, screenH),
            restingBottom = animatedRestingBottomPx,
            density = density,
        )

        val r = fluidState.expandProgress.value
        val dismissT = AppCurves.exit.transform(dismissAnim.value)
        val stretch = if (dismissT > 0f) {
            -lerp(dismissFromPx, geometry.dismissTravel, dismissT)
        } else {
            geometry.stretchOf(r)
        }
        val lift = if (stretch > 0f) stretch.roundToInt().toFloat() else 0f
        val hOffset = miniHorizontal.value * (1f - p)
        val panel = geometry.panelRect(p, stretch = stretch, horizontalOffset = hOffset)
        val cornerRadius = FluidPlayerGeometry.panelRadiusAt(p, pill = isPillLike)
        val panelShape = RoundedCornerShape(cornerRadius)
        val shadowAlpha = 0.3f * (1f - p * 5f).coerceIn(0f, 1f)
        val dismissAlpha = 1f - AppCurves.easeIn.transform(dismissAnim.value)

        val fluidGestureModifier = Modifier
            .pointerInput(Unit) {
                // Catch an in-flight animation on pointer-down before children react.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val caught = fluidState.expandProgress.isRunning
                    MusicBarMotionLog.notePointerDown(caughtAnimation = caught)
                    if (caught) {
                        catchPointer = down.id
                        scope.launch { fluidState.expandProgress.stop() }
                    }
                }
            }
            .pointerInput(geometry.travel, hasNext, hasPrev, reducedMotion) {
                val touchSlopPx = 8.dp.toPx()
                val eagerClaimDownPx = 10.dp.toPx()
                val dismissThresholdPx = 70.dp.toPx()
                val dismissVelocityPx = 700.dp.toPx()

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (dismissAnim.isRunning) return@awaitEachGesture

                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var dragAxis = FluidDragAxis.None
                    var accDx = 0f
                    var accDy = 0f
                    var hapticTriggered = false
                    var giggled = false
                    var started = false
                    val startR = fluidState.expandProgress.value
                    val isEagerAtDown = startR >= 0.95f && !FluidPlayerPanRecognizer.childClaimsDown

                    fun ensureStarted() {
                        if (started) return
                        started = true
                        fluidState.isDragging = true
                        scope.launch {
                            fluidState.expandProgress.stop()
                            miniHorizontal.stop()
                        }
                        MusicBarMotionLog.startAction(
                            kind = "fluid_drag",
                            startProgress = fluidState.expandProgress.value,
                            globalPosition = down.position,
                        )
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (catchPointer == down.id) {
                                catchPointer = null
                                if (!started) {
                                    val target = releaseTarget(0f)
                                    val seq = MusicBarMotionLog.logInstantAction(
                                        kind = "fluid_catch_release",
                                        outcome = if (target >= 0.5f) "expand" else "collapse",
                                        startProgress = fluidState.expandProgress.value,
                                        settleTarget = target,
                                    )
                                    scope.launch {
                                        runCatching {
                                            fluidState.settle(target, allowBounce = false, reducedMotion = reducedMotion)
                                        }
                                        MusicBarMotionLog.markActionCompleted(seq, fluidState.expandProgress.value, false)
                                    }
                                    break
                                }
                            }
                            if (!started) break

                            fluidState.isDragging = false
                            val vel = tracker.calculateVelocity()
                            val vx = vel.x
                            val vy = vel.y
                            val curR = fluidState.expandProgress.value

                            if (dragAxis == FluidDragAxis.Horizontal && curR <= 0.05f) {
                                val threshold = FluidHorizontalSwipe.threshold(geometry.miniWidth)
                                val projected = FluidHorizontalSwipe.projectedOffset(miniHorizontal.value, vx)
                                when {
                                    projected < -threshold && hasNext -> {
                                        MusicBarMotionLog.endAction("mini_swipe_next", curR, endVx = vx, endVy = vy)
                                        TouchHaptics.light(view)
                                        scope.launch {
                                            if (reducedMotion) {
                                                miniHorizontal.snapTo(0f)
                                                onNext()
                                            } else {
                                                val exitTarget = -geometry.miniWidth
                                                miniHorizontal.animateTo(exitTarget, initialVelocity = vx, animationSpec = fluidPlayerSpring)
                                                onNext()
                                                miniHorizontal.snapTo(-exitTarget)
                                                miniHorizontal.animateTo(0f, animationSpec = fluidPlayerSpring)
                                            }
                                        }
                                    }
                                    projected > threshold && hasPrev -> {
                                        MusicBarMotionLog.endAction("mini_swipe_prev", curR, endVx = vx, endVy = vy)
                                        TouchHaptics.light(view)
                                        scope.launch {
                                            if (reducedMotion) {
                                                miniHorizontal.snapTo(0f)
                                                onPrevious()
                                            } else {
                                                val exitTarget = geometry.miniWidth
                                                miniHorizontal.animateTo(exitTarget, initialVelocity = vx, animationSpec = fluidPlayerSpring)
                                                onPrevious()
                                                miniHorizontal.snapTo(-exitTarget)
                                                miniHorizontal.animateTo(0f, animationSpec = fluidPlayerSpring)
                                            }
                                        }
                                    }
                                    else -> {
                                        MusicBarMotionLog.endAction("mini_swipe_snap_back", curR, endVx = vx, endVy = vy)
                                        scope.launch {
                                            if (reducedMotion) miniHorizontal.snapTo(0f)
                                            else miniHorizontal.animateTo(0f, initialVelocity = vx, animationSpec = fluidPlayerSpring)
                                        }
                                    }
                                }
                                break
                            }

                            val progVel = geometry.progressVelocity(vy)
                            if (curR < 0f && (-curR * geometry.travel > dismissThresholdPx || vy > dismissVelocityPx)) {
                                val seq = MusicBarMotionLog.endAction(
                                    outcome = "dismiss",
                                    endProgress = curR,
                                    endVx = vx,
                                    endVy = vy,
                                    progressVelocity = progVel,
                                    settleTarget = 0f,
                                )
                                dismissFromPx = -geometry.stretchOf(curR)
                                MusicBarMotionLog.noteHapticFeedback("dismiss_medium")
                                TouchHaptics.medium(view)
                                scope.launch {
                                    dismissAnim.snapTo(0f)
                                    dismissAnim.animateTo(1f, tween(AppDurations.medium1))
                                    MusicBarMotionLog.markActionCompleted(seq, fluidState.expandProgress.value, false)
                                    onDismissMiniBar()
                                }
                                break
                            }

                            val target = releaseTarget(vy)
                            val seq = MusicBarMotionLog.endAction(
                                outcome = if (target >= 0.5f) "expand" else "collapse",
                                endProgress = curR,
                                endVx = vx,
                                endVy = vy,
                                progressVelocity = progVel,
                                settleTarget = target,
                            )
                            scope.launch {
                                val result = runCatching {
                                    fluidState.settle(
                                        target = target,
                                        velocity = progVel,
                                        allowBounce = true,
                                        reducedMotion = reducedMotion,
                                    )
                                }
                                MusicBarMotionLog.markActionCompleted(seq, fluidState.expandProgress.value, result.isFailure)
                            }
                            break
                        }

                        val delta = change.positionChange()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val curR = fluidState.expandProgress.value
                        val isCollapsed = curR <= 0.05f

                        if (dragAxis == FluidDragAxis.None) {
                            accDx += delta.x
                            accDy += delta.y

                            // Eager downward claim when expanded (matches FluidPlayerPanRecognizer 10px rule).
                            if (isEagerAtDown && accDy > eagerClaimDownPx && accDy >= abs(accDx)) {
                                ensureStarted()
                                dragAxis = FluidDragAxis.Vertical
                                change.consume()
                                scope.launch {
                                    fluidState.expandProgress.snapTo(curR - accDy / geometry.travel)
                                }
                                MusicBarMotionLog.noteVisualFeedback()
                                continue
                            }

                            if (abs(accDx) > touchSlopPx || abs(accDy) > touchSlopPx) {
                                if (abs(accDx) > abs(accDy) && isCollapsed) {
                                    ensureStarted()
                                    dragAxis = FluidDragAxis.Horizontal
                                    change.consume()
                                    scope.launch { miniHorizontal.snapTo(accDx) }
                                } else if (abs(accDy) >= abs(accDx) && (!isCollapsed || accDy < 0f || accDy > 0f)) {
                                    ensureStarted()
                                    dragAxis = FluidDragAxis.Vertical
                                    change.consume()
                                    scope.launch {
                                        fluidState.expandProgress.snapTo(curR - accDy / geometry.travel)
                                    }
                                    MusicBarMotionLog.noteVisualFeedback()
                                }
                            }
                            continue
                        }

                        change.consume()
                        if (dragAxis == FluidDragAxis.Vertical) {
                            val nextR = fluidState.expandProgress.value - delta.y / geometry.travel
                            scope.launch { fluidState.expandProgress.snapTo(nextR) }
                            MusicBarMotionLog.noteVisualFeedback()
                            if (!giggled && geometry.stretchOf(nextR) > geometry.stretchOpenMax * 0.6f) {
                                giggled = true
                                MusicBarMotionLog.noteHapticFeedback("giggle")
                                TouchHaptics.giggle(view)
                            }
                        } else if (dragAxis == FluidDragAxis.Horizontal && isCollapsed) {
                            val finger = miniHorizontal.value + delta.x
                            val isBlocked = (finger < 0f && !hasNext) || (finger > 0f && !hasPrev)
                            val travelLimit = geometry.miniWidth * 0.25f
                            val nextOffset = FluidHorizontalSwipe.computeOffset(
                                fingerDx = finger,
                                isBlocked = isBlocked,
                                limit = travelLimit,
                            )
                            scope.launch { miniHorizontal.snapTo(nextOffset) }
                            val threshold = FluidHorizontalSwipe.threshold(geometry.miniWidth)
                            if (abs(nextOffset) >= threshold && !hapticTriggered) {
                                hapticTriggered = true
                                MusicBarMotionLog.noteHapticFeedback("mini_horiz")
                                TouchHaptics.light(view)
                            }
                        }

                        MusicBarMotionLog.recordSample(
                            dx = delta.x,
                            dy = delta.y,
                            progress = fluidState.expandProgress.value,
                            axis = dragAxis.name.lowercase(),
                            globalPosition = change.position,
                        )
                    }
                }
            }

        val panelW = with(density) { panel.width.coerceAtLeast(1f).toDp() }
        val panelH = with(density) { panel.height.coerceAtLeast(1f).toDp() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = dismissAlpha },
        ) {
            // 1. Pill shadow + border (drawn behind the panel when collapsed / opening).
            if (p < kFluidHandoff && style == MusicBarStyle.Pill) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(panel.left.roundToInt(), panel.top.roundToInt()) }
                        .width(panelW)
                        .height(panelH)
                        .then(
                            if (shadowAlpha > 0f) {
                                Modifier.shadow(
                                    elevation = 15.dp,
                                    shape = panelShape,
                                    ambientColor = Color.Black.copy(alpha = shadowAlpha),
                                    spotColor = Color.Black.copy(alpha = shadowAlpha),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .border(
                            width = 1.2.dp,
                            color = Color.White.copy(alpha = 0.05f * (1f - p)),
                            shape = panelShape,
                        ),
                )
            }

            // 2. The morphing panel container: hit-tests & clips cleanly to `panel`.
            Box(
                modifier = Modifier
                    .offset { IntOffset(panel.left.roundToInt(), panel.top.roundToInt()) }
                    .width(panelW)
                    .height(panelH)
                    .clip(panelShape)
                    .then(fluidGestureModifier),
            ) {
                // 2a. Minimized background (Pill only).
                if (p < kFluidHandoff && style == MusicBarStyle.Pill) {
                    val rest = if (barGlass) FluidBarBlur.amount(p) else 1f - p
                    val activeBlur = isBlurActive && supportsPlatformBlur() && rest > 0f && barBlurSigma * rest > 0.2f
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (activeBlur) {
                                    Modifier.blur((barBlurSigma * rest).coerceIn(0f, 32f).dp)
                                } else {
                                    Modifier
                                },
                            )
                            .background(minimizedBgColor.copy(alpha = minimizedBgColor.alpha * rest)),
                    )
                }

                // 2b. Expanded background pinned to screen (+ stretchOpenMax bottom strip).
                if (p > 0.01f) {
                    val bgOpacity = if (barGlass) FluidBarBlur.backgroundOpacity(p) else p
                    Box(
                        modifier = Modifier
                            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                            .width(screenWDp)
                            .height(screenHDp + with(density) { geometry.stretchOpenMax.toDp() })
                            .graphicsLayer {
                                translationX = -panel.left
                                translationY = -panel.top - lift
                                alpha = bgOpacity
                            },
                    ) {
                        expandedBackground()
                    }
                }

                // 2c. Mini bar content pinned to top-left of panel (fixed width = miniWidth).
                if (p < 0.34f) {
                    val miniFade = (1f - p * 3f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                            .width(with(density) { geometry.miniWidth.toDp() })
                            .height(if (compact) 56.dp else FluidPlayerGeometry.miniHeight)
                            .graphicsLayer { alpha = miniFade },
                    ) {
                        MiniPlayerContent(
                            style = style,
                            data = data,
                            compact = compact,
                            frostedMusicBar = frostedMusicBar,
                            isFluidMoving = fluidState.isFluidMoving,
                            useBlur = isBlurActive,
                            enableDynamicTheming = enableDynamicTheming,
                            cardBlurSigma = barBlurSigma,
                            forceTransparentPillSurface = true,
                            hideArtwork = p > 0.001f && data.artworkModel != null,
                            applyHorizontalMargin = false,
                            enableInternalSwipe = false,
                            onTap = {
                                val seq = MusicBarMotionLog.logInstantAction(
                                    kind = "fluid_tap_open",
                                    outcome = "expand",
                                    startProgress = fluidState.expandProgress.value,
                                    settleTarget = 1f,
                                )
                                TouchHaptics.light(view)
                                scope.launch {
                                    val res = runCatching {
                                        fluidState.expand(fromTap = true, reducedMotion = reducedMotion)
                                    }
                                    MusicBarMotionLog.markActionCompleted(seq, fluidState.expandProgress.value, res.isFailure)
                                }
                            },
                            onPlayPause = onPlayPause,
                            onNext = onNext,
                            onPrevious = onPrevious,
                            onArtworkPositioned = { rect -> fluidState.artworkAnchorRect = rect },
                        )
                    }
                }

                // 2d. Expanded player content pinned to screen, kept mounted for warm handoff.
                val expandedVisible = p > 0.01f
                Box(
                    modifier = Modifier
                        .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                        .width(screenWDp)
                        .height(screenHDp)
                        .graphicsLayer {
                            translationX = -panel.left
                            translationY = -panel.top - lift
                            alpha = if (expandedVisible) 1f else 0f
                        }
                        .drawWithContent {
                            if (expandedVisible) drawContent()
                        },
                ) {
                    expandedContent(p)
                }

                // 2e. Easter egg in the open-end overshoot strip under the lifted player.
                if (lift > 1f) {
                    val liftDp = with(density) { lift.toDp() }
                    val maxStretchDp = with(density) { geometry.stretchOpenMax.toDp() }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(liftDp)
                            .clipToBounds(),
                    ) {
                        ThanksStrip(
                            reveal = (lift / geometry.stretchOpenMax).coerceIn(0f, 1f),
                            height = maxStretchDp,
                        )
                    }
                }

                // 2f. Morphing album artwork flying between mini bar and expanded player.
                if (data.artworkModel != null && p > 0.001f && p < kFluidHandoff) {
                    val expandedArt = fluidState.expandedArtworkRect ?: run {
                        val sizePx = (screenW - with(density) { 40.dp.toPx() }).coerceAtLeast(1f)
                        val topPx = with(density) { 80.dp.toPx() }
                        Rect(
                            left = with(density) { 20.dp.toPx() },
                            top = topPx,
                            right = with(density) { 20.dp.toPx() } + sizePx,
                            bottom = topPx + sizePx,
                        )
                    }
                    val artRect = geometry.morphArtRect(
                        p = p,
                        expandedArt = expandedArt,
                        stretch = stretch,
                        horizontalOffset = hOffset,
                        compact = compact,
                    )
                    val artDimPx = expandedArt.width.coerceAtLeast(1f)
                    val artDimDp = with(density) { artDimPx.toDp() }
                    val scale = (artRect.width / artDimPx).coerceIn(0.05f, 1.5f)
                    val unscaledRadius = FluidPlayerGeometry.morphArtRadius(
                        p = p,
                        compact = compact,
                        round = isRoundArt,
                    ) / scale
                    val shadowT = ((p - 0.6f) / 0.39f).coerceIn(0f, 1f)

                    AsyncImage(
                        model = data.artworkModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                            .size(artDimDp)
                            .graphicsLayer {
                                translationX = artRect.left - panel.left
                                translationY = artRect.top - panel.top
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(0f, 0f)
                                if (shadowT > 0f) {
                                    shadowElevation = with(density) { (16.dp / scale).toPx() }
                                    ambientShadowColor = Color.Black.copy(alpha = 0.4f * shadowT)
                                    spotShadowColor = Color.Black.copy(alpha = 0.4f * shadowT)
                                }
                                shape = RoundedCornerShape(unscaledRadius)
                                clip = true
                            },
                    )
                }
            }
        }
    }
}

/**
 * Hearts and a thank-you line, pinned to the lifted player's bottom edge and fading in
 * as the pull past the open end grows (`reveal` in `0f..1f`).
 */
@Composable
private fun ThanksStrip(
    reveal: Float,
    height: Dp,
) {
    val t = ((reveal - 0.2f) / 0.6f).coerceIn(0f, 1f)

    @Composable
    fun Heart(size: Dp, delay: Float) {
        val h = ((t - delay) / (1f - delay)).coerceIn(0f, 1f)
        val scale = AppCurves.overshoot.transform(h)
        Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            tint = Color(0xFFFF4D6D),
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .alpha(t)
            .padding(top = AppSpacing.s8),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Heart(14.dp, 0.3f)
                Heart(22.dp, 0.0f)
                Heart(14.dp, 0.3f)
            }
            Spacer(Modifier.height(AppSpacing.s4))
            Text(
                text = stringResource(R.string.thanksForUsingLooper),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.75f),
            )
        }
    }
}
