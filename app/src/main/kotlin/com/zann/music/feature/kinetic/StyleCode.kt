package com.zann.music.feature.kinetic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

private enum class Kind { KW, FUNC, VAR, STR, PUNC, CMT }

private class Seg(val text: String, val kind: Kind)

private fun colorOf(k: Kind): Color = when (k) {
    Kind.KW -> Color(0xFFFF6AC1)
    Kind.FUNC -> Color(0xFF6CB6FF)
    Kind.VAR -> Color(0xFF7EE8FA)
    Kind.STR -> Color(0xFFFFC66D)
    Kind.PUNC -> Color(0xFFB4BCCB)
    Kind.CMT -> Color(0xFF6C7A89)
}

private class Flavor(val ext: String, val open: String, val close: String?, val cmt: String, val end: String, val decl: String, val lang: String)

private val FLAVORS = listOf(
    Flavor(".ts", "async function %s(you) {", "}", "//", ";", "const ", "TypeScript"),
    Flavor(".kt", "suspend fun %s(you: Heart) {", "}", "//", "", "val ", "Kotlin"),
    Flavor(".py", "async def %s(you):", null, "#", "", "", "Python"),
)

private fun quote(s: String) = "\"" + s.replace("\"", "'") + "\""

/** Mengubah satu baris lirik menjadi satu baris kode yang tetap terbaca sebagai lirik. */
private fun codeLine(cue: Cue, fl: Flavor, r: Float): List<Seg> {
    val w = cue.words
    val ind = Seg("  ", Kind.PUNC)
    if (w.size <= 2) {
        return listOf(ind, Seg(fl.decl, Kind.KW), Seg(camel(w), Kind.VAR), Seg(" = ", Kind.PUNC), Seg(quote(cue.text), Kind.STR), Seg(fl.end, Kind.PUNC))
    }
    val head = camel(w.take(2))
    val rest = w.drop(2).joinToString(" ")
    val py = fl.ext == ".py"
    return when ((r * 5f).toInt().coerceAtMost(4)) {
        0 -> listOf(ind, Seg(head, Kind.FUNC), Seg("(", Kind.PUNC), Seg(quote(rest), Kind.STR), Seg(")" + fl.end, Kind.PUNC))
        1 -> if (py) {
            listOf(ind, Seg("if ", Kind.KW), Seg(head, Kind.FUNC), Seg("(", Kind.PUNC), Seg(quote(rest), Kind.STR), Seg("):", Kind.PUNC))
        } else {
            listOf(ind, Seg("if ", Kind.KW), Seg("(", Kind.PUNC), Seg(head, Kind.FUNC), Seg("(", Kind.PUNC), Seg(quote(rest), Kind.STR), Seg(")) {", Kind.PUNC))
        }
        2 -> listOf(ind, Seg("await ", Kind.KW), Seg(head, Kind.FUNC), Seg("(", Kind.PUNC), Seg(quote(rest), Kind.STR), Seg(")" + fl.end, Kind.PUNC))
        3 -> listOf(ind, Seg("return ", Kind.KW), Seg(head, Kind.FUNC), Seg("(", Kind.PUNC), Seg(quote(rest), Kind.STR), Seg(")" + fl.end, Kind.PUNC))
        else -> listOf(ind, Seg(fl.cmt + " ", Kind.CMT), Seg(cue.text, Kind.CMT))
    }
}

private fun fullLength(segs: List<Seg>) = segs.sumOf { it.text.length }

private fun annotate(segs: List<Seg>, count: Int, cursor: Boolean, accent: Color): AnnotatedString = buildAnnotatedString {
    var left = count
    for (s in segs) {
        if (left <= 0) break
        val part = s.text.take(left)
        left -= s.text.length
        withStyle(SpanStyle(color = colorOf(s.kind), fontStyle = if (s.kind == Kind.CMT) FontStyle.Italic else FontStyle.Normal)) { append(part) }
    }
    if (cursor) withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Black)) { append("|") }
}

private val ALT = listOf("then", "emit", "value", "await", "resolve", "toString", "forEach", "apply", "invoke")

/** Saran autocomplete untuk token yang sedang diketik, atau null kalau tidak ada. */
private fun popupFor(segs: List<Seg>, count: Int, seed: Long, salt: Int): Pair<List<String>, Int>? {
    var before = 0
    for (s in segs) {
        val end = before + s.text.length
        if (count > before && count < end) {
            if (s.kind != Kind.FUNC && s.kind != Kind.VAR && s.kind != Kind.STR) return null
            val partial = count - before
            if (partial < 2) return null
            val full = s.text.trim('"')
            val stem = s.text.take(partial).trim('"')
            val a = ALT[(hash01(seed, salt, 1) * ALT.size).toInt().coerceAtMost(ALT.lastIndex)]
            val b = ALT[(hash01(seed, salt, 2) * ALT.size).toInt().coerceAtMost(ALT.lastIndex)]
            val items = listOf(full, stem + a, stem + b).distinct().take(3)
            return items to (if (s.kind == Kind.STR) 2 else if (s.kind == Kind.FUNC) 0 else 1)
        }
        before = end
    }
    return null
}

