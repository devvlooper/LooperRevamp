package com.looper.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
    @Test
    fun parsesStandardAndEnhancedWordSyncedLrc() {
        val raw = """
            [source:LRC.RED]
            [00:01.50]<00:01.50>Hello <00:02.00>world
            [00:05.00]Second line here
        """.trimIndent()

        val lines = LrcParser.parse(raw)
        assertEquals(2, lines.size)
        assertEquals(1_500L, lines[0].startMs)
        assertEquals("Hello world", lines[0].text)
        assertTrue(lines[0].hasWordTiming)
        assertEquals(2, lines[0].words.size)
        assertEquals(0, LrcParser.activeLineIndex(lines, 2_200L))
        assertEquals(1, LrcParser.activeLineIndex(lines, 5_100L))
    }
}
