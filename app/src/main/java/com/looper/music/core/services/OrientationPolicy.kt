package com.looper.music.core.services

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import java.lang.ref.WeakReference
import kotlin.math.max

/**
 * Phones (`smallestScreenWidthDp < 600`) stay locked to portrait except when Now Playing is
 * expanded (`p >= 0.99f`) or the Lyrics screen is open, which both support landscape layouts.
 * Tablets (`smallestScreenWidthDp >= 600`) rotate freely at all times.
 */
object OrientationPolicy {
    private const val TABLET_MIN_SMALLEST_WIDTH_DP = 600

    private val lock = Any()
    private var playerOpen: Boolean = false
    private var lyricsCount: Int = 0
    private var lastFree: Boolean? = null
    private var activityRef: WeakReference<Activity>? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    val isRotationFree: Boolean
        get() = synchronized(lock) { lastFree == true }

    fun isTablet(context: Context): Boolean =
        context.resources.configuration.smallestScreenWidthDp >= TABLET_MIN_SMALLEST_WIDTH_DP

    /** Locks a phone to portrait from app startup, before any player exists. */
    fun init(activity: Activity) {
        synchronized(lock) {
            activityRef = WeakReference(activity)
            lastFree = null
        }
        apply(activity)
    }

    /**
     * Follows the player's expand progress (`0f` collapsed .. `1f` open). Unlocks once fully open
     * (`>= 0.99f`) and locks again only once fully closed (`<= 0.01f`), so a drag never flips
     * orientation mid-gesture.
     */
    fun updatePlayerExpandProgress(
        progress: Float,
        activity: Activity? = activityRef?.get(),
    ) {
        synchronized(lock) {
            if (progress >= 0.99f) {
                playerOpen = true
            } else if (progress <= 0.01f) {
                playerOpen = false
            }
            if (activity != null) activityRef = WeakReference(activity)
        }
        val target = activity ?: synchronized(lock) { activityRef?.get() }
        if (target != null) apply(target)
    }

    fun setPlayerExpanded(
        expanded: Boolean,
        activity: Activity? = activityRef?.get(),
    ) {
        updatePlayerExpandProgress(if (expanded) 1f else 0f, activity)
    }

    /** Ref-counted lyrics screen visibility (lyrics routes can be stacked). */
    fun lyricsShown(activity: Activity? = activityRef?.get()) {
        synchronized(lock) {
            lyricsCount++
            if (activity != null) activityRef = WeakReference(activity)
        }
        val target = activity ?: synchronized(lock) { activityRef?.get() }
        if (target != null) apply(target)
    }

    fun lyricsHidden(activity: Activity? = activityRef?.get()) {
        synchronized(lock) {
            lyricsCount = max(0, lyricsCount - 1)
            if (activity != null) activityRef = WeakReference(activity)
        }
        val target = activity ?: synchronized(lock) { activityRef?.get() }
        if (target != null) apply(target)
    }

    fun apply(activity: Activity) {
        val free = synchronized(lock) {
            val tablet = isTablet(activity)
            val nextFree = tablet || playerOpen || lyricsCount > 0
            if (nextFree == lastFree) return
            lastFree = nextFree
            nextFree
        }

        val targetOrientation = if (free) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        val runBlock = Runnable {
            if (!activity.isDestroyed && activity.requestedOrientation != targetOrientation) {
                activity.requestedOrientation = targetOrientation
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runBlock.run()
        } else {
            mainHandler.post(runBlock)
        }
    }

    fun resetForTesting() {
        synchronized(lock) {
            playerOpen = false
            lyricsCount = 0
            lastFree = null
            activityRef = null
        }
    }
}

@Composable
fun OrientationPolicyEffect(
    playerExpandProgress: Float = 0f,
    lyricsOpen: Boolean = false,
) {
    val activity = LocalContext.current.findActivity()

    LaunchedEffect(activity, playerExpandProgress) {
        if (activity != null) {
            OrientationPolicy.updatePlayerExpandProgress(playerExpandProgress, activity)
        }
    }

    DisposableEffect(activity, lyricsOpen) {
        if (activity != null && lyricsOpen) {
            OrientationPolicy.lyricsShown(activity)
        }
        onDispose {
            if (activity != null && lyricsOpen) {
                OrientationPolicy.lyricsHidden(activity)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
