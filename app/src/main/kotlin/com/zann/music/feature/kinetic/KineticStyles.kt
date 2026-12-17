package com.zann.music.feature.kinetic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import kotlin.math.sin

/** Keadaan satu frame; semuanya turunan dari posisi lagu. */
internal class Frame(val t: Timeline, val i: Int, val ms: Long) {
    val cue = t.cues[i]
    val progress = ((ms - cue.start).toFloat() / (cue.end - cue.start)).coerceIn(0f, 1f)
    /** Ketikan selesai pada 75% durasi baris. */
    val typed = (progress / 0.75f).coerceAtMost(1f)
    val accent = t.mood.accent
    val cursor = if ((ms / 450) % 2 == 0L) "▍" else " "
}

private fun String.typed(f: Float) = take((length * f).toInt().coerceIn(0, length))

private fun fit(text: String, big: Int) = when {
    text.length > 70 -> big * 0.6f
    text.length > 40 -> big * 0.75f
    else -> big.toFloat()
}.sp

@Composable
private fun Label(
    text: String, size: Int, color: Color, modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal, family: FontFamily = FontFamily.SansSerif,
) = BasicText(text, modifier, TextStyle(color = color, fontSize = size.sp, fontWeight = weight, fontFamily = family))

private fun accented(text: String, key: String, accent: Color, underline: Boolean = false) = buildAnnotatedString {
    val at = if (key.isEmpty()) -1 else text.indexOf(key)
    if (at < 0) append(text) else {
        append(text.substring(0, at))
        withStyle(SpanStyle(color = accent, textDecoration = if (underline) TextDecoration.Underline else null)) { append(key) }
        append(text.substring(at + key.length))
    }
}

@Composable
internal fun CodeStyle(f: Frame) = Box(Modifier.fillMaxSize().background(Color(0xFF1C1D21)), Alignment.Center) {
    val shown = f.cue.text.typed(f.typed)
    Column(
        Modifier.padding(24.dp).graphicsLayer {
            rotationY = -10f + 4f * f.progress
            rotationZ = -2.5f
            scaleX = 1f + 0.12f * f.progress
            scaleY = scaleX
        },
    ) {
        Label("function lagu() {", 18, Color(0xFF7FB4FF), family = FontFamily.Monospace)
        BasicText(
            buildAnnotatedString {
                withStyle(SpanStyle(Color(0xFF9CE09C))) { append("  lirik.nyanyi(\n    ") }
                withStyle(SpanStyle(Color(0xFFE8A87C))) { append("\"$shown") }
                withStyle(SpanStyle(f.accent)) { append(f.cursor) }
                if (f.typed >= 1f) withStyle(SpanStyle(Color(0xFFE8A87C))) { append("\")") }
            },
            style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 22.sp, lineHeight = 32.sp),
        )
        Label("}", 18, Color(0xFF7FB4FF), family = FontFamily.Monospace)
    }
}

