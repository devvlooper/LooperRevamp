package com.looper.music.playback

import kotlin.math.roundToLong

data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

data class LyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val backgroundWords: List<LyricWord> = emptyList(),
    val backgroundText: String = "",
    val isOppositeSide: Boolean = false,
) {
    val hasWordTiming: Boolean get() = words.isNotEmpty()
}

/**
 * Parses standard `[mm:ss.xx]` LRC, enhanced `<mm:ss.xx>` word-synced LRC,
 * and Looper's `[w:off,dur,len;...]`, `[v:2]`, and `[bg:...]` tags.
 */
object LrcParser {
    private val lrcRegex = Regex("""\[(\d+):(\d+[.:]\d+)](.*)""")
    private val wordRegex = Regex("""<(\d+):(\d+[.:]\d+)>(.*)""")
    private val sourceTagRegex = Regex("""^\[source:.*]\n?""")
    private val htmlTagRegex = Regex("""<[^>]*>""")

    fun stripSourceTag(raw: String?): String? = raw?.replaceFirst(sourceTagRegex, "")

    fun extractSourceTag(raw: String?): String? {
        val m = Regex("""^\[source:([^\]]+)]""").find(raw.orEmpty()) ?: return null
        return m.groupValues[1]
    }

    fun isTimed(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return lrcRegex.containsMatchIn(raw)
    }

