package com.looper.music.platform

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Three-step user haptic intensity multiplier matching `AppHaptics._strengthScale` (`[1.0, 1.6, 2.3]`).
 */
enum class HapticStrength(val level: Int, val multiplier: Float) {
    Low(0, 1.0f),
    Medium(1, 1.6f),
    High(2, 2.3f),
    ;

    companion object {
        val scales: FloatArray = floatArrayOf(1.0f, 1.6f, 2.3f)

        fun fromLevel(level: Int): HapticStrength = when (level.coerceIn(0, 2)) {
            0 -> Low
            1 -> Medium
            else -> High
        }
    }
}

/**
 * Plays tuned touch haptics using scaled primitives (API 30+), amplitude waveforms,
 * or a fallback system clock tick.
 */
object TouchHaptics {
    enum class Primitive(val tag: Int) {
        Tick(0),
        Click(1),
        LowTick(2),
    }

    data class Pulse(
        val gapMs: Int = 0,
        val durationMs: Int = 12,
        val amplitude: Int = 60,
        val primitive: Primitive = Primitive.Tick,
        val scalePercent: Int = 40,
    ) {
        fun scaled(multiplier: Float): Pulse = copy(
            amplitude = (amplitude * multiplier).roundToInt().coerceIn(1, 255),
            scalePercent = (scalePercent * multiplier).roundToInt().coerceIn(1, 100),
        )
    }

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var strength: Int = 0

    private val lightPulses = listOf(
        Pulse(gapMs = 0, durationMs = 10, amplitude = 50, primitive = Primitive.Tick, scalePercent = 30),
    )
    private val tickPulses = listOf(
        Pulse(gapMs = 0, durationMs = 8, amplitude = 35, primitive = Primitive.Tick, scalePercent = 20),
    )
    private val mediumPulses = listOf(
        Pulse(gapMs = 0, durationMs = 12, amplitude = 85, primitive = Primitive.Click, scalePercent = 35),
    )
    private val selectionPulses = listOf(
        Pulse(gapMs = 0, durationMs = 8, amplitude = 40, primitive = Primitive.Tick, scalePercent = 25),
    )
    private val snapPulses = listOf(
        Pulse(gapMs = 0, durationMs = 10, amplitude = 105, primitive = Primitive.Click, scalePercent = 45),
    )
    private val softPulses = listOf(
        Pulse(gapMs = 0, durationMs = 18, amplitude = 40, primitive = Primitive.LowTick, scalePercent = 45),
    )
    private val successPulses = listOf(
        Pulse(gapMs = 0, durationMs = 16, amplitude = 45, primitive = Primitive.LowTick, scalePercent = 40),
        Pulse(gapMs = 65, durationMs = 12, amplitude = 105, primitive = Primitive.Click, scalePercent = 50),
    )
    private val warningPulses = listOf(
        Pulse(gapMs = 0, durationMs = 12, amplitude = 90, primitive = Primitive.Click, scalePercent = 40),
        Pulse(gapMs = 120, durationMs = 12, amplitude = 90, primitive = Primitive.Click, scalePercent = 40),
    )
    private val errorPulses = listOf(
        Pulse(gapMs = 0, durationMs = 10, amplitude = 100, primitive = Primitive.Click, scalePercent = 45),
        Pulse(gapMs = 40, durationMs = 10, amplitude = 100, primitive = Primitive.Click, scalePercent = 45),
        Pulse(gapMs = 70, durationMs = 22, amplitude = 55, primitive = Primitive.LowTick, scalePercent = 55),
    )
    private val heartbeatPulses = listOf(
        Pulse(gapMs = 0, durationMs = 20, amplitude = 55, primitive = Primitive.LowTick, scalePercent = 50),
        Pulse(gapMs = 85, durationMs = 14, amplitude = 115, primitive = Primitive.Click, scalePercent = 55),
    )
    private val gigglePulses = listOf(
        Pulse(gapMs = 0, durationMs = 12, amplitude = 120, primitive = Primitive.Click, scalePercent = 55),
        Pulse(gapMs = 85, durationMs = 12, amplitude = 110, primitive = Primitive.Click, scalePercent = 50),
        Pulse(gapMs = 75, durationMs = 11, amplitude = 95, primitive = Primitive.Click, scalePercent = 45),
        Pulse(gapMs = 70, durationMs = 10, amplitude = 80, primitive = Primitive.Click, scalePercent = 40),
        Pulse(gapMs = 70, durationMs = 10, amplitude = 60, primitive = Primitive.Click, scalePercent = 30),
    )

