package com.zann.music.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * Kanvas dekorasi diperbesar [factor] dari kotak foto dan digambar di tengahnya (tanpa dipotong),
 * jadi partikel bisa keluar dari tepi foto seperti efek Discord.
 */
internal fun Modifier.decoOverflow(factor: Float): Modifier = layout { measurable, constraints ->
    val w = (constraints.maxWidth * factor).toInt()
    val h = (constraints.maxHeight * factor).toInt()
    val placeable = measurable.measure(Constraints.fixed(w, h))
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place((constraints.maxWidth - w) / 2, (constraints.maxHeight - h) / 2)
    }
}

/** Angka acak deterministik 0..1 dari (i, k). Sama setiap frame, jadi animasinya stabil. */
internal fun frameHash(i: Int, k: Int): Float {
    val x = sin(i * 12.9898f + k * 78.233f) * 43758.5453f
    return x - floor(x)
}

/** Dasar lingkaran foto di dalam kanvas [decoOverflow] 1.6x: jari-jari foto = min(size) / 3.2. */
private fun DrawScope.photoRadius(): Float = size.minDimension / 3.2f

/** Bola 3D mengkilap: badan berwarna, sorotan putih di kiri-atas, pantulan kecil di kanan-bawah, tepi terang. */
internal fun DrawScope.drawGlossyBubble(c: Offset, r: Float, tint: Color) {
    val hi = c + Offset(-r * 0.32f, -r * 0.34f)
    drawCircle(
        Brush.radialGradient(listOf(tint.copy(alpha = 0.22f), tint.copy(alpha = 0.7f), tint.copy(alpha = 0.95f)), center = hi, radius = r * 1.9f),
        radius = r, center = c,
    )
    drawCircle(Color.White.copy(alpha = 0.55f), radius = r * 0.96f, center = c, style = Stroke(r * 0.09f))
    drawCircle(Color.White.copy(alpha = 0.95f), radius = r * 0.28f, center = hi)
    drawCircle(Color.White.copy(alpha = 0.5f), radius = r * 0.10f, center = c + Offset(r * 0.38f, r * 0.42f))
}

/** Titik pada lingkaran [c] berjari-jari [rad] dan sudut [deg] (derajat). */
private fun polarPoint(c: Offset, rad: Float, deg: Float): Offset {
    val a = deg * PI.toFloat() / 180f
    return Offset(c.x + rad * kotlin.math.cos(a), c.y + rad * sin(a))
}

/** Petir zigzag dari [r0] ke [r1] pada sudut [deg]. Tiap segmen bergeser acak, [seed] mengubah bentuknya. */
private fun boltPath(c: Offset, r0: Float, r1: Float, deg: Float, seed: Int): Path = Path().apply {
    val steps = 6
    for (s in 0..steps) {
        val rr = r0 + (r1 - r0) * s / steps
        val jitter = if (s == 0 || s == steps) 0f else (frameHash(seed, s) - 0.5f) * 16f
        val p = polarPoint(c, rr, deg + jitter)
        if (s == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
}

/**
 * Cincin Petir Menggelegar: cincin biru listrik yang berkedip. Tiga kali per putaran busur petir baru
 * menyambar keluar dari foto, lalu memudar. Loop mulus karena semua frekuensi bilangan bulat.
 */
internal fun DrawScope.drawStormDeco(t: Float) {
    val c = center
    val r = photoRadius()
    val slot = floor(t * 3f).toInt()
    val local = t * 3f - slot
    val flash = (1f - local * 9f).coerceIn(0f, 1f)
    // Cahaya biru di belakang cincin yang ikut berkedip saat petir menyambar.
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFF5CC8FF).copy(alpha = 0.18f + 0.35f * flash), Color.Transparent),
            center = c, radius = r * 1.7f,
        ),
        radius = r * 1.7f, center = c,
    )
    // Cincin tipis yang bergetar.
    drawCircle(Color(0xFFBFE4FF).copy(alpha = 0.55f + 0.45f * flash), radius = r * 1.05f, center = c, style = Stroke(r * 0.035f))
    // Busur petir: lima sambaran kecil yang selalu ada, ditambah sambaran utama saat kilat.
    for (k in 0 until 5) {
        val deg = frameHash(slot, k) * 360f
        val path = boltPath(c, r * 1.05f, r * (1.25f + 0.25f * frameHash(slot, k + 9)), deg, slot * 7 + k)
        drawPath(path, Color(0xFF5CC8FF).copy(alpha = 0.35f + 0.5f * flash), style = Stroke(r * 0.09f, cap = StrokeCap.Round))
        drawPath(path, Color(0xFFF2FBFF).copy(alpha = 0.5f + 0.5f * flash), style = Stroke(r * 0.025f, cap = StrokeCap.Round))
    }
    // Percikan listrik kecil yang mengorbit.
    for (i in 0 until 10) {
        val deg = i * 36f + t * 360f * (if (i % 2 == 0) 1f else -2f)
        val p = polarPoint(c, r * (1.15f + 0.08f * sin(t * 2f * PI.toFloat() + i)), deg)
        drawCircle(Color.White.copy(alpha = 0.8f), radius = r * 0.035f, center = p)
    }
}

/**
 * Gelembung Imut 3D: delapan gelembung mengkilap mengorbit foto, sebagian berlawanan arah, plus hati mungil.
 */
