// The scenes of Kinetic Lyric Styles that follow the two reference videos: a code editor seen at an angle where the words become
// the names of functions (with a popup of suggestions and a glowing cursor), a search bar that types the line and offers it back,
// lined paper with bold red words thrown across it, huge words that flip over in 3D, and a dusk with the line in script.
// Every picture here is a function of the song's clock ([clock]) alone: a seek, a pause or a new song lands every letter and every
// flip exactly where the music is, and a recording of it (see AetherExport.kt) comes out the same as it looked.
package com.zann.music.feature.aether

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.feature.aether.kit.Sans
import com.zann.music.feature.aether.kit.Serif
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private fun ease(x: Float): Float = x * x * (3f - 2f * x)

/** A blur that is only there when there is some to give (and the phone can: it is a feature of Android 12 and later). */
internal fun Modifier.softBlur(radius: Dp): Modifier = if (radius.value > 0.4f && Build.VERSION.SDK_INT >= 31) this.blur(radius) else this

/** How much of word [i] of the line has been typed at [now]: 0 before it begins, 1 when its letters are all there (see typedText). */
private fun unitFrac(line: SkyLine, i: Int, now: Long): Float {
    val u = line.units[i]
    if (now < u.startMs) return 0f
    val until = line.units.getOrNull(i + 1)?.startMs ?: line.endMs
    val span = max(120L, min(until - u.startMs, 90L * u.text.length))
    return ((now - u.startMs) / span.toFloat()).coerceIn(0f, 1f)
}

// ---------------------------------------------------------------------------------------------------------------------------------
// Code editor, seen at an angle
// ---------------------------------------------------------------------------------------------------------------------------------

private enum class Role { KEYWORD, FN, VAR, STRING, PUNCT, COMMENT }

/** A piece of a line of code. [kind] 0: the letters of word [owner], typed with it; 1: appears when word [owner] begins; 2: when it is done. */
private class Tok(val text: String, val role: Role, val owner: Int, val kind: Int)

private fun camel(s: String, first: Boolean): String {
    val w = s.lowercase()
    return if (first) w else w.replaceFirstChar { it.uppercase() }
}

/**
 * A line of the song as a line of code: its first words become the name of a function joined in camelCase, the rest a string
 * (or, by the song's own variant, an argument and a second call, or the condition of an `if`); a line of one or two words (an
 * ad-lib) becomes a comment. The same line in the same song always becomes the same code.
 */
private fun codeTokens(line: SkyLine, variant: Int): List<Tok> {
    val u = line.units
    val clean = u.map { it.text.filter { c -> c.isLetterOrDigit() } }
    val idx = u.indices.filter { clean[it].isNotEmpty() }
    val n = idx.size
    if (n == 0) return emptyList()
    val out = ArrayList<Tok>()
    if (n <= 2) {
        out += Tok("// ", Role.COMMENT, idx[0], 1)
        idx.forEachIndexed { j, i ->
            out += Tok(u[i].text, Role.COMMENT, i, 0)
            if (j < n - 1) out += Tok(" ", Role.COMMENT, i, 2)
        }
        out += Tok("...", Role.COMMENT, idx.last(), 2)
        return out
    }
    val m = (n / 2).coerceIn(1, 3)
    fun ident(from: Int, count: Int, role: Role) {
        for (j in 0 until count) out += Tok(camel(clean[idx[from + j]], j == 0), role, idx[from + j], 0)
    }
    fun text(from: Int) {
        out += Tok("\"", Role.STRING, idx[from], 1)
        for (j in from until n) {
            out += Tok(u[idx[j]].text, Role.STRING, idx[j], 0)
            if (j < n - 1) out += Tok(" ", Role.STRING, idx[j], 2)
        }
        out += Tok("\"", Role.STRING, idx.last(), 2)
    }
    val v = if (variant == 1 && n >= m + 3) 1 else if (variant == 2 && n >= 5) 2 else 0
    when (v) {
        1 -> {
            ident(0, m, Role.FN)
            out += Tok("(", Role.PUNCT, idx[m - 1], 2)
            out += Tok(clean[idx[m]].lowercase(), Role.VAR, idx[m], 0)
            out += Tok(", ", Role.PUNCT, idx[m], 2)
            out += Tok(camel(clean[idx[m + 1]], true), Role.FN, idx[m + 1], 0)
            out += Tok("(", Role.PUNCT, idx[m + 1], 2)
            text(m + 2)
            out += Tok("));", Role.PUNCT, idx.last(), 2)
        }
        2 -> {
            out += Tok("if (", Role.KEYWORD, idx[0], 1)
            ident(0, m, Role.FN)
            out += Tok("(", Role.PUNCT, idx[m - 1], 2)
            text(m)
            out += Tok(")) {", Role.PUNCT, idx.last(), 2)
        }
        else -> {
            ident(0, m, Role.FN)
            out += Tok("(", Role.PUNCT, idx[m - 1], 2)
            if (n > m) text(m)
            out += Tok(");", Role.PUNCT, idx.last(), 2)
        }
    }
    return out
}

