package com.looper.music.playback.lyrics

import java.text.Normalizer
import kotlin.math.abs

data class TimedSyllable(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

data class TimedLyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<TimedSyllable> = emptyList(),
    val background: List<TimedSyllable> = emptyList(),
    val isOppositeSide: Boolean = false,
    val translation: String? = null,
    val romanization: String? = null,
    val isInstrumental: Boolean = false,
) {
    val hasWordTiming: Boolean get() = words.isNotEmpty()
    val backgroundText: String
        get() = background.joinToString("") { it.text }.trim()
}

typealias LrcWord = TimedSyllable
typealias LrcLine = TimedLyricLine

private val instrumentalPattern = Regex(
    """^(?:[♪♫🎵🎶•·.\-—~*\s]+|\(?\s*(?:instrumental|interlude|music|intro|outro|solo|break|instrumental break)\s*\)?|\[\s*(?:instrumental|interlude|music)\s*])$""",
    RegexOption.IGNORE_CASE,
)

fun isInstrumentalText(text: String?): Boolean {
    val trimmed = text?.trim().orEmpty()
    if (trimmed.isEmpty()) return true
    return instrumentalPattern.matches(trimmed)
}

object TimedLrcWriter {
    private val creditLineRegex = Regex("""^[^:：]{1,24}[:：]\s*\S""")

    fun write(lines: List<TimedLyricLine>): String {
        val usable = lines.filter {
            it.text.isNotBlank() ||
                it.words.any { w -> w.text.isNotBlank() } ||
                it.background.isNotEmpty() ||
                it.isInstrumental
        }
        if (usable.isEmpty()) return ""

        val unsynced = usable.all { it.startMs == 0L && it.endMs == 0L }
        if (unsynced) {
            return usable.joinToString("\n") { line ->
                val raw = if (line.words.isNotEmpty()) line.words.joinToString("") { it.text }.trim() else line.text.trim()
                clean(raw)
            }
        }

        val sb = StringBuilder()
        for (line in usable) {
            val main = timedText(line.words, line.startMs)
            val fallbackText = clean(line.text.trim())
            val lineText = main?.first ?: fallbackText
            if (lineText.isEmpty() && line.background.isEmpty() && !line.isInstrumental) continue

            sb.append(formatTimestamp(line.startMs)).append(lineText).append('\n')
            if (main != null) {
                sb.append("[w:").append(main.second).append("]\n")
            }
            if (line.isOppositeSide) {
                sb.append("[v:2]\n")
            }
            val bg = timedText(line.background, line.startMs)
            if (bg != null) {
                sb.append("[bg:").append(bg.first).append("]\n")
                sb.append("[w:").append(bg.second).append("]\n")
            } else if (line.background.isNotEmpty()) {
                val bgPlain = clean(line.background.joinToString("") { it.text }.trim())
                if (bgPlain.isNotEmpty()) {
                    sb.append("[bg:").append(bgPlain).append("]\n")
                }
            }
            line.translation?.trim()?.takeIf { it.isNotEmpty() }?.let { tr ->
                sb.append("[tr:").append(clean(tr)).append("]\n")
            }
            line.romanization?.trim()?.takeIf { it.isNotEmpty() }?.let { ro ->
                sb.append("[ro:").append(clean(ro)).append("]\n")
            }
        }
        return sb.toString().trimEnd()
    }

    private fun timedText(syllables: List<TimedSyllable>, lineStartMs: Long): Pair<String, String>? {
        val parts = syllables
            .filter { it.text.isNotEmpty() }
            .map { clean(it.text) to it }
            .toMutableList()

        while (parts.isNotEmpty() && parts.first().first.trimStart().isEmpty()) {
            parts.removeAt(0)
        }
        while (parts.isNotEmpty() && parts.last().first.trimEnd().isEmpty()) {
            parts.removeAt(parts.lastIndex)
        }
        if (parts.isEmpty()) return null

        parts[0] = parts[0].first.trimStart() to parts[0].second
        val lastIdx = parts.lastIndex
        parts[lastIdx] = parts[lastIdx].first.trimEnd() to parts[lastIdx].second

        val text = parts.joinToString("") { it.first }
        val timing = parts.joinToString(";") { (partText, syl) ->
            val off = syl.startMs - lineStartMs
            val dur = (syl.endMs - syl.startMs).coerceAtLeast(0L)
            "$off,$dur,${partText.length}"
        }
        return text to timing
    }

    private fun clean(text: String): String =
        text.replace(Regex("[\r\n]"), " ")
            .replace('[', '(')
            .replace(']', ')')