    /** Small, frequent touches: list taps, chips, menu items. */
    fun light(context: Context, view: View? = null, strength: Int = this.strength) =
        playScaled(context, view, lightPulses, strength)

    /** Faintest touch for repeating controls: navigation bar tabs, fast-scroll letters. */
    fun tick(context: Context, view: View? = null, strength: Int = this.strength) =
        playScaled(context, view, tickPulses, strength)

    /** Confirming a choice: toggles, primary buttons, sheet actions. */
    fun medium(context: Context, view: View? = null, strength: Int = this.strength) =
        playScaled(context, view, mediumPulses, strength)

    /** Stepping while dragging: sliders, pickers, segmented rows. */
    fun selection(context: Context, view: View? = null, strength: Int = this.strength) =
        playScaled(context, view, selectionPulses, strength)

    /** Slider detent whose firmness follows [force] in `[0, 1]`. */
    fun detent(context: Context, force: Float, view: View? = null, strength: Int = this.strength) {
        val f = force.coerceIn(0f, 1f)
        val pulses = listOf(
            Pulse(
                gapMs = 0,
                durationMs = (6f + 6f * f).roundToInt(),
                amplitude = (25f + 95f * f).roundToInt(),
                primitive = Primitive.Click,
                scalePercent = (12f + 48f * f).roundToInt(),
            ),
        )
        playScaled(context, view, pulses, strength)
    }

    /** Crisp click when locking into a detent or zero point. */
    fun snap(context: Context, view: View? = null, strength: Int = this.strength) =
        playScaled(context, view, snapPulses, strength)

    /** Gentle bump for reveals and drag handles. */
    fun soft(context: Context, view: View? = null, strength: Int = this.strength) =
        playScaled(context, view, softPulses, strength)

    /** Task finished well: saved, imported, restored. */
    fun success(context: Context, view: View? = null, strength: Int = this.strength) =
        playScaled(context, view, successPulses, strength)

    /** Attention nudge without failure: two even unhurried taps. */
    fun warning(context: Context, view: View? = null, strength: Int = this.strength) =
        playScaled(context, view, warningPulses, strength)

    /** Failure: quick double knock dropping into a dull tap. */
    fun error(context: Context, view: View? = null, strength: Int = this.strength) =
        playScaled(context, view, errorPulses, strength)

    /** Liking a song: "lub-dub" heartbeat. */
    fun heartbeat(context: Context, view: View? = null, strength: Int = this.strength) =
        playScaled(context, view, heartbeatPulses, strength)

    /** Pulling the open Fluid Player past the top: five decaying taps. */
    fun giggle(context: Context, view: View? = null, strength: Int = this.strength) =
        playScaled(context, view, gigglePulses, strength)

    /** Legacy helper preserved for backwards compatibility. */
    fun lightTap(context: Context, view: View? = null, strength: Int = this.strength) {
        light(context, view, strength)
    }

    // View-only overloads for Compose callers passing LocalView.current
    fun light(view: View) = light(view.context, view)
    fun tick(view: View) = tick(view.context, view)
    fun medium(view: View) = medium(view.context, view)
    fun selection(view: View) = selection(view.context, view)
    fun detent(view: View, force: Float) = detent(view.context, force, view)
    fun snap(view: View) = snap(view.context, view)
    fun soft(view: View) = soft(view.context, view)
    fun success(view: View) = success(view.context, view)
    fun warning(view: View) = warning(view.context, view)
    fun error(view: View) = error(view.context, view)
    fun heartbeat(view: View) = heartbeat(view.context, view)
    fun giggle(view: View) = giggle(view.context, view)
    fun lightTap(view: View) = lightTap(view.context, view)

