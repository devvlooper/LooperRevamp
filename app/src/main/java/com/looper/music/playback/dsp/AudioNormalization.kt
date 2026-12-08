package com.looper.music.playback.dsp

import com.looper.music.data.db.SongEntity
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.TagField
import org.jaudiotagger.tag.flac.FlacTag
import org.jaudiotagger.tag.id3.AbstractID3v2Frame
import org.jaudiotagger.tag.id3.framebody.FrameBodyTXXX
import org.jaudiotagger.tag.mp4.Mp4Tag
import org.jaudiotagger.tag.vorbiscomment.VorbisCommentTag
import java.io.File
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow

data class ReplayGainTags(
    val trackGainDb: Double? = null,
    val trackPeak: Double? = null,
    val albumGainDb: Double? = null,
    val albumPeak: Double? = null,
) {
    val isEmpty: Boolean
        get() = trackGainDb == null && albumGainDb == null
}

/**
 * Volume normalization rules, ReplayGain tag parsing, and online loudness gain helper
 * (100% parity with `audio_normalization.dart`).
 *
 * Principles:
 * 1. Local files: ReplayGain (track or album mode, preamp, clip prevention, 0 dB fallback).
 * 2. Online songs: apply `-(loudness above -14 LKFS)` as a cut `<= 0 dB` (never boosting quiet tracks).
 * 3. No tags / no value means 0 dB. Never carry the last song's gain over.
 * 4. ReplayGain (`slot 36 != 0`) and live Loudnorm (`slot 28`) are mutually exclusive.
 */
object AudioNormalization {

    private val GAIN_REGEX = Regex("""^([+-]?\d+(?:\.\d+)?)(?:\s*dB)?$""", RegexOption.IGNORE_CASE)
    private val PEAK_REGEX = Regex("""^([+-]?\d+(?:\.\d+)?)$""")