    fun formatTimestamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val minutes = clamped / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return "[%02d:%02d.%03d]".format(minutes, seconds, millis)
    }

    fun withoutCreditLines(lines: List<TimedLyricLine>, title: String = ""): List<TimedLyricLine> {
        if (lines.isEmpty()) return lines
        val creditPrefixes = listOf(
            "作词", "作曲", "编曲", "制作人", "混音", "母带", "录音",
            "lyricist", "composer", "arranger", "producer", "written by",
        )
        val titleKey = LyricsQuery.key(title)
        fun textOf(l: TimedLyricLine): String =
            if (l.hasWordTiming) l.words.joinToString("") { it.text }.trim() else l.text.trim()

        fun isCredit(l: TimedLyricLine): Boolean {
            val t = textOf(l)
            val lower = t.lowercase()
            if (creditPrefixes.any { p -> lower.startsWith("$p:") || lower.startsWith("$p：") }) return true
            return creditLineRegex.matches(t)
        }

        fun isHeading(l: TimedLyricLine): Boolean {
            if (titleKey.isEmpty()) return false
            val t = textOf(l)
            return t.contains(" - ") && LyricsQuery.key(t).startsWith(titleKey)
        }

        var start = 0
        while (start < lines.size && (isCredit(lines[start]) || isHeading(lines[start]))) {
            start++
        }
        var end = lines.size
        while (end > start && isCredit(lines[end - 1])) {
            end--
        }
        val trimmed = if (start >= end) lines else lines.subList(start, end)
        return trimmed.filterNot { line ->
            val lower = textOf(line).lowercase()
            creditPrefixes.any { prefix -> lower.startsWith("$prefix:") || lower.startsWith("$prefix：") }
        }
    }

    fun fitsDuration(lines: List<TimedLyricLine>, durationSeconds: Int): Boolean {
        if (durationSeconds <= 0 || lines.isEmpty()) return true
        val lastStartSec = lines.last().startMs / 1000.0
        return lastStartSec <= durationSeconds + 1.0
    }
}

object LyricsQuery {
    private val junkSuffix = Regex(
        """\s*[\(\[][^\]\)]*(official|video|audio|lyrics?|visualizer|hd|hq|4k|remaster(?:ed)?|live|feat\.?|ft\.?|with)[^\]\)]*[\)\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val trailingFeat = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
    private val nonAlnum = Regex("""[^\p{L}\p{N}]""")

    fun cleanTitle(title: String): String =
        title.replace(junkSuffix, "")
            .replace(trailingFeat, "")
            .replace(Regex("""\s+"""), " ")
            .trim()

    fun artistVariants(artist: String?): List<String> {
        if (artist.isNullOrBlank()) return emptyList()
        val trimmed = artist.trim()
        if (trimmed.equals("unknown artist", ignoreCase = true) || trimmed.equals("unknown", ignoreCase = true)) {
            return emptyList()
        }
        val parts = trimmed.split(Regex("""\s*[,&;/]\s*|\s+feat\.?\s+|\s+ft\.?\s+|\s+x\s+""", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val variants = linkedSetOf(trimmed)
        if (parts.isNotEmpty()) variants.add(parts.first())
        if (parts.size > 1) variants.addAll(parts)
        return variants.toList()
    }

    fun key(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase().replace("&", "and"), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(nonAlnum, "")
    }

    fun sameSong(
        wantTitle: String,
        wantArtist: String?,
        gotTitle: String,
        gotArtists: List<String>,
    ): Boolean {
        val wt = key(cleanTitle(wantTitle))
        val gt = key(cleanTitle(gotTitle))
        if (wt.isEmpty() || gt.isEmpty()) return false
        val titleOk = wt == gt || gt.contains(wt) || wt.contains(gt)
        if (!titleOk) return false
        val wa = artistVariants(wantArtist).map(::key).filter { it.isNotEmpty() }
        if (wa.isEmpty()) return true
        val ga = gotArtists.map(::key).filter { it.isNotEmpty() }
        if (ga.isEmpty()) return false
        return wa.any { w -> ga.any { g -> w == g || g.contains(w) || w.contains(g) } }
    }

    fun sameLength(gotSeconds: Double, wantSeconds: Int, drift: Int = 4): Boolean {
        if (wantSeconds <= 0 || gotSeconds <= 0) return true
        return abs(gotSeconds - wantSeconds) <= drift
    }
}

fun assignDuetSides(
    lines: List<TimedLyricLine>,
    lineAgents: List<String?>,
    groupAgents: Set<String> = emptySet(),
): List<TimedLyricLine> {
    if (lines.isEmpty() || lineAgents.size != lines.size) return lines
    val order = mutableListOf<String>()
    val assigned = lines.mapIndexed { idx, line ->
        val agent = lineAgents[idx]
        val opposite = when {
            agent.isNullOrBlank() || agent in groupAgents -> false
            else -> {
                if (agent !in order) order.add(agent)
                order.indexOf(agent) % 2 == 1
            }
        }
        line.copy(isOppositeSide = opposite)
    }

    val oppositeRatio = assigned.count { it.isOppositeSide }.toDouble() / assigned.size
    return if (oppositeRatio >= 0.85) {
        assigned.map { it.copy(isOppositeSide = !it.isOppositeSide) }
    } else {
        assigned
    }
}

fun assignDuetSides(
    lines: List<TimedLyricLine>,
    lineAgents: List<String?>,
    agentTypes: Map<String, String>,
): List<TimedLyricLine> {
    val groups = agentTypes.filterValues { it == "group" }.keys
    return assignDuetSides(lines, lineAgents, groups)
}
