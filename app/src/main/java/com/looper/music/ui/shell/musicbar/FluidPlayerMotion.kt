package com.looper.music.ui.shell.musicbar

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import com.looper.music.core.motion.rubberBand
import com.looper.music.core.theme.AppCurves
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign

/**
 * Soft spring for swipe/flick open (`stiffness = 200f, dampingRatio = 0.90f`).
 */
val fluidPlayerOpenBounceSpring: SpringSpec<Float> = spring(
    dampingRatio = 0.90f,
    stiffness = 200f,
)

/**
 * Tap on the mini bar to open: the same glide, a touch more damped (`200f, 0.94f`).
 */
val fluidPlayerTapOpenSpring: SpringSpec<Float> = spring(
    dampingRatio = 0.94f,
    stiffness = 200f,
)

/**
 * Minimizing: glides back down into the mini bar's resting spot (`220f, 0.92f`).
 */
val fluidPlayerCloseBounceSpring: SpringSpec<Float> = spring(
    dampingRatio = 0.92f,
    stiffness = 220f,
)

/**
 * Critically damped settle (no bounce): releases from inside a stretch, caught panel let go
 * without a drag, horizontal swipes, and reduced motion (`380f, 1.0f`).
 */
val fluidPlayerSpring: SpringSpec<Float> = spring(
    dampingRatio = 1.0f,
    stiffness = 380f,
)

/**
 * Geometry and motion of the Fluid Player (the slide-to-expand player), as pure functions of the
 * expand progress `p` (`0f = mini bar`, `1f = full player`), matching `FluidPlayerGeometry` in
 * `fluid_player_motion.dart`.
 */
