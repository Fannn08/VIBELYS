package com.zann.music.feature.kinetic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

// ------------------------------------------------------------------ alat gambar kertas

/** Bintik halus seperti serat kertas; posisinya tetap untuk lagu yang sama. */
private fun DrawScope.specks(seed: Long, count: Int, color: Color, ms: Long, drift: Float) {
    for (n in 0 until count) {
        val x = size.width * hash01(seed, n, 1) + sin(ms / 6000f + n) * drift
        val y = size.height * hash01(seed, n, 2)
        val r = (0.6f + 1.6f * hash01(seed, n, 3)) * density
        drawCircle(color.copy(alpha = 0.04f + 0.08f * hash01(seed, n, 4)), r, Offset(x, y))
    }
}

private fun DrawScope.vignette(color: Color) {
    drawRect(
        Brush.radialGradient(
            listOf(Color.Transparent, color),
            center = Offset(size.width / 2f, size.height / 2f),
            radius = size.maxDimension * 0.75f,
        ),
    )
}

// ------------------------------------------------------------------ EDITORIAL

private val EDITORIAL_PAPER = Color(0xFFF6F1E8)
private val EDITORIAL_INK = Color(0xFF1B1B1F)

/** Serif elegan di latar terang; kelopak dan debu jatuh pelan memberi jeda yang tenang. */
@Composable
internal fun EditorialStyle(f: Frame) {
    val key = keywordOf(f.cue.text)
    Box(Modifier.fillMaxSize().background(EDITORIAL_PAPER)) {
        Canvas(Modifier.fillMaxSize()) {
            specks(f.mood.seed, 90, Color(0xFF8A7A5C), f.ms, 3.dp.toPx())
            // debu: titik kecil yang melayang naik-turun
            for (n in 0 until 26) {
                val x = size.width * hash01(f.mood.seed, n, 20) + sin(f.ms / 2600f + n) * 14.dp.toPx()
                val y = size.height * ((hash01(f.mood.seed, n, 21) + f.ms / (30000f + n * 900f)) % 1f)
                drawCircle(f.accent.copy(alpha = 0.18f), (1.2f + 1.8f * hash01(f.mood.seed, n, 22)) * density, Offset(x, y))
            }
            // kelopak: dua oval bertumpuk berputar, jatuh dengan ayunan
            for (n in 0 until 16) {
                val big = 0.7f + 0.6f * hash01(f.mood.seed, n, 23)
                val fall = ((f.ms / (6500f + n * 330f)) + n * 0.137f) % 1f
                val x = size.width * ((n * 0.618f) % 1f) + sin(f.ms / 900f + n) * 26.dp.toPx()
                val y = size.height * (fall * 1.2f - 0.1f)
                rotate((f.ms / 18f + n * 47) % 360f, Offset(x, y)) {
                    drawOval(f.accent.copy(alpha = 0.50f), Offset(x, y), Size(13.dp.toPx() * big, 7.dp.toPx() * big))
                    drawOval(f.accent.mix(Color.White, 0.5f).copy(alpha = 0.55f), Offset(x + 2.dp.toPx(), y + 1.dp.toPx()), Size(8.dp.toPx() * big, 4.dp.toPx() * big))
                }
            }
            vignette(Color(0x22604020))
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val fs = fitSp(f.cue.text.length, (maxWidth.value - 64f) * 1.5f, 0.5f, 36f, 22f)
            Column(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
                    .graphicsLayer { translationY = 4f * density * swing(f.ms, 3000f) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Txt(
                    "N°  %02d".format(f.scene.index + 1), 11f, EDITORIAL_INK.copy(alpha = 0.4f),
                    family = f.fonts.serif, spacing = 4f, italic = true,
                )
                for (k in maxOf(f.scene.first, f.i - 2) until f.i) {
                    Txt(
                        f.cueAt(k)?.text.orEmpty(), 19f, EDITORIAL_INK.copy(alpha = if (f.i - k > 1) 0.18f else 0.34f),
                        family = f.fonts.serif, align = TextAlign.Center, italic = true, lineHeight = 26f,
                    )
                }
                val at = if (key.isEmpty()) -1 else f.shown.indexOf(key)
                TxtA(
                    buildAnnotatedString {
                        if (at < 0) append(f.shown) else {
                            append(f.shown.substring(0, at))
                            withStyle(
                                SpanStyle(
                                    color = f.accent.mix(Color.Black, 0.2f),
                                    background = f.accent.copy(alpha = 0.16f),
                                    fontStyle = FontStyle.Italic,
                                ),
                            ) { append(key) }
                            append(f.shown.substring(at + key.length))
                        }
                        if (f.cursorOn) withStyle(SpanStyle(color = f.accent, fontWeight = FontWeight.Black)) { append("|") }
                    },
                    fs, EDITORIAL_INK, family = f.fonts.serif, align = TextAlign.Center, lineHeight = fs * 1.3f,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ PAPER

private val RULED_PAPER = Color(0xFFEFE9DD)

/** Kertas bergaris dengan huruf tebal berwarna menghantam dari samping bersama blur gerak. */
@Composable
internal fun PaperStyle(f: Frame) {
    val words = f.cue.words
    val nChunks = ((words.size + 1) / 2).coerceIn(1, 3)
    val per = ((words.size + nChunks - 1) / nChunks).coerceAtLeast(1)
    val chunks = words.chunked(per).map { it.joinToString(" ") }
    val sign = if (f.mood.rnd(f.scene.index, 12) < 0.5f) 1f else -1f
    val ink = f.mood.ink.mix(f.accent, 0.35f)
    val key = keywordOf(f.cue.text)

    Box(Modifier.fillMaxSize().background(RULED_PAPER)) {
        Canvas(Modifier.fillMaxSize()) {
            val gap = 36.dp.toPx()
            var y = gap * 1.5f + sin(f.ms / 2500f) * 8.dp.toPx()
            while (y < size.height) {
                drawLine(Color(0xFF8FA4C8).copy(alpha = 0.38f), Offset(0f, y), Offset(size.width, y), 1.2f * density)
                y += gap
            }
            drawLine(Color(0xFFE08A8A).copy(alpha = 0.55f), Offset(size.width * 0.14f, 0f), Offset(size.width * 0.14f, size.height), 1.6f * density)
            specks(f.mood.seed + 1, 110, Color(0xFF7A6A4C), f.ms, 2.dp.toPx())
            // selotip di pojok
            rotate(-8f, Offset(size.width * 0.12f, 30.dp.toPx())) {
                drawRect(f.accent2.copy(alpha = 0.22f), Offset(size.width * 0.04f, 18.dp.toPx()), Size(70.dp.toPx(), 22.dp.toPx()))
            }
            vignette(Color(0x33503820))
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth.value - 56f
            Column(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp)
                    .graphicsLayer {
                        rotationY = sign * 8f * swing(f.ms, 2600f) * f.mood.tilt
                        rotationX = 5f * swing(f.ms, 3300f) * f.mood.tilt
                        rotationZ = -2f * sign
                        cameraDistance = 14f * density
                    },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                chunks.forEachIndexed { n, c ->
                    val at = 0.75f * n / chunks.size
                    val ms = (f.typed - at) * f.typeMs
                    val pop = easeOut(seg(ms, 0f, 380f))
                    val r = f.rnd(30 + n)
                    val fs = fitSp(c.length, w, 0.5f, 78f, 34f) * (0.85f + 0.3f * r)
                    val side = when ((n + f.scene.variant) % 3) {
                        0 -> Alignment.Start
                        1 -> Alignment.End
                        else -> Alignment.CenterHorizontally
                    }
                    val line = n == chunks.lastIndex || c.contains(key, ignoreCase = true)
                    val draw = seg(ms, 300f, 800f)
                    Txt(
                        c.uppercase(), fs, ink,
                        Modifier
                            .align(side)
                            .graphicsLayer {
                                alpha = easeOut(seg(ms, 0f, 140f))
                                translationX = (1f - pop) * (if (n % 2 == 0) -1f else 1f) * fs * 0.9f * density
                                val sc = 1.18f - 0.18f * backOut(pop)
                                scaleX = sc
                                scaleY = sc
                                rotationZ = (r - 0.5f) * 9f + (1f - pop) * 5f * (if (n % 2 == 0) -1f else 1f)
                                blurFx(32f * (1f - pop), 0f)
                            }
                            .drawBehind {
                                if (line && draw > 0f) {
                                    val yy = size.height * 0.96f
                                    drawLine(ink.copy(alpha = 0.85f), Offset(0f, yy), Offset(size.width * draw, yy), 5.dp.toPx(), StrokeCap.Round)
                                }
                            },
                        f.fonts.display, FontWeight.Black, TextAlign.Start, lineHeight = fs * 0.98f, scaleX = 0.82f,
                    )
                }
            }
        }
        Txt(
            "— %d —".format(f.i + 1), 11f, Color(0xFF6A5C48).copy(alpha = 0.6f),
            Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), f.fonts.mono,
        )
    }
}

// ------------------------------------------------------------------ ZINE

private val ZINE_PAPER = Color(0xFFE8E2D6)
private val ZINE_INK = Color(0xFF111111)

private fun Modifier.marker(p: Float, color: Color, padX: Float, padY: Float, rot: Float) = drawBehind {
    if (p > 0f) {
        val px = padX.dp.toPx()
        val py = padY.dp.toPx()
        rotate(rot, center) {
            drawArc(
                color, -40f, 345f * p, false, Offset(-px, -py), Size(size.width + 2f * px, size.height + 2f * py),
                style = Stroke(5.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

private fun Modifier.strike(p: Float, color: Color) = drawBehind {
    if (p > 0f) drawLine(color, Offset(-6.dp.toPx(), size.height * 0.52f), Offset(size.width * p + 6.dp.toPx(), size.height * 0.52f), 6.dp.toPx(), StrokeCap.Round)
}

private fun Modifier.underline(p: Float, color: Color) = drawBehind {
    if (p > 0f) drawLine(color, Offset(0f, size.height), Offset(size.width * p, size.height), 6.dp.toPx(), StrokeCap.Round)
}

@Composable
private fun BrushTxt(text: String, size: Float, brush: Brush, modifier: Modifier, f: Frame) = BasicText(
    text, modifier,
    TextStyle(
        brush = brush, fontSize = size.sp, fontWeight = FontWeight.Black, fontFamily = f.fonts.display,
        textAlign = TextAlign.Center, lineHeight = (size * 0.95f).sp, textGeometricTransform = TextGeometricTransform(0.8f, 0f),
    ),
)

/** Kartu foto halftone hitam-putih dengan lorong, siluet, dan pinggir kertas. */
@Composable
private fun PhotoCard(seed: Long, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val b = 6.dp.toPx()
        drawRect(Color(0x33000000), Offset(5.dp.toPx(), 6.dp.toPx()), size)
        drawRect(Color(0xFFF3EFE6), Offset.Zero, size)
        val inner = Size(w - 2f * b, h - 2f * b)
        drawRect(
            Brush.verticalGradient(listOf(Color(0xFF1B1B1B), Color(0xFF8C8C8C), Color(0xFF222222)), startY = b, endY = h - b),
            Offset(b, b), inner,
        )
        val vx = w * (0.4f + 0.2f * hash01(seed, 1))
        val vy = h * 0.45f
        for (n in 0..6) {
            val x = b + inner.width * n / 6f
            drawLine(Color(0xAA000000), Offset(x, h - b), Offset(vx + (x - vx) * 0.12f, vy), 1.5f * density)
        }
        val step = 9.dp.toPx()
        var y = b + step / 2f
        while (y < h - b) {
            val shade = (y - b) / (h - 2f * b)
            var x = b + step / 2f
            while (x < w - b) {
                val r = step * 0.5f * (0.15f + 0.75f * hash01(seed, (x / step).toInt() * 31 + (y / step).toInt(), 2) * (0.4f + 0.6f * shade))
                drawCircle(Color(0xCC000000), r, Offset(x, y))
                x += step
            }
            y += step
        }
        val head = Offset(vx, vy + h * 0.12f)
        drawCircle(Color.Black, 5.dp.toPx(), head)
        drawRect(Color.Black, Offset(vx - 4.dp.toPx(), head.y + 5.dp.toPx()), Size(8.dp.toPx(), h * 0.22f))
    }
}

/** Majalah zine: kertas kusam, huruf hitam raksasa, foto halftone, dan coretan spidol merah. */
@Composable
internal fun ZineStyle(f: Frame) {
    val red = f.accent.mix(Color(0xFFD62E3A), 0.55f)
    val words = f.cue.words
    val key = keywordOf(f.cue.text)
    val ki = words.indexOf(key).coerceAtLeast(0)
    val label = words.take(ki).joinToString(" ")
    val sub = words.drop(ki + 1).joinToString(" ")
    val lay = (f.scene.variant + f.inScene) % 4
    val sign = if (f.mood.rnd(f.scene.index, 14) < 0.5f) 1f else -1f
    val t = f.since * f.mood.pace
    val issue = 10 + (f.mood.rnd(2, 3) * 89f).toInt()
    val stripes = Brush.linearGradient(
        listOf(Color(0xFF0E0E0E), Color(0xFF4A4A4A), Color(0xFF0E0E0E), Color(0xFF2E2E2E), Color(0xFF0A0A0A)),
        start = Offset.Zero, end = Offset(110f, 190f), tileMode = TileMode.Repeated,
    )

    Box(Modifier.fillMaxSize().background(ZINE_PAPER)) {
        Canvas(Modifier.fillMaxSize()) {
            specks(f.mood.seed + 2, 120, Color(0xFF5E5240), f.ms, 2.dp.toPx())
            vignette(Color(0x40403018))
            // tanda registrasi di keempat pojok
            val m = 18.dp.toPx()
            val c = 5.dp.toPx()
            for (p in listOf(Offset(m, m), Offset(size.width - m, m), Offset(m, size.height - m), Offset(size.width - m, size.height - m))) {
                drawLine(Color(0x88000000), Offset(p.x - c, p.y), Offset(p.x + c, p.y), 1.dp.toPx())
                drawLine(Color(0x88000000), Offset(p.x, p.y - c), Offset(p.x, p.y + c), 1.dp.toPx())
            }
        }
        Txt(
            "ISSUE $issue // SIDE ${if (f.scene.index % 2 == 0) "A" else "B"}", 9f, ZINE_INK.copy(alpha = 0.55f),
            Modifier.align(Alignment.TopCenter).padding(top = 34.dp), f.fonts.mono, spacing = 1.5f,
        )
        Txt(
            "P.%02d // DO NOT REPRINT".format(f.i + 1), 9f, ZINE_INK.copy(alpha = 0.55f),
            Modifier.align(Alignment.BottomCenter).padding(bottom = 34.dp), f.fonts.mono, spacing = 1.5f,
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth.value - 56f
            val bigSize = fitSp(key.length, w, 0.5f, 170f, 60f)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationY = sign * 6f * swing(f.ms, 3000f) * f.mood.tilt
                        rotationX = 3f * swing(f.ms, 3700f) * f.mood.tilt
                        cameraDistance = 14f * density
                    },
            ) {
                when (lay) {
                    0 -> Column(
                        Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (label.isNotBlank()) {
                            Txt(
                                label.uppercase(), 22f, ZINE_INK, Modifier.graphicsLayer { alpha = easeOut(seg(t, 0f, 160f)) },
                                f.fonts.display, FontWeight.Black, TextAlign.Center, scaleX = 0.85f,
                            )
                        }
                        val p = seg(t, 120f, 460f)
                        BrushTxt(
                            key.uppercase(), bigSize, stripes,
                            Modifier
                                .graphicsLayer {
                                    alpha = easeOut(seg(t, 120f, 220f))
                                    val sc = 1.5f - 0.5f * backOut(p)
                                    scaleX = sc
                                    scaleY = sc
                                    rotationZ = (1f - p) * 6f * sign
                                }
                                .underline(seg(t, 520f, 980f), red),
                            f,
                        )
                        Spacer(Modifier.height(10.dp))
                        if (sub.isNotBlank()) {
                            Txt(
                                sub.uppercase(), 20f, ZINE_INK, Modifier.graphicsLayer { alpha = easeOut(seg(t, 420f, 640f)) },
                                f.fonts.display, FontWeight.Black, TextAlign.Center, scaleX = 0.85f,
                            )
                        }
                    }
                    1 -> {
                        val slide = easeOut(seg(t, 0f, 520f))
                        PhotoCard(
                            f.mood.seed + f.i,
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 70.dp, end = 26.dp)
                                .size(130.dp, 170.dp)
                                .graphicsLayer {
                                    rotationY = -55f * (1f - slide)
                                    rotationZ = 7f * sign
                                    translationX = (1f - slide) * 120f * density
                                    alpha = slide
                                    cameraDistance = 12f * density
                                },
                        )
                        Column(
                            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 28.dp, end = 28.dp, bottom = 90.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (label.isNotBlank()) {
                                Txt(label.uppercase(), 30f, ZINE_INK, Modifier.graphicsLayer { alpha = easeOut(seg(t, 80f, 260f)) }, f.fonts.display, FontWeight.Black, scaleX = 0.82f)
                            }
                            Txt(
                                key.uppercase(), fitSp(key.length, w * 0.9f, 0.46f, 110f, 48f), ZINE_INK,
                                Modifier
                                    .graphicsLayer {
                                        alpha = easeOut(seg(t, 200f, 320f))
                                        val sc = 1.4f - 0.4f * backOut(seg(t, 200f, 540f))
                                        scaleX = sc
                                        scaleY = sc
                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                                    }
                                    .marker(seg(t, 520f, 1000f), red, 14f, 6f, -5f),
                                f.fonts.display, FontWeight.Black, scaleX = 0.82f,
                            )
                            if (sub.isNotBlank()) {
                                Txt(sub.uppercase(), 26f, ZINE_INK, Modifier.graphicsLayer { alpha = easeOut(seg(t, 440f, 660f)) }, f.fonts.display, FontWeight.Black, scaleX = 0.82f)
                            }
                        }
                    }
                    2 -> {
                        val parts = f.phrases(if (words.size > 5) 2 else 1)
                        Column(
                            Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            parts.forEachIndexed { n, part ->
                                val at = 0.7f * n / parts.size
                                val pop = easeOut(seg((f.typed - at) * f.typeMs, 0f, 300f))
                                val side = if ((n + f.scene.variant) % 2 == 0) Alignment.Start else Alignment.End
                                val fs = fitSp(part.length, w, 0.47f, 120f, 40f)
                                Txt(
                                    part.uppercase(), fs, ZINE_INK,
                                    Modifier
                                        .align(side)
                                        .graphicsLayer {
                                            alpha = pop
                                            val sc = 1.45f - 0.45f * backOut(pop)
                                            scaleX = sc
                                            scaleY = sc
                                            rotationZ = (f.rnd(40 + n) - 0.5f) * 8f
                                            translationX = (1f - pop) * (if (side == Alignment.Start) -1f else 1f) * 90f * density
                                        },
                                    f.fonts.display, FontWeight.Black, scaleX = 0.8f, lineHeight = fs * 0.95f,
                                )
                            }
                        }
                        // coretan zigzag merah di bawah, tergambar bertahap setelah semua kata masuk
                        val zig = seg(t, 600f, 1200f)
                        Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(90.dp).padding(horizontal = 30.dp)) {
                            val pts = listOf(Offset(0f, 0.7f), Offset(0.22f, 0.25f), Offset(0.42f, 0.8f), Offset(0.66f, 0.2f), Offset(1f, 0.55f))
                            val total = pts.size - 1
                            val upto = zig * total
                            for (n in 0 until total) {
                                val part = (upto - n).coerceIn(0f, 1f)
                                if (part <= 0f) break
                                val a = Offset(pts[n].x * size.width, pts[n].y * size.height)
                                val bb = Offset(pts[n + 1].x * size.width, pts[n + 1].y * size.height)
                                drawLine(red, a, Offset(a.x + (bb.x - a.x) * part, a.y + (bb.y - a.y) * part), 5.dp.toPx(), StrokeCap.Round)
                            }
                        }
                    }
                    else -> Column(
                        Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val head = (words.take(ki) + words.drop(ki + 1)).joinToString(" ").ifBlank { f.cue.text }
                        Txt(
                            head.uppercase(), fitSp(head.length, w, 0.46f, 64f, 30f), ZINE_INK,
                            Modifier.graphicsLayer {
                                alpha = easeOut(seg(t, 0f, 200f))
                                val sc = 1.3f - 0.3f * backOut(seg(t, 0f, 360f))
                                scaleX = sc
                                scaleY = sc
                            },
                            f.fonts.display, FontWeight.Black, TextAlign.Center, scaleX = 0.82f, lineHeight = 60f,
                        )
                        // label hitam dengan kata kunci yang dicoret merah
                        Txt(
                            key.uppercase(), 30f, Color.White,
                            Modifier
                                .graphicsLayer { alpha = easeOut(seg(t, 300f, 460f)) }
                                .background(ZINE_INK)
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .strike(seg(t, 560f, 900f), red),
                            f.fonts.display, FontWeight.Black, scaleX = 0.85f, spacing = 1f,
                        )
                    }
                }
            }
        }
    }
}
