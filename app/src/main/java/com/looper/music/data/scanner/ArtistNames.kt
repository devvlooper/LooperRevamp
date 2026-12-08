package com.looper.music.data.scanner

/**
 * Turns an artist tag like `"A / B feat. C"` into the separate artists it
 * credits, so every one of them gets an artist page and the song shows up
 * on each.
 *
 * Separators come in two strengths:
 * - Strong ones always split: `;`, ` / `, ` | `, `\0` (multi-value tags) and
 *   `feat.` / `ft.` / `featuring`.
 * - Weak ones (`,`, `&`, `+`, `/` without spaces, ` x `, ` and `, ` with `,
 *   ` vs `) also show up inside band names (`"Simon & Garfunkel"`,
 *   `"Earth, Wind & Fire"`, `"Tyler, The Creator"`, `"AC/DC"`). They only split
 *   when one of the resulting names is already an artist on its own somewhere
 *   in the library ([known]).
 *
 * Guests after `feat.` (in the artist tag or the title) are always split on
 * `,` and `&`, since a featured list is nearly always separate people.
 */
class ArtistNames private constructor(
    private val known: Set<String>,
) {
    /**
     * Every artist credited by a song tagged [tag] and titled [title], main
     * artists first. Never empty: an untagged song gets [UNKNOWN].
     */
    fun namesFor(tag: String?, title: String? = null): List<String> {
        val names = mutableListOf<String>()
        val seen = HashSet<String>()

        fun add(name: String) {
            val trimmed = name.trim()
            if (trimmed.isNotEmpty() && seen.add(trimmed.lowercase())) {
                names.add(trimmed)
            }
        }

        if (isUnknown(tag)) {
            add(UNKNOWN)
        } else {
            val (main, guests) = splitFeat(tag)
            for (part in split(main, STRONG)) {
                val pieces = split(part, WEAK)
                if (pieces.size > 1 && pieces.any { known.contains(it.lowercase()) }) {
                    pieces.forEach(::add)
                } else {
                    add(part)
                }
            }
            split(guests, GUEST_SPLIT).forEach(::add)
            if (names.isEmpty()) add(tag!!.trim())
        }

        if (title != null) {
            for (match in TITLE_GUESTS.findAll(title)) {
                val group = match.groupValues[1].ifEmpty { match.groupValues[2] }
                split(group, GUEST_SPLIT).forEach(::add)
            }
        }
        return names
    }

    /**
     * Whether a song tagged [tag] and titled [title] credits [artist].
     */
    fun credits(tag: String?, title: String?, artist: String): Boolean {
        val wanted = artist.trim().lowercase()
        return namesFor(tag, title).any { it.lowercase() == wanted }
    }

    companion object {
        const val UNKNOWN = "Unknown Artist"

        private val FEAT = Regex(
            """\s*[(\[]\s*(?:feat\.?|ft\.?|featuring)\s+|\s+(?:feat\.?|ft\.?|featuring)\s+""",
            RegexOption.IGNORE_CASE,
        )

        private val STRONG = Regex(
            """\s*(?:;|\u0000)\s*|\s+[/|\\]\s+""",
            RegexOption.IGNORE_CASE,
        )

        private val WEAK = Regex(
            """\s*(?:,|&|\+|/)\s*|\s+(?:x|×|and|with|vs\.?)\s+""",
            RegexOption.IGNORE_CASE,
        )

        private val GUEST_SPLIT = Regex(
            """\s*(?:;|,|&|/|\u0000)\s*|\s+(?:and|x)\s+""",
            RegexOption.IGNORE_CASE,
        )

        private val TITLE_GUESTS = Regex(
            """[(\[]\s*(?:feat\.?|ft\.?|featuring|with)\s+([^)\]]+)[)\]]|\s(?:feat\.?|ft\.?|featuring)\s+(.+)$""",
            RegexOption.IGNORE_CASE,
        )

        private val CLOSING_BRACKET = Regex("""[)\]]""")

        /** An index that splits on strong separators only. */
        val strongOnly: ArtistNames = ArtistNames(emptySet())

        /** Builds the index from every artist tag in the library. */
        fun fromTags(tags: Iterable<String?>): ArtistNames {
            val known = HashSet<String>()
            for (tag in tags) {
                val (main, guests) = splitFeat(tag)
                for (part in split(main, STRONG)) {
                    known.add(part.lowercase())
                }
                for (guest in split(guests, GUEST_SPLIT)) {
                    known.add(guest.lowercase())
                }
            }
            return ArtistNames(known)
        }

        /** Whether [tag] has no usable artist. */
        fun isUnknown(tag: String?): Boolean {
            val t = tag?.trim().orEmpty()
            return t.isEmpty() || t.equals(UNKNOWN, ignoreCase = true) || t.equals("<unknown>", ignoreCase = true)
        }

        private fun splitFeat(tag: String?): Pair<String, String> {
            val t = tag?.trim().orEmpty()
            val match = FEAT.find(t) ?: return t to ""
            val guests = t.substring(match.range.last + 1).replace(CLOSING_BRACKET, " ")
            return t.substring(0, match.range.first) to guests
        }

        private fun split(text: String, separator: Regex): List<String> =
            text.split(separator).map { it.trim() }.filter { it.isNotEmpty() }
    }
}
