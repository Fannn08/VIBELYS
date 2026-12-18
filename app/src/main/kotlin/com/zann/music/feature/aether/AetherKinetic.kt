// Kinetic lyric styles for BERKELAS: the words of a song set in motion, each style a different way to be on screen. Everything here is a
// function of the song's clock ([clock], the player's position carried on frame by frame) and of the lines' own times, so a seek, a pause,
// a resume or a new song puts every word, every typed letter and every camera push exactly where the music is, never stuck behind it.
//
//  - CodeTypingLyrics: the lines typed letter by letter into an editor, the cursor always at the last letter.
//  - PhrasePopLyrics: a line cut into phrases that pop in one after the other, and leave sliding up and blurring.
//  - FocusLyrics: the line being sung large between the one before and the one after, one word picked out in the part's colour.
//  - StackLyrics: a line broken into blocks of different size, weight and place, thin against heavy.
//  - NightLyrics: a note typed letter by letter that turns into a rainy lock screen with a figure standing in it.
// And the song's feel (how fast, how heavy) that sets how fast the camera moves in every scene ([feelOf]).
package com.zann.music.feature.aether

import android.os.Build
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.feature.aether.kit.Serif
import com.zann.music.feature.aether.kit.Sans
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ---------------------------------------------------------------------------------------------------------------------------------
// The clock-bound pieces: what is typed, and how the song feels
// ---------------------------------------------------------------------------------------------------------------------------------

private fun ease(x: Float): Float = x * x * (3f - 2f * x)

/**
 * The line as typed so far at [now]: each word gains its letters one by one in the time before the next word begins (at most
 * about 90 ms a letter, so a word sung slowly is not typed slowly). A word not yet reached is not there at all.
 */
internal fun typedText(line: SkyLine, now: Long): String {
    val sb = StringBuilder()
    for (i in line.units.indices) {
        val u = line.units[i]
        if (now < u.startMs) break
        val until = line.units.getOrNull(i + 1)?.startMs ?: line.endMs
        val span = max(120L, min(until - u.startMs, 90L * u.text.length))
        val f = ((now - u.startMs) / span.toFloat()).coerceIn(0f, 1f)
        val n = ceil(u.text.length * f).toInt().coerceIn(1, u.text.length)
        if (i > 0 && spaced(line.units[i - 1].text, u.text)) sb.append(' ')
        sb.append(u.text, 0, n)
    }
    return sb.toString()
}

/** The whole line as text. */
internal fun fullText(line: SkyLine): String = typedText(line, Long.MAX_VALUE / 4)

/** A blinking cursor: solid while letters are coming, then on and off about twice a second. */
private fun cursorOn(typing: Boolean, now: Long): Boolean = typing || (now / 450L) % 2L == 0L

private val SadWords = listOf("cry", "tears", "pain", "hurt", "goodbye", "broken", "sad", "lonely", "alone", "rain", "miss", "lost", "sedih", "luka", "sakit", "tangis", "pergi", "hilang", "patah", "sepi", "sendiri", "hujan", "rindu")
private val FierceWords = listOf("run", "jump", "dance", "fire", "burn", "hot", "party", "loud", "fast", "wild", "fight", "scream", "lari", "loncat", "dansa", "api", "panas", "pesta", "keras", "cepat", "liar", "teriak")

/** How the song feels: how fast the camera moves ([pace]) and how hard it pushes and kicks ([energy]); both 1 for an ordinary song. */
internal class Feel(val pace: Float, val energy: Float)

/** The feel from the lines alone: how many words a second are sung, and whether the words lean sad or fierce. */
internal fun feelOf(lines: List<SkyLine>): Feel {
    if (lines.isEmpty()) return Feel(1f, 1f)
    val words = lines.sumOf { it.units.size }
    val span = max(1f, (lines.last().endMs - lines.first().startMs) / 1000f)
    val rate = words / span
    val tokens = lines.flatMap { l -> l.units.map { wordKey(it.text) } }
    val sad = tokens.count { t -> SadWords.any { t == it || (it.length >= 4 && t.startsWith(it)) } }
    val fierce = tokens.count { t -> FierceWords.any { t == it || (it.length >= 4 && t.startsWith(it)) } }
    val lean = ((fierce - sad).toFloat() / max(1f, words / 8f)).coerceIn(-1f, 1f)
    val speed = rate / 2.4f
    return Feel(pace = (speed * (1f + 0.15f * lean)).coerceIn(0.65f, 1.4f), energy = (0.7f + 0.35f * lean + 0.25f * (speed - 1f)).coerceIn(0.4f, 1.4f))
}

