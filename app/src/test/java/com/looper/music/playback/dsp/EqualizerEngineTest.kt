package com.looper.music.playback.dsp

import com.looper.music.core.defaults.AppDefaults
import com.looper.music.data.db.SongEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerEngineTest {

    private class FakeSongEqStore(
        initialSongs: List<SongEntity> = emptyList(),
        var globalGains: List<Double> = AppDefaults.createDefaultEqualizerGains(),
    ) : SongEqStore {
        val songs = initialSongs.associateBy { it.id }.toMutableMap()
        val updateCalls = mutableListOf<Triple<Long, Boolean, List<Double>?>>()
        var globalSaveCount = 0

        override suspend fun updateSongEqualizer(
            songId: Long,
            hasCustom: Boolean,
            gains: List<Double>?,
        ) {
            updateCalls += Triple(songId, hasCustom, gains)
            songs[songId]?.let { existing ->
                songs[songId] = existing.copy(
                    hasCustomEqualizer = hasCustom,
                    equalizerGains = gains,
                )
            }
        }

        override suspend fun getAllSongs(): List<SongEntity> = songs.values.toList()

        override suspend fun updateGlobalEqualizerGains(gains: List<Double>) {
            globalSaveCount++
            globalGains = gains
        }
    }

    private fun song(
        id: Long,
        hasCustomEqualizer: Boolean = false,
        equalizerGains: List<Double>? = null,
    ) = SongEntity(
        id = id,
        path = "/music/track_$id.flac",
        title = "Track $id",
        artist = "Artist",
        album = "Album",
        durationMs = 180_000L,
        dateAdded = 1_000L + id,
        hasCustomEqualizer = hasCustomEqualizer,
        equalizerGains = equalizerGains,
    )

    @Test
    fun `built-in presets table has all 8 presets with exact 18-band gains`() {
        val expected = linkedMapOf(
            "Flat" to listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
            "Bass Booster" to listOf(2.5, 2.5, 2.0, 2.0, 1.5, 1.0, 0.5, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
            "Treble Booster" to listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.0, 1.5, 2.0, 2.0, 2.5, 2.5, 2.5, 2.5),
            "Vocal Booster" to listOf(-1.0, -1.0, -0.5, 0.0, 0.5, 1.0, 1.5, 2.0, 2.0, 2.0, 1.5, 1.0, 0.5, 0.0, -0.5, -1.0, -1.0, -1.0),
            "Electronic" to listOf(2.0, 1.5, 1.0, 0.5, 0.0, -0.5, 0.5, 1.0, 1.0, 0.5, 1.0, 1.5, 2.0, 2.0, 1.5, 1.0, 2.0, 1.5),
            "Rock" to listOf(1.5, 1.5, 1.0, 0.5, -0.5, -1.0, -1.0, -0.5, 0.0, 0.5, 1.0, 1.0, 1.5, 1.5, 1.5, 1.5, 1.5, 1.5),
            "Pop" to listOf(-0.5, -0.5, -0.5, 0.0, 0.5, 1.0, 1.5, 1.5, 1.5, 1.0, 0.5, 0.0, -0.5, -0.5, -0.5, -0.5, -0.5, -0.5),
            "Jazz" to listOf(1.5, 1.5, 1.0, 0.5, 0.5, 1.0, 1.0, 0.5, -0.5, -0.5, 0.0, 0.5, 0.5, 1.0, 1.0, 1.5, 1.5, 1.5),
        )

        assertEquals(expected.keys, BuiltInEqPresets.all.keys)
        for ((name, expectedBands) in expected) {
            val actual = BuiltInEqPresets.all[name]!!
            assertEquals("Preset $name must have 18 bands", 18, actual.size)
            assertEquals("Preset $name band gains mismatch", expectedBands, actual)
        }
    }

    @Test
    fun `applyPresetToGains sets 18 bands and tone shelving while preserving unrelated slots`() {
        val base = AppDefaults.createDefaultEqualizerGains().toMutableList().apply {
            this[EqSlot.PREAMP] = 3.5
            this[EqSlot.PITCH] = 1.25
            this[EqSlot.TEMPO] = 1.15
        }

        val bassBoost = BuiltInEqPresets.applyPresetToGains("Bass Booster", base)
        assertEquals(48, bassBoost.size)
        assertEquals(BuiltInEqPresets.all["Bass Booster"], bassBoost.take(18))
        assertEquals(4.0, bassBoost[EqSlot.BASS_BOOST_DB], 1e-6)
        assertEquals(0.0, bassBoost[EqSlot.TREBLE_BOOST_DB], 1e-6)
        assertEquals(1.0, bassBoost[EqSlot.TONE_SHELVING_ENABLED], 1e-6)
        assertEquals(3.5, bassBoost[EqSlot.PREAMP], 1e-6)
        assertEquals(1.25, bassBoost[EqSlot.PITCH], 1e-6)
        assertEquals(1.15, bassBoost[EqSlot.TEMPO], 1e-6)

        val flat = BuiltInEqPresets.applyPresetToGains("Flat", bassBoost)
        assertEquals(List(18) { 0.0 }, flat.take(18))
        assertEquals(0.0, flat[EqSlot.BASS_BOOST_DB], 1e-6)
        assertEquals(0.0, flat[EqSlot.TREBLE_BOOST_DB], 1e-6)
        assertEquals(0.0, flat[EqSlot.TONE_SHELVING_ENABLED], 1e-6)

        val rock = BuiltInEqPresets.applyPresetToGains("Rock", base)
        assertEquals(2.0, rock[EqSlot.BASS_BOOST_DB], 1e-6)
        assertEquals(1.0, rock[EqSlot.TREBLE_BOOST_DB], 1e-6)
        assertEquals(1.0, rock[EqSlot.TONE_SHELVING_ENABLED], 1e-6)

        val unknown = BuiltInEqPresets.applyPresetToGains("NonExistent", base)
        assertEquals(base, unknown)
    }

    @Test
    fun `48-slot clamping and defaults match contract`() {
        assertEquals(48, AppDefaults.createDefaultEqualizerGains().size)
        assertEquals(-20.0, EqSlot.clamp(0, -99.0), 1e-6)
        assertEquals(20.0, EqSlot.clamp(17, 99.0), 1e-6)
        assertEquals(-12.0, EqSlot.clamp(EqSlot.PREAMP, -30.0), 1e-6)
        assertEquals(12.0, EqSlot.clamp(EqSlot.PREAMP, 30.0), 1e-6)
        assertEquals(0.5, EqSlot.clamp(EqSlot.PITCH, 0.1), 1e-6)
        assertEquals(3.0, EqSlot.clamp(EqSlot.TEMPO, 5.0), 1e-6)
        assertEquals(150.0, DspConfig().speechHighpassHz, 1e-6)
        assertEquals(4000.0, DspConfig().speechLowpassHz, 1e-6)

        val short = EqSlot.ensureLength(listOf(1.0, 2.0))
        assertEquals(48, short.size)
        assertEquals(1.0, short[0], 1e-6)
        assertEquals(-50.0, short[EqSlot.SILENCE_TRIM_THRESHOLD_DB], 1e-6)
        assertEquals(1.0, short[EqSlot.TONE_SHELVING_ENABLED], 1e-6)
        assertEquals(1.0, short[EqSlot.PITCH_TEMPO_ENABLED], 1e-6)
    }

    @Test
    fun `per-song persistence saves song-specific EQ and flushes on song change`() = runBlocking {
        val song1 = song(1L)
        val song2 = song(2L)
        val store = FakeSongEqStore(initialSongs = listOf(song1, song2))
        val session = PerSongEqSession(store = store, initialGlobalMode = false)

        session.onSongChanged(song1)
        assertFalse(session.currentSongHasCustom)

        // Edit song 1 in per-song mode
        session.applyBuiltInPreset("Rock")
        assertTrue(session.currentSongHasCustom)
        assertEquals(BuiltInEqPresets.all["Rock"], session.activeGains.take(18))
        // Global gains must remain untouched
        assertEquals(List(18) { 0.0 }, session.globalGains.take(18))

        // Switching to song 2 flushes pending save for song 1 and loads flat defaults for song 2
        session.onSongChanged(song2)
        assertFalse(session.currentSongHasCustom)
        assertEquals(List(18) { 0.0 }, session.activeGains.take(18))

        val savedSong1 = store.songs[1L]!!
        assertTrue(savedSong1.hasCustomEqualizer)
        assertEquals(BuiltInEqPresets.all["Rock"], savedSong1.equalizerGains?.take(18))
        assertFalse(store.songs[2L]!!.hasCustomEqualizer)

        // Switching back to song 1 (now with persisted custom EQ) restores Rock even in global mode
        session.globalMode = true
        session.onSongChanged(savedSong1)
        assertTrue(session.currentSongHasCustom)
        assertEquals(BuiltInEqPresets.all["Rock"], session.activeGains.take(18))

        // Resetting song 1 clears its custom EQ in the store and reverts to global
        session.resetCurrentSongToDefault()
        assertFalse(session.currentSongHasCustom)
        assertFalse(store.songs[1L]!!.hasCustomEqualizer)
        assertNull(store.songs[1L]!!.equalizerGains)
        assertEquals(List(18) { 0.0 }, session.activeGains.take(18))
    }

    @Test
    fun `global mode edits global gains and propagates to songs without custom EQ`() = runBlocking {
        val song1 = song(1L)
        val song2 = song(2L)
        val store = FakeSongEqStore(initialSongs = listOf(song1, song2))
        val session = PerSongEqSession(store = store, initialGlobalMode = true)

        session.onSongChanged(song1)
        session.applyBuiltInPreset("Jazz")
        assertFalse(session.currentSongHasCustom)
        session.flushPendingSave()

        assertEquals(1, store.globalSaveCount)
        assertEquals(BuiltInEqPresets.all["Jazz"], store.globalGains.take(18))
        assertFalse(store.songs[1L]!!.hasCustomEqualizer)

        session.onSongChanged(song2)
        assertFalse(session.currentSongHasCustom)
        assertEquals(BuiltInEqPresets.all["Jazz"], session.activeGains.take(18))
    }

    @Test
    fun `resetAllSongsEqualizerData clears custom EQ across all songs`() = runBlocking {
        val customGains = BuiltInEqPresets.applyPresetToGains("Pop", AppDefaults.createDefaultEqualizerGains())
        val song1 = song(1L, hasCustomEqualizer = true, equalizerGains = customGains)
        val song2 = song(2L, hasCustomEqualizer = true, equalizerGains = customGains)
        val store = FakeSongEqStore(initialSongs = listOf(song1, song2))
        val session = PerSongEqSession(store = store, initialGlobalMode = true)

        session.onSongChanged(song1)
        assertTrue(session.currentSongHasCustom)

        session.resetAllSongsEqualizerData()
        assertFalse(session.currentSongHasCustom)
        assertFalse(store.songs[1L]!!.hasCustomEqualizer)
        assertNull(store.songs[1L]!!.equalizerGains)
        assertFalse(store.songs[2L]!!.hasCustomEqualizer)
        assertNull(store.songs[2L]!!.equalizerGains)
    }

    @Test
    fun `AutoEqFilterType maps filter codes and BitPerfectManager audits blockers`() {
        assertEquals(AutoEqFilterType.PEAKING, AutoEqFilterType.fromCode("PK"))
        assertEquals(AutoEqFilterType.LOW_SHELF, AutoEqFilterType.fromCode("LSC"))
        assertEquals(AutoEqFilterType.HIGH_SHELF, AutoEqFilterType.fromCode("HSC"))

        val clean = BitPerfectManager.getActiveBlockers(
            dspConfig = DspConfig(enabled = false),
            audioLab = AudioLabSettings(),
            crossfadeActive = false,
        )
        assertTrue(clean.isEmpty())
        assertTrue(
            BitPerfectManager.isBitPerfect(
                exclusiveMode = true,
                activeBlockers = clean,
                sourceRate = 48_000,
                outRate = 48_000,
                sourceFormat = "FLAC",
                outFormat = "flac",
                sourceChannels = 2,
                outChannels = 2,
            ),
        )

        val blocked = BitPerfectManager.getActiveBlockers(
            dspConfig = DspConfig(enabled = true),
            audioLab = AudioLabSettings(monoEnabled = true, autoEqEnabled = true),
            crossfadeActive = true,
        )
        assertTrue(blocked.any { it.key == "eq_enabled" })
        assertTrue(blocked.any { it.key == "mono" })
        assertTrue(blocked.any { it.key == "auto_eq" })
        assertTrue(blocked.any { it.key == "crossfade" })
        assertFalse(
            BitPerfectManager.isBitPerfect(
                exclusiveMode = true,
                activeBlockers = blocked,
                sourceRate = 48_000,
                outRate = 48_000,
                sourceFormat = "FLAC",
                outFormat = "FLAC",
                sourceChannels = 2,
                outChannels = 2,
            ),
        )
    }
}
