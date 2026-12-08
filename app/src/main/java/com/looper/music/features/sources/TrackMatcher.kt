package com.looper.music.features.sources

import com.looper.music.data.scanner.ArtistNames
import kotlin.math.abs

data class ParsedTitle(
    val words: List<String>,
    val versions: Set<String>,
    val context: Set<String>,
)

/**
 * Strict "same recording" matcher across external music catalogues, with version-marker
 * guards (`live`, `remix`, `acoustic`, `slowed`, etc.), credited artist intersection,
 * duration delta check (<= 30s), and album/context tie-breaking.
 */
object TrackMatcher {
    private val VERSION_TOKENS = setOf(
        "live",
        "remix",
        "acoustic",
        "instrumental",
        "remaster",
        "remastered",
        "edit",
        "version",
        "mix",
        "cover",
        "karaoke",
        "sped",
        "slowed",
        "reverb",
        "8d",
        "demo",
        "unplugged",
        "deluxe",
        "mono",
        "stereo",
        "extended",
        "dub",
    )

    private val BRACKET_GROUP = Regex("""[(\[]([^)\]]+)[)\]]""")
    private val DASH_TAIL = Regex("""\s+-\s+(.+)$""")
    private val NON_ALNUM = Regex("""[^a-z0-9\s]""")
    private val MULTI_SPACE = Regex("""\s+""")
    private val FEAT_TAIL = Regex("""\s(?:feat\.?|ft\.?|featuring)\s""", RegexOption.IGNORE_CASE)

    fun fold(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input.lowercase()) {
            sb.append(
                when (ch) {
                    in '\u00E0'..'\u00E5' -> 'a'
                    '\u00E7' -> 'c'
                    in '\u00E8'..'\u00EB' -> 'e'
                    in '\u00EC'..'\u00EF' -> 'i'
                    '\u00F1' -> 'n'
                    in '\u00F2'..'\u00F6', '\u00F8' -> 'o'
                    in '\u00F9'..'\u00FC' -> 'u'
                    '\u00FD', '\u00FF' -> 'y'
                    else -> ch
                },
            )
        }
        return sb.toString()
    }

    private fun tokens(raw: String): List<String> {
        val cleaned = fold(raw).replace(NON_ALNUM, " ").trim()
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.split(MULTI_SPACE).filter { it.isNotEmpty() }
    }

    fun parseTitle(raw: String): ParsedTitle {
        val versions = mutableSetOf<String>()
        val context = mutableSetOf<String>()
        var base = raw

        for (m in BRACKET_GROUP.findAll(raw)) {
            val inner = m.groupValues[1]
            for (tok in tokens(inner)) {
                if (tok in VERSION_TOKENS) {
                    versions += if (tok == "remastered") "remaster" else tok
                } else if (tok !in setOf("from", "feat", "ft", "featuring", "official", "audio", "video")) {
                    context += tok
                }
            }
        }
        base = base.replace(BRACKET_GROUP, " ")

        val dashMatch = DASH_TAIL.find(base)
        if (dashMatch != null) {
            val tailToks = tokens(dashMatch.groupValues[1])
            if (tailToks.any { it in VERSION_TOKENS }) {
                for (tok in tailToks) {
                    if (tok in VERSION_TOKENS) {
                        versions += if (tok == "remastered") "remaster" else tok
                    } else {
                        context += tok
                    }
                }
                base = base.substring(0, dashMatch.range.first)
            }
        }

        val featMatch = FEAT_TAIL.find(base)
        if (featMatch != null) {
            base = base.substring(0, featMatch.range.first)
        }

        val words = mutableListOf<String>()
        for (tok in tokens(base)) {
            if (tok in VERSION_TOKENS) {
                versions += if (tok == "remastered") "remaster" else tok
            } else {
                words += tok
            }
        }
        return ParsedTitle(words = words, versions = versions, context = context)
    }

    fun queries(target: MatchTarget): List<String> {
        val parsed = parseTitle(target.title)
        val titleQuery = if (parsed.words.isNotEmpty()) {
            parsed.words.joinToString(" ")
        } else {
            tokens(target.title).joinToString(" ")
        }
        if (titleQuery.isEmpty()) return emptyList()

        val primaryArtist = primaryArtist(target.artist)
        return if (primaryArtist.isNotEmpty()) {
            listOf("$primaryArtist $titleQuery", titleQuery)
        } else {
            listOf(titleQuery)
        }
    }

    private fun primaryArtist(raw: String): String {
        if (raw.isBlank()) return ""
        val names = ArtistNames.strongOnly.namesFor(raw, null)
        val pick = names.firstOrNull() ?: raw
        return tokens(pick).joinToString(" ")
    }

    private fun foldedCredits(title: String, artist: String): Set<String> {
        val names = ArtistNames.strongOnly.namesFor(artist, title)
        val out = mutableSetOf<String>()
        for (c in names) {
            val norm = tokens(c).joinToString(" ")
            if (norm.isNotEmpty()) out += norm
        }
        return out
    }

    fun score(candidate: SourceTrack, target: MatchTarget): Int? {
        val candTitle = parseTitle(candidate.title)
        val targTitle = parseTitle(target.title)

        if (candTitle.words.isEmpty() || targTitle.words.isEmpty()) return null
        if (candTitle.words.joinToString(" ") != targTitle.words.joinToString(" ")) return null
        if (candTitle.versions != targTitle.versions) return null

        var points = 100

        val candArtistRaw = candidate.artist.trim()
        val targArtistRaw = target.artist.trim()
        if (candArtistRaw.isNotEmpty() && targArtistRaw.isNotEmpty()) {
            val candCredits = foldedCredits(candidate.title, candArtistRaw)
            val targCredits = foldedCredits(target.title, targArtistRaw)
            val shared = candCredits.intersect(targCredits)
            if (shared.isEmpty()) return null

            val candFull = tokens(candArtistRaw).joinToString(" ")
            val targFull = tokens(targArtistRaw).joinToString(" ")
            if (candFull == targFull) {
                points += 25
            } else {
                points += 10
                if (candCredits.size != targCredits.size) points -= 30
            }
        }

        if (candidate.durationMs > 0L && target.durationMs != null && target.durationMs > 0L) {
            val diffMs = abs(candidate.durationMs - target.durationMs)
            if (diffMs > 30_000L) return null
            points += if (diffMs <= 3_000L) 40 else 15
        }

        if (candidate.album != null && target.album != null &&
            tokens(candidate.album).joinToString(" ") == tokens(target.album).joinToString(" ")
        ) {
            points += 35
        }

        if (candTitle.context.isNotEmpty() && targTitle.context.isNotEmpty() &&
            candTitle.context.intersect(targTitle.context).isNotEmpty()
        ) {
            points += 20
        }

        return points
    }

    fun ranked(candidates: List<SourceTrack>, target: MatchTarget): List<SourceTrack> {
        return candidates.mapIndexedNotNull { idx, track ->
            score(track, target)?.let { s -> Triple(track, s, idx) }
        }.sortedWith(
            compareByDescending<Triple<SourceTrack, Int, Int>> { it.second }
                .thenBy { it.third },
        ).map { it.first }
    }
}
