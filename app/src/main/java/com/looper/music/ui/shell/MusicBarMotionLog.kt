package com.looper.music.ui.shell

import androidx.compose.ui.geometry.Offset
import com.looper.music.LoggerHelper
import java.time.Instant
import kotlin.math.roundToInt

/**
 * In-memory ring buffer capturing the last [maxActions] music bar expand/collapse/drag
 * interactions (finger deltas, velocities, accelerations, gesture/collapse counters, and
 * inter-action/feedback/completion timings) for inclusion in exported diagnostic logs.
 */
object MusicBarMotionLog {
    const val maxActions: Int = 100
    private const val maxSamplesPerAction: Int = 80
    private const val minSampleIntervalUs: Long = 12_000L // ~83 Hz cap per action

    private val actionsList = ArrayList<RecordedAction>()
    private var seq: Int = 0
    private var active: ActiveMotion? = null
    private var lastActionEndUs: Long? = null
    private var lastPointerDownUs: Long? = null
    private var lastPointerCaught: Boolean = false

    @Volatile var totalGestures: Int = 0
        private set
    @Volatile var collapsedCount: Int = 0
        private set
    @Volatile var notCollapsedCount: Int = 0
        private set
    @Volatile var expandedCount: Int = 0
        private set
    @Volatile var dismissedCount: Int = 0
        private set
    @Volatile var horizontalCount: Int = 0
        private set
    @Volatile var cancelledCount: Int = 0
        private set
    @Volatile var noopCount: Int = 0
        private set

    val isNotEmpty: Boolean
        @Synchronized get() = actionsList.isNotEmpty()

    val actions: List<String>
        @Synchronized get() = actionsList.map { it.render() }

    private fun nowUs(): Long = System.nanoTime() / 1_000L

    @Synchronized
    fun notePointerDown(caughtAnimation: Boolean = false) {
        lastPointerDownUs = nowUs()
        lastPointerCaught = caughtAnimation
    }

    @Synchronized
    fun startAction(
        kind: String,
        startProgress: Float,
        globalPosition: Offset? = null,
    ) {
        val tUs = nowUs()
        val gapMs = lastActionEndUs?.let { ((tUs - it) / 1000.0).roundToInt() }
        val downUs = lastPointerDownUs
        val arenaDelayMs = if (downUs != null && (tUs - downUs) < 2_000_000L) {
            ((tUs - downUs) / 1000.0).roundToInt()
        } else {
            null
        }
        val caught = arenaDelayMs != null && lastPointerCaught
        lastPointerDownUs = null
        lastPointerCaught = false

        totalGestures++
        active = ActiveMotion(
            seq = ++seq,
            startedAtIso = Instant.now().toString(),
            kind = kind,
            startProgress = startProgress,
            startUs = tUs,
            lastSampleUs = tUs,
            lastRecordedSampleUs = tUs,
            gapSincePrevMs = gapMs,
            arenaDelayMs = arenaDelayMs,
            caughtInFlight = caught,
            startPos = globalPosition,
        )
    }

    @Synchronized
    fun noteVisualFeedback() {
        val current = active ?: return
        if (current.firstVisualFeedbackMs != null) return
        val tUs = nowUs()
        current.firstVisualFeedbackMs = ((tUs - current.startUs) / 1000.0).roundToInt()
    }

    @Synchronized
    fun noteHapticFeedback(type: String) {
        val current = active ?: return
        val tUs = nowUs()
        val ms = ((tUs - current.startUs) / 1000.0).roundToInt()
        current.hapticEvents.add("$type@${ms}ms")
    }

