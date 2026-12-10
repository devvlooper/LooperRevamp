package com.looper.music.core.motion

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Immutable
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import kotlin.math.roundToInt

@Immutable
data class DialogTransitionSpec(
    val enter: EnterTransition,
    val exit: ExitTransition,
)

@Immutable
data class RouteTransitionSpec(
    val enter: EnterTransition,
    val exit: ExitTransition,
    val popEnter: EnterTransition,
    val popExit: ExitTransition,
)

/**
 * Maps a sub-interval `[start, end]` of `[0, 1]` through [curve], matching Flutter's
 * `Interval(start, end, curve: ...)`.
 */
fun intervalEasing(start: Float, end: Float, curve: Easing): Easing = Easing { t ->
    if (t <= start) {
        0f
    } else if (t >= end || end <= start) {
        1f
    } else {
        curve.transform(((t - start) / (end - start)).coerceIn(0f, 1f))
    }
}

/**
 * Dialog transition configuration equivalent to Dart's `_RiseDialogRoute` (`260ms` vertical
 * `0.04f -> 0f` + fade, or `100ms` crossfade under reduced motion).
 */
@Immutable
data class RiseDialogRoute(
    val reducedMotion: Boolean = false,
) {
    val transitionDurationMs: Int
        get() = if (reducedMotion) AppRoutes.DIALOG_REDUCED_MS else AppRoutes.DIALOG_MS

    val enter: EnterTransition
        get() = dialogEnterTransition(reducedMotion)

    val exit: ExitTransition
        get() = dialogExitTransition(reducedMotion)
}

/**
 * Motion vocabulary for Compose Navigation routes and dialogs:
 * - Drill routes (album, artist, settings): subtle 6% horizontal slide + zoom + fade.
 * - Rise routes (full-screen tasks like equalizer, tag editor): 8% vertical rise + zoom + fade.
 * - Tab switches: subtle cross-zoom + fade over 220ms.
 * - Dialogs: 4% vertical rise + fade over 260ms.
 * - Reduced motion: collapses to crisp 100-120ms crossfade with no spatial translation or scale.
 */
object AppRoutes {
    const val DRILL_ENTER_MS: Int = AppDurations.Medium2 // 300ms
    const val DRILL_POP_MS: Int = AppDurations.Medium1   // 250ms
    const val DRILL_REDUCED_MS: Int = AppDurations.Short2 // 100ms
    const val DRILL_SLIDE_FRACTION: Float = 0.06f

    const val RISE_ENTER_MS: Int = AppDurations.Medium2  // 300ms
    const val RISE_POP_MS: Int = AppDurations.Medium1    // 250ms
    const val RISE_REDUCED_MS: Int = 120
    const val RISE_SLIDE_FRACTION: Float = 0.08f

    const val TAB_MS: Int = 220
    const val DIALOG_MS: Int = 260
    const val DIALOG_REDUCED_MS: Int = 100
    const val DIALOG_SLIDE_FRACTION: Float = 0.04f

    val drillBackdropReverseEasing: Easing = intervalEasing(0.5f, 1.0f, AppCurves.emphasizedExit)
    val drillContentReverseEasing: Easing = intervalEasing(0.4f, 1.0f, AppCurves.emphasizedExit)
    val drillCoveredReverseEasing: Easing = intervalEasing(0.0f, 0.6f, AppCurves.emphasizedExit)

    fun drillRoute(reducedMotion: Boolean = false): RouteTransitionSpec = RouteTransitionSpec(
        enter = drillRouteEnter(reducedMotion),
        exit = drillRouteExit(reducedMotion),
        popEnter = drillRoutePopEnter(reducedMotion),
        popExit = drillRoutePopExit(reducedMotion),
    )

    fun riseRoute(reducedMotion: Boolean = false): RouteTransitionSpec = RouteTransitionSpec(
        enter = riseRouteEnter(reducedMotion),
        exit = riseRouteExit(reducedMotion),
        popEnter = riseRoutePopEnter(reducedMotion),
        popExit = riseRoutePopExit(reducedMotion),
    )

    fun drillRouteEnter(reducedMotion: Boolean = false): EnterTransition =
        com.looper.music.core.motion.drillRouteEnter(reducedMotion)

    fun drillRouteExit(reducedMotion: Boolean = false): ExitTransition =
        com.looper.music.core.motion.drillRouteExit(reducedMotion)

    fun drillRoutePopEnter(reducedMotion: Boolean = false): EnterTransition =
        com.looper.music.core.motion.drillRoutePopEnter(reducedMotion)

    fun drillRoutePopExit(reducedMotion: Boolean = false): ExitTransition =
        com.looper.music.core.motion.drillRoutePopExit(reducedMotion)

