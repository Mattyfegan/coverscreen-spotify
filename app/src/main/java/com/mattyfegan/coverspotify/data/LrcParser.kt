package com.mattyfegan.coverspotify.data

object LrcParser {
    private val timestamp = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val offset = Regex("""(?im)^\[offset:\s*(-?\d+)]\s*$""")

    fun parse(source: String): List<LyricsLine> {
        val offsetMs = offset.find(source)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        return source.lineSequence()
            .flatMap { line ->
                val matches = timestamp.findAll(line).toList()
                if (matches.isEmpty()) {
                    emptySequence()
                } else {
                    val lyric = timestamp.replace(line, "").trim()
                    matches.asSequence().mapNotNull { match ->
                        val minutes = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                        val seconds = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                        if (seconds >= 60) return@mapNotNull null
                        val fraction = match.groupValues[3]
                        val fractionMs = when (fraction.length) {
                            0 -> 0L
                            1 -> fraction.toLong() * 100
                            2 -> fraction.toLong() * 10
                            else -> fraction.take(3).toLong()
                        }
                        LyricsLine(
                            timeMs = (minutes * 60_000L + seconds * 1_000L + fractionMs + offsetMs)
                                .coerceAtLeast(0L),
                            text = lyric,
                        )
                    }
                }
            }
            .sortedBy(LyricsLine::timeMs)
            .toList()
    }

    fun activeLineIndex(lines: List<LyricsLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        if (positionMs < lines.first().timeMs) return -1
        return lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
    }
}