    fun playScaled(
        context: Context,
        view: View? = null,
        pulses: List<Pulse>,
        strength: Int = this.strength,
    ) {
        if (!enabled || pulses.isEmpty()) return
        val k = HapticStrength.fromLevel(strength).multiplier
        play(context, view, pulses.map { it.scaled(k) })
    }

    fun play(context: Context, view: View?, pulses: List<Pulse>) {
        if (!enabled || pulses.isEmpty()) return
        runCatching {
            val vibrator = vibrator(context)
            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                )
            ) {
                val hasLowTick = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
                val composition = VibrationEffect.startComposition()
                for (p in pulses) {
                    val primitive = when {
                        p.primitive == Primitive.LowTick && hasLowTick ->
                            VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                        p.primitive == Primitive.Tick || p.primitive == Primitive.LowTick ->
                            VibrationEffect.Composition.PRIMITIVE_TICK
                        else -> VibrationEffect.Composition.PRIMITIVE_CLICK
                    }
                    composition.addPrimitive(primitive, (p.scalePercent / 100f).coerceIn(0f, 1f), p.gapMs)
                }
                vibrate(vibrator, composition.compose())
                return
            }

            if (vibrator.hasAmplitudeControl()) {
                val timings = ArrayList<Long>()
                val amplitudes = ArrayList<Int>()
                for (p in pulses) {
                    if (p.gapMs > 0) {
                        timings.add(p.gapMs.toLong())
                        amplitudes.add(0)
                    }
                    timings.add(p.durationMs.toLong())
                    amplitudes.add(p.amplitude.coerceIn(1, 255))
                }
                vibrate(
                    vibrator,
                    VibrationEffect.createWaveform(timings.toLongArray(), amplitudes.toIntArray(), -1),
                )
                return
            }

            view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private fun vibrator(context: Context): Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    private fun vibrate(vibrator: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(
                effect,
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH),
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(
                effect,
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .build(),
            )
        }
    }
}

typealias AppHaptics = TouchHaptics

/**
 * Cancels any currently displayed snackbar and fires [haptic] on the same frame as showing
 * the new snackbar so haptic and visual feedback never desynchronize behind a queue.
 */
suspend fun SnackbarHostState.showHapticSnackbar(
    context: Context,
    message: String,
    haptic: (Context, View?, Int) -> Unit = TouchHaptics::light,
    view: View? = null,
    strength: Int = TouchHaptics.strength,
    actionLabel: String? = null,
    withDismissAction: Boolean = false,
    duration: SnackbarDuration = SnackbarDuration.Short,
): SnackbarResult {
    currentSnackbarData?.dismiss()
    haptic(context, view, strength)
    return showSnackbar(
        message = message,
        actionLabel = actionLabel,
        withDismissAction = withDismissAction,
        duration = duration,
    )
}

@Stable
class HapticSnackbarController(
    val hostState: SnackbarHostState,
    private val scope: CoroutineScope,
    private val context: Context,
    private val view: View?,
) {
    private var activeJob: Job? = null

    fun show(
        message: String,
        haptic: (Context, View?, Int) -> Unit = TouchHaptics::light,
        strength: Int = TouchHaptics.strength,
        actionLabel: String? = null,
        withDismissAction: Boolean = false,
        duration: SnackbarDuration = SnackbarDuration.Short,
        onResult: ((SnackbarResult) -> Unit)? = null,
    ) {
        activeJob?.cancel()
        hostState.currentSnackbarData?.dismiss()
        haptic(context, view, strength)
        activeJob = scope.launch {
            val result = hostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                withDismissAction = withDismissAction,
                duration = duration,
            )
            onResult?.invoke(result)
        }
    }
}

@Composable
fun rememberHapticSnackbarController(
    hostState: SnackbarHostState = remember { SnackbarHostState() },
): HapticSnackbarController {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val view = LocalView.current
    return remember(hostState, scope, context, view) {
        HapticSnackbarController(
            hostState = hostState,
            scope = scope,
            context = context,
            view = view,
        )
    }
}

/**
 * Drop-in [SnackbarHost] wrapper for synchronized haptic snackbars.
 */
@Composable
fun HapticSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    snackbar: @Composable (SnackbarData) -> Unit = { Snackbar(it) },
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier,
        snackbar = snackbar,
    )
}
