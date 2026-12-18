package com.mattyfegan.coverspotify.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LrcParserTest {
    @Test
    fun parsesHundredthsAndOrdersMultipleTimestamps() {
        val lines = LrcParser.parse("[00:02.30][00:01.04] hello\n[01:03.5] world")

        assertEquals(
            listOf(
                LyricsLine(1_040, "hello"),
                LyricsLine(2_300, "hello"),
                LyricsLine(63_500, "world"),
            ),
            lines,
        )
    }

    @Test
    fun appliesLrcOffsetAndIgnoresMetadataLines() {
        val lines = LrcParser.parse("[offset:-100]\n[00:01.00] line\n[ar:Artist]")

        assertEquals(listOf(LyricsLine(900, "line")), lines)
    }

    @Test
    fun choosesMostRecentLineAtPlaybackPosition() {
        val lines = listOf(LyricsLine(1_000, "one"), LyricsLine(2_500, "two"))

        assertEquals(-1, LrcParser.activeLineIndex(lines, 999))
        assertEquals(0, LrcParser.activeLineIndex(lines, 2_000))
        assertEquals(1, LrcParser.activeLineIndex(lines, 2_500))
        assertEquals(-1, LrcParser.activeLineIndex(emptyList(), 2_500))
    }
}
