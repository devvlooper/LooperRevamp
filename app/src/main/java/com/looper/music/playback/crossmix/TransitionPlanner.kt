package com.looper.music.playback.crossmix

import com.looper.music.data.db.SongEntity
import com.looper.music.playback.LyricLine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin

enum class TransitionStyle {
    EQUAL_POWER,
    BASS_SWAP,
    FILTER_RIDE,
    GAPLESS,
    CUT,
}

data class TransitionPlan(
    val outgoingSong: SongEntity,
    val incomingSong: SongEntity,
    val style: TransitionStyle,
    val outgoingTriggerOffsetMs: Long,
    val incomingStartOffsetMs: Long,
    val overlapDurationMs: Long,
    val speedAdjustment: Float = 1.0f,
    val swapProgress: Float = 0.5f,
    val filterCutoffHz: Double? = null,
    val incomingBpm: Double? = null,
) {
    val hasOverlap: Boolean
        get() = overlapDurationMs > 0L &&
            style != TransitionStyle.GAPLESS &&
            style != TransitionStyle.CUT

    companion object {
        /**
         * Equal-power outgoing gain: `cos(t * pi / 2)` (`1/sqrt(2)` at `t = 0.5`).
         */
        fun calculateOutgoingGain(t: Double): Float =
            cos(t.coerceIn(0.0, 1.0) * PI / 2.0).toFloat()

        /**
         * Equal-power incoming gain: `sin(t * pi / 2)` (`1/sqrt(2)` at `t = 0.5`).
         */
        fun calculateIncomingGain(t: Double): Float =
            sin(t.coerceIn(0.0, 1.0) * PI / 2.0).toFloat()
    }
}

/**
 * Deterministic transition planner for Crossmix hand-overs
 * (100% parity with `transition_planner.dart`).
 */
object TransitionPlanner {
    private const val MIN_TRACK_DURATION_MS = 45_000L
    private const val MAX_LEAD_IN_SKIP_MS = 3_000
    private const val MAX_UNPLAYED_OUTRO_MS = 12_000
    private const val MIN_OUTRO_TRACK_MS = 30_000
    private const val SKIP_FADE_MS = 1_500L

    fun shouldSkipCrossfade(
        settings: CrossmixSettings,
        currentSong: SongEntity?,
        nextSong: SongEntity?,
        isRepeatOne: Boolean = false,
        isSleepTimerAtEnd: Boolean = false,
        isManualUserSkip: Boolean = false,
    ): Boolean {
        if (!settings.crossfadeEnabled) return true
        if (currentSong == null || nextSong == null) return true
        if (isRepeatOne) return true
        if (isSleepTimerAtEnd) return true

        val curDurMs = currentSong.durationMs ?: 0L
        val nextDurMs = nextSong.durationMs ?: 0L
        if (curDurMs < MIN_TRACK_DURATION_MS || nextDurMs < MIN_TRACK_DURATION_MS) return true

        if (isConsecutiveAlbumTrack(currentSong, nextSong)) return true

        return false
    }

    fun isConsecutiveAlbumTrack(a: SongEntity, b: SongEntity): Boolean {
        val albumA = a.album?.trim()?.lowercase().orEmpty()
        val albumB = b.album?.trim()?.lowercase().orEmpty()
        if (albumA.isEmpty() || albumA != albumB) return false
        val trackA = a.trackNumber
        val trackB = b.trackNumber
        return trackA != null && trackB != null && trackA > 0 && trackB > 0 && trackB == trackA + 1
    }

