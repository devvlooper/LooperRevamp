package com.looper.music.core.motion

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.utils.Motion
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withTimeoutOrNull

object ScrollStageDefaults {
    const val LAG: Float = 0.45f
    const val END_SCALE: Float = 0.86f
}

/**
 * One frame of a scroll-driven stage derived purely from the scroll offset,
 * so scrolling back replays every phase cleanly in reverse.
 */
@Immutable
data class StagePhase(
    val scale: Float,
    val opacity: Float,
    /** Extra downward shift against the scroll (positive = lags behind it). */
    val dy: Float,
) {
    companion object {
        val Rest = StagePhase(scale = 1f, opacity = 1f, dy = 0f)

        fun at(
            offset: Float,
            length: Float,
            lag: Float = ScrollStageDefaults.LAG,
            endScale: Float = ScrollStageDefaults.END_SCALE,
        ): StagePhase {
            if (length <= 0f) return Rest
            if (offset < 0f) {
                val pull = -offset
                return StagePhase(
                    scale = 1f + (pull / length * 0.35f).coerceIn(0f, 0.18f),
                    opacity = 1f,
                    dy = offset / 2f,
                )
            }
            val sp = (offset / length).coerceIn(0f, 1f)
            val fade = ((sp - 0.4f) / 0.6f).coerceIn(0f, 1f)
            return StagePhase(
                scale = 1f - (1f - endScale) * AppCurves.standard.transform(sp),
                opacity = 1f - AppCurves.exit.transform(fade),
                dy = offset.coerceIn(0f, length) * lag,
            )
        }
    }
}

/**
 * Paint-only scroll stage modifier: scales toward [endScale], lags by [lag] of the scroll
 * offset, and fades out over the final 60% of [lengthPx].
 */
fun Modifier.scrollStage(
    lengthPx: Float,
    scrollOffset: () -> Float,
    lag: Float = ScrollStageDefaults.LAG,
    endScale: Float = ScrollStageDefaults.END_SCALE,
    reducedMotion: Boolean = false,
): Modifier = composed {
    if (reducedMotion || Motion.reducedOf()) {
        return@composed this
    }
    this.graphicsLayer {
        val phase = StagePhase.at(
            offset = scrollOffset(),
            length = lengthPx,
            lag = lag,
            endScale = endScale,
        )
        alpha = phase.opacity
        translationY = phase.dy
        scaleX = phase.scale
        scaleY = phase.scale
        transformOrigin = TransformOrigin(0.5f, 1f) // Alignment.bottomCenter
    }
}

fun Modifier.scrollStage(
    length: Dp,
    scrollOffset: () -> Float,
    lag: Float = ScrollStageDefaults.LAG,
    endScale: Float = ScrollStageDefaults.END_SCALE,
    reducedMotion: Boolean = false,
): Modifier = composed {
    val lengthPx = with(LocalDensity.current) { length.toPx() }
    scrollStage(
        lengthPx = lengthPx,
        scrollOffset = scrollOffset,
        lag = lag,
        endScale = endScale,
        reducedMotion = reducedMotion,
    )
}

fun Modifier.scrollStage(
    scrollState: ScrollState,
    length: Dp,
    lag: Float = ScrollStageDefaults.LAG,
    endScale: Float = ScrollStageDefaults.END_SCALE,
    reducedMotion: Boolean = false,
): Modifier = scrollStage(
    length = length,
    scrollOffset = { scrollState.value.toFloat() },
    lag = lag,
    endScale = endScale,
    reducedMotion = reducedMotion,
)

fun Modifier.scrollStage(
    lazyListState: LazyListState,
    length: Dp,
    lag: Float = ScrollStageDefaults.LAG,
    endScale: Float = ScrollStageDefaults.END_SCALE,
    reducedMotion: Boolean = false,
): Modifier = composed {
    val lengthPx = with(LocalDensity.current) { length.toPx() }
    scrollStage(
        lengthPx = lengthPx,
        scrollOffset = {
            if (lazyListState.firstVisibleItemIndex == 0) {
                lazyListState.firstVisibleItemScrollOffset.toFloat()
            } else {
                lengthPx
            }
        },
        lag = lag,
        endScale = endScale,
        reducedMotion = reducedMotion,
    )
}

