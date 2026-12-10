package com.looper.music.playback.lyrics

import android.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.io.StringReader
import java.nio.charset.Charset
import java.util.zip.InflaterInputStream
import kotlin.math.roundToLong

/**
 * Parser #1 & #2: Standard `[mm:ss.xx]` LRC and Enhanced `<mm:ss.xx>` LRC,
 * including Looper's `[w:off,dur,len;...]`, `[v:2]`, `[bg:...]`, `[tr:...]`,
 * `[ro:...]`, `[offset:ms]`, multi-timestamp lines, same-timestamp
 * translation/romanization merging, parenthetical background vocal extraction,
 * and instrumental cue detection.
 */
object LrcLyricsParser {
    private val timeTagRegex = Regex("""\[(\d+):(\d+(?:[.:]\d+)?)]""")
    private val offsetTagRegex = Regex("""^\[offset:([+-]?\d+)]$""", RegexOption.IGNORE_CASE)
    private val inlineWordRegex = Regex("""<(\d+):(\d+(?:[.:]\d+)?)>([^<]*)""")
    private val sourceTagRegex = Regex("""^(?:\[source:[^\]]*]\r?\n?)+""")
    private val pickedTagRegex = Regex("""\[picked:user]""", RegexOption.IGNORE_CASE)
    private val htmlTagRegex = Regex("""<[^>]*>""")
    private val trailingParenRegex = Regex("""\s*\(([^()]{2,})\)\s*$""")

    fun stripTags(raw: String?): String? =
        raw?.replaceFirst(sourceTagRegex, "")?.replace(pickedTagRegex, "")?.trim()

    fun parse(rawInput: String): List<TimedLyricLine> {
        val cleaned = stripTags(rawInput).orEmpty()
        if (cleaned.isBlank()) return emptyList()

        val rawLines = cleaned.lines()
        var globalOffsetMs = 0L
        for (line in rawLines) {
            offsetTagRegex.matchEntire(line.trim())?.let { m ->
                globalOffsetMs = m.groupValues[1].toLongOrNull() ?: 0L
            }
        }

        data class RawParsed(
            val startMs: Long,
            val rawContent: String,
            val text: String,
            val words: List<TimedSyllable>,
            val bgWords: List<TimedSyllable>,
            val bgPlain: String?,
            val opposite: Boolean,
            val translation: String?,
            val romanization: String?,
        )

        val rawEntries = mutableListOf<RawParsed>()
        var i = 0
        while (i < rawLines.size) {
            val trimmed = rawLines[i].trim()
            val timeMatches = timeTagRegex.findAll(trimmed).toList()
            if (timeMatches.isEmpty() || !trimmed.startsWith("[")) {
                i++
                continue
            }
            val firstMatch = timeMatches.first()
            if (firstMatch.range.first != 0) {
                i++
                continue
            }

            // Collect contiguous leading timestamps like [00:12.00][01:20.00]Chorus
            val leadingTimestamps = mutableListOf<Long>()
            var pos = 0
            for (tm in timeMatches) {
                if (tm.range.first == pos) {
                    leadingTimestamps += (parseTimestamp(tm.groupValues[1], tm.groupValues[2]) - globalOffsetMs).coerceAtLeast(0L)
                    pos = tm.range.last + 1
                } else {
                    break
                }
            }
            val content = trimmed.substring(pos)

            var opposite = false
            var wTag: String? = null
            var bgText: String? = null
            var bgWTag: String? = null
            var trText: String? = null
            var roText: String? = null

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
                    next.startsWith("[w:") && next.endsWith("]") && bgText != null && bgWTag == null -> {
                        bgWTag = next.substring(3, next.length - 1)
                        lookahead++
                    }
                    next.startsWith("[tr:") && next.endsWith("]") -> {
                        trText = next.substring(4, next.length - 1).trim()
                        lookahead++
                    }
                    next.startsWith("[ro:") && next.endsWith("]") -> {
                        roText = next.substring(4, next.length - 1).trim()
                        lookahead++
                    }
                    else -> break
                }
            }
            i = lookahead

