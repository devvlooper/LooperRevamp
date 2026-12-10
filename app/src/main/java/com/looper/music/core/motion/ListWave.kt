package com.looper.music.core.motion

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.utils.Motion
import kotlin.math.roundToInt

object ListWaveDefaults {
    const val TOTAL_DURATION_MS: Int = AppDurations.ExtraLong4 // 1000ms
    const val ITEM_SHARE: Float = 0.45f
    val DISTANCE: Dp = 18.dp
    const val ITEM_DURATION_MS: Int = 450 // (1000 * 0.45f)
    const val MAX_DELAY_MS: Int = 550    // (1000 * (1f - 0.45f))
}

@Stable
class ListWaveScope(
    val startedAtMs: Long = SystemClock.uptimeMillis(),
    val enabled: Boolean = true,
) {
    fun isWaveExpired(nowMs: Long = SystemClock.uptimeMillis()): Boolean =
        !enabled || (nowMs - startedAtMs) >= ListWaveDefaults.TOTAL_DURATION_MS
}

val LocalListWaveScope = staticCompositionLocalOf<ListWaveScope?> { null }

/**
 * Optional host scoping a [ListWaveScope] so items composed after the 1000ms wave window
 * render immediately at rest instead of replaying the entrance wave during scrolling.
 */
@Composable
fun ListWaveHost(
    key: Any? = Unit,
    enabled: Boolean = true,
    routeSettled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val reduced = Motion.reducedOf()
    val scope = remember(key, enabled, routeSettled, reduced) {
        ListWaveScope(
            startedAtMs = SystemClock.uptimeMillis(),
            enabled = enabled && routeSettled && !reduced,
        )
    }
    CompositionLocalProvider(LocalListWaveScope provides scope, content = content)
}

/**
 * Staggers [WaveItem] descendants into view as one 1000ms diagonal entrance wave
 * (`itemShare = 0.45f`, `distance = 18.dp`, [AppCurves.standard]).
 */
@Composable
fun ListWave(
    key: Any? = Unit,
    enabled: Boolean = true,
    routeSettled: Boolean = true,
    content: @Composable () -> Unit,
) {
    ListWaveHost(
        key = key,
        enabled = enabled,
        routeSettled = routeSettled,
        content = content,
    )
}

/**
 * One item of a [ListWave]. Outside a wave (or once it has finished, or below the fold) it
 * renders at rest.
 */
@Composable
fun WaveItem(
    index: Int = 0,
    enabled: Boolean = true,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.listWaveItem(
            index = index,
            enabled = enabled,
            reducedMotion = reducedMotion,
        ),
    ) {
        content()
    }
}

/**
 * Staggers a list/grid item into view as part of a 1000ms diagonal entrance wave
 * (`itemShare = 0.45f`, `18.dp` rise, [AppCurves.standard]).
 *
 * Items below the fold (`start > 1f`) or composed after the wave completes snap immediately
 * to rest. Disabled when [enabled] is false or Reduced Motion is active.
 */
fun Modifier.listWaveItem(
    index: Int,
    enabled: Boolean = true,
    reducedMotion: Boolean = false,
): Modifier = composed {
    val sysReduced = Motion.reducedOf()
    val waveScope = LocalListWaveScope.current
    val scopeExpired = waveScope?.isWaveExpired() == true

    if (!enabled || reducedMotion || sysReduced || scopeExpired) {
        return@composed this
    }

    val density = LocalDensity.current
    val distancePx = with(density) { ListWaveDefaults.DISTANCE.toPx() }

    var measuredStart by remember(index) { mutableFloatStateOf(-1f) }
    var atRest by remember(index) { mutableStateOf(false) }
    val progress = remember(index) { Animatable(0f) }

    LaunchedEffect(measuredStart, atRest) {
        if (atRest) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        val start = measuredStart
        if (start < 0f) return@LaunchedEffect
        if (start > 1f || (waveScope?.isWaveExpired() == true)) {
            atRest = true
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        val delayMs = (start * ListWaveDefaults.MAX_DELAY_MS).roundToInt().coerceAtLeast(0)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = ListWaveDefaults.ITEM_DURATION_MS,
                delayMillis = delayMs,
                easing = AppCurves.standard,
            ),
        )
        atRest = true
    }

    this
        .onGloballyPositioned { coords ->
            if (measuredStart >= 0f || atRest) return@onGloballyPositioned
            val root = coords.findRootCoordinates()
            val vw = root.size.width.toFloat()
            val vh = root.size.height.toFloat()
            measuredStart = if (vw > 0f && vh > 0f) {
                val pos = coords.positionInRoot()
                val down = (pos.y / vh).coerceAtLeast(0f)
                val across = (pos.x / vw).coerceAtLeast(0f)
                (down * 0.85f + across * 0.15f).coerceIn(0f, 2f)
            } else {
                (index * 0.08f).coerceIn(0f, 2f)
            }
        }
        .graphicsLayer {
            val p = if (atRest) 1f else progress.value
            alpha = p
            translationY = (1f - p) * distancePx
        }
}
