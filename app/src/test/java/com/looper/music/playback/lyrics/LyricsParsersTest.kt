package com.looper.music.playback.lyrics

import com.looper.music.playback.LrcParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.Deflater

class LyricsParsersTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parsesStandardLrcAndPlainTextHelpers() {
        val raw = """
            [source:lrclib]
            [00:01.50]Hello world
            [00:05.00]Second line
        """.trimIndent()

        assertTrue(LrcParser.isTimed(raw))
        assertEquals("Hello world\nSecond line", LrcParser.plainText(raw))

        val lines = LrcLyricsParser.parse(raw)
        assertEquals(2, lines.size)
        assertEquals(1_500L, lines[0].startMs)
        assertEquals("Hello world", lines[0].text)
        assertEquals(5_000L, lines[1].startMs)
        assertEquals("Second line", lines[1].text)
        assertFalse(LrcParser.isTimed("Just plain lyrics\nWithout timestamps"))
    }

    @Test
    fun parsesEnhancedWordSyncedLrc() {
        val raw = "[00:01.00]<00:01.00>Hello <00:01.50>world"
        val lines = LrcLyricsParser.parse(raw)
        assertEquals(1, lines.size)
        assertTrue(lines[0].hasWordTiming)
        assertEquals(2, lines[0].words.size)
        assertEquals(1_000L, lines[0].words[0].startMs)
        assertEquals(1_500L, lines[0].words[0].endMs)
        assertEquals("Hello ", lines[0].words[0].text)
        assertEquals("world", lines[0].words[1].text)
    }

    @Test
    fun parsesLooperTaggedLrcWithWordsDuetBackgroundTranslationAndRomanization() {
        val raw = """
            [00:02.000]Hello world
            [w:0,400,6;400,500,5]
            [v:2]
            [bg:ooh]
            [w:100,300,3]
            [tr:Hola mundo]
            [ro:helo werld]
        """.trimIndent()

        val lines = LrcLyricsParser.parse(raw)
        assertEquals(1, lines.size)
        val line = lines[0]
        assertEquals(2_000L, line.startMs)
        assertEquals("Hello world", line.text)
        assertTrue(line.isOppositeSide)
        assertEquals(2, line.words.size)
        assertEquals(2_000L, line.words[0].startMs)
        assertEquals(2_400L, line.words[0].endMs)
        assertEquals("Hello ", line.words[0].text)
        assertEquals("world", line.words[1].text)
        assertEquals(1, line.background.size)
        assertEquals("ooh", line.backgroundText)
        assertEquals("Hola mundo", line.translation)
        assertEquals("helo werld", line.romanization)

        val roundTrip = TimedLrcWriter.write(lines)
        assertTrue(roundTrip.contains("[v:2]"))
        assertTrue(roundTrip.contains("[bg:ooh]"))
        assertTrue(roundTrip.contains("[tr:Hola mundo]"))
        assertTrue(roundTrip.contains("[ro:helo werld]"))
    }

    @Test
    fun parsesTtmlWithSyllablesBackgroundAndDuetAgents() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <head>
                <metadata>
                  <ttm:agent type="person" xml:id="v1"/>
                  <ttm:agent type="person" xml:id="v2"/>
                </metadata>
              </head>
              <body>
                <div>
                  <p begin="00:01.000" end="00:03.000" ttm:agent="v1">
                    <span begin="00:01.000" end="00:01.500">Hel</span><span begin="00:01.500" end="00:02.000">lo</span>
                    <span begin="00:02.000" end="00:03.000">world</span>
                    <span ttm:role="x-bg"><span begin="00:02.200" end="00:02.800">(yeah)</span></span>
                  </p>
                  <p begin="00:04.000" end="00:06.000" ttm:agent="v2">
                    <span begin="00:04.000" end="00:05.000">Reply</span>
                  </p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val lines = TtmlLyricsParser.parse(ttml)
        assertEquals(2, lines.size)
        assertFalse(lines[0].isOppositeSide)
        assertTrue(lines[1].isOppositeSide)
        assertTrue(lines[0].hasWordTiming)
        assertEquals(1_000L, lines[0].startMs)
        assertTrue(lines[0].text.contains("Hello"))
        assertTrue(lines[0].backgroundText.contains("yeah"))
    }

    @Test
    fun parsesKrcAndYrcFormats() {
        val krc = "[1000,2000]<0,500,0>Hel<500,500,0>lo <1000,1000,0>world"
        val krcLines = KrcLyricsParser.parseKrc(krc)
        assertEquals(1, krcLines.size)
        assertEquals(1_000L, krcLines[0].startMs)
        assertEquals(3_000L, krcLines[0].endMs)
        assertEquals(3, krcLines[0].words.size)
        assertEquals("Hello world", krcLines[0].text)

        val yrc = "[1000,2000](1000,500,0)Hello(1500,1000,0)world"
        val yrcLines = KrcLyricsParser.parseYrc(yrc)
        assertEquals(1, yrcLines.size)
        assertEquals("Hello world", yrcLines[0].text)
        assertEquals(2, yrcLines[0].words.size)
        assertEquals(1_000L, yrcLines[0].words[0].startMs)
        assertEquals(1_500L, yrcLines[0].words[1].startMs)
    }

    @Test
    fun parsesQrcFormat() {
        val qrc = """
            <QrcInfos>
              <LyricInfo>
                <Lyric_1 LyricContent="[1000,2000]Hel(1000,400)lo (1400,600)world(2000,500)"/>
              </LyricInfo>
            </QrcInfos>
        """.trimIndent()

        val lines = QrcLyricsParser.parse(qrc)
        assertEquals(1, lines.size)
        assertEquals(1_000L, lines[0].startMs)
        assertEquals(3_000L, lines[0].endMs)
        assertTrue(lines[0].hasWordTiming)
        assertTrue(lines[0].text.contains("Hello"))
    }

    @Test
    fun parsesRichsyncJsonFormat() {
        val richsyncJson = """
            [
              {
                "ts": 1.5,
                "te": 4.0,
                "l": [
                  {"c": "Hello", "o": 0.0},
                  {"c": " ", "o": 0.5},
                  {"c": "world", "o": 0.6}
                ],
                "x": "Hello world"
              }
            ]
        """.trimIndent()

        val lines = RichsyncLyricsParser.parse(richsyncJson, json)
        assertEquals(1, lines.size)
        assertEquals(1_500L, lines[0].startMs)
        assertEquals(4_000L, lines[0].endMs)
        assertEquals("Hello world", lines[0].text)
        assertEquals(2, lines[0].words.size)
    }

    @Test
    fun parsesKpoeJsonFormat() {
        val kpoeJson = """
            {
              "type": "Word",
              "lyrics": [
                {
                  "time": 1000,
                  "duration": 2000,
                  "text": "Hello world",
                  "syllabus": [
                    {"time": 1000, "duration": 800, "text": "Hello "},
                    {"time": 1800, "duration": 1200, "text": "world"}
                  ],
                  "translation": "Hola mundo",
                  "element": {"singer": "v1"}
                }
              ]
            }
        """.trimIndent()

        val root = json.parseToJsonElement(kpoeJson).jsonObject
        val lines = KpoeLyricsParser.parse(root)
        assertEquals(1, lines.size)
        assertEquals(1_000L, lines[0].startMs)
        assertEquals(3_000L, lines[0].endMs)
        assertEquals("Hello world", lines[0].text)
        assertEquals(2, lines[0].words.size)
        assertEquals("Hola mundo", lines[0].translation)
    }

    @Test
    fun parsesLyricifySyllableFormat() {
        val raw = """
            [type:LyricifySyllable]
            [1]Hel(1000,400)lo (1400,200)world(1600,500)
        """.trimIndent()

        val lines = LyricifyLyricsParser.parse(raw)
        assertEquals(1, lines.size)
        assertEquals(1_000L, lines[0].startMs)
        assertEquals(2_100L, lines[0].endMs)
        assertEquals("Hello world", lines[0].text)
        assertEquals(3, lines[0].words.size)
    }

    @Test
    fun readsId3v2SyltFrame() {
        // Build a minimal ID3v2.3 tag with a SYLT frame (ISO-8859-1, ms timestamp format=2, contentType=1)
        val payload = ByteArrayOutputStream().apply {
            write(0x00) // encoding: ISO-8859-1
            write("eng".toByteArray(Charsets.ISO_8859_1)) // language
            write(0x02) // timestamp format: milliseconds
            write(0x01) // content type: lyrics
            write(0x00) // empty content descriptor
            // Event 1: "Hello " at 1000ms
            write("Hello ".toByteArray(Charsets.ISO_8859_1))
            write(0x00)
            write(ByteBuffer.allocate(4).putInt(1000).array())
            // Event 2: "world\n" at 1500ms
            write("world\n".toByteArray(Charsets.ISO_8859_1))
            write(0x00)
            write(ByteBuffer.allocate(4).putInt(1500).array())
        }.toByteArray()

        val frameHeader = ByteArrayOutputStream().apply {
            write("SYLT".toByteArray(Charsets.ISO_8859_1))
            write(ByteBuffer.allocate(4).putInt(payload.size).array())
            write(byteArrayOf(0x00, 0x00)) // flags
        }.toByteArray()

        val tagBodySize = frameHeader.size + payload.size
        // Sync-safe 28-bit integer for tag header
        val syncSafe = byteArrayOf(
            ((tagBodySize shr 21) and 0x7F).toByte(),
            ((tagBodySize shr 14) and 0x7F).toByte(),
            ((tagBodySize shr 7) and 0x7F).toByte(),
            (tagBodySize and 0x7F).toByte(),
        )

        val tag = ByteArrayOutputStream().apply {
            write("ID3".toByteArray(Charsets.ISO_8859_1))
            write(byteArrayOf(0x03, 0x00, 0x00)) // v2.3, flags=0
            write(syncSafe)
            write(frameHeader)
            write(payload)
        }.toByteArray()

        val lines = Id3SyltReader.fromTagBytes(tag)
        assertEquals(1, lines.size)
        assertEquals(1_000L, lines[0].startMs)
        assertEquals("Hello world", lines[0].text)
    }

    @Test
    fun dispatcherAutoDetectsFormats() {
        val lrcLines = LyricsParserDispatcher.parse("[00:05.00]Line one", json)
        assertEquals(1, lrcLines.size)
        assertEquals(5_000L, lrcLines[0].startMs)

        val plainLines = LyricsParserDispatcher.parse("Line A\nLine B", json)
        assertEquals(2, plainLines.size)
        assertEquals("Line A", plainLines[0].text)
    }

    @Test
    fun providerInfoAndOrderWorkCorrectly() {
        assertEquals(21, LyricsProviderInfo.all.size)
        assertEquals("LRC.RED", LyricsProviderInfo.defaultOrder.first())
        assertEquals("LYRICSOVH", LyricsProviderInfo.defaultOrder.last())
        assertEquals(4, LyricsProviderInfo.of("amll")?.bestLevel)
        assertEquals(1, LyricsProviderInfo.of("GENIUS")?.bestLevel)

        val custom = LyricsProviderInfo.order(listOf("LRCLIB", "UNKNOWN_ID", "GENIUS"))
        assertTrue(custom.indexOf("LRCLIB") < custom.indexOf("GENIUS"))
        assertFalse(custom.contains("UNKNOWN_ID"))
        assertEquals(21, custom.size)
    }

    @Test
    fun lrclibSelectionRespectsDurationTolerance() {
        val rows: List<JsonObject> = listOf(
            buildJsonObject {
                put("duration", 240.0)
                put("syncedLyrics", "[00:10.00]Wrong length")
                put("plainLyrics", "Wrong length")
            },
            buildJsonObject {
                put("duration", 182.0)
                put("syncedLyrics", "[00:05.00]Right length")
                put("plainLyrics", "Right length")
            },
        )

        val matched = LyricsService.pickLrcLibResult(rows, 180)
        assertNotNull(matched)
        assertEquals("[00:05.00]Right length", matched?.syncedLyrics)

        val mismatchedOnly = listOf(rows.first())
        val fallbackPlain = LyricsService.pickLrcLibResult(mismatchedOnly, 180)
        assertNotNull(fallbackPlain)
        assertNull(fallbackPlain?.syncedLyrics)
        assertEquals("Wrong length", fallbackPlain?.plainLyrics)
    }

    @Test
    fun lyricsSelectionCapsAtSixLinesAndTogglesAnchor() {
        val selection = LyricsSelection()
        selection.startSelection(2)
        assertTrue(selection.state.value.isActive)
        assertEquals(1, selection.state.value.count)

        selection.extendTo(10)
        assertEquals(LyricsSelection.MAX_LINES, selection.state.value.count)
        assertEquals(2, selection.state.value.startIndex)
        assertEquals(7, selection.state.value.endIndex)

        selection.clear()
        selection.startSelection(4)
        selection.extendTo(4)
        assertFalse(selection.state.value.isActive)
    }

    @Test
    fun lyricsHttpClassifiesStatusCodes() {
        val report = LyricsLookupReport()
        assertTrue(LyricsHttp.ok(200, report = report))
        assertFalse(report.failed)

        assertFalse(LyricsHttp.ok(429, headers = mapOf("Retry-After" to "15"), report = report))
        assertTrue(report.rateLimited)
        assertTrue(report.failed)
        assertEquals(15_000L, report.retryAfterMs)
    }
}