    @Synchronized
    fun recordSample(
        dx: Float,
        dy: Float,
        progress: Float,
        axis: String? = null,
        globalPosition: Offset? = null,
    ) {
        val current = active ?: return
        val tUs = nowUs()
        val dtUs = tUs - current.lastSampleUs
        current.totalDx += dx
        current.totalDy += dy
        current.sampleCount++
        if (!axis.isNullOrEmpty() && axis != "none") {
            current.axis = axis
        }

        var vx: Float? = null
        var vy: Float? = null
        var ax: Float? = null
        var ay: Float? = null

        if (dtUs >= 500L) {
            val dt = dtUs / 1_000_000f
            vx = dx / dt
            vy = dy / dt
            current.recordVelocity(vx, vy)
            if (current.hasPrevVel) {
                ax = (vx - current.prevVx) / dt
                ay = (vy - current.prevVy) / dt
                current.recordAcceleration(ax, ay)
            }
            current.prevVx = vx
            current.prevVy = vy
            current.hasPrevVel = true
            current.lastSampleUs = tUs
        }

        val sinceLastRecorded = tUs - current.lastRecordedSampleUs
        if (current.samples.size < maxSamplesPerAction &&
            (current.samples.isEmpty() || sinceLastRecorded >= minSampleIntervalUs)
        ) {
            current.lastRecordedSampleUs = tUs
            val tMs = ((tUs - current.startUs) / 1000.0).roundToInt()
            val posStr = globalPosition?.let { " pos=(%.1f,%.1f)".format(it.x, it.y) }.orEmpty()
            val vStr = if (vx != null && vy != null) " v=(${vx.roundToInt()},${vy.roundToInt()})px/s" else ""
            val aStr = if (ax != null && ay != null) " a=(${ax.roundToInt()},${ay.roundToInt()})px/s2" else ""
            val axisPart = if (axis != null) " [$axis]" else ""
            current.samples.add(
                "  +${tMs}ms d=(%.1f,%.1f)$axisPart r=%.3f$vStr$aStr$posStr".format(dx, dy, progress),
            )
        }
    }

    @Synchronized
    fun endAction(
        outcome: String,
        endProgress: Float,
        endVx: Float? = null,
        endVy: Float? = null,
        progressVelocity: Float? = null,
        settleTarget: Float? = null,
        note: String? = null,
    ): Int? {
        val current = active ?: return null
        active = null

        val tUs = nowUs()
        val durMs = ((tUs - current.startUs) / 1000.0).roundToInt()
        lastActionEndUs = tUs
        countOutcome(outcome)

        val targetPart = settleTarget?.let { ", target=%.1f".format(it) }.orEmpty()
        val caughtPart = if (current.caughtInFlight) ", caught=true" else ""
        val summary = "#${current.seq} [${current.startedAtIso}] ${current.kind}(${current.axis}) -> $outcome " +
            "(gestureDur=${durMs}ms, r=${"%.3f".format(current.startProgress)}->${"%.3f".format(endProgress)}" +
            "$targetPart, samples=${current.sampleCount}$caughtPart)"

        val timingParts = buildList {
            current.gapSincePrevMs?.let { add("gap=${it}ms") }
            current.arenaDelayMs?.let { add("arena=${it}ms") }
            current.firstVisualFeedbackMs?.let { add("visualFb=${it}ms") }
            if (current.hapticEvents.isNotEmpty()) add("haptics=[${current.hapticEvents.joinToString(",")}]")
        }

        val endVPart = if (endVx != null && endVy != null) ", endV=(${endVx.roundToInt()},${endVy.roundToInt()})px/s" else ""
        val progVPart = progressVelocity?.let { ", progV=%.2f/s".format(it) }.orEmpty()
        val peakVyPart = if (current.hasVel) ", peakVy=[${current.minVy.roundToInt()}..${current.maxVy.roundToInt()}]px/s" else ""
        val peakAyPart = if (current.hasAcc) ", peakAy=[${current.minAy.roundToInt()}..${current.maxAy.roundToInt()}]px/s2" else ""
        val timingPart = if (timingParts.isNotEmpty()) ", ${timingParts.joinToString(", ")}" else ""
        val notePart = note?.let { ", note=$it" }.orEmpty()

        val metrics = "  travel=(%.1f,%.1f)px$endVPart$progVPart$peakVyPart$peakAyPart$timingPart$notePart"
            .format(current.totalDx, current.totalDy)

        val recorded = RecordedAction(
            seq = current.seq,
            startUs = current.startUs,
            releaseUs = tUs,
            gapMs = current.gapSincePrevMs,
            arenaDelayMs = current.arenaDelayMs,
            visualFeedbackMs = current.firstVisualFeedbackMs,
            header = summary,
            metrics = metrics,
            samples = current.samples,
        )
        push(recorded)
        LoggerHelper.record("[musicbar_motion] $summary | $metrics")
        return current.seq
    }