private fun lineKey(line: SkyLine, preferred: String?): String? {
    val keys = line.units.map { wordKey(it.text) }
    if (preferred != null && preferred in keys) return preferred
    return keys.filter { it.length >= 5 }.maxByOrNull { it.length }
}

// ---------------------------------------------------------------------------------------------------------------------------------
// Code typing
// ---------------------------------------------------------------------------------------------------------------------------------

/** A code editor: each line of the song a statement, its words typed into the string letter by letter, the cursor after the last one. */
@Composable
internal fun CodeTypingLyrics(lines: List<SkyLine>, clock: State<Long>, song: SongTag, modifier: Modifier = Modifier, accent: Color = Color(0xFF79C0FF)) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val mono = FontFamily.Monospace
    val dim = Color(0xFF6E7681)
    val keyword = Color(0xFFFF7B72)
    val fn = Color(0xFFD2A8FF)
    val string = androidx.compose.ui.graphics.lerp(Color(0xFFA5D6FF), accent, 0.35f)
    val name = remember(song.title) { song.title.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "song" }.take(16) }
    val text = TextStyle(fontFamily = mono, fontSize = 14.sp, lineHeight = 25.sp)
    Column(modifier.background(Color(0xFF0D1117)).padding(top = 84.dp)) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF161B22)).padding(horizontal = 16.dp, vertical = 9.dp)) {
            BasicText("$name.kt", style = TextStyle(color = Color(0xFFC9D1D9), fontFamily = mono, fontSize = 12.sp))
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 18.dp)) {
            Row {
                BasicText(" 1", style = text.copy(color = dim))
                Spacer(Modifier.width(14.dp))
                BasicText(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = keyword)) { append("fun ") }
                        withStyle(SpanStyle(color = fn)) { append("lyrics") }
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
                    Row {
                        BasicText("%2d".format(i - from + 2), style = text.copy(color = if (i == cur) Color.White.copy(alpha = 0.75f) else dim))
                        Spacer(Modifier.width(14.dp))
                        BasicText(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = Color.White)) { append("    say(") }
                                withStyle(SpanStyle(color = string)) {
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
}

// ---------------------------------------------------------------------------------------------------------------------------------
// Phrase pop
// ---------------------------------------------------------------------------------------------------------------------------------

/** The line cut into phrases: at a pause in the words (a comma, a stop) or after three words. */
private fun phrases(line: SkyLine): List<SkyLine> {
    val out = ArrayList<SkyLine>()
    var group = ArrayList<SkyUnit>()
    line.units.forEachIndexed { i, u ->
        group += u
        val last = i == line.units.lastIndex
        val pause = u.text.lastOrNull()?.let { it in ",.;:!?" } == true
        if (last || pause || group.size >= 3) {
            out += SkyLine(group.first().startMs, line.units.getOrNull(i + 1)?.startMs ?: line.endMs, group.toList())
            group = ArrayList()
        }
    }
    return out
}

/** Phrases that pop in one after another as they are sung, grey and coloured by turns, and leave upward through a blur. */
@Composable
internal fun PhrasePopLyrics(lines: List<SkyLine>, clock: State<Long>, modifier: Modifier = Modifier, accent: Color = Color(0xFF0A84FF)) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    Column(modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.Center) {
        if (cur >= 0) {
            for (i in max(0, cur - 1)..cur) {
                // the line before leaves as the next begins; the line itself leaves a little after it has been sung
                val leave = if (i < cur) ((now - lines[cur].startMs) / 380f).coerceIn(0f, 1f) else ((now - lines[i].endMs - 900L) / 380f).coerceIn(0f, 1f)
                if (leave >= 1f) continue
                phrases(lines[i]).forEachIndexed { k, piece ->
                    PopBubble(piece, now, left = (k + i) % 2 == 0, accent = accent, leave = leave)
                }
            }
        }
    }
}