/** The letters of a token that have appeared at [now]. */
private fun shownOf(t: Tok, line: SkyLine, now: Long): String {
    val f = unitFrac(line, t.owner, now)
    val started = now >= line.units[t.owner].startMs
    return when (t.kind) {
        0 -> if (!started) "" else t.text.take(ceil(t.text.length * f).toInt().coerceIn(1, t.text.length))
        1 -> if (started) t.text else ""
        else -> if (f >= 1f) t.text else ""
    }
}

/**
 * A code editor seen at an angle, as in the reference: the lines of the song as code, typed as they are sung, the line being sung on a
 * lit band with a glowing cursor, the lines around it going soft with distance, a popup of suggestions at the word being typed.
 */
@Composable
internal fun IdeLyrics(lines: List<SkyLine>, clock: State<Long>, song: SongTag, theme: KTheme, accent: Color, modifier: Modifier = Modifier) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }.coerceAtLeast(0)
    val next = lines.getOrNull(cur + 1)
    val p = if (next == null) 0f else ease(((now - (next.startMs - 140L)) / 420f).coerceIn(0f, 1f))
    val pos = cur + p
    val mono = FontFamily.Monospace
    val t = now / 1000f * theme.pace
    val name = remember(song.title) { song.title.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "song" }.take(14) }
    val keyword = lerpColor(theme.accent2, Color(0xFFC678DD), 0.5f)
    val roleColor = mapOf(Role.KEYWORD to keyword, Role.FN to accent, Role.VAR to Color(0xFFE5C07B), Role.STRING to Color(0xFF98C379), Role.PUNCT to Color(0xFFABB2BF), Role.COMMENT to theme.accent2)
    val style = TextStyle(fontFamily = mono, fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.W500)
    Box(modifier.background(Color(0xFF070A10))) {
        // the editor, turned toward the camera and drifting
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                rotationX = (13f + 3f * sin(t * 0.4f)) * theme.tilt
                rotationY = (-9f + 4f * sin(t * 0.3f + 1f)) * theme.tilt
                cameraDistance = 14f * density
                scaleX = 1.14f
                scaleY = 1.14f
                transformOrigin = TransformOrigin(0.28f, 0.5f)
            },
        ) {
            // what is open: the tab and the function the cursor is in
            Row(Modifier.fillMaxWidth().padding(top = 88.dp, start = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFE5C07B)))
                Spacer(Modifier.width(8.dp))
                BasicText("$name.ts", style = TextStyle(color = Color(0xFFC9D1D9), fontFamily = mono, fontSize = 13.sp))
                Spacer(Modifier.width(12.dp))
                BasicText("fn ", style = TextStyle(color = Color(0xFF6E7681), fontFamily = mono, fontSize = 13.sp))
                BasicText(name, style = TextStyle(color = accent, fontFamily = mono, fontSize = 13.sp))
            }
            // the band the active line stands on
            Box(
                Modifier.align(Alignment.CenterStart).fillMaxWidth().height(50.dp).background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.05f), Color.Transparent))),
            )
            for (i in max(0, cur - 3)..min(lines.lastIndex, cur + 4)) {
                val d = i - pos
                val ad = abs(d)
                val line = lines[i]
                val toks = codeTokens(line, (theme.seed + i) % 3)
                Box(
                    Modifier.align(Alignment.CenterStart).padding(start = 18.dp).graphicsLayer {
                        translationY = d * 34.dp.toPx()
                        alpha = (1f - ad * 0.22f).coerceIn(0.12f, 1f)
                    }.softBlur((ad * 1.6f).dp),
                ) {
                    BasicText(
                        buildAnnotatedString {
                            toks.forEach { tk ->
                                val s = shownOf(tk, line, now)
                                if (s.isNotEmpty()) withStyle(SpanStyle(color = roleColor.getValue(tk.role))) { append(s) }
                            }
                            // the cursor, glowing, on the line being sung
                            if (i == cur && (toks.any { shownOf(it, line, now).length < it.text.length } || (now / 450L) % 2L == 0L)) {
                                withStyle(SpanStyle(color = Color.White)) { append("▍") }
                            }
                        },
                        style = style.copy(shadow = if (i == cur) androidx.compose.ui.graphics.Shadow(accent.copy(alpha = 0.9f), Offset.Zero, 18f) else null),
                    )
                }
            }
            // the suggestions at the word being typed
            val line = lines[cur]
            val ui = line.units.indexOfLast { it.startMs <= now }
            if (ui >= 0) {
                val f = unitFrac(line, ui, now)
                val word = line.units[ui].text.filter { it.isLetterOrDigit() }
                if (word.isNotEmpty() && f < 1f || (ui >= 0 && now - line.units[ui].startMs < 520L)) {
                    val prefix = word.take(ceil(word.length * f).toInt().coerceIn(1, max(1, word.length))).lowercase()
                    val pool = lines.flatMap { l -> l.units.map { it.text.filter { c -> c.isLetterOrDigit() } } }.filter { it.length > 2 }.distinct()
                    val more = pool.filter { it.lowercase().startsWith(prefix.take(1)) && !it.equals(word, true) }.take(2)
                    val rows = listOf(camel(word, true)) + more.map { camel(it, true) } + listOf("function", "return").filter { it.startsWith(prefix.take(1)) }
                    val shown = rows.distinct().take(3)
                    val typedChars = toksCount(line, now)
                    Column(
                        Modifier.align(Alignment.CenterStart).offset(x = (40 + min(typedChars, 22) * 11).dp, y = 52.dp)
                            .clip(RoundedCornerShape(8.dp)).background(Color(0xFF1B2230)).border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp)).padding(vertical = 4.dp),
                    ) {
                        shown.forEachIndexed { r, s ->
                            Row(
                                Modifier.background(if (r == 0) accent.copy(alpha = 0.28f) else Color.Transparent).padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(if (r == 0) accent else Color(0xFF6E7681)))
                                Spacer(Modifier.width(8.dp))
                                BasicText(s, style = TextStyle(color = Color.White, fontFamily = mono, fontSize = 14.sp))
                                Spacer(Modifier.width(18.dp))
                                BasicText(if (r == 0) "fn" else "abc", style = TextStyle(color = Color(0xFF6E7681), fontFamily = mono, fontSize = 11.sp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** How many characters of the active line are on screen (roughly where its cursor is). */
private fun toksCount(line: SkyLine, now: Long): Int = codeTokens(line, 0).sumOf { shownOf(it, line, now).length }

// ---------------------------------------------------------------------------------------------------------------------------------
// Search bar
// ---------------------------------------------------------------------------------------------------------------------------------

/** A search bar that types the line and offers it back as a suggestion, with the lines on either side of it beneath. */
@Composable
internal fun SearchLyrics(lines: List<SkyLine>, clock: State<Long>, theme: KTheme, accent: Color, modifier: Modifier = Modifier) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val t = now / 1000f * theme.pace
    Box(
        modifier.background(Brush.verticalGradient(listOf(theme.bg, theme.bg2))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp).graphicsLayer {
                rotationX = 6f * theme.tilt * sin(t * 0.35f)
                rotationY = -5f * theme.tilt * sin(t * 0.27f + 1f)
                cameraDistance = 16f * density
            },
        ) {
            val line = lines.getOrNull(cur)
            val typed = if (line != null) typedText(line, now) else ""
            val full = if (line != null) fullText(line) else ""
            val done = line != null && typed.length >= full.length
            // the bar
            Row(
                Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(30.dp)).background(Color(0xFFF1F3F4)).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchGlyph(Color(0xFF5F6368))
                Spacer(Modifier.width(14.dp))
                BasicText(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color(0xFF202124))) { append(typed) }
                        if (!done || (now / 450L) % 2L == 0L) withStyle(SpanStyle(color = accent)) { append("|") }
                    },
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W500, fontSize = 20.sp),
                )
                Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
            }
            Spacer(Modifier.height(10.dp))
            // the suggestions: the line completed, then what comes after and before it
            if (line != null) {
                val rows = listOfNotNull(
                    full to true,
                    lines.getOrNull(cur + 1)?.let { fullText(it) to false },
                    lines.getOrNull(cur - 1)?.let { fullText(it) to false },
                )
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFFF8F9FA)).padding(vertical = 8.dp)) {
                    rows.forEach { (text, first) ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            SearchGlyph(Color(0xFF9AA0A6), small = true)
                            Spacer(Modifier.width(14.dp))
                            BasicText(
                                buildAnnotatedString {
                                    if (first) {
                                        withStyle(SpanStyle(color = Color(0xFF202124), fontWeight = FontWeight.W700)) { append(text.take(typed.length)) }
                                        withStyle(SpanStyle(color = Color(0xFF5F6368))) { append(text.drop(typed.length)) }
                                    } else {
                                        withStyle(SpanStyle(color = Color(0xFF80868B))) { append(text) }
                                    }
                                },
                                maxLines = 1,
                                style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W500, fontSize = 17.sp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchGlyph(color: Color, small: Boolean = false) {
    val s = if (small) 16.dp else 22.dp
    Canvas(Modifier.size(s)) {
        val w = size.width
        drawCircle(color, radius = w * 0.34f, center = Offset(w * 0.42f, w * 0.42f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.11f))
        drawLine(color, Offset(w * 0.67f, w * 0.67f), Offset(w * 0.93f, w * 0.93f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
    }
}

// ---------------------------------------------------------------------------------------------------------------------------------
// Lined paper, red words
// ---------------------------------------------------------------------------------------------------------------------------------

/** Lined paper with the line's words thrown across it in bold red and black, each landing a little crooked as it is sung. */
@Composable
internal fun PaperLyrics(lines: List<SkyLine>, clock: State<Long>, theme: KTheme, accent: Color, modifier: Modifier = Modifier) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val t = now / 1000f * theme.pace
    val red = lerpColor(accent, Color(0xFFB3202A), 0.55f)
    Box(modifier.background(Color(0xFFF3EFDF))) {
        Canvas(Modifier.fillMaxSize()) {
            val gap = 34.dp.toPx()
            var y = gap * 2.2f
            while (y < size.height) {
                drawLine(Color(0xFFB9C7DB).copy(alpha = 0.75f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.2.dp.toPx())
                y += gap
            }
            drawLine(Color(0xFFE5A0A0).copy(alpha = 0.8f), Offset(64.dp.toPx(), 0f), Offset(64.dp.toPx(), size.height), strokeWidth = 1.4.dp.toPx())
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 28.dp).graphicsLayer {
                rotationX = 7f * theme.tilt * sin(t * 0.3f)
                rotationY = 6f * theme.tilt * sin(t * 0.25f + 2f)
                cameraDistance = 16f * density
            },
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (cur >= 0) {
                val line = lines[cur]
                val groups = line.units.chunked(if (line.units.size > 6) 3 else 2)
                groups.forEachIndexed { b, units ->
                    val start = units.first().startMs
                    if (now >= start) {
                        val age = (now - start).toFloat()
                        val land = 1f - exp(-age / 120f) * cos(age / 75f)
                        val word = units.joinToString(" ") { it.text }.uppercase()
                        val angle = (((theme.seed + cur * 7 + b * 13) % 17) - 8) * 0.9f
                        val shift = (((theme.seed + cur * 5 + b * 11) % 9) - 4) * 8
                        Box(
                            Modifier.padding(vertical = 2.dp).graphicsLayer {
                                alpha = min(1f, age / 90f)
                                translationY = (1f - land.coerceIn(0f, 1f)) * 60.dp.toPx()
                                translationX = shift.dp.toPx()
                                rotationZ = angle * (0.4f + 0.6f * land.coerceIn(0f, 1f))
                                val s = land.coerceIn(0f, 1.1f)
                                scaleX = 0.7f + 0.3f * s
                                scaleY = 0.7f + 0.3f * s
                            },
                        ) {
                            BasicText(
                                word,
                                maxLines = 1,
                                softWrap = false,
                                style = TextStyle(
                                    color = if (b % 2 == 0) red else Color(0xFF1D1D1F),
                                    fontFamily = Sans,
                                    fontWeight = FontWeight.W600,
                                    fontSize = (330f / max(5, word.length)).coerceIn(34f, 78f).sp,
                                    textGeometricTransform = TextGeometricTransform(scaleX = 0.84f),
                                    letterSpacing = 1.sp,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------------------
// Words that flip
// ---------------------------------------------------------------------------------------------------------------------------------

/** One huge word at a time, each flipping over into place in 3D (the last one flipping away), a faint mirror of it above, the line small beneath. */
@Composable
internal fun FlipLyrics(lines: List<SkyLine>, clock: State<Long>, theme: KTheme, accent: Color, keyword: String?, modifier: Modifier = Modifier) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    Box(modifier.background(Brush.verticalGradient(listOf(theme.bg, theme.bg2))), contentAlignment = Alignment.Center) {
        if (cur >= 0) {
            val line = lines[cur]
            val ui = line.units.indexOfLast { it.startMs <= now }.coerceAtLeast(0)
            for (k in max(0, ui - 1)..ui) {
                val u = line.units[k]
                val e = ease(((now - u.startMs) / 280f).coerceIn(0f, 1f))
                val entering = k == ui
                val word = u.text.filter { it.isLetterOrDigit() || it == '\'' }.uppercase().ifEmpty { u.text.uppercase() }
                if (!entering && e >= 1f) continue
                val sizeSp = (460f / max(5, word.length)).coerceIn(46f, 124f)
                val hot = keyword != null && wordKey(u.text) == keyword
                val flip = if (entering) -88f * (1f - e) else 88f * e
                val fade = if (entering) min(1f, e * 2.2f) else 1f - e
                val blurDp = (if (entering) 1f - e else e) * 10f
                Box(
                    Modifier.graphicsLayer {
                        rotationX = flip
                        alpha = fade
                        cameraDistance = 16f * density
                        val s = if (entering) 0.9f + 0.1f * e else 1f
                        scaleX = s
                        scaleY = s
                    }.softBlur(blurDp.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // the mirror: the same word turned over above it, faint
                    Box(Modifier.offset(y = (-sizeSp * 0.98f).dp).graphicsLayer {
                        scaleY = -1f
                        alpha = 0.13f
                    }) { FlipWord(word, sizeSp, if (hot) accent else Color.White) }
                    FlipWord(word, sizeSp, if (hot) accent else Color.White)
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 140.dp, start = 28.dp, end = 28.dp)) {
                BasicText(
                    sung(line, now, Color.White, ahead = Color.White.copy(alpha = 0.22f), emphasis = keyword, emColor = accent),
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W500, fontSize = 19.sp, lineHeight = 26.sp, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun FlipWord(word: String, sizeSp: Float, color: Color) {
    BasicText(
        word,
        maxLines = 1,
        softWrap = false,
        style = TextStyle(color = color, fontFamily = Sans, fontWeight = FontWeight.W600, fontSize = sizeSp.sp, letterSpacing = 1.sp, textGeometricTransform = TextGeometricTransform(scaleX = 0.88f)),
    )
}

// ---------------------------------------------------------------------------------------------------------------------------------
// Dusk and script
// ---------------------------------------------------------------------------------------------------------------------------------

private class Glow(val x: Float, val y: Float, val r: Float, val speed: Float, val phase: Float)

/** A dusk with soft lights drifting, the line in italic script, a thin bar beneath that fills as the part goes: slow, nothing sudden. */
@Composable
internal fun ScriptLyrics(lines: List<SkyLine>, clock: State<Long>, theme: KTheme, accent: Color, modifier: Modifier = Modifier) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val glows = remember(theme.seed) {
        val r = Random(theme.seed)
        List(11) { Glow(r.nextFloat(), r.nextFloat(), 40f + r.nextFloat() * 90f, 0.012f + r.nextFloat() * 0.02f, r.nextFloat()) }
    }
    val first = lines.first().startMs
    val last = lines.last().endMs
    Box(modifier.background(Brush.verticalGradient(listOf(theme.bg, theme.bg2)))) {
        Canvas(Modifier.fillMaxSize()) {
            val t = now / 1000f
            glows.forEach { g ->
                val x = ((g.x + t * g.speed) % 1f) * size.width
                val y = (g.y + 0.05f * sin(t * 0.3f + g.phase * 6f)) * size.height
                drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.22f), Color.Transparent), Offset(x, y), g.r.dp.toPx()), radius = g.r.dp.toPx(), center = Offset(x, y))
            }
        }
        Box(Modifier.fillMaxSize().padding(horizontal = 30.dp), contentAlignment = Alignment.Center) {
            for (i in max(0, cur - 1)..cur) {
                if (i < 0) continue
                val leave = if (i < cur) ((now - lines[cur].startMs) / 700f).coerceIn(0f, 1f) else 0f
                if (leave >= 1f) continue
                val born = ease(((now - lines[i].startMs) / 600f).coerceIn(0f, 1f))
                Box(Modifier.graphicsLayer {
                    alpha = (1f - leave) * (0.25f + 0.75f * born)
                    translationY = -34.dp.toPx() * leave + (1f - born) * 18.dp.toPx()
                }) {
                    BasicText(
                        sung(lines[i], now, Color.White, ahead = Color.White.copy(alpha = 0.22f)),
                        style = TextStyle(fontFamily = Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.W500, fontSize = 42.sp, lineHeight = 54.sp, textAlign = TextAlign.Center),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        // the bar of the part, as on a player
        val progress = ((now - first).toFloat() / max(1L, last - first)).coerceIn(0f, 1f)
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp).fillMaxWidth(0.62f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.2f))) {
            Box(Modifier.fillMaxWidth(progress).height(3.dp).background(Color.White.copy(alpha = 0.85f)))
        }
    }
}

internal fun lerpColor(a: Color, b: Color, f: Float): Color = androidx.compose.ui.graphics.lerp(a, b, f)
