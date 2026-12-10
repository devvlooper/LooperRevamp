package com.looper.music.playback.lyrics

import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.defaults.AppLinks

/**
 * An online lyrics service: how it's stored ([id], also the lowercase
 * `[source:]` tag on saved lyrics), shown ([label]) and credited ([url]).
 */
data class LyricsProviderInfo(
    val id: String,
    val label: String,
    val url: String,
    val wordCapable: Boolean = false,
    val letterCapable: Boolean = false,
    val plainOnly: Boolean = false,
) {
    /**
     * The best kind of lyrics this service can return, on
     * [LyricsFetcher]'s scale: 1 plain text, 2 line by line, 3 word by word,
     * 4 letter by letter.
     */
    val bestLevel: Int
        get() = when {
            letterCapable -> 4
            wordCapable -> 3
            plainOnly -> 1
            else -> 2
        }

    companion object {
        val defaultOrder: List<String> = AppDefaults.defaultLyricsProviderOrder

        val all: List<LyricsProviderInfo> = listOf(
            LyricsProviderInfo("LRC.RED", "lrc.red", "https://lrc.red", wordCapable = true, letterCapable = true),
            LyricsProviderInfo("LYRICSPLUS", "LyricsPlus", "https://lyricsplus.binimum.org", wordCapable = true, letterCapable = true),
            LyricsProviderInfo("AMLL", "AMLL", "https://amll.dev", wordCapable = true, letterCapable = true),
            LyricsProviderInfo("NETEASE", "NetEase", "https://music.163.com", wordCapable = true),
            LyricsProviderInfo("KUGOU", "KuGou", "https://www.kugou.com", wordCapable = true),
            LyricsProviderInfo("MUSIXMATCH", "Musixmatch", "https://www.musixmatch.com", wordCapable = true),
            LyricsProviderInfo("LYRICIFY", "Lyricify", "https://lyricify.app", wordCapable = true, letterCapable = true),
            LyricsProviderInfo("BETTERLYRICS", "BetterLyrics", "https://lyrics-api.boidu.dev", wordCapable = true, letterCapable = true),
            LyricsProviderInfo("SIMPMUSIC", "SimpMusic", "https://simpmusic.org", wordCapable = true),
            LyricsProviderInfo("PAXSENIX", "PaxSenix", "https://lyrics.paxsenix.org", wordCapable = true, letterCapable = true),
            LyricsProviderInfo("BINILYRICS", "BiniLyrics", "https://lyrics-api.binimum.org", wordCapable = true),
            LyricsProviderInfo("UNISON", "Unison", "https://unison.boidu.dev", wordCapable = true),
            LyricsProviderInfo("BETTERLYRICS_QQ", "BetterLyrics (QQ)", "https://lyrics-api.boidu.dev/qq", wordCapable = true),
            LyricsProviderInfo("LRCLIB", "LRCLIB", "https://lrclib.net"),
            LyricsProviderInfo("YTMUSIC", "YouTube Music", "https://music.youtube.com", plainOnly = true),
            LyricsProviderInfo("YT_CAPTIONS", "YouTube Captions", "https://music.youtube.com"),
            LyricsProviderInfo("GENIUS", "Genius", "https://genius.com", plainOnly = true),
            LyricsProviderInfo("AZLYRICS", "AZLyrics", "https://www.azlyrics.com", plainOnly = true),
            LyricsProviderInfo("LYRICSMINT", "LyricsMINT", "https://www.lyricsmint.com", plainOnly = true),
            LyricsProviderInfo("LYRICFIND", "LyricFind", "https://www.lyricfind.com", plainOnly = true),
            LyricsProviderInfo("LYRICSOVH", "lyrics.ovh", "https://lyrics.ovh", plainOnly = true),
        )

        /** By [id], a `[source:]` tag or a [label] - any letter case. */
        fun of(name: String?): LyricsProviderInfo? {
            if (name.isNullOrBlank()) return null
            val id = name.uppercase()
            return all.firstOrNull { it.id == id }
        }

        /**
         * [stored] (ids, as the user arranged them) made complete and valid:
         * unknown ids dropped, services added since it was saved slotted in at
         * their default position. Nothing stored yet: the default order, with
         * [legacyPrimary] first.
         */
        fun order(stored: List<String>, legacyPrimary: String? = null): List<String> {
            val known = all.map { it.id }
            val result = stored.map { it.uppercase() }.filter { it in known }.distinct().toMutableList()
            if (result.isEmpty()) {
                val primary = legacyPrimary?.uppercase()
                return buildList {
                    if (primary != null && primary in known) add(primary)
                    known.filterTo(this) { it != primary }
                }
            }
            for (i in known.indices) {
                val id = known[i]
                if (id in result) continue
                var insertAt = 0
                for (j in i - 1 downTo 0) {
                    val before = result.indexOf(known[j])
                    if (before != -1) {
                        insertAt = before + 1
                        break
                    }
                }
                result.add(insertAt, id)
            }
            return result
        }
    }
}