    @Synchronized
    fun logInstantAction(
        kind: String,
        outcome: String,
        startProgress: Float,
        settleTarget: Float? = null,
        velocity: Float? = null,
        note: String? = null,
    ): Int {
        val tUs = nowUs()
        val gapMs = lastActionEndUs?.let { ((tUs - it) / 1000.0).roundToInt() }
        lastActionEndUs = tUs

        totalGestures++
        countOutcome(outcome)

        val id = ++seq
        val ts = Instant.now().toString()
        val targetPart = settleTarget?.let { ", target=%.1f".format(it) }.orEmpty()
        val vPart = velocity?.let { ", v=%.1f".format(it) }.orEmpty()
        val gapPart = gapMs?.let { ", gap=${it}ms" }.orEmpty()
        val notePart = note?.let { ", note=$it" }.orEmpty()
        val summary = "#$id [$ts] $kind -> $outcome (r=${"%.3f".format(startProgress)}$targetPart$vPart$gapPart$notePart)"

        push(
            RecordedAction(
                seq = id,
                startUs = tUs,
                releaseUs = tUs,
                gapMs = gapMs,
                header = summary,
            ),
        )
        LoggerHelper.record("[musicbar_motion] $summary")
        return id
    }

    @Synchronized
    fun markActionCompleted(
        seqId: Int?,
        finalProgress: Float,
        interrupted: Boolean,
    ) {
        if (seqId == null) return
        val tUs = nowUs()
        for (i in actionsList.indices.reversed()) {
            val a = actionsList[i]
            if (a.seq == seqId) {
                a.settleMs = ((tUs - a.releaseUs) / 1000.0).roundToInt()
                a.totalMs = ((tUs - a.startUs) / 1000.0).roundToInt()
                a.finalProgress = finalProgress
                a.completionState = if (interrupted) "interrupted" else "completed"
                lastActionEndUs = tUs
                break
            }
        }
    }

    @Synchronized
    fun formatForExport(): String {
        if (actionsList.isEmpty() && totalGestures == 0) return ""
        val sb = StringBuilder()
        sb.appendLine("===== MusicBar Motion Capture (last ${actionsList.size}/$maxActions actions, temp) =====")
        sb.appendLine(
            "Stats: totalGestures=$totalGestures, collapsed=$collapsedCount, " +
                "notCollapsed=$notCollapsedCount (expanded=$expandedCount, dismissed=$dismissedCount, " +
                "horizontal=$horizontalCount, cancelled=$cancelledCount, noop/stay=$noopCount)",
        )
        val gapAvg = avg(actionsList.map { it.gapMs })
        val arenaAvg = avg(actionsList.map { it.arenaDelayMs })
        val visualAvg = avg(actionsList.map { it.visualFeedbackMs })
        val settleAvg = avg(actionsList.map { it.settleMs })
        val totalAvg = avg(actionsList.map { it.totalMs })
        sb.appendLine(
            "Timing avgs: gapBetween=${gapAvg ?: "?"}ms, arenaDelay=${arenaAvg ?: "?"}ms, " +
                "visualFeedback=${visualAvg ?: "?"}ms, settleComplete=${settleAvg ?: "?"}ms, totalAction=${totalAvg ?: "?"}ms",
        )
        for (action in actionsList) {
            sb.appendLine(action.render())
        }
        sb.appendLine("======================================================================")
        return sb.toString()
    }