    fun planTransition(
        outgoingSong: SongEntity,
        incomingSong: SongEntity,
        settings: CrossmixSettings,
        outgoingAnalysis: CrossmixAnalysis? = null,
        incomingAnalysis: CrossmixAnalysis? = null,
        outgoingLyrics: List<LyricLine> = emptyList(),
        isManualUserSkip: Boolean = false,
    ): TransitionPlan {
        val outDurMs = (outgoingSong.durationMs ?: 0L).coerceAtLeast(0L)
        val inDurMs = (incomingSong.durationMs ?: 0L).coerceAtLeast(0L)

        // Manual user skip: short outgoing fade of at most 1.5s
        if (isManualUserSkip) {
            val trigger = (outDurMs - SKIP_FADE_MS).coerceAtLeast(0L)
            return TransitionPlan(
                outgoingSong = outgoingSong,
                incomingSong = incomingSong,
                style = TransitionStyle.EQUAL_POWER,
                outgoingTriggerOffsetMs = trigger,
                incomingStartOffsetMs = 0L,
                overlapDurationMs = SKIP_FADE_MS,
                swapProgress = 0.5f,
            )
        }

        // Consecutive album tracks stay gapless
        if (isConsecutiveAlbumTrack(outgoingSong, incomingSong)) {
            return TransitionPlan(
                outgoingSong = outgoingSong,
                incomingSong = incomingSong,
                style = TransitionStyle.GAPLESS,
                outgoingTriggerOffsetMs = outDurMs,
                incomingStartOffsetMs = 0L,
                overlapDurationMs = 0L,
            )
        }

        // Direct cut if crossfade disabled or either song < 45s
        if (!settings.crossfadeEnabled || outDurMs < MIN_TRACK_DURATION_MS || inDurMs < MIN_TRACK_DURATION_MS) {
            return TransitionPlan(
                outgoingSong = outgoingSong,
                incomingSong = incomingSong,
                style = TransitionStyle.CUT,
                outgoingTriggerOffsetMs = outDurMs,
                incomingStartOffsetMs = 0L,
                overlapDurationMs = 0L,
            )
        }

        val targetOverlapMs = settings.durationMs.coerceIn(1_000L, 12_000L)

        // Stage 2: Smart cue points
        var leadInOffsetMs = 0L
        var realMusicEndMs = outDurMs

        if (settings.smartTransitions) {
            if (incomingAnalysis != null && incomingAnalysis.leadInMs > 50) {
                leadInOffsetMs = min(MAX_LEAD_IN_SKIP_MS, incomingAnalysis.leadInMs).toLong()
            }
            if (outgoingAnalysis != null && outgoingAnalysis.leadOutMs > 0) {
                val candidateEnd = outgoingAnalysis.leadOutMs.toLong()
                if (outDurMs - candidateEnd <= MAX_UNPLAYED_OUTRO_MS && candidateEnd > MIN_OUTRO_TRACK_MS) {
                    realMusicEndMs = candidateEnd
                }
            }
        }

        var triggerOffsetMs = (realMusicEndMs - targetOverlapMs).coerceAtLeast(0L)

        // Stage 2: Lyrics line boundary protection (±300 ms)
        if (settings.smartTransitions && outgoingLyrics.isNotEmpty()) {
            triggerOffsetMs = CueAnalyzer.adjustTriggerForLyrics(
                desiredTriggerMs = triggerOffsetMs,
                lyrics = outgoingLyrics,
                songDurationMs = outDurMs,
            )
        }

        val plannedOverlapMs = realMusicEndMs - triggerOffsetMs
        if (plannedOverlapMs > 12_000L || plannedOverlapMs < 1_000L) {
            triggerOffsetMs = (realMusicEndMs - targetOverlapMs).coerceAtLeast(0L)
        }

        // Stage 3: Beat-matched mix
        var style = TransitionStyle.EQUAL_POWER
        var speedAdjustment = 1.0f
        var filterCutoffHz: Double? = null

        val outBpm = outgoingAnalysis?.bpm
        val inBpm = incomingAnalysis?.bpm
        val outConf = outgoingAnalysis?.tempoConfidence ?: 0.0
        val inConf = incomingAnalysis?.tempoConfidence ?: 0.0

        if (settings.beatMixing &&
            outBpm != null &&
            inBpm != null &&
            outBpm > 0.0 &&
            inBpm > 0.0 &&
            outConf >= BeatTracker.MIN_CONFIDENCE &&
            inConf >= BeatTracker.MIN_CONFIDENCE
        ) {
            var ratio = inBpm / outBpm
            if (ratio > 1.8 && ratio < 2.2) ratio /= 2.0
            if (ratio > 0.45 && ratio < 0.55) ratio *= 2.0

            if (ratio in 0.90..1.10) {
                if (ratio < 0.997) {
                    speedAdjustment = (1.0 / ratio).toFloat().coerceIn(1.0f, 1.10f)
                }
                style = TransitionStyle.BASS_SWAP
                filterCutoffHz = 200.0
            } else {
                style = TransitionStyle.FILTER_RIDE
                filterCutoffHz = 350.0
            }
        }

        val effectiveOverlapMs = if (realMusicEndMs > triggerOffsetMs) {
            realMusicEndMs - triggerOffsetMs
        } else {
            targetOverlapMs
        }

        return TransitionPlan(
            outgoingSong = outgoingSong,
            incomingSong = incomingSong,
            style = style,
            outgoingTriggerOffsetMs = triggerOffsetMs,
            incomingStartOffsetMs = leadInOffsetMs,
            overlapDurationMs = effectiveOverlapMs,
            speedAdjustment = speedAdjustment,
            swapProgress = 0.5f,
            filterCutoffHz = filterCutoffHz,
            incomingBpm = incomingAnalysis?.bpm,
        )
    }
}