    /**
     * Parses a gain tag string (Vorbis comment / ID3 / MP4).
     * Handles `"-8.89 dB"` -> `-8.89`, `"+2.1 dB"` -> `2.1`, `"1.000000"` -> `1.0`, or `null`.
     */
    fun parseGain(raw: String?): Double? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val match = GAIN_REGEX.find(trimmed) ?: return null
        return match.groupValues[1].toDoubleOrNull()
    }

    /**
     * Parses a linear peak tag string (e.g. `"0.987654"`), returning `null` if invalid or <= 0.
     */
    fun parsePeak(raw: String?): Double? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val match = PEAK_REGEX.find(trimmed) ?: return null
        return match.groupValues[1].toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    /**
     * Calculates the volume normalization gain (dB <= 0.0) to apply for an online track.
     *
     * [loudnessDb] is track loudness in dB relative to YouTube's -14 LKFS target.
     * When positive (louder than target), returns `-loudnessDb`; when <= 0 or null, returns `0.0`.
     */
    fun computeOnlineLoudnessGain(loudnessDb: Double?): Double {
        if (loudnessDb == null || loudnessDb <= 0.0) return 0.0
        return -loudnessDb
    }

    /**
     * Converts a dB gain to a linear amplitude multiplier, clamped to `[0f, 4f]`.
     */
    fun dbToLinear(db: Double): Float =
        10.0.pow(db.coerceIn(-40.0, 12.0) / 20.0).toFloat()

    /**
     * Determines whether [song] is part of an album being played in order.
     * When true, album-mode ReplayGain is appropriate; otherwise track mode.
     */
    fun isAlbumInOrder(
        song: SongEntity,
        playlist: List<SongEntity>,
        currentIndex: Int,
        isShuffle: Boolean = false,
    ): Boolean {
        if (isShuffle) return false
        val album = song.album?.trim().orEmpty()
        if (album.isEmpty()) return false
        if (playlist.size < 2 || currentIndex !in playlist.indices) return false

        var hasAdjacentSameAlbum = false
        var trackOrderPreserved = true

        if (currentIndex > 0) {
            val prev = playlist[currentIndex - 1]
            if (prev.album?.trim() == album) {
                hasAdjacentSameAlbum = true
                if (song.trackNumber != null && prev.trackNumber != null && song.trackNumber < prev.trackNumber) {
                    trackOrderPreserved = false
                }
            }
        }

        if (currentIndex < playlist.lastIndex) {
            val next = playlist[currentIndex + 1]
            if (next.album?.trim() == album) {
                hasAdjacentSameAlbum = true
                if (song.trackNumber != null && next.trackNumber != null && song.trackNumber > next.trackNumber) {
                    trackOrderPreserved = false
                }
            }
        }

        return hasAdjacentSameAlbum && trackOrderPreserved
    }

    /**
     * Reads ReplayGain tags from a local audio file via jaudiotagger.
     */
    fun readReplayGainTags(path: String): ReplayGainTags {
        if (path.isBlank() || path.startsWith("yt:") || path.startsWith("src:") || path.startsWith("content://")) {
            return ReplayGainTags()
        }
        val file = File(path)
        if (!file.exists() || !file.canRead()) return ReplayGainTags()
        return runCatching {
            val audioFile = AudioFileIO.read(file)
            val tag = audioFile.tag ?: return ReplayGainTags()
            extractFromTag(tag)
        }.getOrDefault(ReplayGainTags())
    }

    /**
     * Computes effective ReplayGain adjustment in dB for [song] given [mode] (`0=off, 1=track, 2=album`)
     * and [preampDb] (`-20..+20 dB`). Includes clip prevention against track/album peak.
     */
    fun computeReplayGainDb(
        song: SongEntity,
        mode: Int,
        preampDb: Double,
        playlist: List<SongEntity> = emptyList(),
        currentIndex: Int = -1,
        isShuffle: Boolean = false,
    ): Double {
        if (mode == 0 || song.isRemote) return 0.0
        val tags = readReplayGainTags(song.path)
        if (tags.isEmpty) return 0.0

        val preferAlbum = mode == 2 || (mode == 1 && isAlbumInOrder(song, playlist, currentIndex, isShuffle))
        val rawGain = if (preferAlbum) {
            tags.albumGainDb ?: tags.trackGainDb
        } else {
            tags.trackGainDb ?: tags.albumGainDb
        } ?: return 0.0

        val peak = if (preferAlbum) {
            tags.albumPeak ?: tags.trackPeak
        } else {
            tags.trackPeak ?: tags.albumPeak
        }

        var gainDb = rawGain + preampDb.coerceIn(-20.0, 20.0)
        if (peak != null && peak > 0.0) {
            val maxClipFreeDb = -20.0 * log10(peak)
            gainDb = min(gainDb, maxClipFreeDb)
        }
        return gainDb.coerceIn(-30.0, 20.0)
    }

    private fun extractFromTag(tag: Tag): ReplayGainTags {
        val rawMap = linkedMapOf<String, String>()

        fun putIfNotBlank(key: String?, value: String?) {
            val k = key?.trim()?.uppercase() ?: return
            val v = value?.trim() ?: return
            if (v.isNotEmpty() && !rawMap.containsKey(k)) {
                rawMap[k] = v
            }
        }

        when (tag) {
            is VorbisCommentTag -> {
                listOf(
                    "REPLAYGAIN_TRACK_GAIN",
                    "REPLAYGAIN_TRACK_PEAK",
                    "REPLAYGAIN_ALBUM_GAIN",
                    "REPLAYGAIN_ALBUM_PEAK",
                ).forEach { k -> putIfNotBlank(k, tag.getFirst(k)) }
            }
            is FlacTag -> {
                val vc = tag.vorbisCommentTag
                if (vc != null) {
                    listOf(
                        "REPLAYGAIN_TRACK_GAIN",
                        "REPLAYGAIN_TRACK_PEAK",
                        "REPLAYGAIN_ALBUM_GAIN",
                        "REPLAYGAIN_ALBUM_PEAK",
                    ).forEach { k -> putIfNotBlank(k, vc.getFirst(k)) }
                }
            }
            is Mp4Tag -> {
                val iterator = tag.fields
                while (iterator.hasNext()) {
                    val field = iterator.next() as TagField
                    val id = field.id.uppercase()
                    if (id.contains("REPLAYGAIN")) {
                        putIfNotBlank(id.substringAfterLast(':'), field.toString())
                    }
                }
            }
        }

        // Generic scan for ID3v2 TXXX frames & fallback tags
        val fields = tag.fields
        while (fields.hasNext()) {
            val field = fields.next() as TagField
            if (field is AbstractID3v2Frame && field.body is FrameBodyTXXX) {
                val body = field.body as FrameBodyTXXX
                putIfNotBlank(body.description, body.text)
            } else {
                val id = field.id.uppercase()
                if (id.contains("REPLAYGAIN")) {
                    putIfNotBlank(id, runCatching { tag.getFirst(FieldKey.CUSTOM1) }.getOrNull())
                }
            }
        }

        return ReplayGainTags(
            trackGainDb = parseGain(rawMap["REPLAYGAIN_TRACK_GAIN"]),
            trackPeak = parsePeak(rawMap["REPLAYGAIN_TRACK_PEAK"]),
            albumGainDb = parseGain(rawMap["REPLAYGAIN_ALBUM_GAIN"]),
            albumPeak = parsePeak(rawMap["REPLAYGAIN_ALBUM_PEAK"]),
        )
    }
}