    @Synchronized
    fun clear() {
        actionsList.clear()
        seq = 0
        active = null
        lastActionEndUs = null
        lastPointerDownUs = null
        lastPointerCaught = false
        totalGestures = 0
        collapsedCount = 0
        notCollapsedCount = 0
        expandedCount = 0
        dismissedCount = 0
        horizontalCount = 0
        cancelledCount = 0
        noopCount = 0
    }

    private fun countOutcome(outcome: String) {
        if (outcome == "collapse") {
            collapsedCount++
            return
        }
        notCollapsedCount++
        when {
            outcome == "expand" -> expandedCount++
            outcome == "dismiss" -> dismissedCount++
            outcome.startsWith("cancel") -> cancelledCount++
            outcome.contains("swipe") || outcome == "next" || outcome == "prev" -> horizontalCount++
            else -> noopCount++
        }
    }

    private fun push(entry: RecordedAction) {
        if (actionsList.size >= maxActions) actionsList.removeAt(0)
        actionsList.add(entry)
    }

    private fun avg(values: List<Int?>): Int? {
        var sum = 0
        var count = 0
        for (v in values) {
            if (v != null) {
                sum += v
                count++
            }
        }
        return if (count == 0) null else (sum.toFloat() / count).roundToInt()
    }

    private data class RecordedAction(
        val seq: Int,
        val startUs: Long,
        val releaseUs: Long,
        val gapMs: Int? = null,
        val arenaDelayMs: Int? = null,
        val visualFeedbackMs: Int? = null,
        val header: String,
        val metrics: String? = null,
        val samples: List<String> = emptyList(),
        var settleMs: Int? = null,
        var totalMs: Int? = null,
        var finalProgress: Float? = null,
        var completionState: String? = null,
    ) {
        fun render(): String = buildString {
            append(header)
            if (completionState != null) {
                append(
                    " [settle=${settleMs ?: "?"}ms, total=${totalMs ?: "?"}ms, " +
                        "end=${finalProgress?.let { "%.3f".format(it) } ?: "?"}, $completionState]",
                )
            }
            if (!metrics.isNullOrEmpty()) {
                appendLine()
                append(metrics)
            }
            for (s in samples) {
                appendLine()
                append(s)
            }
        }
    }

    private class ActiveMotion(
        val seq: Int,
        val startedAtIso: String,
        val kind: String,
        val startProgress: Float,
        val startUs: Long,
        var lastSampleUs: Long,
        var lastRecordedSampleUs: Long,
        val gapSincePrevMs: Int?,
        val arenaDelayMs: Int?,
        val caughtInFlight: Boolean,
        val startPos: Offset?,
    ) {
        var axis: String = "none"
        var totalDx: Float = 0f
        var totalDy: Float = 0f
        var sampleCount: Int = 0
        var firstVisualFeedbackMs: Int? = null
        val hapticEvents = ArrayList<String>()
        val samples = ArrayList<String>()

        var hasPrevVel: Boolean = false
        var prevVx: Float = 0f
        var prevVy: Float = 0f

        var hasVel: Boolean = false
        var minVy: Float = 0f
        var maxVy: Float = 0f

        var hasAcc: Boolean = false
        var minAy: Float = 0f
        var maxAy: Float = 0f

        fun recordVelocity(vx: Float, vy: Float) {
            if (!hasVel) {
                hasVel = true
                minVy = vy
                maxVy = vy
            } else {
                if (vy < minVy) minVy = vy
                if (vy > maxVy) maxVy = vy
            }
        }

        fun recordAcceleration(ax: Float, ay: Float) {
            if (!hasAcc) {
                hasAcc = true
                minAy = ay
                maxAy = ay
            } else {
                if (ay < minAy) minAy = ay
                if (ay > maxAy) maxAy = ay
            }
        }
    }
}
