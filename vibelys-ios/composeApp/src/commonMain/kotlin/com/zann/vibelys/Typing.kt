package com.zann.vibelys

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

/** Eases 0..1 into 0..1 with a soft start and end. */
fun ease(x: Float): Float = x * x * (3f - 2f * x)

/**
 * The line as typed so far at [now]: each word gains its letters one by one in the time before the next word begins (at most about 90 ms
 * a letter). A word not yet reached is not there at all.
 */
fun typedText(line: LyricLine, now: Long): String {
    val sb = StringBuilder()
    for (i in line.units.indices) {
        val u = line.units[i]
        if (now < u.startMs) break
        val until = line.units.getOrNull(i + 1)?.startMs ?: line.endMs
        val span = maxOf(120L, minOf(until - u.startMs, 90L * u.text.length))
        val f = ((now - u.startMs) / span.toFloat()).coerceIn(0f, 1f)
        var n = kotlin.math.ceil(u.text.length * f).toInt()
        if (n < 1) n = 1
        if (n > u.text.length) n = u.text.length
        if (i > 0) sb.append(' ')
        sb.append(u.text.substring(0, n))
    }
    return sb.toString()
}

fun fullText(line: LyricLine): String = line.units.joinToString(" ") { it.text }

/** A cursor that stays on while letters are coming and then blinks about twice a second. */
fun cursorOn(typing: Boolean, now: Long): Boolean = typing || (now / 450L) % 2L == 0L

/**
 * A line as a string whose words come in as they are sung: a word not yet reached is [ahead] (or clear when there is none), the one
 * being sung [current], the others [color].
 */
fun sungText(line: LyricLine, now: Long, color: Color, ahead: Color? = null, current: Color? = null): AnnotatedString =
    buildAnnotatedString {
        val last = line.units.indexOfLast { it.startMs <= now }
        line.units.forEachIndexed { i, u ->
            if (i > 0) append(" ")
            val a = ((now - u.startMs) / 220f).coerceIn(0f, 1f)
            val target = if (current != null && i == last && now < line.endMs) current else color
            val c = if (ahead != null) lerp(ahead, target, a) else target.copy(alpha = a)
            withStyle(SpanStyle(color = c)) { append(u.text) }
        }
    }