/**
 * Sticky scroll-driven stage composable matching Dart's `ScrollStage`: scales toward
 * [endScale] (`0.86f`), lags by [lag] (`0.45f`), and fades out over the final 60% of [length].
 */
@Composable
fun ScrollStage(
    length: Dp,
    scrollOffset: () -> Float,
    modifier: Modifier = Modifier,
    lag: Float = ScrollStageDefaults.LAG,
    endScale: Float = ScrollStageDefaults.END_SCALE,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.scrollStage(
            length = length,
            scrollOffset = scrollOffset,
            lag = lag,
            endScale = endScale,
            reducedMotion = reducedMotion,
        ),
    ) {
        content()
    }
}

@Composable
fun ScrollStage(
    scrollState: ScrollState,
    length: Dp,
    modifier: Modifier = Modifier,
    lag: Float = ScrollStageDefaults.LAG,
    endScale: Float = ScrollStageDefaults.END_SCALE,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.scrollStage(
            scrollState = scrollState,
            length = length,
            lag = lag,
            endScale = endScale,
            reducedMotion = reducedMotion,
        ),
    ) {
        content()
    }
}

@Composable
fun ScrollStage(
    lazyListState: LazyListState,
    length: Dp,
    modifier: Modifier = Modifier,
    lag: Float = ScrollStageDefaults.LAG,
    endScale: Float = ScrollStageDefaults.END_SCALE,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.scrollStage(
            lazyListState = lazyListState,
            length = length,
            lag = lag,
            endScale = endScale,
            reducedMotion = reducedMotion,
        ),
    ) {
        content()
    }
}

/**
 * Tracks whether a primary scroll container is actively dragging or flinging so heavy
 * background work (palette extraction, artwork decode, metadata fills) can wait for
 * scrolling to settle instead of dropping frames mid-fling.
 */
object ScrollSettler {
    private val lock = Any()
    private val _scrollingFlow = MutableStateFlow(false)
    val scrollingFlow: StateFlow<Boolean> = _scrollingFlow.asStateFlow()

    private val activeOwners = mutableSetOf<Any>()
    private var manualScrolling: Boolean = false
    private var idleSignal: CompletableDeferred<Unit>? = null

    val isScrolling: Boolean
        get() = _scrollingFlow.value

    fun setScrolling(active: Boolean) {
        updateState {
            manualScrolling = active
        }
    }

    fun setScrolling(owner: Any, active: Boolean) {
        updateState {
            if (active) activeOwners.add(owner) else activeOwners.remove(owner)
        }
    }

    private inline fun updateState(mutate: () -> Unit) {
        val toComplete: CompletableDeferred<Unit>?
        synchronized(lock) {
            val wasScrolling = _scrollingFlow.value
            mutate()
            val nowScrolling = manualScrolling || activeOwners.isNotEmpty()
            if (nowScrolling == wasScrolling) return
            _scrollingFlow.value = nowScrolling
            toComplete = if (!nowScrolling) {
                idleSignal.also { idleSignal = null }
            } else {
                null
            }
        }
        toComplete?.complete(Unit)
    }

    /**
     * Suspends until all active scroll/fling gestures settle, or returns after [timeoutMs]
     * so long continuous drags never starve background updates. Returns immediately if idle.
     */
    suspend fun awaitSettled(timeoutMs: Long = 350L) {
        val signal = synchronized(lock) {
            if (!_scrollingFlow.value) return
            idleSignal ?: CompletableDeferred<Unit>().also { idleSignal = it }
        }
        withTimeoutOrNull(timeoutMs.coerceAtLeast(0L)) {
            signal.await()
        }
    }

    suspend fun waitUntilIdle(timeoutMs: Long = 350L) = awaitSettled(timeoutMs)
}

/**
 * Binds a Compose [ScrollableState] (e.g. `LazyListState`, `LazyGridState`, `ScrollState`)
 * to [ScrollSettler] so active drags and flings defer heavy background work automatically.
 */
@Composable
fun BindScrollSettler(state: ScrollableState) {
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .collect { active ->
                ScrollSettler.setScrolling(state, active)
            }
    }
    DisposableEffect(state) {
        onDispose {
            ScrollSettler.setScrolling(state, false)
        }
    }
}

fun Modifier.trackScrollSettler(state: ScrollableState): Modifier = composed {
    BindScrollSettler(state)
    this
}