class FluidPlayerGeometry(
    val screenSize: Size,
    val restingBottom: Float,
    density: Density,
) {
    private val miniHeightPx: Float = with(density) { miniHeight.toPx() }
    private val miniMarginPx: Float = with(density) { miniMargin.toPx() }
    private val miniArtLeftPx: Float = with(density) { miniArtLeft.toPx() }
    private val dismissExtraPx: Float = with(density) { 24.dp.toPx() }
    private val compactMiniArtSizePx: Float = with(density) { 40.dp.toPx() }
    private val normalMiniArtSizePx: Float = with(density) { 47.dp.toPx() }
    private val compactMiniArtTopPx: Float = with(density) { 8.dp.toPx() }
    private val normalMiniArtTopPx: Float = with(density) { 9.5.dp.toPx() }

    val miniWidth: Float
        get() = (screenSize.width - 2f * miniMarginPx).coerceAtLeast(1f)

    val collapsedTop: Float
        get() = screenSize.height - restingBottom - miniHeightPx

    val travel: Float
        get() = if (collapsedTop > 1f) collapsedTop else 1f

    val stretchOpenMax: Float
        get() = screenSize.height * 0.12f

    val dismissTravel: Float
        get() = restingBottom + miniHeightPx + dismissExtraPx

    fun stretchOf(r: Float): Float {
        if (r > 1f) return rubberBand((r - 1f) * travel, stretchOpenMax)
        if (r < 0f) return -rubberBand(-r * travel, dismissTravel)
        return 0f
    }

    fun panelRect(
        p: Float,
        stretch: Float = 0f,
        horizontalOffset: Float = 0f,
    ): Rect {
        val margin = miniMarginPx * (1f - p)
        var top = collapsedTop * (1f - p)
        var bottom = screenSize.height - restingBottom * (1f - p)
        if (stretch > 0f) {
            top -= stretch
        } else if (stretch < 0f) {
            top -= stretch
            bottom -= stretch
        }
        val left = margin + horizontalOffset
        val right = screenSize.width - margin + horizontalOffset
        return Rect(left, top, right, bottom)
    }

    fun progressVelocity(pixelsPerSecondDy: Float): Float = -pixelsPerSecondDy / travel

    fun morphArtRect(
        p: Float,
        expandedArt: Rect,
        stretch: Float = 0f,
        horizontalOffset: Float = 0f,
        compact: Boolean = false,
    ): Rect {
        val panel = panelRect(p, stretch = stretch, horizontalOffset = horizontalOffset)
        val miniSize = if (compact) compactMiniArtSizePx else normalMiniArtSizePx
        val miniTop = if (compact) compactMiniArtTopPx else normalMiniArtTopPx
        val size = lerp(miniSize, expandedArt.width, p)
        val left = panel.left + miniArtLeftPx + (expandedArt.left - miniArtLeftPx) * p
        val top = panel.top + miniTop + (expandedArt.top - miniTop) * p
        return Rect(left, top, left + size, top + size)
    }

    fun miniOrigin(
        p: Float,
        stretch: Float = 0f,
        horizontalOffset: Float = 0f,
    ): Offset = panelRect(p, stretch = stretch, horizontalOffset = horizontalOffset).topLeft

    companion object {
        val miniHeight: Dp = 66.dp
        val miniMargin: Dp = 15.dp
        val panelRadius: Dp = 15.dp
        val miniArtLeft: Dp = 11.dp
        const val panelCornerProgressThreshold: Float = 0.94f

        fun miniArtSize(compact: Boolean = false): Dp = if (compact) 40.dp else 47.dp

        fun miniArtTop(compact: Boolean = false): Dp = if (compact) 8.dp else 9.5.dp

        fun miniArtRadius(compact: Boolean = false, round: Boolean = false): Dp =
            if (round) miniArtSize(compact) / 2f else if (compact) 7.dp else 8.dp

        fun restRadius(pill: Boolean = false): Dp =
            if (pill) miniHeight / 2f else panelRadius

        fun panelRadiusAt(p: Float, pill: Boolean = false): Dp {
            val rest = restRadius(pill = pill)
            if (p <= panelCornerProgressThreshold) return rest
            if (p >= 1f) return 0.dp
            val t = (p - panelCornerProgressThreshold) / (1f - panelCornerProgressThreshold)
            val curved = AppCurves.inOut.transform(t)
            return lerp(rest, 0.dp, curved)
        }

        fun progressOf(r: Float): Float = r.coerceIn(0f, 1f)

        fun morphArtRadius(
            p: Float,
            compact: Boolean = false,
            round: Boolean = false,
        ): Dp = lerp(miniArtRadius(compact = compact, round = round), 12.dp, p)
    }
}

/**
 * Staggered entrance of one expanded-player section over `[start, end]` of `p`
 * (`48.dp` vertical slide + `AppCurves.standard` fade), matching `FluidSectionMotion`.
 */
data class FluidSectionMotion(
    val start: Float,
    val end: Float,
    val slide: Boolean = true,
) {
    private fun t(p: Float): Float {
        val span = (end - start).coerceAtLeast(0.001f)
        return curve.transform(((p - start) / span).coerceIn(0f, 1f))
    }

    fun opacity(p: Float): Float = t(p)

    fun offsetY(p: Float, density: Density): Float =
        if (slide) (1f - t(p)) * with(density) { distance.toPx() } else 0f

    companion object {
        val distance: Dp = 48.dp
        val curve: Easing = AppCurves.standard

        val utilityRow = FluidSectionMotion(0.30f, 0.75f)
        val transportRow = FluidSectionMotion(0.35f, 0.80f)
        val seekBar = FluidSectionMotion(0.40f, 0.85f)
        val songInfo = FluidSectionMotion(0.45f, 0.90f)
        val topBar = FluidSectionMotion(0.55f, 1.0f)
        val backgroundFill = FluidSectionMotion(0.0f, 1.0f, slide = false)
    }
}

/**
 * Blur handoff during open/close: fades mini-bar backdrop blur out by `p = 0.15f`
 * so full-screen backdrop blur never halves the frame rate during expansion.
 */
object FluidBarBlur {
    const val end: Float = 0.15f

    private fun t(p: Float): Float = AppCurves.inOut.transform((p / end).coerceIn(0f, 1f))

    fun amount(p: Float): Float = 1f - t(p)

