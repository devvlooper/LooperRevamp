package com.looper.music

import android.app.Activity
import android.app.Application
import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.TextView
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Records user actions into the session log alongside app events: taps, long presses,
 * swipes with the label/text of the touched control, screens opened/closed, app
 * lifecycle transitions, and failed state providers.
 *
 * Typed text is never logged (a touch inside an [EditText] logs `"text field"`), and
 * lines go only to [LoggerHelper.record]: never to logcat, never reported remotely.
 */
object ActivityLog {
    private const val TAP_MAX_DISTANCE_PX = 18f
    private const val SWIPE_MIN_DISTANCE_PX = 120f
    private const val LONG_PRESS_DURATION_MS = 500L // Duration(milliseconds: 500)

    @Volatile
    private var installed = false

    private data class DownPoint(val x: Float, val y: Float, val timeMs: Long)

    private val downPoints = HashMap<Int, DownPoint>()
    private val wrappedWindows = WeakHashMap<Window, Boolean>()

    fun install(application: Application) {
        if (installed) return
        installed = true

        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                    attachToWindow(activity.window)
                }

                override fun onActivityStarted(activity: Activity) = Unit

                override fun onActivityResumed(activity: Activity) {
                    attachToWindow(activity.window)
                    log("[app] resumed")
                }

                override fun onActivityPaused(activity: Activity) {
                    log("[app] paused")
                }

                override fun onActivityStopped(activity: Activity) {
                    log("[app] stopped")
                }

                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
    }

    fun attachToWindow(window: Window?) {
        if (window == null || wrappedWindows.containsKey(window)) return
        val existing = window.callback ?: return
        wrappedWindows[window] = true
        window.callback = object : Window.Callback by existing {
            override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
                if (event != null) {
                    onPointer(event, window.decorView)
                }
                return existing.dispatchTouchEvent(event)
            }
        }
    }

    fun log(line: String) {
        LoggerHelper.record(line)
    }

    private fun onPointer(event: MotionEvent, rootView: View?) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val id = event.getPointerId(idx)
                downPoints[id] = DownPoint(
                    x = event.getX(idx),
                    y = event.getY(idx),
                    timeMs = event.eventTime,
                )
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                val id = event.getPointerId(idx)
                val start = downPoints.remove(id) ?: return
                val x = event.getX(idx)
                val y = event.getY(idx)
                val dx = x - start.x
                val dy = y - start.y
                val moved = hypot(dx, dy)
                val heldMs = event.eventTime - start.timeMs
                val where = "(${x.roundToInt()},${y.roundToInt()})"
                if (moved < TAP_MAX_DISTANCE_PX) {
                    val what = describeAt(rootView, start.x, start.y)
                    val kind = if (heldMs > LONG_PRESS_DURATION_MS) "long press" else "tap"
                    log("[$kind] ${what ?: "?"} $where")
                } else if (moved > SWIPE_MIN_DISTANCE_PX) {
                    val dir = if (abs(dx) > abs(dy)) {
                        if (dx > 0f) "right" else "left"
                    } else {
                        if (dy > 0f) "down" else "up"
                    }
                    val what = describeAt(rootView, start.x, start.y) ?: "?"
                    log("[swipe $dir] from $what $where")
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                downPoints.clear()
            }
        }
    }

    fun describeAt(rootView: View?, x: Float, y: Float): String? {
        if (rootView == null) return null
        return runCatching {
            val hit = findDeepestHit(rootView, x.roundToInt(), y.roundToInt()) ?: return null
            ownLabel(hit) ?: collectText(hit, 0).takeIf { it.isNotEmpty() }?.joinToString(" / ")
        }.getOrNull()
    }

    private fun findDeepestHit(view: View, x: Int, y: Int): View? {
        if (!view.isShown) return null
        val rect = Rect()
        if (!view.getGlobalVisibleRect(rect) || !rect.contains(x, y)) return null
        if (view is ViewGroup) {
            for (i in view.childCount - 1 downTo 0) {
                val child = view.getChildAt(i)
                val hit = findDeepestHit(child, x, y)
                if (hit != null) return hit
            }
        }
        return view
    }

    private fun ownLabel(view: View): String? {
        if (view is EditText) return "text field"
        if (view is TextView) {
            val t = view.text?.toString()?.trim()
            if (!t.isNullOrEmpty()) return clip(t)
        }
        val desc = view.contentDescription?.toString()?.trim()
        if (!desc.isNullOrEmpty()) return clip(desc)
        val tooltip = view.tooltipText?.toString()?.trim()
        if (!tooltip.isNullOrEmpty()) return clip(tooltip)
        return null
    }

    private fun collectText(view: View, depth: Int, out: MutableList<String> = mutableListOf()): List<String> {
        if (out.size >= 2 || depth > 8) return out
        if (view is EditText) return out // never log typed text
        if (view is TextView) {
            val text = view.text?.toString()?.trim()
            if (!text.isNullOrEmpty()) out.add(clip(text))
            return out
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectText(view.getChildAt(i), depth + 1, out)
                if (out.size >= 2) break
            }
        }
        return out
    }

    private fun clip(s: String): String {
        val one = s.replace('\n', ' ').trim()
        return "\"${one.substring(0, min(one.length, 60))}\""
    }
}

/**
 * Logs screens opened and closed on one navigator ([name]: "root", "tab").
 */
class ActivityNavObserver(val name: String) : NavController.OnDestinationChangedListener {
    private var lastRoute: String? = null

    fun didPush(route: String, previousRoute: String? = lastRoute) {
        lastRoute = route
        ActivityLog.log("[screen:$name] open $route")
    }

    fun didPop(route: String, previousRoute: String? = null) {
        lastRoute = previousRoute
        ActivityLog.log("[screen:$name] close $route -> ${previousRoute ?: "-"}")
    }

    fun didReplace(newRoute: String?, oldRoute: String?) {
        lastRoute = newRoute
        ActivityLog.log("[screen:$name] replace ${oldRoute ?: "-"} -> ${newRoute ?: "-"}")
    }

    override fun onDestinationChanged(
        controller: NavController,
        destination: NavDestination,
        arguments: Bundle?,
    ) {
        val route = destination.route ?: destination.label?.toString() ?: destination.id.toString()
        if (route != lastRoute) {
            didPush(route, lastRoute)
        }
    }
}

/**
 * Logs state/provider failures and watched state changes (e.g. active tab).
 */
class LogProviderObserver(
    val watched: Set<String> = emptySet(),
) {
    fun providerDidFail(
        providerName: String,
        error: Throwable,
        stackTrace: String? = error.stackTraceToString(),
    ) {
        val trace = stackTrace?.lineSequence()?.take(8)?.joinToString("\n") ?: ""
        LoggerHelper.record("[failed] $providerName: $error\n$trace")
    }

    fun didUpdateProvider(
        providerName: String,
        previousValue: Any?,
        newValue: Any?,
    ) {
        if (!watched.contains(providerName)) return
        ActivityLog.log("[state] $providerName: $previousValue -> $newValue")
    }
}