@Composable
private fun PopBubble(piece: SkyLine, now: Long, left: Boolean, accent: Color, leave: Float) {
    val t = (now - piece.startMs).coerceAtLeast(0L).toFloat()
    // a spring that overshoots a little and settles
    val pop = if (now < piece.startMs) 0f else 1f - exp(-t / 110f) * cos(t / 70f)
    val blurred = if (leave > 0.02f && Build.VERSION.SDK_INT >= 31) Modifier.blur((14f * leave).dp) else Modifier
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).graphicsLayer {
            alpha = (if (now < piece.startMs) 0f else 1f) * (1f - leave)
            val s = pop.coerceIn(0f, 1.15f)
            scaleX = s
            scaleY = s
            transformOrigin = TransformOrigin(if (left) 0f else 1f, 1f)
            translationY = -52f * leave
        }.then(blurred),
        horizontalArrangement = if (left) Arrangement.Start else Arrangement.End,
    ) {
        Box(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(24.dp)).background(if (left) Color(0xFF2C2C2E) else accent).padding(horizontal = 18.dp, vertical = 11.dp)) {
            BasicText(sung(piece, now, Color.White), style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = 24.sp, lineHeight = 30.sp))
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------------------
// Active line with an accent word
// ---------------------------------------------------------------------------------------------------------------------------------

/**
 * The line being sung, large, between the lines around it (the ones sung dimmer above, the ones to come dim below), the whole
 * column gliding up as the next line begins; one word of the active line is picked out in the part's colour.
 */
@Composable
internal fun FocusLyrics(lines: List<SkyLine>, clock: State<Long>, modifier: Modifier = Modifier, accent: Color = Color(0xFFE0245E), keyword: String? = null) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }.coerceAtLeast(0)
    val next = lines.getOrNull(cur + 1)
    // the glide: it begins a moment before the next line does and takes under half a second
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
                    sung(lines[i], now, Color.White, ahead = Color.White.copy(alpha = 0.32f), emphasis = if (ad < 1.2f) lineKey(lines[i], keyword) else null, emColor = accent),
                    maxLines = 3,
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = 31.sp, lineHeight = 39.sp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------------------
// Split blocks
// ---------------------------------------------------------------------------------------------------------------------------------

/** A line broken into blocks that differ in size, weight and place: thin italic against heavy serif against spaced capitals. */
@Composable
internal fun StackLyrics(lines: List<SkyLine>, clock: State<Long>, modifier: Modifier = Modifier, accent: Color = Color(0xFFFF4D6D)) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    if (cur < 0) return
    val prev = lines.getOrNull(cur - 1)
    val leave = ((now - lines[cur].startMs) / 380f).coerceIn(0f, 1f)
    Box(modifier.padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
        if (prev != null && leave < 1f) {
            Box(Modifier.graphicsLayer {
                alpha = 1f - leave
                translationY = -40f * leave
            }) { StackBlocks(prev, now, accent) }
        }
        StackBlocks(lines[cur], now, accent)
    }
}

@Composable
private fun StackBlocks(line: SkyLine, now: Long, accent: Color) {
    val blocks = ceil(line.units.size / 3f).toInt().coerceIn(1, 4)
    val chunks = line.units.chunked(ceil(line.units.size / blocks.toFloat()).toInt().coerceAtLeast(1))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chunks.forEachIndexed { b, units ->
            val shout = b % 4 == 1 || b % 4 == 3
            val shown = if (shout) units.map { SkyUnit(it.text.uppercase(), it.startMs) } else units
            val piece = SkyLine(units.first().startMs, line.endMs, shown)
            val e = ease(((now - units.first().startMs) / 420f).coerceIn(0f, 1f))
            val fromLeft = b % 2 == 0
            val style =
                when (b % 4) {
                    0 -> TextStyle(fontFamily = Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.W400, fontSize = 54.sp, lineHeight = 58.sp)
                    1 -> TextStyle(fontFamily = Sans, fontWeight = FontWeight.W600, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = 5.sp)
                    2 -> TextStyle(fontFamily = Serif, fontWeight = FontWeight.W800, fontSize = 62.sp, lineHeight = 64.sp)
                    else -> TextStyle(fontFamily = Sans, fontWeight = FontWeight.W500, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = 4.sp)
                }
            val ink = when (b % 4) { 1 -> accent; 3 -> Color(0xFF9A9A9F); else -> Color.White }
            Box(
                Modifier.fillMaxWidth().padding(start = if (b % 4 == 2) 28.dp else 0.dp).graphicsLayer {
                    alpha = e
                    translationX = (1f - e) * (if (fromLeft) -60.dp.toPx() else 60.dp.toPx())
                },
                contentAlignment = when (b % 4) { 1 -> Alignment.CenterEnd; 3 -> Alignment.Center; else -> Alignment.CenterStart },
            ) {
                BasicText(sung(piece, now, ink), style = style)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------------------
// Note, then lock screen in the rain
// ---------------------------------------------------------------------------------------------------------------------------------

/**
 * The first half of the lines typed into a note; then the note gives way to a lock screen at night (rain, the time, the line in
 * two colours, a figure standing in the rain) for the rest.
 */
@Composable
internal fun NightLyrics(lines: List<SkyLine>, clock: State<Long>, song: SongTag, modifier: Modifier = Modifier, accent: Color = Color(0xFF6C8CFF)) {
    val now = clock.value
    val half = lines.size / 2
    val switchAt = if (half >= 1) lines[half].startMs else lines.first().startMs
    val r = if (half >= 1) ease(((now - switchAt) / 700f).coerceIn(0f, 1f)) else 1f
    Box(modifier) {
        if (half >= 1 && r < 1f) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha = 1f - r
                scaleX = 1f + 0.05f * r
                scaleY = 1f + 0.05f * r
            }) { TypedNotes(lines.subList(0, half), now) }
        }
        if (r > 0f) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = r }) { NightLock(lines.subList(half, lines.size), lines.first().startMs, now, song, accent) }
        }
    }
}