    fun backgroundOpacity(p: Float): Float = t(p)
}

/**
 * Pure calculation helper for horizontal swipe gesture physics and commit thresholds.
 */
object FluidHorizontalSwipe {
    const val commitThresholdFraction: Float = 0.25f
    const val commitThresholdMin: Float = 60f
    const val projectionTime: Float = 0.15f

    fun computeOffset(
        fingerDx: Float,
        isBlocked: Boolean,
        limit: Float,
    ): Float {
        if (!isBlocked) return fingerDx
        if (fingerDx == 0f) return 0f
        return sign(fingerDx) * rubberBand(abs(fingerDx), limit)
    }

    fun projectedOffset(
        offset: Float,
        velocityX: Float,
        projectionTime: Float = this.projectionTime,
    ): Float = offset + velocityX * projectionTime

    fun threshold(containerWidth: Float): Float {
        val fraction = containerWidth * commitThresholdFraction
        return max(fraction, commitThresholdMin)
    }

    fun shouldCommit(
        projectedOffset: Float,
        threshold: Float,
    ): Boolean = abs(projectedOffset) >= threshold
}

/**
 * Gesture arbitration helpers matching `FluidPlayerPanRecognizer`, `FluidScrollKeepsDown`,
 * and `FluidSideSwipeRecognizer` from `fluid_player_motion.dart`.
 */
object FluidPlayerPanRecognizer {
    @Volatile
    var childClaimsDown: Boolean = false
}

/**
 * Wraps an inner scrollable inside the expanded player so downward drags while scrolled
 * keep scrolling the inner list back to the top instead of eagerly collapsing the player.
 */
@Composable
fun FluidScrollKeepsDown(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f) {
                    FluidPlayerPanRecognizer.childClaimsDown = true
                }
                return Offset.Zero
            }
        }
    }
    Box(
        modifier = modifier
            .nestedScroll(connection)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    FluidPlayerPanRecognizer.childClaimsDown = false
                }
            },
    ) {
        content()
    }
}

/**
 * Horizontal swipe modifier for the player's cover swipe that steps aside when the first
 * `6.dp` of movement are mostly vertical, avoiding accidental track skips on downward dismisses.
 */
fun Modifier.fluidSideSwipeGesture(
    enabled: Boolean = true,
    onHorizontalDelta: (dx: Float) -> Unit,
    onHorizontalEnd: (velocityX: Float) -> Unit,
    onHorizontalCancel: () -> Unit = {},
): Modifier {
    if (!enabled) return this
    return this.pointerInput(enabled) {
        val slopPx = 6.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var moved = Offset.Zero
            var deciding = true
            var accepted = false
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)

            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    if (accepted) {
                        onHorizontalEnd(tracker.calculateVelocity().x)
                    }
                    break
                }
                val delta = change.positionChange()
                tracker.addPosition(change.uptimeMillis, change.position)
                if (deciding) {
                    moved += delta
                    if (moved.getDistance() > slopPx) {
                        deciding = false
                        if (abs(moved.y) > abs(moved.x)) {
                            onHorizontalCancel()
                            break
                        }
                        accepted = true
                        change.consume()
                        onHorizontalDelta(moved.x)
                    }
                } else if (accepted) {
                    change.consume()
                    onHorizontalDelta(delta.x)
                }
            }
        }
    }
}

fun fluidPanelRadius(progress: Float, collapsedRadius: Dp = 33.dp): Dp {
    val p = progress.coerceIn(0f, 1f)
    if (p <= FluidPlayerGeometry.panelCornerProgressThreshold) return collapsedRadius
    if (p >= 1f) return 0.dp
    val t = (p - FluidPlayerGeometry.panelCornerProgressThreshold) /
        (1f - FluidPlayerGeometry.panelCornerProgressThreshold)
    return lerp(collapsedRadius, 0.dp, AppCurves.inOut.transform(t))
}