    fun riseRouteEnter(reducedMotion: Boolean = false): EnterTransition =
        com.looper.music.core.motion.riseRouteEnter(reducedMotion)

    fun riseRouteExit(reducedMotion: Boolean = false): ExitTransition =
        com.looper.music.core.motion.riseRouteExit(reducedMotion)

    fun riseRoutePopEnter(reducedMotion: Boolean = false): EnterTransition =
        com.looper.music.core.motion.riseRoutePopEnter(reducedMotion)

    fun riseRoutePopExit(reducedMotion: Boolean = false): ExitTransition =
        com.looper.music.core.motion.riseRoutePopExit(reducedMotion)

    fun dialogTransition(reducedMotion: Boolean = false): DialogTransitionSpec =
        com.looper.music.core.motion.dialogTransition(reducedMotion)

    fun dialogEnterTransition(reducedMotion: Boolean = false): EnterTransition =
        com.looper.music.core.motion.dialogEnterTransition(reducedMotion)

    fun dialogExitTransition(reducedMotion: Boolean = false): ExitTransition =
        com.looper.music.core.motion.dialogExitTransition(reducedMotion)

    fun drillContentTransform(isPop: Boolean, reducedMotion: Boolean = false): ContentTransform =
        if (isPop) {
            drillRoutePopEnter(reducedMotion) togetherWith drillRoutePopExit(reducedMotion)
        } else {
            drillRouteEnter(reducedMotion) togetherWith drillRouteExit(reducedMotion)
        }

    fun riseContentTransform(isPop: Boolean, reducedMotion: Boolean = false): ContentTransform =
        if (isPop) {
            riseRoutePopEnter(reducedMotion) togetherWith riseRoutePopExit(reducedMotion)
        } else {
            riseRouteEnter(reducedMotion) togetherWith riseRouteExit(reducedMotion)
        }

    fun tabContentTransform(reducedMotion: Boolean = false): ContentTransform {
        if (reducedMotion) {
            return fadeIn(tween(DRILL_REDUCED_MS)) togetherWith fadeOut(tween(DRILL_REDUCED_MS))
        }
        return (fadeIn(tween(TAB_MS, easing = AppCurves.emphasized)) +
            scaleIn(tween(TAB_MS, easing = AppCurves.emphasized), initialScale = 0.978f)) togetherWith
            (fadeOut(tween(150, easing = AppCurves.exit)) +
                scaleOut(tween(150, easing = AppCurves.exit), targetScale = 1.015f))
    }
}

fun drillRouteEnter(reducedMotion: Boolean = false): EnterTransition {
    if (reducedMotion) {
        return fadeIn(animationSpec = tween(durationMillis = AppRoutes.DRILL_REDUCED_MS))
    }
    return slideInHorizontally(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_ENTER_MS,
            easing = AppCurves.emphasized,
        ),
        initialOffsetX = { (it * AppRoutes.DRILL_SLIDE_FRACTION).roundToInt() },
    ) + scaleIn(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_ENTER_MS,
            easing = AppCurves.emphasized,
        ),
        initialScale = 0.965f,
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_ENTER_MS,
            easing = AppCurves.emphasized,
        ),
    )
}

fun drillRouteExit(reducedMotion: Boolean = false): ExitTransition {
    if (reducedMotion) {
        return fadeOut(animationSpec = tween(durationMillis = AppRoutes.DRILL_REDUCED_MS))
    }
    return slideOutHorizontally(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_ENTER_MS,
            easing = AppCurves.emphasized,
        ),
        targetOffsetX = { -(it * AppRoutes.DRILL_SLIDE_FRACTION).roundToInt() },
    ) + scaleOut(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_ENTER_MS,
            easing = AppCurves.emphasized,
        ),
        targetScale = 0.975f,
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_ENTER_MS,
            easing = AppCurves.emphasized,
        ),
    )
}

fun drillRoutePopEnter(reducedMotion: Boolean = false): EnterTransition {
    if (reducedMotion) {
        return fadeIn(animationSpec = tween(durationMillis = AppRoutes.DRILL_REDUCED_MS))
    }
    return slideInHorizontally(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_POP_MS,
            easing = AppRoutes.drillCoveredReverseEasing,
        ),
        initialOffsetX = { -(it * AppRoutes.DRILL_SLIDE_FRACTION).roundToInt() },
    ) + scaleIn(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_POP_MS,
            easing = AppRoutes.drillCoveredReverseEasing,
        ),
        initialScale = 0.975f,
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_POP_MS,
            easing = AppRoutes.drillCoveredReverseEasing,
        ),
    )
}

