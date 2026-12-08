package com.looper.music.platform

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import java.lang.ref.WeakReference

/**
 * Reference-counted `FLAG_KEEP_SCREEN_ON` manager so closing one screen (e.g. Lyrics) never
 * clears the wake flag while another active holder (e.g. Now Playing) still requests it,
 * gated by `settings.keepScreenAwake`.
 */
object ScreenAwake {
    private val lock = Any()
    private val holders = mutableSetOf<Any>()
    private var enabled: Boolean = true
    private var activityRef: WeakReference<Activity>? = null
    private var lastFlagApplied: Boolean? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    val isEnabled: Boolean
        get() = synchronized(lock) { enabled }

    val isActive: Boolean
        get() = synchronized(lock) { enabled && holders.isNotEmpty() }

    fun holds(holder: Any): Boolean = synchronized(lock) { holders.contains(holder) }

    fun attach(activity: Activity) {
        val active: Boolean
        synchronized(lock) {
            activityRef = WeakReference(activity)
            lastFlagApplied = null
            active = enabled && holders.isNotEmpty()
        }
        applyWindowFlag(activity, active)
    }

    fun setEnabled(
        enabled: Boolean,
        activity: Activity? = activityRef?.get(),
    ) {
        val targetActivity: Activity?
        val shouldApply: Boolean
        val nowActive: Boolean
        synchronized(lock) {
            if (activity != null) activityRef = WeakReference(activity)
            if (this.enabled == enabled) return
            val wasActive = this.enabled && holders.isNotEmpty()
            this.enabled = enabled
            nowActive = this.enabled && holders.isNotEmpty()
            shouldApply = nowActive != wasActive
            targetActivity = activity ?: activityRef?.get()
        }
        if (shouldApply && targetActivity != null) {
            applyWindowFlag(targetActivity, nowActive)
        }
    }

    fun set(
        holder: Any,
        on: Boolean,
        activity: Activity? = activityRef?.get(),
    ) {
        val targetActivity: Activity?
        val shouldApply: Boolean
        val nowActive: Boolean
        synchronized(lock) {
            if (activity != null) activityRef = WeakReference(activity)
            val wasActive = enabled && holders.isNotEmpty()
            if (on) {
                holders.add(holder)
            } else {
                holders.remove(holder)
            }
            nowActive = enabled && holders.isNotEmpty()
            shouldApply = nowActive != wasActive
            targetActivity = activity ?: activityRef?.get()
        }
        if (shouldApply && targetActivity != null) {
            applyWindowFlag(targetActivity, nowActive)
        }
    }

    private fun applyWindowFlag(activity: Activity, keepOn: Boolean) {
        synchronized(lock) {
            if (lastFlagApplied == keepOn) return
            lastFlagApplied = keepOn
        }
        val runBlock = Runnable {
            if (activity.isDestroyed) return@Runnable
            val window = activity.window ?: return@Runnable
            if (keepOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
            holders.clear()
            enabled = true
            activityRef = null
            lastFlagApplied = null
        }
    }
}

@Composable
fun KeepScreenAwakeEffect(
    holderKey: Any,
    active: Boolean,
    keepScreenAwakeSetting: Boolean,
) {
    val activity = LocalContext.current.findActivityOrNull()

    LaunchedEffect(activity, keepScreenAwakeSetting) {
        ScreenAwake.setEnabled(keepScreenAwakeSetting, activity)
    }

    DisposableEffect(activity, holderKey, active) {
        if (active) {
            ScreenAwake.set(holderKey, true, activity)
        } else {
            ScreenAwake.set(holderKey, false, activity)
        }
        onDispose {
            ScreenAwake.set(holderKey, false, activity)
        }
    }
}