    fun plainText(raw: String?): String {
        val cleaned = stripSourceTag(raw).orEmpty()
        if (cleaned.isBlank()) return ""
        return cleaned.lines()
            .mapNotNull { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() ||
                    trimmed.startsWith("[w:") ||
                    trimmed.startsWith("[v:") ||
                    trimmed.startsWith("[bg:") ||
                    trimmed.startsWith("[tr:") ||
                    trimmed.startsWith("[ro:")
                ) {
                    return@mapNotNull null
                }
                val m = lrcRegex.find(trimmed)
                val body = (m?.groupValues?.get(3) ?: trimmed).replace(htmlTagRegex, "").trim()
                body.takeIf { it.isNotEmpty() }
            }
            .joinToString("\n")
    }

    fun parse(lrcContent: String): List<LyricLine> {
        val cleaned = stripSourceTag(lrcContent).orEmpty()
        if (cleaned.isBlank()) return emptyList()

        val rawLines = cleaned.lines()
        val parsed = mutableListOf<LyricLine>()
        var i = 0
        while (i < rawLines.size) {
            val match = lrcRegex.find(rawLines[i].trim())
            if (match == null) {
                i++
                continue
            }
            val startMs = parseTimestamp(match.groupValues[1], match.groupValues[2])
            val content = match.groupValues[3]

            var opposite = false
            var wTag: String? = null
            var bgText: String? = null
            var bgWTag: String? = null

            var lookahead = i + 1
            while (lookahead < rawLines.size) {
                val next = rawLines[lookahead].trim()
                when {
                    next == "[v:2]" -> {
                        opposite = true
                        lookahead++
                    }
                    next.startsWith("[w:") && next.endsWith("]") && bgText == null && wTag == null -> {
                        wTag = next.substring(3, next.length - 1)
                        lookahead++
                    }
                    next.startsWith("[bg:") && next.endsWith("]") -> {
                        bgText = next.substring(4, next.length - 1)
                        lookahead++
                    }
                    next.startsWith("[w:") && next.endsWith("]") && bgText != null -> {
                        bgWTag = next.substring(3, next.length - 1)
                        lookahead++
                    }
                    else -> break
                }
            }
            i = lookahead

            val explicitWords = if (wTag != null) parseLooperWords(content, startMs, wTag) else emptyList()
            val explicitBg = if (bgText != null && bgWTag != null) parseLooperWords(bgText, startMs, bgWTag) else emptyList()

            parsed += LyricLine(
                startMs = startMs,
                endMs = startMs + 5_000L,
                text = content.replace(htmlTagRegex, "").trim(),
                words = explicitWords,
                backgroundWords = explicitBg,
                backgroundText = bgText.orEmpty(),
                isOppositeSide = opposite,
            )
        }

        if (parsed.isEmpty()) return emptyList()
        parsed.sortBy { it.startMs }

        return parsed.mapIndexed { idx, line ->
            val nextStart = if (idx < parsed.lastIndex) parsed[idx + 1].startMs else line.startMs + 5_000L
            val endMs = maxOf(line.startMs, nextStart)
            val finalWords = if (line.words.isNotEmpty()) {
                line.words
            } else {
                parseInlineOrArtificialWords(line.text, line.startMs, endMs)
            }
            val plain = if (finalWords.isNotEmpty()) {
                finalWords.joinToString("") { it.text }.trim()
            } else {
                line.text
            }
            line.copy(endMs = endMs, text = plain, words = finalWords)
        }
    }

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long, offsetMs: Int = 0): Int {
        if (lines.isEmpty()) return -1
        val adjusted = positionMs + offsetMs
        var lo = 0
        var hi = lines.lastIndex
        var result = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startMs <= adjusted) {
                result = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return result
    }

    private fun parseLooperWords(lineText: String, anchorMs: Long, tagBody: String): List<LyricWord> {
        val out = mutableListOf<LyricWord>()
        var cursor = 0
        for (entry in tagBody.split(';')) {
            val parts = entry.split(',')
            if (parts.size < 3) continue
            val off = parts[0].toLongOrNull() ?: continue
            val dur = parts[1].toLongOrNull() ?: continue
            val len = parts[2].toIntOrNull() ?: continue
            if (cursor >= lineText.length) break
            val end = (cursor + len).coerceAtMost(lineText.length)
            val txt = lineText.substring(cursor, end)
            cursor = end
            out += LyricWord(
                startMs = anchorMs + off,
                endMs = anchorMs + off + dur,
                text = txt,
            )
        }
        return out
    }

    private fun parseInlineOrArtificialWords(content: String, lineStartMs: Long, lineEndMs: Long): List<LyricWord> {
        if (content.contains('<')) {
            val parts = content.split(Regex("(?=<)"))
            val tagged = mutableListOf<Pair<Long, String>>()
            for (part in parts) {
                val m = wordRegex.find(part.trim()) ?: continue
                val ts = parseTimestamp(m.groupValues[1], m.groupValues[2])
                val text = m.groupValues[3].trim()
                if (text.isNotEmpty()) tagged += ts to "$text "
            }
            if (tagged.isNotEmpty()) {
                return tagged.mapIndexed { idx, (ts, text) ->
                    val nextTs = if (idx < tagged.lastIndex) tagged[idx + 1].first else lineEndMs
                    LyricWord(startMs = ts, endMs = maxOf(ts, nextTs), text = text)
                }
            }
        }

        val plain = content.replace(htmlTagRegex, "").trim()
        if (plain.isEmpty()) return emptyList()
        val tokens = plain.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        val lineDuration = (lineEndMs - lineStartMs).coerceAtLeast(300L)
        val totalChars = tokens.sumOf { it.length }.coerceAtLeast(1)
        var cursor = lineStartMs
        return tokens.mapIndexed { idx, token ->
            val slice = (lineDuration.toDouble() * token.length / totalChars).roundToLong().coerceAtLeast(40L)
            val txt = if (idx < tokens.lastIndex) "$token " else token
            val word = LyricWord(startMs = cursor, endMs = cursor + slice, text = txt)
            cursor += slice
            word
        }
    }

    private fun parseTimestamp(minStr: String, secStr: String): Long {
        val minutes = minStr.toLongOrNull() ?: 0L
        val normalized = secStr.replace(':', '.')
        val parts = normalized.split('.')
        val seconds = parts.getOrNull(0)?.toLongOrNull() ?: 0L
        val fracRaw = parts.getOrNull(1) ?: "0"
        val millis = when (fracRaw.length) {
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            else -> fracRaw.take(3).toLongOrNull() ?: 0L
        }
        return minutes * 60_000L + seconds * 1_000L + millis
    }
}
