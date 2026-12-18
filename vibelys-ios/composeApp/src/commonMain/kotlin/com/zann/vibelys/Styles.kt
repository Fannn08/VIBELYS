package com.zann.vibelys

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A code editor: each line of the song a statement, its words typed into the string letter by letter, the cursor after the last
 * one, the line being sung on a lit band. Ported from the Android version of VIBELYS (Kinetic Lyric Styles).
 */
@Composable
fun CodeTypingLyrics(lines: List<LyricLine>, now: Long, accent: Color, modifier: Modifier = Modifier) {
    val cur = lines.indexOfLast { it.startMs <= now }
    val mono = FontFamily.Monospace
    val dim = Color(0xFF6E7681)
    val text = TextStyle(fontFamily = mono, fontSize = 15.sp, lineHeight = 26.sp)
    Column(modifier.background(Color(0xFF0D1117)).padding(18.dp)) {
        Row {
            BasicText(" 1", style = text.copy(color = dim))
            Spacer(Modifier.width(14.dp))
            BasicText(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Color(0xFFFF7B72))) { append("fun ") }
                    withStyle(SpanStyle(color = Color(0xFFD2A8FF))) { append("lyrics") }
                    withStyle(SpanStyle(color = Color.White)) { append("() {") }
                },
                style = text,
            )
        }
        if (cur >= 0) {
            val page = 7
            val from = cur / page * page
            for (i in from..min(cur, from + page - 1)) {
                val typed = typedText(lines[i], now)
                val done = typed.length >= fullText(lines[i]).length
                Row(
                    Modifier.fillMaxWidth().background(if (i == cur) accent.copy(alpha = 0.12f) else Color.Transparent),
                ) {
                    BasicText((i - from + 2).toString().padStart(2, ' '), style = text.copy(color = if (i == cur) Color.White else dim))
                    Spacer(Modifier.width(14.dp))
                    BasicText(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = Color.White)) { append("    say(") }
                            withStyle(SpanStyle(color = Color(0xFFA5D6FF))) {
                                append("\"")
                                append(typed)
                                if (i == cur && cursorOn(!done, now)) withStyle(SpanStyle(color = Color.White)) { append("▍") }
                                append("\"")
                            }
                            if (done) withStyle(SpanStyle(color = Color.White)) { append(")") }
                        },
                        style = text,
                    )
                }
            }
        }
    }
}

/**
 * The line being sung, large, between the lines around it, the whole column gliding up as the next line begins; the words come in as
 * they are sung, and one is picked out in [accent].
 */
@Composable
fun FocusLyrics(lines: List<LyricLine>, now: Long, accent: Color, modifier: Modifier = Modifier) {
    val cur = lines.indexOfLast { it.startMs <= now }.coerceAtLeast(0)
    val next = lines.getOrNull(cur + 1)
    val p = if (next == null) 0f else ease(((now - (next.startMs - 140L)) / 460f).coerceIn(0f, 1f))
    val pos = cur + p
    Box(modifier.padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
        for (i in max(0, cur - 2)..min(lines.lastIndex, cur + 3)) {
            val d = i - pos
            val ad = abs(d)
            Box(
                Modifier.fillMaxWidth().graphicsLayer {
                    translationY = d * 138.dp.toPx()
                    alpha = (1f - ad * 0.5f).coerceIn(0.08f, 1f)
                    val s = 1f - 0.07f * min(ad, 2f)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                },
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicText(
                    sungText(lines[i], now, Color.White, ahead = Color.White.copy(alpha = 0.32f), current = if (ad < 1.2f) accent else null),
                    maxLines = 3,
                    style = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 38.sp),
                )
            }
        }
    }
}

/** One huge word at a time, each flipping over into place in 3D (the last one flipping away), the line small beneath. */
@Composable
fun FlipLyrics(lines: List<LyricLine>, now: Long, accent: Color, modifier: Modifier = Modifier) {
    val cur = lines.indexOfLast { it.startMs <= now }
    Box(modifier.background(Brush.verticalGradient(listOf(Color(0xFF120405), Color(0xFF3B0A0F)))), contentAlignment = Alignment.Center) {
        if (cur >= 0) {
            val line = lines[cur]
            val ui = line.units.indexOfLast { it.startMs <= now }.coerceAtLeast(0)
            for (k in max(0, ui - 1)..ui) {
                val u = line.units[k]
                val e = ease(((now - u.startMs) / 280f).coerceIn(0f, 1f))
                val entering = k == ui
                if (!entering && e >= 1f) continue
                val word = u.text.filter { it.isLetterOrDigit() || it == '\'' }.uppercase().ifEmpty { u.text.uppercase() }
                val sizeSp = (460f / max(5, word.length)).coerceIn(46f, 120f)
                Box(
                    Modifier.graphicsLayer {
                        rotationX = if (entering) -88f * (1f - e) else 88f * e
                        alpha = if (entering) min(1f, e * 2.2f) else 1f - e
                        cameraDistance = 16f * density
                        val s = if (entering) 0.9f + 0.1f * e else 1f
                        scaleX = s
                        scaleY = s
                    },
                ) {
                    BasicText(
                        word,
                        maxLines = 1,
                        softWrap = false,
                        style = TextStyle(color = Color.White, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = sizeSp.sp),
                    )
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp, start = 28.dp, end = 28.dp)) {
                BasicText(
                    sungText(line, now, Color.White, ahead = Color.White.copy(alpha = 0.22f), current = accent),
                    style = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 18.sp, lineHeight = 25.sp, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** A gentle drift, used by the screen to move the background a little with the song. */
fun drift(now: Long, speed: Float): Float = sin(now / 1000f * speed)

/** An empty gap of a given height (a small convenience for the screen). */
@Composable
fun Gap(h: Int) = Spacer(Modifier.height(h.dp))

/** A column that centres its children (kept for the next stage's scenes). */
@Composable
fun Centered(content: @Composable () -> Unit) = Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { content() }