@Composable
internal fun ChatStyle(f: Frame) = Box(Modifier.fillMaxSize().background(Color(0xFF050507)), Alignment.Center) {
    val words = f.cue.text.split(' ').filter { it.isNotBlank() }
    val phrases = words.chunked(if (words.size > 8) 3 else 2).map { it.joinToString(" ") }
    Column(Modifier.fillMaxWidth().padding(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        phrases.forEachIndexed { n, p ->
            val at = 0.75f * n / phrases.size
            if (f.progress >= at) {
                val pop = ((f.progress - at) * (f.cue.end - f.cue.start) / 260f).coerceIn(0f, 1f)
                val mine = n % 2 == 1
                Label(
                    p, 24, Color.White,
                    Modifier.align(if (mine) Alignment.End else Alignment.Start)
                        .graphicsLayer {
                            alpha = pop
                            translationX = (1f - pop) * (if (mine) 120f else -120f)
                            scaleX = 0.8f + 0.2f * pop + 0.04f * sin(pop * 3.14f)
                            scaleY = scaleX
                        }
                        .background(if (mine) f.accent else Color(0xFF2A2A2E), RoundedCornerShape(20.dp))
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                    FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
internal fun EditorialStyle(f: Frame) = Box(Modifier.fillMaxSize().background(Color(0xFFFAF8F5)), Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) {
        repeat(18) { n ->
            val fall = ((f.ms / (7000f + n * 310)) + n * 0.137f) % 1f
            val x = size.width * ((n * 0.618f) % 1f) + sin(f.ms / 900f + n) * 24.dp.toPx()
            val y = size.height * (fall * 1.2f - 0.1f)
            rotate((f.ms / 18f + n * 47) % 360, Offset(x, y)) {
                drawOval(f.accent.copy(alpha = 0.55f), Offset(x, y), Size((7 + n % 4 * 2).dp.toPx(), 6.dp.toPx()))
            }
        }
    }
    val shown = f.cue.text.typed(f.typed)
    BasicText(
        buildAnnotatedString {
            append(accented(shown, keywordOf(f.cue.text), f.accent, underline = true))
            withStyle(SpanStyle(f.accent)) { append(f.cursor) }
        },
        Modifier.padding(32.dp),
        TextStyle(color = Color(0xFF1B1B1F), fontSize = fit(f.cue.text, 34), fontFamily = FontFamily.Serif, textAlign = TextAlign.Center, lineHeight = 44.sp),
    )
}

@Composable
internal fun ActiveStyle(f: Frame) = Box(Modifier.fillMaxSize().background(Color(0xFF1A0E14)), Alignment.CenterStart) {
    Column(Modifier.padding(30.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Label(f.t.cues.getOrNull(f.i - 1)?.text.orEmpty(), 17, Color.White.copy(alpha = 0.28f))
        BasicText(
            accented(f.cue.text, keywordOf(f.cue.text), f.accent),
            style = TextStyle(color = Color.White, fontSize = fit(f.cue.text, 36), fontWeight = FontWeight.ExtraBold, lineHeight = 42.sp),
        )
        Box(Modifier.fillMaxWidth(f.progress.coerceAtLeast(0.02f)).height(3.dp).background(f.accent))
        Label(f.t.cues.getOrNull(f.i + 1)?.text.orEmpty(), 17, Color.White.copy(alpha = 0.28f))
    }
}

@Composable
internal fun StackStyle(f: Frame) = Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0F)), Alignment.Center) {
    val words = f.cue.text.split(' ').filter { it.isNotBlank() }
    val blocks = words.chunked(((words.size + 2) / 3).coerceAtLeast(1)).map { it.joinToString(" ") }
    Column(Modifier.fillMaxWidth().padding(26.dp)) {
        blocks.forEachIndexed { n, b ->
            val at = 0.6f * n / blocks.size
            val pop = ((f.progress - at) / 0.12f).coerceIn(0f, 1f)
            val bold = n % 2 == 1 || blocks.size == 1
            Label(
                if (bold) b.uppercase() else b,
                fit(b, if (bold) 50 else 30).value.toInt(),
                if (n == 1) f.accent else Color.White,
                Modifier.align(listOf(Alignment.Start, Alignment.End, Alignment.CenterHorizontally)[n % 3])
                    .graphicsLayer {
                        alpha = pop
                        translationY = (1f - pop) * 60f
                        rotationZ = if (bold) -2f else 0f
                    },
                if (bold) FontWeight.Black else FontWeight.Thin,
            )
        }
    }
}

/** Baris pertama bagian: diketik di catatan. Baris berikutnya: layar kunci, hujan, stickman. */
@Composable
internal fun NotesLockStyle(f: Frame) {
    val range = f.t.sectionRange(f.i)
    val notes = f.i == range.first && (range.first != range.last || f.progress < 0.55f)
    if (notes) {
        Column(Modifier.fillMaxSize().background(Color(0xFF17171A)).padding(30.dp), verticalArrangement = Arrangement.Center) {
            Label("‹ Catatan", 16, Color(0xFFE8B931))
            Spacer(Modifier.height(20.dp))
            val part = if (range.first == range.last) (f.progress / 0.45f).coerceAtMost(1f) else f.typed
            Label(f.cue.text.typed(part) + f.cursor, 30, Color.White, weight = FontWeight.SemiBold)
        }
        return
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF0E1120))) {
        Canvas(Modifier.fillMaxSize()) {
            repeat(60) { n ->
                val y = size.height * (((f.ms / (1100f + n % 7 * 90)) + n * 0.173f) % 1f)
                val x = size.width * ((n * 0.618f) % 1f)
                drawLine(Color(0x447FA6E8), Offset(x, y), Offset(x - 3f, y + 14.dp.toPx()), 1.dp.toPx())
            }
        }
        Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            val s = f.ms / 1000
            Label("%d:%02d".format(s / 60, s % 60), 76, Color.White, weight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            val cut = (f.cue.text.length * f.typed).toInt().coerceIn(0, f.cue.text.length)
            BasicText(
                buildAnnotatedString {
                    withStyle(SpanStyle(f.accent)) { append(f.cue.text.substring(0, cut)) }
                    withStyle(SpanStyle(Color.White.copy(alpha = 0.3f))) { append(f.cue.text.substring(cut)) }
                },
                style = TextStyle(fontSize = fit(f.cue.text, 26), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            )
            Spacer(Modifier.height(28.dp))
            Canvas(Modifier.size(70.dp, 96.dp)) {
                val w = size.width
                val h = size.height
                val sway = sin(f.ms / 700f) * w * 0.05f
                val line = 3.dp.toPx()
                fun limb(x1: Float, y1: Float, x2: Float, y2: Float) =
                    drawLine(Color.White, Offset(x1, y1), Offset(x2, y2), line, StrokeCap.Round)
                drawCircle(Color.White, h * 0.13f, Offset(w / 2 + sway, h * 0.15f), style = androidx.compose.ui.graphics.drawscope.Stroke(line))
                limb(w / 2 + sway, h * 0.29f, w / 2, h * 0.64f)
                limb(w / 2 + sway, h * 0.38f, w * 0.2f, h * 0.55f)
                limb(w / 2 + sway, h * 0.38f, w * 0.8f, h * 0.55f)
                limb(w / 2, h * 0.64f, w * 0.25f, h * 0.97f)
                limb(w / 2, h * 0.64f, w * 0.75f, h * 0.97f)
            }
        }
    }
}