@Composable
private fun TypedNotes(lines: List<SkyLine>, now: Long) {
    val yellow = Color(0xFFFFD60A)
    val cur = lines.indexOfLast { it.startMs <= now }
    Column(Modifier.fillMaxSize().background(Color(0xFF1C1C1E)).padding(horizontal = 22.dp).padding(top = 64.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BasicText("‹ Notes", style = TextStyle(color = yellow, fontSize = 17.sp, fontFamily = Sans))
            BasicText("Done", style = TextStyle(color = yellow, fontSize = 15.sp, fontFamily = Sans))
        }
        Spacer(Modifier.height(26.dp))
        if (cur >= 0) {
            for (i in 0..cur) {
                val typed = typedText(lines[i], now)
                val done = typed.length >= fullText(lines[i]).length
                BasicText(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White)) { append(typed) }
                        if (i == cur && cursorOn(!done, now)) withStyle(SpanStyle(color = yellow)) { append("▏") }
                    },
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = 27.sp, lineHeight = 36.sp),
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun NightLock(lines: List<SkyLine>, sceneStart: Long, now: Long, song: SongTag, accent: Color) {
    val cur = lines.indexOfLast { it.startMs <= now }
    val date = remember { SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date()) }
    val time = remember { SimpleDateFormat("h:mm", Locale.getDefault()).format(Date()) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF05070F), Color(0xFF0E1730))))) {
        Rain(now, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp).padding(top = 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(date, style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 17.sp, fontFamily = Sans, fontWeight = FontWeight.W500))
            BasicText(time, style = TextStyle(color = Color.White, fontSize = 84.sp, lineHeight = 90.sp, fontFamily = Sans, fontWeight = FontWeight.W700))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.TopStart) {
                if (cur >= 0) {
                    // two colours: what has been sung in the part's colour, the word being sung in white, what is to come in grey
                    BasicText(
                        sung(lines[cur], now, androidx.compose.ui.graphics.lerp(accent, Color.White, 0.35f), current = Color.White, ahead = Color(0xFF6B7385)),
                        style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = 24.sp, lineHeight = 31.sp),
                    )
                }
            }
        }
        Canvas(Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 100.dp).width(130.dp).height(190.dp)) {
            drawFigure(Color.White, accent, now, sceneStart, canFall = false)
        }
        BasicText(
            "${song.title} · ${song.artist}",
            maxLines = 1,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp, start = 26.dp, end = 26.dp),
            style = TextStyle(color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp, fontFamily = Sans, textAlign = TextAlign.Center),
        )
    }
}

private class Drop(val x: Float, val speed: Float, val len: Float, val phase: Float)

/** Fine rain, slanted, falling at the song's own clock. */
@Composable
private fun Rain(now: Long, modifier: Modifier) {
    val drops = remember {
        val r = Random(11)
        List(70) { Drop(r.nextFloat(), 0.55f + r.nextFloat() * 0.7f, 14f + r.nextFloat() * 26f, r.nextFloat()) }
    }
    Canvas(modifier) {
        val h = size.height
        val t = now / 1000f
        drops.forEach { d ->
            val y = ((t * d.speed * 0.9f + d.phase) % 1f) * (h + d.len) - d.len
            val x = d.x * size.width - y * 0.12f
            drawLine(Color.White.copy(alpha = 0.16f + 0.14f * d.speed), Offset(x, y), Offset(x - d.len * 0.12f, y + d.len), strokeWidth = 1.4.dp.toPx())
        }
    }
}
