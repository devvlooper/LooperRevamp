package com.looper.music.features.online

enum class UnicodeScript(val label: String) {
    DEVANAGARI("Devanagari"),
    ARABIC("Arabic"),
    HANGUL("Hangul"),
    CJK("Kana/Han"),
    CYRILLIC("Cyrillic"),
    LATIN("Latin"),
    OTHER("Other");

    companion object {
        fun detect(text: String): UnicodeScript {
            var idx = 0
            while (idx < text.length) {
                val cp = text.codePointAt(idx)
                idx += Character.charCount(cp)
                when {
                    cp in 0x0900..0x097F -> return DEVANAGARI
                    cp in 0x0600..0x06FF || cp in 0x0750..0x077F || cp in 0x08A0..0x08FF -> return ARABIC
                    cp in 0xAC00..0xD7AF || cp in 0x1100..0x11FF || cp in 0x3130..0x318F -> return HANGUL
                    cp in 0x3040..0x30FF || cp in 0x4E00..0x9FFF -> return CJK
                    cp in 0x0400..0x04FF -> return CYRILLIC
                }
            }
            var latinIdx = 0
            while (latinIdx < text.length) {
                val cp = text.codePointAt(latinIdx)
                latinIdx += Character.charCount(cp)
                if (cp in 0x0041..0x005A || cp in 0x0061..0x007A || cp in 0x00C0..0x024F) {
                    return LATIN
                }
            }
            return OTHER
        }
    }
}

/**
 * Extracts `kind:value` traits (`genre:`, `mood:`, `type:`, `lang:`) for a song
 * so the taste profile can learn stylistic preferences beyond artist names.
 */
object SongTraits {
    private val GENRE_SPLIT = Regex("""\s*[;,/|]\s*""")

    private fun wordRegex(words: String): Regex =
        Regex("""\b(?:$words)\b""", RegexOption.IGNORE_CASE)

    private val types: Map<String, Regex> = mapOf(
        "remix" to wordRegex("""remix|rmx|edit mix|bootleg|vip mix"""),
        "live" to wordRegex("""live|concert|live at|unplugged session"""),
        "acoustic" to wordRegex("""acoustic|unplugged|stripped"""),
        "lofi" to wordRegex("""lo-?fi"""),
        "slowed" to wordRegex("""slowed|reverb"""),
        "sped-up" to wordRegex("""sped up|speed up|nightcore"""),
        "instrumental" to wordRegex("""instrumental|karaoke|backing track|bgm"""),
        "cover" to wordRegex("""cover|covered by|tribute"""),
        "mashup" to wordRegex("""mashup|medley|megamix"""),
        "remaster" to wordRegex("""remaster(?:ed)?"""),
        "bass-boosted" to wordRegex("""bass boosted|8d audio|8d"""),
    )

    private val typeQuery = mapOf(
        "slowed" to "slowed reverb",
        "sped-up" to "sped up",
        "bass-boosted" to "bass boosted",
        "remaster" to "remastered",
    )

    private val moods: Map<String, Regex> = mapOf(
        "chill" to wordRegex("""chill|chillout|lo-?fi|relax\w*|calm|ambient|mellow|sleep"""),
        "sad" to wordRegex("""sad|broken|heartbreak|cry\w*|tears|alone|lonely|dard|tanha"""),
        "romantic" to wordRegex("""love|romantic|romance|ishq|pyaar|pyar|mohabbat|valentine"""),
        "party" to wordRegex("""party|dance|club|edm|house|disco|dj|banger"""),
        "workout" to wordRegex("""workout|gym|pump|phonk|hardstyle|metal|motivation\w*"""),
        "focus" to wordRegex("""focus|study|piano|classical|meditation|concentration"""),
        "happy" to wordRegex("""happy|feel good|good vibes|sunshine|summer"""),
        "devotional" to wordRegex("""bhajan|aarti|devotional|gospel|worship|qawwali|kirtan"""),
    )

    private val genreAlias = mapOf(
        "hip hop" to "hip-hop",
        "hiphop" to "hip-hop",
        "rap" to "hip-hop",
        "rnb" to "r&b",
        "r and b" to "r&b",
        "electronic dance music" to "edm",
        "lo-fi" to "lofi",
        "lo fi" to "lofi",
        "bollywood music" to "bollywood",
        "filmi" to "bollywood",
    )

    fun songTraits(
        title: String,
        genre: String? = null,
        album: String? = null,
        artistGenre: String? = null,
    ): Set<String> {
        val traits = linkedSetOf<String>()
        val tags = genreTags(genre ?: artistGenre)
        for (g in tags) {
            traits += "genre:$g"
        }
        val text = "$title ${album.orEmpty()} ${tags.joinToString(" ")}".lowercase()
        for ((type, pattern) in types) {
            if (pattern.containsMatchIn(text)) traits += "type:$type"
        }
        for (mood in moodsIn(text)) {
            traits += "mood:$mood"
        }
        val script = UnicodeScript.detect(title)
        if (script != UnicodeScript.OTHER) {
            traits += "lang:${script.label}"
        }
        return traits
    }

    fun genreTags(genre: String?): List<String> {
        if (genre == null) return emptyList()
        val out = linkedSetOf<String>()
        for (part in genre.lowercase().split(GENRE_SPLIT)) {
            val trimmed = part.trim()
            if (trimmed.isNotEmpty()) {
                out += genreAlias[trimmed] ?: trimmed
            }
        }
        return out.toList()
    }

    fun moodsIn(text: String): Set<String> {
        val lower = text.lowercase()
        return moods.entries
            .filter { it.value.containsMatchIn(lower) }
            .map { it.key }
            .toSet()
    }

    fun traitQuery(trait: String, language: String? = null): String? {
        val idx = trait.indexOf(':')
        if (idx < 0) return null
        val kind = trait.substring(0, idx)
        val value = trait.substring(idx + 1)
        val langPrefix = if (language.isNullOrBlank()) "" else "$language "
        return when (kind) {
            "genre", "mood" -> "$langPrefix$value songs"
            "type" -> "$langPrefix${typeQuery[value] ?: value} songs"
            else -> null
        }
    }

    fun languageWord(trait: String): String? = when (trait) {
        "lang:Devanagari" -> "hindi"
        "lang:Arabic" -> "arabic"
        "lang:Hangul" -> "korean"
        "lang:Kana/Han" -> "japanese"
        "lang:Cyrillic" -> "russian"
        else -> null
    }
}
