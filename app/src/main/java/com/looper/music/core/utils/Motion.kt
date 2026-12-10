package com.looper.music.core.utils

import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext

/**
 * The system "remove animations" accessibility setting and app reduced-motion toggle, in one place.
 * Decorative motion (slides, scales, loops, marquees) checks this and falls back to a plain fade
 * or a still frame; motion that carries meaning (lyrics following the song, the seek bar) is left
 * alone.
 */
object Motion {
    /**
     * App-level reduced-motion preference override (mirrored from user settings).
     * When `true`, [reduced] returns `true` regardless of system animation scale.
     */
    @Volatile
    var appReducedMotion: Boolean = false

    @Volatile
    private var lastKnownSystemReduced: Boolean = false

    /**
     * For non-UI code without a [Context] (e.g. route durations, controllers).
     * Updated whenever [reduced] or [reducedOf] is evaluated with a [Context].
     */
    val reduced: Boolean
        get() = appReducedMotion || lastKnownSystemReduced

    /**
     * Evaluates whether reduced motion is active for [context], checking:
     * 1. [appReducedMotion]
     * 2. `Settings.Global.ANIMATOR_DURATION_SCALE == 0f`
     * 3. Accessibility touch-exploration with near-zero animator scale (`<= 0.1f`).
     */
    fun reduced(context: Context): Boolean {
        val systemReduced = isSystemAnimationsDisabled(context)
        lastKnownSystemReduced = systemReduced
        return appReducedMotion || systemReduced
    }

    /**
     * Composable helper matching Dart's `Motion.reducedOf(context)`.
     */
    @Composable
    @ReadOnlyComposable
    fun reducedOf(): Boolean = reduced(LocalContext.current)

    fun isSystemAnimationsDisabled(context: Context): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        if (scale <= 0f) return true
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        return am != null && am.isEnabled && am.isTouchExplorationEnabled && scale <= 0.1f
    }
}
