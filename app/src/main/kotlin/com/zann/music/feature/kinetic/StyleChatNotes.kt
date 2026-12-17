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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// ------------------------------------------------------------------ CHAT

private class Bubble(val text: String, val mine: Boolean, val popMs: Float, val age: Int)

@Composable
internal fun ChatStyle(f: Frame) {
    val sign = if (f.mood.rnd(f.scene.index, 4) < 0.5f) 1f else -1f
    val bubbles = ArrayList<Bubble>()
    var dotsMine: Boolean? = null
    for (k in maxOf(f.scene.first, f.i - 2)..f.i) {
        val c = f.cueAt(k) ?: continue
        val parts = f.phrases(if (c.words.size > 8) 3 else 2, c)
        parts.forEachIndexed { n, p ->
            val mine = (n + (k - f.scene.first) + f.scene.variant) % 2 == 1
            if (k < f.i) {
                bubbles.add(Bubble(p, mine, 1000f, f.i - k))
            } else {
                val at = 0.9f * n / parts.size
                if (f.typed >= at) {
                    bubbles.add(Bubble(p, mine, (f.typed - at) * f.typeMs, 0))
                } else if (dotsMine == null && (at - f.typed) * f.typeMs < 360f) {
                    dotsMine = mine
                }
            }
        }
    }
    val shown = bubbles.takeLast(6)
    val latest = shown.lastOrNull { it.age == 0 }
    val settle = if (latest == null) 1f else easeOut(latest.popMs / 320f)

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF050507), f.mood.dark.mix(f.accent, 0.12f)))),
    ) {
        // kepala percakapan
        Row(Modifier.align(Alignment.TopCenter).padding(top = 30.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).background(f.accent.copy(alpha = 0.9f), CircleShape))
            Spacer(Modifier.width(8.dp))
            Txt("Lirik", 15f, Color.White.copy(alpha = 0.85f), weight = FontWeight.SemiBold, family = f.fonts.sans)
        }
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .graphicsLayer {
                    rotationY = sign * 9f * f.mood.tilt
                    rotationX = 3f * swing(f.ms, 2900f)
                    translationY = (1f - settle) * 46f
                    cameraDistance = 14f * density
                },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            shown.forEach { b ->
                val pop = (b.popMs / 320f).coerceIn(0f, 1f)
                val round = 22.dp
                val tail = 6.dp
                val shape = RoundedCornerShape(
                    topStart = round, topEnd = round,
                    bottomStart = if (b.mine) round else tail, bottomEnd = if (b.mine) tail else round,
                )
                Txt(
                    b.text, 22f, Color.White,
                    Modifier
                        .align(if (b.mine) Alignment.End else Alignment.Start)
                        .widthIn(max = 310.dp)
                        .graphicsLayer {
                            alpha = pop * (1f - 0.28f * (b.age).coerceAtMost(2))
                            val sc = 0.55f + 0.45f * backOut(pop)
                            scaleX = sc
                            scaleY = sc
                            translationY = (1f - pop) * 70f
                            transformOrigin = TransformOrigin(if (b.mine) 1f else 0f, 1f)
                            blurFx(0f, 16f * (1f - pop))
                        }
                        .background(if (b.mine) f.accent else Color(0xFF2C2C30), shape)
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                    family = f.fonts.sans, weight = FontWeight.SemiBold,
                )
            }
            val dm = dotsMine
            if (dm != null) {
                Row(
                    Modifier
                        .align(if (dm) Alignment.End else Alignment.Start)
                        .background(if (dm) f.accent.copy(alpha = 0.55f) else Color(0xFF2C2C30), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (d in 0 until 3) {
                        val a = 0.35f + 0.65f * (0.5f + 0.5f * sin(f.ms / 150f - d * 0.9f))
                        Box(Modifier.size(8.dp).graphicsLayer { alpha = a }.background(Color.White, CircleShape))
                    }
                }
            }
        }
        // kolom pesan di bawah
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) { Txt("Pesan", 14f, Color.White.copy(alpha = 0.3f), family = f.fonts.sans) }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(30.dp).background(Color.White.copy(alpha = 0.12f), CircleShape))
        }
    }
}

// ------------------------------------------------------------------ CATATAN

private val NOTE_YELLOW = Color(0xFFE9B93A)