internal fun DrawScope.drawCuteDeco(t: Float) {
    val c = center
    val r = photoRadius()
    val tints = listOf(Color(0xFFFFA8D4), Color(0xFFC7B8FF), Color(0xFFA8F2E2), Color(0xFFFFE08A))
    for (i in 0 until 8) {
        // Kecepatan bilangan bulat supaya loop mulus.
        val speed = if (i % 2 == 0) 1f else -2f
        val deg = i * 45f + t * 360f * speed
        val wobble = sin(t * 2f * PI.toFloat() + i) * r * 0.08f
        val p = polarPoint(c, r * 1.18f + wobble, deg)
        drawGlossyBubble(p, r * (0.13f + 0.05f * frameHash(i, 3)), tints[i % tints.size])
    }
    for (i in 0 until 4) {
        val deg = 45f + i * 90f - t * 360f
        val p = polarPoint(c, r * 1.42f, deg)
        drawHeart(p, r * 0.11f, Color(0xFFFF6FAE).copy(alpha = 0.9f))
    }
}

/** Bentuk kelelawar: dua sayap melengkung yang bisa mengepak lewat [flap] (0..1) dan badan kecil. */
internal fun batPath(c: Offset, s: Float, flap: Float): Path = Path().apply {
    for (side in listOf(-1f, 1f)) {
        moveTo(c.x, c.y)
        quadraticBezierTo(c.x + side * s * 0.6f, c.y - s * (0.45f + 0.35f * flap), c.x + side * s * 1.25f, c.y - s * (0.05f + 0.25f * flap))
        quadraticBezierTo(c.x + side * s * 0.85f, c.y + s * 0.15f, c.x + side * s * 0.6f, c.y + s * 0.05f)
        quadraticBezierTo(c.x + side * s * 0.4f, c.y + s * 0.35f, c.x + side * s * 0.15f, c.y + s * 0.35f)
        close()
    }
    addOval(Rect(c.x - s * 0.16f, c.y - s * 0.22f, c.x + s * 0.16f, c.y + s * 0.32f))
}

/**
 * Kelelawar Gotik Aesthetic: cahaya ungu redup, duri-duri kecil yang berkilau di sekeliling foto,
 * dan empat kelelawar siluet yang mengepak sambil mengorbit.
 */
internal fun DrawScope.drawGothicDeco(t: Float) {
    val c = center
    val r = photoRadius()
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFF7B2FBE).copy(alpha = 0.35f), Color(0xFF2A0A44).copy(alpha = 0.18f), Color.Transparent),
            center = c, radius = r * 1.8f,
        ),
        radius = r * 1.8f, center = c,
    )
    // Duri tajam di tepi foto, berkedip bergantian.
    for (i in 0 until 24) {
        val deg = i * 15f
        val tip = polarPoint(c, r * (1.12f + 0.06f * frameHash(i, 5)), deg)
        val base1 = polarPoint(c, r * 1.02f, deg - 3f)
        val base2 = polarPoint(c, r * 1.02f, deg + 3f)
        val alpha = 0.45f + 0.45f * sin(t * 2f * PI.toFloat() + i * 0.7f)
        val spike = Path().apply { moveTo(base1.x, base1.y); lineTo(tip.x, tip.y); lineTo(base2.x, base2.y); close() }
        drawPath(spike, Color(0xFFC77DFF).copy(alpha = alpha))
    }
    // Empat kelelawar mengorbit, mengepak dua kali per putaran.
    for (i in 0 until 4) {
        val deg = i * 90f + t * 360f
        val p = polarPoint(c, r * 1.5f, deg)
        val flap = (sin(t * 2f * PI.toFloat() * 6f + i) + 1f) / 2f
        drawPath(batPath(p, r * 0.16f, flap), Color(0xFF15001F).copy(alpha = 0.95f))
        drawPath(batPath(p, r * 0.16f, flap), Color(0xFFB36BFF).copy(alpha = 0.6f), style = Stroke(r * 0.012f))
    }
}

/**
 * Asap Hantu Seram: kabut hijau pucat yang naik dari tepi foto lalu memudar, dengan kilau dingin yang berkedip pelan.
 */
internal fun DrawScope.drawGhostDeco(t: Float) {
    val c = center
    val r = photoRadius()
    // Cincin hijau pucat yang berdenyut pelan.
    val breathe = 0.5f + 0.5f * sin(t * 2f * PI.toFloat())
    drawCircle(Color(0xFF9CFFD0).copy(alpha = 0.25f + 0.2f * breathe), radius = r * 1.06f, center = c, style = Stroke(r * 0.03f))
    // Asap yang naik: setiap asap berangkat dari titik acak di tepi, naik, lalu memudar.
    for (i in 0 until 9) {
        val phase = (frameHash(i, 1) + t) % 1f
        val baseDeg = frameHash(i, 2) * 360f
        val drift = sin(phase * 2f * PI.toFloat() + i) * r * 0.10f
        val origin = polarPoint(c, r * 1.02f, baseDeg)
        val p = Offset(origin.x + drift, origin.y - phase * r * 0.85f)
        val alpha = (1f - phase) * 0.55f
        val rad = r * (0.14f + 0.12f * phase)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFCFFFE8).copy(alpha = alpha), Color.Transparent),
                center = p, radius = rad,
            ),
            radius = rad, center = p,
        )
    }
    // Dua mata kecil yang berkilau sesekali di sisi atas (bukan gore, cuma aura seram manis).
    val blink = (t * 2f) % 1f
    val eyeAlpha = if (blink > 0.85f) (1f - blink) * 6f else 0.22f
    for (dx in listOf(-r * 0.16f, r * 0.16f)) {
        drawCircle(Color(0xFFB8FFE0).copy(alpha = eyeAlpha.coerceIn(0f, 1f)), radius = r * 0.045f, center = c + Offset(dx, -r * 1.25f))
    }
}
