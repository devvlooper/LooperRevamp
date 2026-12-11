package com.looper.music.platform

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

/**
 * 1:1 port of `SystemNavigationBar` (`lib/core/services/system_navigation_bar.dart`).
 */
object SystemNavigationBar {
    fun apply(activity: Activity, transparent: Boolean = true) {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        if (transparent) {
            @Suppress("DEPRECATION")
            activity.window.navigationBarColor = android.graphics.Color.TRANSPARENT
        }
    }
}

/**
 * Ref-counted Android system bar visibility controller (maintaining edge-to-edge layout
 * with [WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE]) plus
 * `AudioManager.STREAM_MUSIC` volume observation and control.
 */
object SystemUiController {
    private const val TAG = "SystemUiController"

    private val lock = Any()
    private val navHiddenHolders = mutableSetOf<Any>()
    private val fullscreenHolders = mutableSetOf<Any>()
    private var lastAppliedState: Pair<Boolean, Boolean>? = null
    private var activityRef: WeakReference<Activity>? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    val isFullscreen: Boolean
        get() = synchronized(lock) { fullscreenHolders.isNotEmpty() }

    val isNavigationBarHidden: Boolean
        get() = synchronized(lock) { navHiddenHolders.isNotEmpty() || fullscreenHolders.isNotEmpty() }

    val isStatusBarHidden: Boolean
        get() = synchronized(lock) { fullscreenHolders.isNotEmpty() }

    fun attach(activity: Activity) {
        synchronized(lock) {
            activityRef = WeakReference(activity)
        }
        applyVisibility(activity, force = true)
    }

    /**
     * Ref-counted navigation-bar-only hiding (e.g. lyrics bottom chrome fade).
     */
    fun setNavigationBarHidden(
        holder: Any,
        hidden: Boolean,
        activity: Activity? = activityRef?.get(),
    ) {
        synchronized(lock) {
            if (hidden) navHiddenHolders.add(holder) else navHiddenHolders.remove(holder)
            if (activity != null) activityRef = WeakReference(activity)
        }
        val target = activity ?: synchronized(lock) { activityRef?.get() }
        if (target != null) applyVisibility(target)
    }

    /**
     * Ref-counted immersive fullscreen hiding both status and navigation bars
     * (e.g. Studio player 3s idle mode or landscape lyrics).
     */
    fun setFullscreen(
        holder: Any,
        fullscreen: Boolean,
        activity: Activity? = activityRef?.get(),
    ) {
        synchronized(lock) {
            if (fullscreen) fullscreenHolders.add(holder) else fullscreenHolders.remove(holder)
            if (activity != null) activityRef = WeakReference(activity)
        }
        val target = activity ?: synchronized(lock) { activityRef?.get() }
        if (target != null) applyVisibility(target)
    }

    /** Reapplies current bar visibility (e.g. from `Activity.onResume`). */
    fun reapply(activity: Activity) {
        applyVisibility(activity, force = true)
    }

    fun resetForTesting() {
        synchronized(lock) {
            navHiddenHolders.clear()
            fullscreenHolders.clear()
            lastAppliedState = null
            activityRef = null
        }
    }

    private fun applyVisibility(activity: Activity, force: Boolean = false) {
        val next = synchronized(lock) {
            val hideNav = navHiddenHolders.isNotEmpty() || fullscreenHolders.isNotEmpty()
            val hideStatus = fullscreenHolders.isNotEmpty()
            val state = hideNav to hideStatus
            if (!force && state == lastAppliedState) return
            lastAppliedState = state
            state
        }

        val applyBlock = Runnable {
            if (activity.isDestroyed) return@Runnable
            val window = activity.window ?: return@Runnable
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (next.first) {
                controller.hide(WindowInsetsCompat.Type.navigationBars())
            } else {
                controller.show(WindowInsetsCompat.Type.navigationBars())
            }
            if (next.second) {
                controller.hide(WindowInsetsCompat.Type.statusBars())
            } else {
                controller.show(WindowInsetsCompat.Type.statusBars())
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            applyBlock.run()
        } else {
            mainHandler.post(applyBlock)
        }
    }

    fun getMusicVolumeFraction(context: Context): Float {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) return 0f
        return (am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    fun getMusicVolumeSteps(context: Context): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0
        return am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    }

    fun setMusicVolumeFraction(context: Context, fraction: Float): Float {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) return 0f
        val targetIndex = (fraction.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max)
        try {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
        } catch (e: SecurityException) {
            // Do Not Disturb policies can refuse programmatic stream volume edits.
            Log.w(TAG, "setStreamVolume refused by system policy", e)
        }
        return getMusicVolumeFraction(context)
    }

    fun observeMusicVolume(context: Context): Flow<Float> = callbackFlow {
        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        trySend(getMusicVolumeFraction(appContext))

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(getMusicVolumeFraction(appContext))
            }
        }
        resolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)

        awaitClose {
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }.distinctUntilChanged()
}

/**
 * Convenience wrapper around [SystemUiController]'s `AudioManager.STREAM_MUSIC` volume APIs.
 */
class SystemVolumeController(private val context: Context) {
    private val appContext = context.applicationContext

    fun getVolumeFraction(): Float = SystemUiController.getMusicVolumeFraction(appContext)

    fun getVolumeSteps(): Int = SystemUiController.getMusicVolumeSteps(appContext)

    fun setVolumeFraction(fraction: Float): Float =
        SystemUiController.setMusicVolumeFraction(appContext, fraction)

    fun observeVolume(): Flow<Float> = SystemUiController.observeMusicVolume(appContext)
}

@Composable
fun rememberMusicVolumeState(): State<Float> {
    val context = LocalContext.current
    val initial = remember(context) { SystemUiController.getMusicVolumeFraction(context) }
    return produceState(initialValue = initial, context) {
        SystemUiController.observeMusicVolume(context).collect { fraction ->
            value = fraction
        }
    }
}

@Composable
fun ImmersiveSystemBarsEffect(
    holderKey: Any,
    fullscreen: Boolean = false,
    hideNavigationBar: Boolean = false,
) {
    val activity = LocalContext.current.findActivityOrNull()
    DisposableEffect(activity, holderKey, fullscreen, hideNavigationBar) {
        if (activity != null) {
            SystemUiController.setFullscreen(holderKey, fullscreen, activity)
            SystemUiController.setNavigationBarHidden(holderKey, hideNavigationBar, activity)
        }
        onDispose {
            if (activity != null) {
                SystemUiController.setFullscreen(holderKey, false, activity)
                SystemUiController.setNavigationBarHidden(holderKey, false, activity)
            }
        }
    }
}

internal tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}