fun fluidSectionAlpha(progress: Float, start: Float, end: Float): Float {
    val span = (end - start).coerceAtLeast(0.001f)
    return FluidSectionMotion.curve.transform(((progress - start) / span).coerceIn(0f, 1f))
}

@Composable
fun Modifier.fluidSectionReveal(
    progress: Float,
    start: Float,
    end: Float,
    slideDp: Dp = FluidSectionMotion.distance,
): Modifier {
    val t = fluidSectionAlpha(progress, start, end)
    val slidePx = with(LocalDensity.current) { slideDp.toPx() }
    return this.graphicsLayer {
        alpha = t
        translationY = slidePx * (1f - t)
    }
}

/**
 * Hero-artwork transition overlay helper kept for callers hosting custom overlay content.
 */
@Composable
fun FluidPlayerOverlay(
    state: FluidPlayerState,
    enabled: Boolean,
    rootWidthPx: Float,
    rootHeightPx: Float,
    rootTopLeftInRoot: Offset,
    artworkModel: Any?,
    miniArtCornerRadius: Dp,
    expandedContent: @Composable (progress: Float) -> Unit,
) {
    val p = state.clampedProgress
    if (p <= 0.001f || rootWidthPx <= 1f || rootHeightPx <= 1f) return

    val density = LocalDensity.current
    val expandedAlpha = if (p >= kFluidHandoff) 1f else ((p - 0.12f) / 0.48f).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize()) {
        if (expandedAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = expandedAlpha },
            ) {
                expandedContent(p)
            }
        }

        if (p < kFluidHandoff && artworkModel != null) {
            val anchor = state.artworkAnchorRect
            val fallbackSizePx = with(density) { 47.dp.toPx() }
            val fallbackLeftPx = with(density) { 26.dp.toPx() }
            val fallbackBottomPx = with(density) { 106.dp.toPx() }

            val startArt = if (anchor != null && anchor.width > 4f && anchor.height > 4f) {
                Rect(
                    left = anchor.left - rootTopLeftInRoot.x,
                    top = anchor.top - rootTopLeftInRoot.y,
                    right = anchor.right - rootTopLeftInRoot.x,
                    bottom = anchor.bottom - rootTopLeftInRoot.y,
                )
            } else {
                Rect(
                    left = fallbackLeftPx,
                    top = (rootHeightPx - fallbackBottomPx - fallbackSizePx).coerceAtLeast(0f),
                    right = fallbackLeftPx + fallbackSizePx,
                    bottom = (rootHeightPx - fallbackBottomPx).coerceAtLeast(fallbackSizePx),
                )
            }

            val targetRect = state.expandedArtworkRect ?: Rect(
                left = 0f,
                top = 0f,
                right = rootWidthPx.coerceAtLeast(1f),
                bottom = (rootHeightPx * (507f / 874f)).coerceAtLeast(1f),
            )
            val targetArtW = targetRect.width.coerceAtLeast(1f)
            val targetArtH = targetRect.height.coerceAtLeast(1f)
            val startScaleX = (startArt.width / targetArtW).coerceIn(0.05f, 1f)
            val startScaleY = (startArt.height / targetArtH).coerceIn(0.05f, 1f)
            val heroCorner = lerp(miniArtCornerRadius, 12.dp, p)
            val heroAlpha = (1f - ((p - 0.78f) / 0.22f).coerceIn(0f, 1f))

            if (heroAlpha > 0.005f) {
                AsyncImage(
                    model = artworkModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(with(density) { targetArtW.toDp() })
                        .height(with(density) { targetArtH.toDp() })
                        .graphicsLayer {
                            translationX = lerp(startArt.left, targetRect.left, p)
                            translationY = lerp(startArt.top, targetRect.top, p)
                            scaleX = startScaleX + (1f - startScaleX) * p
                            scaleY = startScaleY + (1f - startScaleY) * p
                            transformOrigin = TransformOrigin(0f, 0f)
                            shape = RoundedCornerShape(heroCorner)
                            clip = true
                            alpha = heroAlpha
                        },
                )
            }
        }
    }
}
