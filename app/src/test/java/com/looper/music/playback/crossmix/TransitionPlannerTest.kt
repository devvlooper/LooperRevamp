package com.looper.music.playback.crossmix

import com.looper.music.data.db.SongEntity
import com.looper.music.playback.LyricLine
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class TransitionPlannerTest {

    private fun song(
        id: Long,
        durationMs: Long = 180_000L,
        album: String? = "Album $id",
        trackNumber: Int? = 1,
    ) = SongEntity(
        id = id,
        path = "/music/song_$id.flac",
        title = "Song $id",
        artist = "Artist $id",
        album = album,
        durationMs = durationMs,
        trackNumber = trackNumber,
        dateAdded = 1_000L + id,
    )

    private fun pcmWithSilenceAndTone(
        sampleRate: Int = 8_000,
        leadInSec: Int = 2,
        toneSec: Int = 4,
        leadOutSilenceSec: Int = 2,
        fadeOut: Boolean = false,
    ): ShortArray {
        val totalSec = leadInSec + toneSec + leadOutSilenceSec
        val totalSamples = totalSec * sampleRate
        val samples = ShortArray(totalSamples)
        val toneStart = leadInSec * sampleRate
        val toneEnd = (leadInSec + toneSec) * sampleRate
        for (i in toneStart until toneEnd) {
            val env = if (fadeOut) {
                val progress = (i - toneStart).toDouble() / (toneEnd - toneStart)
                (1.0 - progress).coerceAtLeast(0.0)
            } else {
                1.0
            }
            val wave = sin(2.0 * PI * 440.0 * i / sampleRate)
            samples[i] = (wave * 20_000.0 * env).toInt().toShort()
        }
        return samples
    }

    private fun pcmBeatTrain(
        bpm: Double = 120.0,
        durationSec: Int = 8,
        sampleRate: Int = 8_000,
    ): ShortArray {
        val totalSamples = durationSec * sampleRate
        val samples = ShortArray(totalSamples)
        val beatIntervalSamples = (sampleRate * 60.0 / bpm).toInt()
        val burstSamples = (sampleRate * 0.03).toInt() // 30 ms click burst per beat
        var pos = 0
        while (pos < totalSamples) {
            val end = minOf(totalSamples, pos + burstSamples)
            for (i in pos until end) {
                val wave = sin(2.0 * PI * 100.0 * (i - pos) / sampleRate)
                samples[i] = (wave * 28_000.0).toInt().toShort()
            }
            pos += beatIntervalSamples
        }
        return samples
    }

    @Test
    fun `CueAnalyzer detects leadInMs leadOutMs and energyProfile from fixture PCM`() {
        val pcm = pcmWithSilenceAndTone(
            sampleRate = 8_000,
            leadInSec = 2,
            toneSec = 4,
            leadOutSilenceSec = 2,
            fadeOut = false,
        )
        val analysis = CueAnalyzer.analyzePcm16(
            samples = pcm,
            sampleRate = 8_000,
            channels = 1,
            songId = 42L,
        )

        assertEquals(42L, analysis.songId)
        assertTrue("Expected leadInMs ~2000, got ${analysis.leadInMs}", analysis.leadInMs in 1_990..2_010)
        assertTrue("Expected leadOutMs ~6000, got ${analysis.leadOutMs}", analysis.leadOutMs in 5_990..6_010)
        assertEquals(8, analysis.energyProfile.size)
        assertEquals(0.0, analysis.energyProfile[0], 1e-6)
        assertTrue(analysis.energyProfile[3] > 0.3)
        assertEquals(0.0, analysis.energyProfile[7], 1e-6)
        assertTrue(analysis.hasFadeOut) // last second RMS < 0.05
    }

    @Test
    fun `CueAnalyzer detects fade-out trend when ending decays`() {
        val pcm = pcmWithSilenceAndTone(
            sampleRate = 8_000,
            leadInSec = 0,
            toneSec = 6,
            leadOutSilenceSec = 0,
            fadeOut = true,
        )
        val analysis = CueAnalyzer.analyzePcm16(
            samples = pcm,
            sampleRate = 8_000,
            channels = 1,
            songId = 43L,
        )
        assertTrue(analysis.hasFadeOut)
        assertTrue(analysis.energyProfile.last() < analysis.energyProfile.first())
    }

    @Test
    fun `CueAnalyzer adjustTriggerForLyrics shifts trigger outside 300ms lyric buffer`() {
        val lyrics = listOf(
            LyricLine(startMs = 170_000L, endMs = 173_000L, text = "Singing line"),
        )
        val adjusted = CueAnalyzer.adjustTriggerForLyrics(
            desiredTriggerMs = 171_500L,
            lyrics = lyrics,
            songDurationMs = 180_000L,
        )
        assertEquals(173_300L, adjusted)

        val untouched = CueAnalyzer.adjustTriggerForLyrics(
            desiredTriggerMs = 160_000L,
            lyrics = lyrics,
            songDurationMs = 180_000L,
        )
        assertEquals(160_000L, untouched)
    }

    @Test
    fun `BeatTracker detects 120 BPM from periodic impulse fixture PCM`() {
        val pcm = pcmBeatTrain(bpm = 120.0, durationSec = 8, sampleRate = 8_000)
        val result = BeatTracker.analyzePcm(pcm, sampleRate = 8_000, channels = 1)

        assertTrue("Expected BPM near 120, got ${result.bpm}", result.bpm in 115.0..125.0)
        assertTrue("Expected confidence >= 0.35, got ${result.confidence}", result.confidence >= BeatTracker.MIN_CONFIDENCE)
        assertTrue(result.beatTimestampsMs.isNotEmpty())
    }

    @Test
    fun `BeatTracker returns default fallback for empty or short PCM`() {
        val empty = BeatTracker.analyzePcm(ShortArray(0), sampleRate = 44_100, channels = 2)
        assertEquals(120.0, empty.bpm, 1e-6)
        assertEquals(0.0, empty.confidence, 1e-6)
        assertTrue(empty.beatTimestampsMs.isEmpty())
    }

    @Test
    fun `TransitionPlanner shouldSkipCrossfade enforces all skip rules`() {
        val s1 = song(1L, durationMs = 180_000L, album = "Album A", trackNumber = 1)
        val s2 = song(2L, durationMs = 180_000L, album = "Album B", trackNumber = 1)
        val enabled = CrossmixSettings(crossfadeEnabled = true)

        assertFalse(TransitionPlanner.shouldSkipCrossfade(enabled, s1, s2))
        assertTrue(TransitionPlanner.shouldSkipCrossfade(CrossmixSettings(crossfadeEnabled = false), s1, s2))
        assertTrue(TransitionPlanner.shouldSkipCrossfade(enabled, null, s2))
        assertTrue(TransitionPlanner.shouldSkipCrossfade(enabled, s1, null))
        assertTrue(TransitionPlanner.shouldSkipCrossfade(enabled, s1, s2, isRepeatOne = true))
        assertTrue(TransitionPlanner.shouldSkipCrossfade(enabled, s1, s2, isSleepTimerAtEnd = true))

        // Track under 45s
        val shortSong = song(3L, durationMs = 44_999L, album = "Album C")
        assertTrue(TransitionPlanner.shouldSkipCrossfade(enabled, shortSong, s2))
        assertTrue(TransitionPlanner.shouldSkipCrossfade(enabled, s1, shortSong))

        // Consecutive album tracks
        val albumNext = song(4L, durationMs = 180_000L, album = "  album a ", trackNumber = 2)
        assertTrue(TransitionPlanner.shouldSkipCrossfade(enabled, s1, albumNext))
    }

    @Test
    fun `TransitionPlanner plans cue points from fixture PCM analysis`() {
        val outSong = song(10L, durationMs = 120_000L, album = "Alpha", trackNumber = 1)
        val inSong = song(11L, durationMs = 120_000L, album = "Beta", trackNumber = 1)

        // Incoming has 4.5s silent lead-in -> planner caps skip at 3000ms
        val inPcm = pcmWithSilenceAndTone(sampleRate = 8_000, leadInSec = 5, toneSec = 3, leadOutSilenceSec = 0)
        val inAnalysis = CueAnalyzer.analyzePcm16(inPcm, sampleRate = 8_000, channels = 1, songId = 11L)

        // Outgoing analysis with leadOutMs at 115_000ms (5s silent outro <= 12s cap)
        val outAnalysis = CrossmixAnalysis(
            songId = 10L,
            leadInMs = 0,
            leadOutMs = 115_000,
            hasFadeOut = true,
        )

        val settings = CrossmixSettings(
            crossfadeEnabled = true,
            durationSeconds = 6.0f,
            smartTransitions = true,
            beatMixing = false,
        )

        val plan = TransitionPlanner.planTransition(
            outgoingSong = outSong,
            incomingSong = inSong,
            settings = settings,
            outgoingAnalysis = outAnalysis,
            incomingAnalysis = inAnalysis,
        )

        assertEquals(TransitionStyle.EQUAL_POWER, plan.style)
        assertEquals(3_000L, plan.incomingStartOffsetMs)
        assertEquals(109_000L, plan.outgoingTriggerOffsetMs)
        assertEquals(6_000L, plan.overlapDurationMs)
        assertTrue(plan.hasOverlap)
    }

    @Test
    fun `TransitionPlanner selects BASS_SWAP or FILTER_RIDE when beatMixing is enabled`() {
        val outSong = song(20L, durationMs = 180_000L, album = "A")
        val inSong = song(21L, durationMs = 180_000L, album = "B")
        val settings = CrossmixSettings(
            crossfadeEnabled = true,
            durationSeconds = 6.0f,
            smartTransitions = true,
            beatMixing = true,
        )

        // Matching tempo (120 -> 114 BPM, ratio = 0.95 -> speed up incoming by 1/0.95)
        val bassSwapPlan = TransitionPlanner.planTransition(
            outgoingSong = outSong,
            incomingSong = inSong,
            settings = settings,
            outgoingAnalysis = CrossmixAnalysis(20L, 0, 180_000, false, bpm = 120.0, tempoConfidence = 0.8),
            incomingAnalysis = CrossmixAnalysis(21L, 0, 180_000, false, bpm = 114.0, tempoConfidence = 0.8),
        )
        assertEquals(TransitionStyle.BASS_SWAP, bassSwapPlan.style)
        assertEquals(200.0, bassSwapPlan.filterCutoffHz!!, 1e-6)
        assertEquals((1.0 / 0.95).toFloat(), bassSwapPlan.speedAdjustment, 1e-4f)

        // Clashing tempo (120 -> 160 BPM, ratio = 1.333 -> FILTER_RIDE)
        val filterRidePlan = TransitionPlanner.planTransition(
            outgoingSong = outSong,
            incomingSong = inSong,
            settings = settings,
            outgoingAnalysis = CrossmixAnalysis(20L, 0, 180_000, false, bpm = 120.0, tempoConfidence = 0.8),
            incomingAnalysis = CrossmixAnalysis(21L, 0, 180_000, false, bpm = 160.0, tempoConfidence = 0.8),
        )
        assertEquals(TransitionStyle.FILTER_RIDE, filterRidePlan.style)
        assertEquals(350.0, filterRidePlan.filterCutoffHz!!, 1e-6)
        assertEquals(1.0f, filterRidePlan.speedAdjustment, 1e-6f)
    }

    @Test
    fun `TransitionPlanner handles manual skip gapless and cut`() {
        val outSong = song(30L, durationMs = 180_000L, album = "Album", trackNumber = 1)
        val sameAlbumNext = song(31L, durationMs = 180_000L, album = "Album", trackNumber = 2)
        val otherSong = song(32L, durationMs = 180_000L, album = "Other", trackNumber = 1)
        val enabled = CrossmixSettings(crossfadeEnabled = true)

        val skipPlan = TransitionPlanner.planTransition(
            outgoingSong = outSong,
            incomingSong = otherSong,
            settings = enabled,
            isManualUserSkip = true,
        )
        assertEquals(TransitionStyle.EQUAL_POWER, skipPlan.style)
        assertEquals(1_500L, skipPlan.overlapDurationMs)
        assertEquals(178_500L, skipPlan.outgoingTriggerOffsetMs)

        val gaplessPlan = TransitionPlanner.planTransition(
            outgoingSong = outSong,
            incomingSong = sameAlbumNext,
            settings = enabled,
        )
        assertEquals(TransitionStyle.GAPLESS, gaplessPlan.style)
        assertEquals(0L, gaplessPlan.overlapDurationMs)
        assertFalse(gaplessPlan.hasOverlap)

        val cutPlan = TransitionPlanner.planTransition(
            outgoingSong = outSong,
            incomingSong = otherSong,
            settings = CrossmixSettings(crossfadeEnabled = false),
        )
        assertEquals(TransitionStyle.CUT, cutPlan.style)
        assertEquals(0L, cutPlan.overlapDurationMs)
        assertFalse(cutPlan.hasOverlap)
    }

    @Test
    fun `TransitionPlan equal-power curves preserve constant total power`() {
        assertEquals(1.0f, TransitionPlan.calculateOutgoingGain(0.0), 1e-5f)
        assertEquals(0.0f, TransitionPlan.calculateIncomingGain(0.0), 1e-5f)

        assertEquals(0.0f, TransitionPlan.calculateOutgoingGain(1.0), 1e-5f)
        assertEquals(1.0f, TransitionPlan.calculateIncomingGain(1.0), 1e-5f)

        val halfExpected = (1.0 / sqrt(2.0)).toFloat()
        assertEquals(halfExpected, TransitionPlan.calculateOutgoingGain(0.5), 1e-5f)
        assertEquals(halfExpected, TransitionPlan.calculateIncomingGain(0.5), 1e-5f)

        for (step in 0..10) {
            val t = step / 10.0
            val outG = TransitionPlan.calculateOutgoingGain(t)
            val inG = TransitionPlan.calculateIncomingGain(t)
            assertEquals(1.0f, outG * outG + inG * inG, 1e-4f)
        }

        // Clamping outside [0, 1]
        assertEquals(1.0f, TransitionPlan.calculateOutgoingGain(-0.5), 1e-5f)
        assertEquals(1.0f, TransitionPlan.calculateIncomingGain(1.5), 1e-5f)
    }

    @Test
    fun `VolumeFader animates curve to target and supports immediate set and cancellation`() = runBlocking {
        val recorded = mutableListOf<Float>()
        val fader = VolumeFader(
            scope = this,
            onChanged = { recorded += it },
            tickMs = 10L,
            playPauseStopFadeLengthMs = 60L,
        )

        fader.set(0.0f)
        assertEquals(0.0f, fader.factor, 1e-5f)
        assertNull(recorded.firstOrNull { it < 0f || it > 1f })

        val completedIn = fader.fadeInOnPlay(durationMs = 60L)
        assertTrue(completedIn)
        assertEquals(1.0f, fader.factor, 1e-5f)
        assertTrue(recorded.size >= 3)
        // Monotonic non-decreasing during fade-in
        val fadeInSlice = recorded.drop(1)
        for (i in 1 until fadeInSlice.size) {
            assertTrue(fadeInSlice[i] >= fadeInSlice[i - 1] - 1e-5f)
        }

        val completedOut = fader.fadeOutOnPauseOrStop(durationMs = 50L)
        assertTrue(completedOut)
        assertEquals(0.0f, fader.factor, 1e-5f)

        // Superseding fade returns false for the cancelled fade
        val firstJob = async { fader.fadeTo(1.0f, durationMs = 200L) }
        delay(20L)
        val secondResult = fader.fadeTo(0.5f, durationMs = 30L)
        assertFalse(firstJob.await())
        assertTrue(secondResult)
        assertEquals(0.5f, fader.factor, 1e-5f)
    }
}