@Composable
internal fun CodeStyle(f: Frame) {
    val fl = FLAVORS[f.scene.variant % FLAVORS.size]
    val kw = keywordOf(f.cue.text).filter { it.isLetterOrDigit() }.lowercase().ifBlank { "regret" }
    val sign = if (f.mood.rnd(f.scene.index, 3) < 0.5f) 1f else -1f
    val base = 8 + f.scene.variant % 30

    // baris-baris adegan sampai baris aktif, ditambah baris pembuka fungsi
    val rows = ArrayList<List<Seg>>()
    rows.add(listOf(Seg(fl.open.format(kw), Kind.FUNC)))
    for (k in f.scene.first..f.i) {
        val c = f.cueAt(k) ?: continue
        rows.add(codeLine(c, fl, f.rndAt(k, 11)))
    }
    val active = rows.last()
    val full = fullLength(active)
    val frac = if (f.cue.text.isEmpty()) 1f else f.typedCount.toFloat() / f.cue.text.length
    val count = if (f.typed >= 1f) full else ceil(frac * full).toInt().coerceIn(0, full)
    val visible = rows.takeLast(6)

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A0B10), Color(0xFF12141C), Color(0xFF0A0B10)))),
    ) {
        // pendar aksen di belakang baris aktif + garis scan tipis
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.radialGradient(
                    listOf(f.accent.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.35f, size.height * 0.5f),
                    radius = size.minDimension * 0.9f,
                ),
            )
            var y = 0f
            while (y < size.height) {
                drawLine(Color(0x08FFFFFF), Offset(0f, y), Offset(size.width, y), 1f)
                y += 4.dp.toPx()
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val availW = maxWidth.value - 36f - 44f
            val fs = fitSp(full, availW, 0.62f, 22f, 13f)
            val rowH = fs * 1.65f
            Column(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .graphicsLayer {
                        rotationY = sign * (-11f + 5f * f.sceneProgress) * f.mood.tilt
                        rotationX = 4f * swing(f.ms, 2700f) * f.mood.tilt
                        rotationZ = -2.2f * sign
                        translationY = rowH * density * (1f - easeOut(f.since / 260f))
                        cameraDistance = 16f * density
                    },
            ) {
                // tab file + breadcrumb
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .background(Color(0xFF1B1E27), RoundedCornerShape(6.dp))
                            .border(1.dp, f.accent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Txt("$kw${fl.ext}  ●", 12f, Color(0xFFD7DEEA), family = f.fonts.mono)
                    }
                    Spacer(Modifier.width(10.dp))
                    Txt("src › lirik › $kw", 11f, Color(0xFF6C7A89), family = f.fonts.mono, maxLines = 1)
                }
                Spacer(Modifier.height(16.dp))
                visible.forEachIndexed { n, segs ->
                    val depth = visible.lastIndex - n
                    val isActive = depth == 0
                    val num = base + (rows.size - visible.size) + n
                    val text = if (isActive) annotate(segs, count, f.cursorOn, f.accent) else annotate(segs, fullLength(segs), false, f.accent)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = (1f - 0.19f * depth).coerceAtLeast(0.18f)
                                blurFx(if (depth >= 2) 1.6f * (depth - 1) else 0f)
                            }
                            .then(
                                if (isActive) Modifier.background(Brush.horizontalGradient(listOf(f.accent.copy(alpha = 0.18f), Color.Transparent))) else Modifier,
                            )
                            .padding(vertical = (rowH - fs * 1.2f).coerceAtLeast(2f).dp / 2),
                    ) {
                        Txt((num).toString(), fs * 0.75f, if (isActive) f.accent else Color(0xFF4B5563), Modifier.width(34.dp), f.fonts.mono, align = TextAlign.End)
                        Spacer(Modifier.width(10.dp))
                        TxtA(text, fs, Color.White, Modifier.weight(1f), f.fonts.mono, lineHeight = fs * 1.35f, softWrap = isActive, maxLines = if (isActive) Int.MAX_VALUE else 1)
                    }
                    if (isActive) {
                        val pop = popupFor(segs, count, f.mood.seed, f.i)
                        if (pop != null && f.typingNow) {
                            val (items, selKind) = pop
                            val px = minOf(minOf(count, 22) * fs * 0.58f, (availW - 150f).coerceAtLeast(0f))
                            Box(Modifier.padding(start = (44f + px).dp, top = 4.dp)) {
                                Popup(items, selKind, f)
                            }
                        }
                    }
                }
                if (fl.close != null) {
                    Row(Modifier.padding(top = 4.dp).graphicsLayer { alpha = 0.3f }) {
                        Txt((base + rows.size).toString(), fs * 0.75f, Color(0xFF4B5563), Modifier.width(34.dp), f.fonts.mono, align = TextAlign.End)
                        Spacer(Modifier.width(10.dp))
                        Txt(fl.close, fs, colorOf(Kind.FUNC), family = f.fonts.mono)
                    }
                }
                Spacer(Modifier.height(18.dp))
                // bilah status: baris dan kolom ikut mengetik
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(f.accent.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Txt("Ln ${base + rows.size - 1}, Col ${count + 1}", 10f, Color.Black, family = f.fonts.mono, weight = FontWeight.Bold)
                    Txt("UTF-8   ${fl.lang}", 10f, Color.Black, family = f.fonts.mono, weight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun Popup(items: List<String>, selKind: Int, f: Frame) {
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier
            .width(150.dp)
            .background(Color(0xFF21252F), shape)
            .border(1.dp, f.accent.copy(alpha = 0.5f), shape)
                        .padding(vertical = 3.dp),
    ) {
        items.forEachIndexed { n, label ->
            val selected = n == 0
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (selected) f.accent.copy(alpha = 0.40f) else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = when (if (n == 0) selKind else n % 3) {
                    0 -> colorOf(Kind.FUNC)
                    1 -> colorOf(Kind.VAR)
                    else -> colorOf(Kind.STR)
                }
                Box(Modifier.width(9.dp).height(9.dp).background(tint, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(7.dp))
                Txt(label, 12f, if (selected) Color.White else Color(0xFFB4BCCB), family = f.fonts.mono, maxLines = 1, softWrap = false)
            }
        }
    }
}