fun drillRoutePopExit(reducedMotion: Boolean = false): ExitTransition {
    if (reducedMotion) {
        return fadeOut(animationSpec = tween(durationMillis = AppRoutes.DRILL_REDUCED_MS))
    }
    return slideOutHorizontally(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_POP_MS,
            easing = AppCurves.emphasizedExit,
        ),
        targetOffsetX = { (it * AppRoutes.DRILL_SLIDE_FRACTION).roundToInt() },
    ) + scaleOut(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_POP_MS,
            easing = AppCurves.emphasizedExit,
        ),
        targetScale = 0.96f,
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = AppRoutes.DRILL_POP_MS,
            easing = AppRoutes.drillContentReverseEasing,
        ),
    )
}

fun riseRouteEnter(reducedMotion: Boolean = false): EnterTransition {
    if (reducedMotion) {
        return fadeIn(animationSpec = tween(durationMillis = AppRoutes.RISE_REDUCED_MS))
    }
    return slideInVertically(
        animationSpec = tween(
            durationMillis = AppRoutes.RISE_ENTER_MS,
            easing = AppCurves.emphasized,
        ),
        initialOffsetY = { (it * AppRoutes.RISE_SLIDE_FRACTION).roundToInt() },
    ) + scaleIn(
        animationSpec = tween(
            durationMillis = AppRoutes.RISE_ENTER_MS,
            easing = AppCurves.emphasized,
        ),
        initialScale = 0.95f,
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = AppRoutes.RISE_ENTER_MS,
            easing = AppCurves.emphasized,
        ),
    )
}

fun riseRouteExit(reducedMotion: Boolean = false): ExitTransition {
    if (reducedMotion) {
        return fadeOut(animationSpec = tween(durationMillis = AppRoutes.RISE_REDUCED_MS))
    }
    return scaleOut(
        animationSpec = tween(
            durationMillis = AppRoutes.RISE_ENTER_MS,
            easing = AppCurves.emphasized,
        ),
        targetScale = 0.975f,
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = AppRoutes.RISE_ENTER_MS,
            easing = AppCurves.emphasized,
        ),
    )
}

fun riseRoutePopEnter(reducedMotion: Boolean = false): EnterTransition {
    if (reducedMotion) {
        return fadeIn(animationSpec = tween(durationMillis = AppRoutes.RISE_REDUCED_MS))
    }
    return scaleIn(
        animationSpec = tween(
            durationMillis = AppRoutes.RISE_POP_MS,
            easing = AppCurves.emphasized,
        ),
        initialScale = 0.975f,
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = AppRoutes.RISE_POP_MS,
            easing = AppCurves.emphasized,
        ),
    )
}

fun riseRoutePopExit(reducedMotion: Boolean = false): ExitTransition {
    if (reducedMotion) {
        return fadeOut(animationSpec = tween(durationMillis = AppRoutes.RISE_REDUCED_MS))
    }
    return slideOutVertically(
        animationSpec = tween(
            durationMillis = AppRoutes.RISE_POP_MS,
            easing = AppCurves.emphasizedExit,
        ),
        targetOffsetY = { (it * AppRoutes.RISE_SLIDE_FRACTION).roundToInt() },
    ) + scaleOut(
        animationSpec = tween(
            durationMillis = AppRoutes.RISE_POP_MS,
            easing = AppCurves.emphasizedExit,
        ),
        targetScale = 0.955f,
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = AppRoutes.RISE_POP_MS,
            easing = AppCurves.emphasizedExit,
        ),
    )
}

fun dialogEnterTransition(reducedMotion: Boolean = false): EnterTransition {
    if (reducedMotion) {
        return fadeIn(animationSpec = tween(durationMillis = AppRoutes.DIALOG_REDUCED_MS))
    }
    return slideInVertically(
        animationSpec = tween(
            durationMillis = AppRoutes.DIALOG_MS,
            easing = AppCurves.emphasized,
        ),
        initialOffsetY = { (it * AppRoutes.DIALOG_SLIDE_FRACTION).roundToInt() },
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = AppRoutes.DIALOG_MS,
            easing = AppCurves.emphasized,
        ),
    )
}

fun dialogExitTransition(reducedMotion: Boolean = false): ExitTransition {
    if (reducedMotion) {
        return fadeOut(animationSpec = tween(durationMillis = AppRoutes.DIALOG_REDUCED_MS))
    }
    return slideOutVertically(
        animationSpec = tween(
            durationMillis = AppRoutes.DIALOG_MS,
            easing = AppCurves.emphasizedExit,
        ),
        targetOffsetY = { (it * AppRoutes.DIALOG_SLIDE_FRACTION).roundToInt() },
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = AppRoutes.DIALOG_MS,
            easing = AppCurves.emphasizedExit,
        ),
    )
}

fun dialogTransition(reducedMotion: Boolean = false): DialogTransitionSpec = DialogTransitionSpec(
    enter = dialogEnterTransition(reducedMotion),
    exit = dialogExitTransition(reducedMotion),
)
