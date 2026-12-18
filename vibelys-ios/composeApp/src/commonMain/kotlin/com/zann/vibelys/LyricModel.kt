package com.zann.vibelys

/** One word of a line and when it is sung. */
class LyricUnit(val text: String, val startMs: Long)

/** One line: when it begins, when its last word is through, and its words. */
class LyricLine(val startMs: Long, val endMs: Long, val units: List<LyricUnit>)

/**
 * Lines that have a start time each, with the words of a line spread over it (a longer word takes longer). This is also what
 * lyrics with no word times become, and (given even start times) lyrics with no times at all.
 */
fun timedLines(source: List<Pair<Long, String>>, endMs: Long): List<LyricLine> =
    source.mapIndexed { i, (start, text) ->
        val next = source.getOrNull(i + 1)?.first ?: endMs
        val end = start + ((next - start) * 9L / 10L)
        val words = text.split(' ').filter { it.isNotEmpty() }
        val total = max1(words.sumOf { it.length + 1 })
        var used = 0
        val units = words.map { w ->
            val unit = LyricUnit(w, start + (end - start) * used / total)
            used += w.length + 1
            unit
        }
        LyricLine(start, end, units)
    }

private fun max1(n: Int) = if (n < 1) 1 else n

/** A short song of our own words, to try the lyric styles on until real songs are connected. */
const val DemoDurationMs = 36_000L

fun demoLines(): List<LyricLine> =
    timedLines(
        listOf(
            2_000L to "this is the first line of the night",
            6_000L to "words arrive as the music does",
            10_000L to "one by one like lights in a window",
            14_000L to "why does the quiet feel so loud?",
            18_000L to "I should have said it long ago",
            22_000L to "now the city hums below",
            26_000L to "hold on, we are almost home",
            30_000L to "and the song goes on without us",
        ),
        DemoDurationMs,
    )