            for (ts in leadingTimestamps) {
                val explicitWords = if (wTag != null) parseLooperWords(content, ts, wTag) else emptyList()
                val explicitBg = if (bgText != null && bgWTag != null) parseLooperWords(bgText, ts, bgWTag) else emptyList()
                val plainBody = content.replace(htmlTagRegex, "").trim()

                var finalMainText = plainBody
                var finalBgPlain = bgText?.trim()
                if (explicitWords.isEmpty() && finalBgPlain.isNullOrEmpty()) {
                    val parenMatch = trailingParenRegex.find(plainBody)
                    if (parenMatch != null && parenMatch.range.first > 0) {
                        val stripped = plainBody.substring(0, parenMatch.range.first).trim()
                        if (stripped.isNotEmpty()) {
                            finalMainText = stripped
                            finalBgPlain = parenMatch.groupValues[1].trim()
                        }
                    }
                }

                rawEntries += RawParsed(
                    startMs = ts,
                    rawContent = content,
                    text = finalMainText,
                    words = explicitWords,
                    bgWords = explicitBg,
                    bgPlain = finalBgPlain,
                    opposite = opposite,
                    translation = trText,
                    romanization = roText,
                )
            }
        }

        if (rawEntries.isEmpty()) return emptyList()

        // Merge duplicate-timestamp translation/romanization lines (common in bilingual LRC files)
        val merged = mutableListOf<RawParsed>()
        for (entry in rawEntries) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.startMs == entry.startMs && prev.words.isEmpty() && entry.words.isEmpty()) {
                val updated = if (prev.translation == null && entry.text.isNotBlank() && entry.text != prev.text) {
                    prev.copy(translation = entry.text)
                } else if (prev.romanization == null && entry.text.isNotBlank() && entry.text != prev.text && entry.text != prev.translation) {
                    prev.copy(romanization = entry.text)
                } else {
                    null
                }
                if (updated != null) {
                    merged[merged.lastIndex] = updated
                    continue
                }
            }
            merged += entry
        }

        merged.sortBy { it.startMs }

        return merged.mapIndexed { idx, entry ->
            val nextStart = if (idx < merged.lastIndex) merged[idx + 1].startMs else entry.startMs + 5_000L
            val endMs = maxOf(entry.startMs, nextStart)

            val words = when {
                entry.words.isNotEmpty() -> entry.words
                else -> parseInlineEnhancedWords(entry.rawContent, entry.startMs, endMs)
            }
            val bgWords = when {
                entry.bgWords.isNotEmpty() -> entry.bgWords
                !entry.bgPlain.isNullOrBlank() -> listOf(TimedSyllable(entry.startMs, endMs, entry.bgPlain))
                else -> emptyList()
            }
            val text = if (words.isNotEmpty()) words.joinToString("") { it.text }.trim() else entry.text
            TimedLyricLine(
                startMs = entry.startMs,
                endMs = endMs,
                text = text,
                words = words,
                background = bgWords,
                isOppositeSide = entry.opposite,
                translation = entry.translation,
                romanization = entry.romanization,
                isInstrumental = isInstrumentalText(text),
            )
        }
    }

    private fun parseInlineEnhancedWords(rawContent: String, lineStartMs: Long, lineEndMs: Long): List<TimedSyllable> {
        if (!rawContent.contains('<')) return emptyList()
        val matches = inlineWordRegex.findAll(rawContent).toList()
        if (matches.isEmpty()) return emptyList()
        val tagged = matches.mapNotNull { m ->
            val ts = parseTimestamp(m.groupValues[1], m.groupValues[2])
            val txt = m.groupValues[3]
            if (txt.isEmpty()) null else ts to txt
        }
        if (tagged.isEmpty()) return emptyList()
        return tagged.mapIndexed { idx, (ts, txt) ->
            val nextTs = if (idx < tagged.lastIndex) tagged[idx + 1].first else lineEndMs
            TimedSyllable(startMs = ts, endMs = maxOf(ts, nextTs), text = txt)
        }
    }

    private fun parseLooperWords(lineText: String, anchorMs: Long, tagBody: String): List<TimedSyllable> {
        val out = mutableListOf<TimedSyllable>()
        var cursor = 0
        for (entry in tagBody.split(';')) {
            val parts = entry.split(',')
            if (parts.size < 3) continue
            val off = parts[0].toLongOrNull() ?: continue
            val dur = parts[1].toLongOrNull() ?: continue
            val len = parts[2].toIntOrNull() ?: continue
            if (cursor >= lineText.length || len <= 0) break
            val end = (cursor + len).coerceAtMost(lineText.length)
            val txt = lineText.substring(cursor, end)
            cursor = end
            out += TimedSyllable(
                startMs = (anchorMs + off).coerceAtLeast(0L),
                endMs = (anchorMs + off + dur).coerceAtLeast(0L),
                text = txt,
            )
        }
        return out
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

/**
 * Parser #3: Apple-style TTML lyrics (lrc.red, AMLL, BetterLyrics, PaxSenix, BiniLyrics, Unison).
 * Supports `<span begin end>` syllable timing, `<span ttm:role="x-bg">` background vocals,
 * `ttm:agent` duets, and `x-translation` / `x-roman` sub-lines.
 */
object TtmlLyricsParser {
    private val clockRegex = Regex("""^(?:(\d+):)?(\d+):(\d+(?:\.\d+)?)$""")
    private val unitRegex = Regex("""^(\d+(?:\.\d+)?)(ms|s|m|h)$""")

    private data class SpanFrame(
        val begin: Long?,
        val end: Long?,
        val isBg: Boolean,
        val role: String?,
        val text: StringBuilder = StringBuilder(),
        var hasChildSpan: Boolean = false,
    )

    fun parse(xml: String): List<TimedLyricLine> {
        if (!xml.contains("<tt", ignoreCase = true) && !xml.contains("<p", ignoreCase = true)) {
            return emptyList()
        }
        return runCatching { parseXml(xml) }
            .recoverCatching { parseDom(xml) }
            .getOrDefault(emptyList())
    }

    private fun parseDom(xml: String): List<TimedLyricLine> {
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        val doc = factory.newDocumentBuilder().parse(org.xml.sax.InputSource(StringReader(xml)))
        val groupAgents = mutableSetOf<String>()
        val agentNodes = doc.getElementsByTagNameNS("*", "agent")
        for (i in 0 until agentNodes.length) {
            val el = agentNodes.item(i) as? org.w3c.dom.Element ?: continue
            val id = el.getAttributeNS("http://www.w3.org/XML/1998/namespace", "id")
                .ifEmpty { el.getAttribute("xml:id") }
                .ifEmpty { el.getAttribute("id") }
            if (el.getAttribute("type") == "group" && id.isNotEmpty()) {
                groupAgents += id
            }
        }

        val parsedLines = mutableListOf<TimedLyricLine>()
        val lineAgents = mutableListOf<String?>()
        val pNodes = doc.getElementsByTagNameNS("*", "p")
        for (i in 0 until pNodes.length) {
            val p = pNodes.item(i) as? org.w3c.dom.Element ?: continue
            val pBegin = parseTimeMs(p.getAttribute("begin")) ?: continue
            val pEnd = parseTimeMs(p.getAttribute("end")) ?: (pBegin + 5_000L)
            val pAgent = p.getAttributeNS("http://www.w3.org/ns/ttml#metadata", "agent")
                .ifEmpty { p.getAttribute("ttm:agent") }
                .ifEmpty { null }
            val pText = StringBuilder()
            val pWords = mutableListOf<TimedSyllable>()
            val pBgWords = mutableListOf<TimedSyllable>()

            fun walk(node: org.w3c.dom.Node, inBg: Boolean) {
                val children = node.childNodes
                for (c in 0 until children.length) {
                    val child = children.item(c)
                    when (child.nodeType) {
                        org.w3c.dom.Node.TEXT_NODE, org.w3c.dom.Node.CDATA_SECTION_NODE -> {
                            val txt = child.nodeValue.orEmpty()
                            if (txt.isEmpty()) continue
                            if (inBg) {
                                // handled on span leaf
                            } else {
                                if (txt.isBlank() && pWords.isNotEmpty() && !pWords.last().text.endsWith(" ")) {
                                    appendTrailingSpace(pWords)
                                }
                                pText.append(txt)
                            }
                        }
                        org.w3c.dom.Node.ELEMENT_NODE -> {
                            val el = child as org.w3c.dom.Element
                            val local = el.localName ?: el.tagName.substringAfter(':')
                            if (local.equals("span", ignoreCase = true)) {
                                val role = el.getAttributeNS("http://www.w3.org/ns/ttml#metadata", "role")
                                    .ifEmpty { el.getAttribute("ttm:role") }
                                val isBg = inBg || role == "x-bg"
                                val hasChildSpan = (0 until el.childNodes.length).any { idx ->
                                    val n = el.childNodes.item(idx) as? org.w3c.dom.Element
                                    (n?.localName ?: n?.tagName?.substringAfter(':'))?.equals("span", ignoreCase = true) == true
                                }
                                if (hasChildSpan) {
                                    walk(el, isBg)
                                } else {
                                    val sBegin = parseTimeMs(el.getAttribute("begin"))
                                    val sEnd = parseTimeMs(el.getAttribute("end"))
                                    val raw = el.textContent.orEmpty()
                                    val txt = if (isBg) stripBgParens(raw) else raw
                                    if (txt.isNotEmpty()) {
                                        if (sBegin != null && sEnd != null) {
                                            val syl = TimedSyllable(sBegin, maxOf(sBegin, sEnd), txt)
                                            if (isBg) pBgWords += syl else pWords += syl
                                        }
                                        if (!isBg) pText.append(txt)
                                    }
                                }
                            } else {
                                walk(el, inBg)
                            }
                        }
                    }
                }
            }

            walk(p, false)
            val lineText = pText.toString().trim()
            if (lineText.isNotEmpty() || pBgWords.isNotEmpty()) {
                parsedLines += TimedLyricLine(
                    startMs = pBegin,
                    endMs = maxOf(pBegin, pEnd),
                    text = lineText,
                    words = pWords,
                    background = pBgWords,
                    isInstrumental = isInstrumentalText(lineText),
                )
                lineAgents += pAgent
            }
        }
        return assignDuetSides(parsedLines.sortedBy { it.startMs }, lineAgents, groupAgents)
    }

    private fun parseXml(xml: String): List<TimedLyricLine> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }

        val groupAgents = mutableSetOf<String>()
        val parsedLines = mutableListOf<TimedLyricLine>()
        val lineAgents = mutableListOf<String?>()

        var eventType = parser.eventType
        var inP = false
        var pBegin: Long? = null
        var pEnd: Long? = null
        var pAgent: String? = null
        val pText = StringBuilder()
        val pWords = mutableListOf<TimedSyllable>()
        val pBgWords = mutableListOf<TimedSyllable>()
        val pTranslation = StringBuilder()
        val pRomanization = StringBuilder()

        val spanStack = ArrayDeque<SpanFrame>()

        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val local = parser.name?.substringAfter(':') ?: ""
                    when (local) {
                        "agent" -> {
                            val id = attrByLocal(parser, "id")
                            val type = attrByLocal(parser, "type")
                            if (id != null && type == "group") groupAgents += id
                        }
                        "p" -> {
                            inP = true
                            pBegin = parseTimeMs(attrByLocal(parser, "begin"))
                            pEnd = parseTimeMs(attrByLocal(parser, "end"))
                            pAgent = attrByLocal(parser, "agent")
                            pText.clear()
                            pWords.clear()
                            pBgWords.clear()
                            pTranslation.clear()
                            pRomanization.clear()
                            spanStack.clear()
                        }
                        "span" -> if (inP) {
                            spanStack.lastOrNull()?.hasChildSpan = true
                            val role = attrByLocal(parser, "role")
                            val parentBg = spanStack.lastOrNull()?.isBg == true
                            val parentRole = spanStack.lastOrNull()?.role
                            val effectiveRole = role ?: parentRole
                            val isBg = parentBg || role == "x-bg"
                            spanStack.addLast(
                                SpanFrame(
                                    begin = parseTimeMs(attrByLocal(parser, "begin")),
                                    end = parseTimeMs(attrByLocal(parser, "end")),
                                    isBg = isBg,
                                    role = effectiveRole,
                                )
                            )
                        }
                    }
                }
                XmlPullParser.TEXT -> if (inP) {
                    val txt = parser.text.orEmpty()
                    val top = spanStack.lastOrNull()
                    if (top != null) {
                        if (top.role == "x-translation" || top.role == "x-roman") {
                            top.text.append(txt)
                        } else if (!top.hasChildSpan && top.begin != null) {
                            top.text.append(txt)
                        } else if (txt.isNotEmpty() && txt.first().isWhitespace()) {
                            // Whitespace text following a closed child <span> marks a word boundary
                            val target = if (top.isBg) pBgWords else pWords
                            appendTrailingSpace(target)
                        }
                    } else {
                        if (txt.isNotEmpty() && txt.first().isWhitespace()) {
                            appendTrailingSpace(pWords)
                        }
                        pText.append(txt)
                    }
                }
                XmlPullParser.END_TAG -> {
                    val local = parser.name?.substringAfter(':') ?: ""
                    when (local) {
                        "span" -> if (inP && spanStack.isNotEmpty()) {
                            val frame = spanStack.removeLast()
                            val rawText = frame.text.toString()
                            when (frame.role) {
                                "x-translation" -> {
                                    if (rawText.isNotBlank()) {
                                        if (pTranslation.isNotEmpty()) pTranslation.append(' ')
                                        pTranslation.append(rawText.trim())
                                    }
                                }
                                "x-roman" -> {
                                    if (rawText.isNotBlank()) {
                                        if (pRomanization.isNotEmpty()) pRomanization.append(' ')
                                        pRomanization.append(rawText.trim())
                                    }
                                }
                                else -> if (!frame.hasChildSpan && frame.begin != null && rawText.trim().isNotEmpty()) {
                                    val cleanText = if (frame.isBg) stripBgParens(rawText) else rawText
                                    if (cleanText.isNotEmpty()) {
                                        val sBegin = frame.begin
                                        val sEnd = maxOf(sBegin, frame.end ?: sBegin)
                                        val syl = TimedSyllable(sBegin, sEnd, cleanText)
                                        if (frame.isBg) pBgWords += syl else pWords += syl
                                    }
                                }
                            }
                        }
                        "p" -> if (inP) {
                            inP = false
                            val startMs = pBegin ?: pWords.firstOrNull()?.startMs ?: 0L
                            val maxChildEnd = maxOf(
                                pEnd ?: 0L,
                                pWords.maxOfOrNull { it.endMs } ?: 0L,
                                pBgWords.maxOfOrNull { it.endMs } ?: 0L,
                            )
                            val endMs = maxOf(startMs, if (maxChildEnd > 0L) maxChildEnd else startMs + 5_000L)
                            val finalText = if (pWords.isNotEmpty()) {
                                pWords.joinToString("") { it.text }.trim()
                            } else {
                                pText.toString().replace(Regex("\\s+"), " ").trim()
                            }
                            if (finalText.isNotEmpty() || pBgWords.isNotEmpty()) {
                                parsedLines += TimedLyricLine(
                                    startMs = startMs,
                                    endMs = endMs,
                                    text = finalText,
                                    words = pWords.toList(),
                                    background = pBgWords.toList(),
                                    translation = pTranslation.toString().trim().takeIf { it.isNotEmpty() },
                                    romanization = pRomanization.toString().trim().takeIf { it.isNotEmpty() },
                                    isInstrumental = isInstrumentalText(finalText),
                                )
                                lineAgents += pAgent
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        if (parsedLines.isEmpty()) return emptyList()
        val withDuets = assignDuetSides(parsedLines, lineAgents, groupAgents)
        return withDuets.withIndex()
            .sortedWith(compareBy<IndexedValue<TimedLyricLine>> { it.value.startMs }.thenBy { it.index })
            .map { it.value }
    }

    private fun appendTrailingSpace(target: MutableList<TimedSyllable>) {
        if (target.isNotEmpty() && !target.last().text.endsWith(" ")) {
            val last = target.removeAt(target.lastIndex)
            target.add(last.copy(text = last.text + " "))
        }
    }

    private fun stripBgParens(text: String): String =
        text.replace(Regex("""^\(|\)(?=\s*$)"""), "")

    private fun attrByLocal(parser: XmlPullParser, localName: String): String? {
        for (i in 0 until parser.attributeCount) {
            if (parser.getAttributeName(i).substringAfter(':') == localName) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }

    fun parseTimeMs(raw: String?): Long? {
        val s = raw?.trim()?.lowercase() ?: return null
        if (s.isEmpty()) return null
        unitRegex.matchEntire(s)?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull() ?: return null
            return when (m.groupValues[2]) {
                "ms" -> v.roundToLong()
                "s" -> (v * 1000.0).roundToLong()
                "m" -> (v * 60_000.0).roundToLong()
                "h" -> (v * 3_600_000.0).roundToLong()
                else -> null
            }
        }
        clockRegex.matchEntire(s)?.let { m ->
            val hours = m.groupValues[1].toLongOrNull() ?: 0L
            val minutes = m.groupValues[2].toLongOrNull() ?: 0L
            val seconds = m.groupValues[3].toDoubleOrNull() ?: 0.0
            return hours * 3_600_000L + minutes * 60_000L + (seconds * 1000.0).roundToLong()
        }
        return s.toDoubleOrNull()?.let { (it * 1000.0).roundToLong() }
    }
}

/**
 * Parser #4 & #5: Chinese karaoke formats:
 * - KRC (KuGou): `[startMs,durMs]<offsetMs,durMs,0>word...` (+ Base64+XOR+zlib decode)
 * - YRC (NetEase): `[startMs,durMs](startMs,durMs,0)word...`
 */
object KrcLyricsParser {
    private val krcXorKey = byteArrayOf(64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45, 206.toByte(), 210.toByte(), 110, 105)
    private val krcLineRegex = Regex("""^\[(\d+),(\d+)](.*)$""")
    private val krcWordRegex = Regex("""<(\d+),(\d+),\d+>([^<]*)""")
    private val yrcWordRegex = Regex("""\((\d+),(\d+),\d+\)([^()]*)""")
    private val latinEnd = Regex("""[A-Za-z0-9',.!?]$""")
    private val latinStart = Regex("""^[A-Za-z0-9]""")

    fun decodeKrcBase64(base64Content: String): String? = runCatching {
        val raw = Base64.decode(base64Content, Base64.DEFAULT)
        if (raw.size <= 4) return null
        val payload = ByteArray(raw.size - 4)
        for (i in payload.indices) {
            payload[i] = (raw[i + 4].toInt() xor krcXorKey[i % krcXorKey.size].toInt()).toByte()
        }
        InflaterInputStream(ByteArrayInputStream(payload)).use { it.readBytes().toString(Charsets.UTF_8) }
    }.getOrNull()

    fun parseKrc(krc: String): List<TimedLyricLine> {
        val out = mutableListOf<TimedLyricLine>()
        for (rawLine in krc.lineSequence()) {
            val m = krcLineRegex.matchEntire(rawLine.trim()) ?: continue
            val start = m.groupValues[1].toLongOrNull() ?: continue
            val dur = m.groupValues[2].toLongOrNull() ?: 0L
            val body = m.groupValues[3]
            val words = mutableListOf<TimedSyllable>()
            for (wm in krcWordRegex.findAll(body)) {
                val off = wm.groupValues[1].toLongOrNull() ?: 0L
                val wDur = wm.groupValues[2].toLongOrNull() ?: 0L
                val text = wm.groupValues[3]
                if (text.isEmpty()) continue
                if (text.isBlank()) {
                    if (words.isNotEmpty() && !words.last().text.endsWith(" ")) {
                        val last = words.removeAt(words.lastIndex)
                        words.add(last.copy(text = last.text + " "))
                    }
                } else {
                    words.add(TimedSyllable(start + off, start + off + wDur, text))
                }
            }
            val lineText = if (words.isEmpty()) body.trim() else words.joinToString("") { it.text }.trim()
            if (lineText.isNotEmpty()) {
                out += TimedLyricLine(
                    startMs = start,
                    endMs = start + dur,
                    text = lineText,
                    words = words,
                    isInstrumental = isInstrumentalText(lineText),
                )
            }
        }
        return out.sortedBy { it.startMs }
    }

    fun parseYrc(yrc: String): List<TimedLyricLine> {
        val out = mutableListOf<TimedLyricLine>()
        for (rawLine in yrc.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("{")) continue
            val m = krcLineRegex.matchEntire(trimmed) ?: continue
            val start = m.groupValues[1].toLongOrNull() ?: continue
            val dur = m.groupValues[2].toLongOrNull() ?: 0L
            val body = m.groupValues[3]
            val words = mutableListOf<TimedSyllable>()
            for (wm in yrcWordRegex.findAll(body)) {
                val wStart = wm.groupValues[1].toLongOrNull() ?: start
                val wDur = wm.groupValues[2].toLongOrNull() ?: 0L
                val text = wm.groupValues[3]
                if (text.isEmpty()) continue
                if (text.isBlank()) {
                    if (words.isNotEmpty() && !words.last().text.endsWith(" ")) {
                        val last = words.removeAt(words.lastIndex)
                        words.add(last.copy(text = last.text + " "))
                    }
                } else {
                    if (words.isNotEmpty() &&
                        latinEnd.containsMatchIn(words.last().text) &&
                        latinStart.containsMatchIn(text)
                    ) {
                        val last = words.removeAt(words.lastIndex)
                        words.add(last.copy(text = last.text + " "))
                    }
                    words.add(TimedSyllable(wStart, wStart + wDur, text))
                }
            }
            val lineText = if (words.isEmpty()) body.trim() else words.joinToString("") { it.text }.trim()
            if (lineText.isNotEmpty()) {
                out += TimedLyricLine(
                    startMs = start,
                    endMs = start + dur,
                    text = lineText,
                    words = words,
                    isInstrumental = isInstrumentalText(lineText),
                )
            }
        }
        return out.sortedBy { it.startMs }
    }
}

/**
 * Parser #6: QQ Music QRC word-synced lyrics.
 * Supports both XML-wrapped `<QrcInfos><LyricInfo><Lyric_1 LyricContent="..."/></LyricInfo></QrcInfos>`
 * and plain QRC lines `[startMs,durMs]word(wStartMs,wDurMs)...`.
 */
object QrcLyricsParser {
    private val lineRegex = Regex("""^\[(\d+),(\d+)](.*)$""")
    private val wordRegex = Regex("""([^(]*)\((\d+),(\d+)\)""")
    private val offsetRegex = Regex("""^\[offset:([+-]?\d+)]$""", RegexOption.IGNORE_CASE)
    private val xmlAttrRegex = Regex("""LyricContent="([^"]*)"""")

    fun parse(raw: String): List<TimedLyricLine> {
        val content = extractQrcBody(raw)
        if (content.isBlank()) return emptyList()

        var offsetMs = 0L
        val out = mutableListOf<TimedLyricLine>()
        for (rawLine in content.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            offsetRegex.matchEntire(trimmed)?.let {
                offsetMs = it.groupValues[1].toLongOrNull() ?: 0L
                return@let
            }
            val m = lineRegex.matchEntire(trimmed) ?: continue
            val start = ((m.groupValues[1].toLongOrNull() ?: continue) - offsetMs).coerceAtLeast(0L)
            val dur = m.groupValues[2].toLongOrNull() ?: 0L
            val body = m.groupValues[3]

            val words = mutableListOf<TimedSyllable>()
            for (wm in wordRegex.findAll(body)) {
                val txt = wm.groupValues[1]
                val wStart = ((wm.groupValues[2].toLongOrNull() ?: start) - offsetMs).coerceAtLeast(0L)
                val wDur = wm.groupValues[3].toLongOrNull() ?: 0L
                if (txt.isEmpty()) continue
                if (txt.isBlank()) {
                    if (words.isNotEmpty() && !words.last().text.endsWith(" ")) {
                        val last = words.removeAt(words.lastIndex)
                        words.add(last.copy(text = last.text + " "))
                    }
                } else {
                    words += TimedSyllable(wStart, wStart + wDur, txt)
                }
            }

            val lineText = if (words.isEmpty()) body.trim() else words.joinToString("") { it.text }.trim()
            if (lineText.isNotEmpty()) {
                out += TimedLyricLine(
                    startMs = start,
                    endMs = start + dur,
                    text = lineText,
                    words = words,
                    isInstrumental = isInstrumentalText(lineText),
                )
            }
        }
        return out.sortedBy { it.startMs }
    }

    private fun extractQrcBody(raw: String): String {
        if (!raw.contains("<QrcInfos", ignoreCase = true) && !raw.contains("LyricContent=", ignoreCase = true)) {
            return raw
        }
        val m = xmlAttrRegex.find(raw) ?: return raw
        return m.groupValues[1]
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("&#10;", "\n")
            .replace("&#13;", "")
    }
}

/**
 * Parser #7: Musixmatch Richsync JSON array.
 */
object RichsyncLyricsParser {
    fun parse(jsonBody: String, json: Json): List<TimedLyricLine> {
        val arr = runCatching { json.parseToJsonElement(jsonBody).jsonArray }.getOrNull() ?: return emptyList()
        val out = mutableListOf<TimedLyricLine>()
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val ts = ((obj["ts"]?.jsonPrimitive?.doubleOrNull) ?: continue) * 1000.0
            val te = ((obj["te"]?.jsonPrimitive?.doubleOrNull) ?: (ts / 1000.0)) * 1000.0
            val startMs = ts.roundToLong()
            val endMs = te.roundToLong()
            val chunks = obj["l"] as? JsonArray
            val words = mutableListOf<TimedSyllable>()
            if (chunks != null && chunks.isNotEmpty()) {
                val raw = chunks.mapNotNull { c ->
                    val co = c as? JsonObject ?: return@mapNotNull null
                    val ch = co["c"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    val off = ((co["o"]?.jsonPrimitive?.doubleOrNull) ?: 0.0) * 1000.0
                    (startMs + off.roundToLong()) to ch
                }
                for (i in raw.indices) {
                    val (wStart, text) = raw[i]
                    val wEnd = if (i < raw.lastIndex) raw[i + 1].first else endMs
                    if (text.isBlank()) {
                        if (words.isNotEmpty() && !words.last().text.endsWith(" ")) {
                            val last = words.removeAt(words.lastIndex)
                            words.add(last.copy(text = last.text + " "))
                        }
                    } else {
                        words.add(TimedSyllable(wStart, maxOf(wStart, wEnd), text))
                    }
                }
            }
            val lineText = if (words.isEmpty()) {
                obj["x"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            } else {
                words.joinToString("") { it.text }.trim()
            }
            if (lineText.isNotEmpty()) {
                out += TimedLyricLine(
                    startMs = startMs,
                    endMs = maxOf(startMs, endMs),
                    text = lineText,
                    words = words,
                    isInstrumental = isInstrumentalText(lineText),
                )
            }
        }
        return out.sortedBy { it.startMs }
    }
}

object KpoeLyricsParser {
    fun parse(root: JsonObject): List<TimedLyricLine> {
        val type = root["type"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: ""
        val dataObj = root["data"] as? JsonObject
        val lyricsArr = (root["lyrics"] as? JsonArray)
            ?: (dataObj?.get("lyrics") as? JsonArray)
            ?: (root["data"] as? JsonArray)
            ?: return emptyList()

        val metadata = (root["metadata"] as? JsonObject) ?: (dataObj?.get("metadata") as? JsonObject)
        val groupAgents = mutableSetOf<String>()
        (metadata?.get("agents") as? JsonObject)?.forEach { (key, value) ->
            val obj = value as? JsonObject ?: return@forEach
            if (obj["type"]?.jsonPrimitive?.contentOrNull == "group") {
                groupAgents += key
                obj["alias"]?.jsonPrimitive?.contentOrNull?.let { groupAgents += it }
            }
        }

        val lines = mutableListOf<TimedLyricLine>()
        val singers = mutableListOf<String?>()

        for (el in lyricsArr) {
            val obj = el as? JsonObject ?: continue
            val startMs = parseNumMs(obj["time"]) ?: continue
            val durMs = parseNumMs(obj["duration"]) ?: 0L
            val endMs = parseNumMs(obj["endTime"]) ?: (startMs + durMs)
            val text = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val sylArr = (obj["syllabus"] as? JsonArray) ?: (obj["words"] as? JsonArray)

            val mainWords = mutableListOf<TimedSyllable>()
            val bgWords = mutableListOf<TimedSyllable>()
            if (type != "line" && sylArr != null) {
                val validSyls = sylArr.mapNotNull { it as? JsonObject }
                for (sObj in validSyls) {
                    val wText = sObj["text"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() } ?: continue
                    val wStart = parseNumMs(sObj["time"]) ?: startMs
                    val wDur = parseNumMs(sObj["duration"]) ?: 0L
                    val wEnd = if (wDur == 0L && validSyls.size == 1) endMs else wStart + wDur
                    val isBg = sObj["isBackground"]?.jsonPrimitive?.booleanOrNull == true
                    val syl = TimedSyllable(wStart, maxOf(wStart, wEnd), wText)
                    if (isBg) bgWords += syl else mainWords += syl
                }
            }

            val useWords = if (mainWords.size > 1) mainWords else emptyList()
            val lineText = if (mainWords.isNotEmpty()) mainWords.joinToString("") { it.text }.trim() else text.trim()
            if (lineText.isEmpty() && bgWords.isEmpty()) continue

            val singer = (obj["element"] as? JsonObject)?.get("singer")?.jsonPrimitive?.contentOrNull
            val translation = obj["translation"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            val romanization = (obj["romanization"] ?: obj["transliteration"])?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

            lines += TimedLyricLine(
                startMs = startMs,
                endMs = maxOf(startMs, endMs),
                text = lineText,
                words = useWords,
                background = bgWords,
                translation = translation,
                romanization = romanization,
                isInstrumental = isInstrumentalText(lineText),
            )
            singers += singer
        }
        return assignDuetSides(lines.sortedBy { it.startMs }, singers, groupAgents)
    }

    private fun parseNumMs(el: JsonElement?): Long? {
        val prim = el?.jsonPrimitive ?: return null
        val raw = prim.contentOrNull ?: return null
        return if (raw.contains('.')) {
            raw.toDoubleOrNull()?.let { (it * 1000.0).roundToLong() }
        } else {
            raw.toLongOrNull()
        }
    }
}

object LyricifyLyricsParser {
    private val lineSpanRegex = Regex("""^\[(\d+),(\d+)](.*)$""")
    private val singerPrefixRegex = Regex("""^\[\d+]""")
    private val wordPairRegex = Regex("""([^(]+)\((\d+),(\d+)\)""")

    fun parse(raw: String, offsetMs: Long = 0L): List<TimedLyricLine> {
        val isSyllable = raw.contains("[type:LyricifySyllable]", ignoreCase = true)
        val out = mutableListOf<TimedLyricLine>()
        for (line in raw.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("[type:", ignoreCase = true)) continue
            if (!isSyllable) {
                val m = lineSpanRegex.matchEntire(trimmed) ?: continue
                val start = ((m.groupValues[1].toLongOrNull() ?: continue) + offsetMs).coerceAtLeast(0L)
                val end = ((m.groupValues[2].toLongOrNull() ?: start) + offsetMs).coerceAtLeast(start)
                val body = m.groupValues[3].trim()
                if (body.isNotEmpty()) {
                    out += TimedLyricLine(start, end, body, isInstrumental = isInstrumentalText(body))
                }
            } else {
                val body = trimmed.replace(singerPrefixRegex, "")
                val words = wordPairRegex.findAll(body).mapNotNull { wm ->
                    val txt = wm.groupValues[1]
                    val start = ((wm.groupValues[2].toLongOrNull() ?: return@mapNotNull null) + offsetMs).coerceAtLeast(0L)
                    val dur = wm.groupValues[3].toLongOrNull() ?: 0L
                    TimedSyllable(start, start + dur, txt)
                }.toList()
                if (words.isNotEmpty()) {
                    val lineText = words.joinToString("") { it.text }.trim()
                    out += TimedLyricLine(
                        startMs = words.first().startMs,
                        endMs = words.last().endMs,
                        text = lineText,
                        words = words,
                        isInstrumental = isInstrumentalText(lineText),
                    )
                }
            }
        }
        return out.sortedBy { it.startMs }
    }
}

/**
 * Auto-detects any of the 7+ supported lyrics formats (TTML, QRC, KRC, YRC,
 * Richsync, KPoe JSON, Lyricify, Enhanced LRC, Standard LRC) or plain text.
 */
object LyricsParserDispatcher {
    fun parse(raw: String, json: Json): List<TimedLyricLine> {
        val cleaned = LrcLyricsParser.stripTags(raw).orEmpty()
        if (cleaned.isBlank()) return emptyList()
        val trimmed = cleaned.trimStart()

        return when {
            trimmed.startsWith("<tt", ignoreCase = true) || trimmed.contains("<tt", ignoreCase = true) ->
                TtmlLyricsParser.parse(cleaned)
            trimmed.contains("<QrcInfos", ignoreCase = true) || trimmed.contains("LyricContent=", ignoreCase = true) ->
                QrcLyricsParser.parse(cleaned)
            trimmed.startsWith("[") && trimmed.contains("<") && Regex("""^\[\d+,\d+]""").containsMatchIn(trimmed) ->
                KrcLyricsParser.parseKrc(cleaned)
            trimmed.startsWith("[") && Regex("""^\[\d+,\d+]\(\d+,\d+,\d+\)""").containsMatchIn(trimmed) ->
                KrcLyricsParser.parseYrc(cleaned)
            trimmed.contains("[type:Lyricify", ignoreCase = true) ->
                LyricifyLyricsParser.parse(cleaned)
            trimmed.startsWith("[") && Regex("""^\[\d+,\d+].*\(\d+,\d+\)""").containsMatchIn(trimmed) ->
                QrcLyricsParser.parse(cleaned)
            trimmed.startsWith("[") && trimmed.contains("\"ts\"") ->
                RichsyncLyricsParser.parse(cleaned, json)
            trimmed.startsWith("{") ->
                runCatching { KpoeLyricsParser.parse(json.parseToJsonElement(cleaned).jsonObject) }.getOrDefault(emptyList())
            Regex("""\[\d+:\d+[.:]\d+]""").containsMatchIn(cleaned) ->
                LrcLyricsParser.parse(cleaned)
            else -> cleaned.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { TimedLyricLine(0L, 0L, it, isInstrumental = isInstrumentalText(it)) }
        }
    }
}

/**
 * Reads the binary ID3v2 `SYLT` / `SLT` frame from an MP3 file (including
 * unsynchronisation reversal, extended headers, UTF-16 BOMs, and word-timed
 * newline grouping) before falling back to `USLT` / `FieldKey.LYRICS`.
 */
object Id3SyltReader {
    private const val MAX_TAG_BYTES = 32 * 1024 * 1024

    fun readFileAsLrc(file: File): String? {
        val lines = readFromFile(file)
        if (lines.isEmpty()) return null
        return TimedLrcWriter.write(lines).takeIf { it.isNotBlank() }
    }

    fun readFromFile(file: File): List<TimedLyricLine> = runCatching<List<TimedLyricLine>> {
        if (!file.exists() || !file.canRead()) return emptyList()
        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() < 10L) return emptyList()
            val header = ByteArray(10)
            raf.readFully(header)
            if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
                return emptyList()
            }
            val size = syncSafeInt(header, 6)
            if (size <= 0 || size > MAX_TAG_BYTES) return emptyList()
            val readLen = minOf(size.toLong(), raf.length() - 10L).toInt()
            val tagBytes = ByteArray(10 + readLen)
            System.arraycopy(header, 0, tagBytes, 0, 10)
            raf.readFully(tagBytes, 10, readLen)
            fromTagBytes(tagBytes)
        }
    }.getOrDefault(emptyList())

    fun fromTagBytes(tag: ByteArray): List<TimedLyricLine> {
        if (tag.size < 10 || tag[0] != 'I'.code.toByte() || tag[1] != 'D'.code.toByte() || tag[2] != '3'.code.toByte()) {
            return emptyList()
        }
        val major = tag[3].toInt() and 0xFF
        if (major !in 2..4) return emptyList()
        val flags = tag[5].toInt() and 0xFF
        val tagUnsync = (flags and 0x80) != 0
        val tagSize = syncSafeInt(tag, 6)
        val rawEnd = minOf(tag.size, 10 + tagSize)
        var data = tag.copyOfRange(10, rawEnd)
        if (tagUnsync && major < 4) {
            data = resync(data)
        }

        var pos = 0
        if ((flags and 0x40) != 0) {
            if (major == 2 || data.size < 4) return emptyList()
            pos = if (major == 3) 4 + bigEndianInt(data, 0) else syncSafeInt(data, 0)
            if (pos < 0 || pos > data.size) return emptyList()
        }

        val idLen = if (major == 2) 3 else 4
        val headerLen = if (major == 2) 6 else 10
        val wantedId = if (major == 2) "SLT" else "SYLT"

        var fallback: List<TimedLyricLine>? = null
        while (pos + headerLen <= data.size) {
            if (data[pos].toInt() == 0) break // padding
            val frameId = String(data, pos, idLen, Charsets.ISO_8859_1)
            val frameSize = when (major) {
                2 -> ((data[pos + 3].toInt() and 0xFF) shl 16) or
                    ((data[pos + 4].toInt() and 0xFF) shl 8) or
                    (data[pos + 5].toInt() and 0xFF)
                3 -> bigEndianInt(data, pos + 4)
                else -> syncSafeInt(data, pos + 4)
            }
            val formatFlags = if (major == 2) 0 else (data[pos + 9].toInt() and 0xFF)
            val start = pos + headerLen
            val end = start + frameSize
            if (frameSize <= 0 || end > data.size) break
            pos = end
            if (frameId != wantedId) continue

            val body = extractFrameBody(data.copyOfRange(start, end), major, formatFlags, tagUnsync)
                ?: continue
            if (body.size < 6) continue
            if ((body[4].toInt() and 0xFF) != 2) continue // ms timestamp format only
            val contentType = body[5].toInt() and 0xFF
            if (contentType !in 0..2) continue

            val parsed = parseSyltPayload(body)
            if (parsed.isEmpty()) continue
            if (contentType == 1) return parsed
            if (fallback == null) fallback = parsed
        }
        return fallback.orEmpty()
    }

    private fun extractFrameBody(
        body: ByteArray,
        major: Int,
        formatFlags: Int,
        tagUnsync: Boolean,
    ): ByteArray? = when (major) {
        3 -> {
            if ((formatFlags and 0xC0) != 0) null // compressed / encrypted
            else if ((formatFlags and 0x20) != 0 && body.size > 1) body.copyOfRange(1, body.size)
            else body
        }
        4 -> {
            if ((formatFlags and 0x0C) != 0) null // compressed / encrypted
            else {
                var out = body
                if ((formatFlags and 0x40) != 0 && out.size > 1) out = out.copyOfRange(1, out.size)
                if ((formatFlags and 0x01) != 0 && out.size > 4) out = out.copyOfRange(4, out.size)
                if (tagUnsync || (formatFlags and 0x02) != 0) out = resync(out)
                out
            }
        }
        else -> body
    }

    private fun parseSyltPayload(data: ByteArray): List<TimedLyricLine> {
        if (data.size < 6) return emptyList()
        val encoding = data[0].toInt() and 0xFF
        if (encoding > 3) return emptyList()
        val twoByteNull = encoding == 1 || encoding == 2

        val descEnd = findNull(data, 6, twoByteNull)
        if (descEnd < 0) return emptyList()
        var idx = descEnd + if (twoByteNull) 2 else 1

        val entries = mutableListOf<Pair<Long, String>>()
        while (idx < data.size) {
            val endStr = findNull(data, idx, twoByteNull)
            if (endStr < 0) break
            val txt = decodeSyltText(data, idx, endStr, encoding).replace("\r", "")
            val stamp = endStr + if (twoByteNull) 2 else 1
            if (stamp + 4 > data.size) break
            val ts = bigEndianUInt(data, stamp)
            entries += ts to txt
            idx = stamp + 4
        }
        if (entries.isEmpty()) return emptyList()

        val hasNewlines = entries.any { it.second.contains('\n') }
        val lines = mutableListOf<TimedLyricLine>()
        if (hasNewlines) {
            val buf = StringBuilder()
            var lineStart = -1L
            fun flushLine() {
                if (lineStart >= 0L) {
                    val cleaned = buf.toString().trim()
                    if (cleaned.isNotEmpty()) {
                        lines += TimedLyricLine(lineStart, lineStart + 4_000L, cleaned, isInstrumental = isInstrumentalText(cleaned))
                    }
                }
                buf.clear()
                lineStart = -1L
            }
            for ((ts, txt) in entries) {
                val pieces = txt.split('\n')
                for (i in pieces.indices) {
                    if (i > 0) flushLine()
                    if (pieces[i].isEmpty()) continue
                    if (lineStart < 0L) lineStart = ts
                    buf.append(pieces[i])
                }
            }
            flushLine()
        } else {
            for ((ts, txt) in entries) {
                val cleaned = txt.trim()
                if (cleaned.isNotEmpty()) {
                    lines += TimedLyricLine(ts, ts + 4_000L, cleaned, isInstrumental = isInstrumentalText(cleaned))
                }
            }
        }
        return lines.mapIndexed { i, line ->
            val nextStart = if (i < lines.lastIndex) lines[i + 1].startMs else line.startMs + 4_000L
            line.copy(endMs = maxOf(line.startMs, nextStart))
        }
    }

    private fun decodeSyltText(bytes: ByteArray, start: Int, end: Int, encoding: Int): String {
        if (end <= start) return ""
        return when (encoding) {
            0 -> String(bytes, start, end - start, Charsets.ISO_8859_1)
            3 -> String(bytes, start, end - start, Charsets.UTF_8)
            else -> {
                var bigEndian = encoding == 2
                var i = start
                if (i + 2 <= end) {
                    val b0 = bytes[i].toInt() and 0xFF
                    val b1 = bytes[i + 1].toInt() and 0xFF
                    if (b0 == 0xFF && b1 == 0xFE) {
                        bigEndian = false
                        i += 2
                    } else if (b0 == 0xFE && b1 == 0xFF) {
                        bigEndian = true
                        i += 2
                    }
                }
                val charset: Charset = if (bigEndian) Charsets.UTF_16BE else Charsets.UTF_16LE
                String(bytes, i, end - i, charset)
            }
        }
    }

    private fun findNull(data: ByteArray, start: Int, twoByte: Boolean): Int {
        if (!twoByte) {
            for (i in start until data.size) {
                if (data[i].toInt() == 0) return i
            }
            return -1
        }
        var i = start
        while (i + 1 < data.size) {
            if (data[i].toInt() == 0 && data[i + 1].toInt() == 0) return i
            i += 2
        }
        return -1
    }

    private fun resync(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(bytes.size)
        var i = 0
        while (i < bytes.size) {
            out.write(bytes[i].toInt() and 0xFF)
            if ((bytes[i].toInt() and 0xFF) == 0xFF && i + 1 < bytes.size && bytes[i + 1].toInt() == 0) {
                i++
            }
            i++
        }
        return out.toByteArray()
    }

    private fun syncSafeInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0x7F) shl 21) or
            ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or
            (b[off + 3].toInt() and 0x7F)

    private fun bigEndianInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    private fun bigEndianUInt(b: ByteArray, off: Int): Long =
        bigEndianInt(b, off).toLong() and 0xFFFF_FFFFL
}