@Composable
private fun ToolbarIcons(tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // sidebar
        Canvas(Modifier.size(20.dp, 16.dp)) {
            val sw = 1.5.dp.toPx()
            drawRoundRect(tint, size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = Stroke(sw))
            drawLine(tint, Offset(size.width * 0.36f, 0f), Offset(size.width * 0.36f, size.height), sw)
        }
        // kembali / maju
        Txt("‹", 22f, tint, family = FontFamilyHolder.sans)
        Txt("›", 22f, tint.copy(alpha = 0.4f), family = FontFamilyHolder.sans)
        // tulis
        Canvas(Modifier.size(18.dp)) {
            val sw = 1.5.dp.toPx()
            drawRoundRect(tint, size = Size(size.width * 0.85f, size.height * 0.85f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = Stroke(sw))
            drawLine(tint, Offset(size.width * 0.35f, size.height * 0.7f), Offset(size.width * 0.95f, size.height * 0.1f), sw * 1.6f, StrokeCap.Round)
        }
        Txt("Aa", 15f, tint, weight = FontWeight.SemiBold, family = FontFamilyHolder.sans)
        // daftar
        Canvas(Modifier.size(18.dp)) {
            val sw = 1.5.dp.toPx()
            for (n in 0 until 3) {
                val y = size.height * (0.2f + 0.3f * n)
                drawCircle(tint, 1.4.dp.toPx(), Offset(size.width * 0.08f, y))
                drawLine(tint, Offset(size.width * 0.3f, y), Offset(size.width, y), sw, StrokeCap.Round)
            }
        }
        // tabel
        Canvas(Modifier.size(18.dp)) {
            val sw = 1.4.dp.toPx()
            drawRoundRect(tint, size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = Stroke(sw))
            drawLine(tint, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), sw)
            drawLine(tint, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), sw)
        }
    }
}

/** Font sans cadangan untuk ikon toolbar (tidak perlu font bawaan untuk satu-dua simbol). */
private object FontFamilyHolder {
    val sans: androidx.compose.ui.text.font.FontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif
}

/** Isi catatan: baris-baris dari [from] sampai baris aktif; kata terakhir yang sedang diketik masih redup. */
@Composable
private fun NotesBody(f: Frame, from: Int, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (k in from..f.i) {
            val c = f.cueAt(k) ?: continue
            val title = k == from
            val active = k == f.i
            val text = if (active) f.shown else c.text
            val size = if (title) 30f else 24f
            val color = if (active) Color.White else Color.White.copy(alpha = if (f.i - k > 2) 0.45f else 0.78f)
            val cut = if (active && f.typingNow) text.lastIndexOf(' ') + 1 else text.length
            TxtA(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = color)) { append(text.substring(0, cut)) }
                    withStyle(SpanStyle(color = color.copy(alpha = 0.42f))) { append(text.substring(cut)) }
                    if (active && f.cursorOn) withStyle(SpanStyle(color = NOTE_YELLOW, fontWeight = FontWeight.Black)) { append("|") }
                },
                size, color, family = f.fonts.sans, weight = if (title) FontWeight.Bold else FontWeight.Medium,
                lineHeight = size * 1.3f,
            )
        }
    }
}

@Composable
private fun NotesScreen(f: Frame, from: Int) {
    val sign = if (f.mood.rnd(f.scene.index, 6) < 0.5f) 1f else -1f
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1D1D1F), Color(0xFF151517))))) {
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationY = sign * 5f * f.mood.tilt * swing(f.ms, 3300f)
                    rotationX = 2f * f.mood.tilt
                    cameraDistance = 14f * density
                }
                .padding(horizontal = 26.dp, vertical = 30.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                for ((n, c) in listOf(Color(0xFFFF5F57), Color(0xFFFFBD2E), Color(0xFF28C840)).withIndex()) {
                    Box(Modifier.size(10.dp).background(c.copy(alpha = 0.9f), CircleShape))
                    if (n < 2) Spacer(Modifier.width(6.dp))
                }
                Spacer(Modifier.width(18.dp))
                ToolbarIcons(Color.White.copy(alpha = 0.62f))
            }
            Spacer(Modifier.height(34.dp))
            Txt("Catatan", 12f, NOTE_YELLOW, family = f.fonts.sans, weight = FontWeight.SemiBold, spacing = 1f)
            Spacer(Modifier.height(10.dp))
            NotesBody(f, from)
        }
    }
}

@Composable
internal fun NotesStyle(f: Frame) = NotesScreen(f, f.scene.first)

// ------------------------------------------------------------------ CATATAN -> LAYAR KUNCI

/** Baris pertama adegan diketik di catatan; sesudahnya layar kunci malam: jam dua warna, hujan, stickman. */
@Composable
internal fun NotesLockStyle(f: Frame) {
    val first = f.scene.first
    val single = f.scene.last == first
    val notes = f.i == first && (!single || f.progress < 0.55f)
    if (notes) {
        NotesScreen(f, first)
        return
    }
    val lockStart = if (single) f.cue.start + (0.55f * f.dur).toLong() else (f.cueAt(first + 1)?.start ?: f.cue.start)
    val reveal = easeOut(((f.ms - lockStart).coerceAtLeast(0)) / 520f)
    LockScreen(f, reveal)
}

@Composable
private fun LockScreen(f: Frame, reveal: Float) {
    val date = remember { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()) }
    val base = 21 * 60 + 7 + f.variantMinutes()
    val minutes = base + (f.ms / 60000L).toInt()
    val hh = ((minutes / 60) % 24).toString().padStart(2, '0')
    val mm = (minutes % 60).toString().padStart(2, '0')
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = reveal
                val z = 1.12f - 0.12f * reveal
                scaleX = z
                scaleY = z
                blurFx(18f * (1f - reveal))
            }
            .background(Brush.verticalGradient(listOf(Color(0xFF0B1022).mix(f.accent, 0.10f), Color(0xFF161C36), Color(0xFF090C18)))),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // hujan rintik: miring, tiap tetes punya kecepatan sendiri; percikan kecil di dasar
            for (n in 0 until 64) {
                val speed = 1000f + (n % 7) * 120f
                val p = ((f.ms / speed) + n * 0.173f) % 1f
                val x = size.width * (((n * 0.618f) % 1f)) - p * 14.dp.toPx()
                val y = size.height * p
                val len = (10 + n % 5 * 3).dp.toPx()
                if (p < 0.93f) {
                    drawLine(Color(0x557FA6E8), Offset(x, y), Offset(x - 3.dp.toPx(), y + len), 1.dp.toPx())
                } else {
                    val s = (p - 0.93f) / 0.07f
                    drawOval(
                        Color(0x447FA6E8).copy(alpha = 0.3f * (1f - s)),
                        Offset(x - 6.dp.toPx() * s, size.height * 0.93f - 1.5.dp.toPx() * s),
                        Size(12.dp.toPx() * s, 3.dp.toPx() * s),
                        style = Stroke(1.dp.toPx()),
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Txt(date, 15f, Color.White.copy(alpha = 0.78f), family = f.fonts.sans, weight = FontWeight.SemiBold, align = TextAlign.Center)
            TxtA(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White)) { append(hh) }
                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.55f))) { append(":") }
                    withStyle(SpanStyle(color = f.accent)) { append(mm) }
                },
                92f, Color.White, family = f.fonts.sans, weight = FontWeight.Bold, spacing = -3f,
            )
            Spacer(Modifier.height(16.dp))
            val cut = f.typedCount.coerceIn(0, f.cue.text.length)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val fs = fitSp(f.cue.text.length.coerceAtMost(46), maxWidth.value, 0.56f, 28f, 17f)
                TxtA(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = f.accent)) { append(f.cue.text.substring(0, cut)) }
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.3f))) { append(f.cue.text.substring(cut)) }
                    },
                    fs, Color.White, Modifier.fillMaxWidth(), f.fonts.sans, FontWeight.Bold, TextAlign.Center, lineHeight = fs * 1.25f,
                )
            }
            Spacer(Modifier.height(34.dp))
            Stickman(f)
        }
    }
}

/** Menit tambahan 0..59 yang unik per lagu, supaya jam di layar kunci tidak selalu sama. */
private fun Frame.variantMinutes(): Int = (mood.rnd(1, 9) * 50f).toInt()

@Composable
private fun Stickman(f: Frame) {
    val w = 84.dp
    val h = 124.dp
    Canvas(
        Modifier
            .size(w, h)
            .graphicsLayer { translationX = (f.sceneProgress - 0.5f) * 150f * density },
    ) {
        val sw = 3.dp.toPx()
        val t = f.ms / 240f
        val swing = sin(t) * 0.55f
        val bob = abs(sin(t)) * 2.dp.toPx()
        val cx = size.width / 2f
        val head = Offset(cx, size.height * 0.30f - bob)
        val neck = Offset(cx, size.height * 0.37f - bob)
        val hip = Offset(cx, size.height * 0.64f - bob)
        val leg = size.height * 0.34f
        val arm = size.height * 0.22f
        fun limb(from: Offset, len: Float, ang: Float): Offset = Offset(from.x + sin(ang) * len, from.y + cos(ang) * len)
        // payung di atas kepala
        val handHold = limb(Offset(cx, size.height * 0.44f - bob), arm, 0.55f)
        drawLine(Color.White, handHold, Offset(cx + 2.dp.toPx(), head.y - 12.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        drawArc(f.accent, 180f, 180f, true, Offset(cx - 30.dp.toPx(), head.y - 40.dp.toPx()), Size(60.dp.toPx(), 56.dp.toPx()))
        drawCircle(Color.White, 8.dp.toPx(), head, style = Stroke(sw))
        drawLine(Color.White, neck, hip, sw, StrokeCap.Round)
        drawLine(Color.White, Offset(cx, size.height * 0.44f - bob), handHold, sw, StrokeCap.Round)
        drawLine(Color.White, Offset(cx, size.height * 0.44f - bob), limb(Offset(cx, size.height * 0.44f - bob), arm, -swing * 0.9f - 0.2f), sw, StrokeCap.Round)
        drawLine(Color.White, hip, limb(hip, leg, swing), sw, StrokeCap.Round)
        drawLine(Color.White, hip, limb(hip, leg, -swing), sw, StrokeCap.Round)
    }
}
