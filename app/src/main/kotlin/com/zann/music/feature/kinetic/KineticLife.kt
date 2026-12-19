package com.zann.music.feature.kinetic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Lapisan "hidup": suasana (hujan, konfeti, debu cahaya, garis kecepatan, hati) dan siluet orang yang bergerak,
 * dipilih per ADEGAN dari kata-kata lirik + tempo. Semua dihitung dari waktu putar (aman untuk seek).
 */
internal enum class Feel { SAD, JOY, CALM, ENERGY, LOVE }

private val F_SAD = setOf(
    "sad", "cry", "tears", "alone", "lonely", "goodbye", "pain", "rain", "lost", "broken", "empty", "gone", "miss", "hurt", "sorry", "regret",
    "sedih", "tangis", "sendiri", "sepi", "hujan", "pergi", "luka", "rindu", "hilang", "kosong", "air", "mata", "sakit", "maaf", "sesal", "kenangan",
)
private val F_LOVE = setOf(
    "love", "heart", "kiss", "rose", "darling", "baby", "forever", "angel", "sweet", "touch", "hold",
    "cinta", "sayang", "hati", "kasih", "peluk", "manis", "bunga", "selamanya", "dekat", "bersama",
)
private val F_JOY = setOf(
    "happy", "smile", "laugh", "sun", "sunshine", "shine", "free", "celebrate", "party", "dance", "tonight",
    "senang", "bahagia", "tawa", "senyum", "pesta", "joget", "bebas", "gembira", "ceria", "terang",
)
private val F_ENERGY = setOf(
    "fire", "run", "wild", "burn", "jump", "loud", "crazy", "fast", "go", "rise", "fight", "power",
    "api", "lari", "gila", "semangat", "naik", "hidup", "berani", "lawan", "kencang", "cepat",
)
private val F_CALM = setOf(
    "slow", "peace", "dream", "wind", "sunset", "sky", "ocean", "breathe", "quiet", "home", "morning",
    "pelan", "tenang", "mimpi", "angin", "senja", "langit", "laut", "pulang", "pagi", "damai", "bintang",
)

private fun feelOf(t: Timeline, scene: Scene): Feel {
    val m = t.mood
    var sad = 0f; var love = 0f; var joy = 0f; var energy = 0f; var calm = 0f
    for (i in scene.first..scene.last) {
        val c = t.cues.getOrNull(i) ?: continue
        for (raw in c.words) {
            val w = raw.lowercase().filter { it.isLetter() }
            if (w in F_SAD) sad += 2f
            if (w in F_LOVE) love += 2f
            if (w in F_JOY) joy += 2f
            if (w in F_ENERGY) energy += 2f
            if (w in F_CALM) calm += 2f
        }
    }
    // watak lagu & tempo jadi dasar bila kata-katanya netral
    when (m.archetype) {
        Archetype.MELANCHOLY -> sad += 1.5f
        Archetype.ENERGY -> energy += 1.5f
        Archetype.CALM -> calm += 1.5f
        Archetype.STORY_POP -> joy += 1.5f
        Archetype.CODE_DARK -> calm += 0.8f
    }
    if (m.pace > 1.15f) { energy += 1f; joy += 0.5f }
    if (m.calm > 0.6f) { calm += 1f; sad += 0.5f }
    // sedikit variasi per adegan agar tidak terus sama saat nilainya seri
    sad += m.rnd(scene.index, 301) * 0.9f
    love += m.rnd(scene.index, 302) * 0.9f
    joy += m.rnd(scene.index, 303) * 0.9f
    energy += m.rnd(scene.index, 304) * 0.9f
    calm += m.rnd(scene.index, 305) * 0.9f
    val best = maxOf(sad, love, joy, energy, calm)
    return when (best) {
        sad -> Feel.SAD
        love -> Feel.LOVE
        energy -> Feel.ENERGY
        joy -> Feel.JOY
        else -> Feel.CALM
    }
}

private fun isLightStyle(s: KineticStyle) = s == KineticStyle.EDITORIAL || s == KineticStyle.PAPER || s == KineticStyle.ZINE

@Composable
internal fun LifeLayer(f: Frame) {
    val scene = f.scene
    val feel = remember(f.t, scene.index) { feelOf(f.t, scene) }
    val light = isLightStyle(scene.style)
    val ms = f.ms
    Canvas(Modifier.fillMaxSize()) {
        val fade = easeOut((f.sceneMs / 700f).coerceIn(0f, 1f))
        drawDepth(f, ms, light, fade)
        drawAtmosphere(feel, f, ms, light, fade)
        drawVignette(light, fade)
    }
}

// ---------------------------------------------------------------- kedalaman sinematik

/** Cahaya lembut yang melayang pelan dan bokeh tiga lapis kedalaman: latar terasa hidup tanpa mengganggu teks. */
private fun DrawScope.drawDepth(f: Frame, ms: Long, light: Boolean, fade: Float) {
    val m = f.mood
    val t = ms / 1000f
    val w = size.width
    val h = size.height
    for (k in 0 until 3) {
        val c = if (k % 2 == 0) m.accent else m.accent2
        val center = Offset(
            w * (0.5f + 0.42f * sin(t * (0.11f + 0.05f * k) + m.rnd(k, 31) * 6.28f)),
            h * (0.45f + 0.36f * cos(t * (0.09f + 0.04f * k) + m.rnd(k, 32) * 6.28f)),
        )
        val r = w * 0.75f
        drawCircle(
            Brush.radialGradient(listOf(c.copy(alpha = (if (light) 0.14f else 0.22f) * fade), Color.Transparent), center = center, radius = r),
            radius = r,
            center = center,
        )
    }
    for (k in 0 until 26) {
        val depth = 0.3f + 0.7f * m.rnd(k, 33)
        val sp = 0.02f + 0.05f * depth
        val dir = if (k % 2 == 0) 1f else -1f
        val x = (((m.rnd(k, 34) + t * sp * dir) % 1f) + 1f) % 1f * w
        val y = (((m.rnd(k, 35) - t * sp * 1.4f) % 1f) + 1f) % 1f * h
        val tw = 0.6f + 0.4f * sin(t * (0.8f + depth) + k)
        val c = if (k % 3 == 0) m.accent2 else m.accent
        drawCircle(c.copy(alpha = (0.05f + 0.11f * depth) * tw * fade), (6f + 26f * depth) * density, Offset(x, y))
    }
}

private fun DrawScope.drawVignette(light: Boolean, fade: Float) {
    drawRect(
        Brush.radialGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = (if (light) 0.10f else 0.36f) * fade)),
            center = Offset(size.width / 2f, size.height / 2f),
            radius = max(size.width, size.height) * 0.75f,
        ),
    )
}

// ---------------------------------------------------------------- suasana

private fun DrawScope.drawAtmosphere(feel: Feel, f: Frame, ms: Long, light: Boolean, fade: Float) {
    val w = size.width
    val h = size.height
    val m = f.mood
    val sIdx = f.scene.index
    val t = ms / 1000f
    val base = if (light) Color(0xFF22222A) else Color.White
    when (feel) {
        Feel.SAD -> {
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF0A1226).copy(alpha = (if (light) 0.10f else 0.30f) * fade))))
            val n = 70
            for (k in 0 until n) {
                val sp = 0.9f + m.rnd(k, 11) * 0.9f
                val x0 = m.rnd(k, 12)
                val y = ((t * sp * 0.9f + m.rnd(k, 13)) % 1f)
                val x = ((x0 + y * 0.12f) % 1f) * w
                val len = (14f + 22f * m.rnd(k, 14)) * density
                val a = (0.10f + 0.20f * m.rnd(k, 15)) * fade
                drawLine(
                    (if (light) Color(0xFF3A4660) else Color(0xFFBFD0FF)).copy(alpha = a),
                    Offset(x, y * (h + len) - len),
                    Offset(x - len * 0.13f, y * (h + len)),
                    strokeWidth = 1.2f * density,
                    cap = StrokeCap.Round,
                )
            }
        }
        Feel.JOY -> {
            val cols = listOf(m.accent, m.accent2, Color(0xFFFFC857), Color(0xFFFF6B9D), Color(0xFF5CE1E6))
            for (k in 0 until 44) {
                val sp = 0.18f + m.rnd(k, 21) * 0.22f
                val y = ((t * sp + m.rnd(k, 22)) % 1f)
                val x = (m.rnd(k, 23) + 0.04f * sin(t * (0.8f + m.rnd(k, 24)) + k)) * w
                val sz = (5f + 7f * m.rnd(k, 25)) * density
                rotate(t * (90f + 200f * m.rnd(k, 26)) + k * 30f, Offset(x, y * h)) {
                    drawRect(cols[k % cols.size].copy(alpha = 0.75f * fade), Offset(x - sz / 2, y * h - sz / 4), Size(sz, sz * 0.5f))
                }
            }
        }
        Feel.CALM -> {
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0xFFFFB46B).copy(alpha = (if (light) 0.22f else 0.20f) * fade), Color.Transparent),
                    center = Offset(w * (if (m.rnd(sIdx, 31) < 0.5f) 0.2f else 0.8f), h * 0.86f),
                    radius = w * 0.75f,
                ),
            )
            for (k in 0 until 30) {
                val x = (m.rnd(k, 32) + 0.03f * sin(t * 0.4f + k)) * w
                val y = ((m.rnd(k, 33) - t * (0.015f + 0.02f * m.rnd(k, 34))) % 1f + 1f) % 1f * h
                val tw = 0.5f + 0.5f * sin(t * (0.9f + m.rnd(k, 35)) + k * 2f)
                drawCircle(Color(0xFFFFE2B0).copy(alpha = (if (light) 0.5f else 0.18f + 0.35f * tw) * fade), (1.6f + 2.4f * m.rnd(k, 36)) * density, Offset(x, y))
            }
        }
        Feel.ENERGY -> {
            val beat = 1f - easeOut((f.since / 420f).coerceIn(0f, 1f))
            drawRect(m.accent.copy(alpha = 0.10f * beat * fade))
            for (k in 0 until 22) {
                val sp = 1.2f + m.rnd(k, 41) * 1.6f
                val x = ((t * sp + m.rnd(k, 42)) % 1.4f - 0.2f) * w
                val y = m.rnd(k, 43) * h
                val len = (60f + 140f * m.rnd(k, 44)) * density
                drawLine(base.copy(alpha = 0.16f * fade), Offset(x, y), Offset(x - len, y), strokeWidth = 1.6f * density, cap = StrokeCap.Round)
            }
            for (k in 0 until 26) {
                val y = (1f - ((t * (0.2f + 0.3f * m.rnd(k, 45)) + m.rnd(k, 46)) % 1f)) * h
                val x = (m.rnd(k, 47) + 0.03f * sin(t * 3f + k)) * w
                drawCircle(m.accent2.copy(alpha = 0.55f * fade), (1.5f + 2.5f * m.rnd(k, 48)) * density, Offset(x, y))
            }
        }
        Feel.LOVE -> {
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFFF4D7D).copy(alpha = (if (light) 0.10f else 0.14f) * fade))))
            for (k in 0 until 14) {
                val y = (1f - ((t * (0.06f + 0.08f * m.rnd(k, 51)) + m.rnd(k, 52)) % 1f))
                val x = (m.rnd(k, 53) + 0.03f * sin(t * 0.9f + k)) * w
                val s = (9f + 16f * m.rnd(k, 54)) * density
                val a = (sin(y * PI.toFloat())).coerceIn(0f, 1f) * 0.55f * fade
                heart(Offset(x, y * h), s, (if (k % 2 == 0) Color(0xFFFF5C8A) else m.accent).copy(alpha = a))
            }
        }
    }
}

private fun DrawScope.heart(c: Offset, s: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y + s * 0.35f)
        cubicTo(c.x - s * 0.9f, c.y - s * 0.15f, c.x - s * 0.5f, c.y - s * 0.75f, c.x, c.y - s * 0.3f)
        cubicTo(c.x + s * 0.5f, c.y - s * 0.75f, c.x + s * 0.9f, c.y - s * 0.15f, c.x, c.y + s * 0.35f)
        close()
    }
    drawPath(p, color)
}

// ---------------------------------------------------------------- orang (siluet)

/** Sudut dihitung dari "lurus ke bawah"; positif = ke arah hadap. */
private class Fig(
    val hipX: Float, val hipY: Float, val face: Float, val u: Float,
    val torso: Float, val headTilt: Float,
    val thighA: Float, val shinA: Float, val thighB: Float, val shinB: Float,
    val armA1: Float, val armA2: Float, val armB1: Float, val armB2: Float,
)

private fun DrawScope.limb(from: Offset, a1: Float, l1: Float, a2: Float, l2: Float, face: Float, w: Float, c: Color) {
    val j = Offset(from.x + sin(a1) * l1 * face, from.y + cos(a1) * l1)
    val e = Offset(j.x + sin(a2) * l2 * face, j.y + cos(a2) * l2)
    drawLine(c, from, j, strokeWidth = w, cap = StrokeCap.Round)
    drawLine(c, j, e, strokeWidth = w * 0.88f, cap = StrokeCap.Round)
}

private fun DrawScope.figure(p: Fig, c: Color) {
    val u = p.u
    val hip = Offset(p.hipX, p.hipY)
    val neck = Offset(hip.x + sin(p.torso) * 0.34f * u * p.face, hip.y - cos(p.torso) * 0.34f * u)
    val th = p.torso + p.headTilt
    val head = Offset(neck.x + sin(th) * 0.095f * u * p.face, neck.y - cos(th) * 0.095f * u)
    val lw = 0.075f * u
    // kaki & lengan belakang dulu (sedikit lebih redup lewat alpha), lalu badan
    val back = c.copy(alpha = c.alpha * 0.78f)
    limb(hip, p.thighB, 0.24f * u, p.shinB, 0.24f * u, p.face, lw, back)
    limb(neck, p.armB1, 0.17f * u, p.armB2, 0.16f * u, p.face, lw * 0.8f, back)
    drawLine(c, hip, neck, strokeWidth = lw * 1.7f, cap = StrokeCap.Round)
    limb(hip, p.thighA, 0.24f * u, p.shinA, 0.24f * u, p.face, lw, c)
    limb(neck, p.armA1, 0.17f * u, p.armA2, 0.16f * u, p.face, lw * 0.8f, c)
    drawCircle(c, 0.072f * u, head)
}

private fun DrawScope.drawPeople(feel: Feel, f: Frame, ms: Long, light: Boolean, fade: Float) {
    val w = size.width
    val h = size.height
    val m = f.mood
    val t = ms / 1000f
    val u = h * 0.36f
    val ground = h * 0.94f
    val left = m.rnd(f.scene.index, 61) < 0.5f
    val face = if (left) 1f else -1f
    val a = (if (light) 0.80f else 0.30f) * fade
    val col = if (light) Color(0xFF1B1B20).copy(alpha = a) else Color.White.copy(alpha = a).let { lerpTint(it, m.accent, 0.25f) }
    val sp = f.sceneProgress
    val tau = (2 * PI).toFloat()

    fun shadow(cx: Float, rx: Float) {
        drawOval(col.copy(alpha = col.alpha * 0.35f), Offset(cx - rx, ground - 0.012f * u), Size(rx * 2, 0.03f * u))
    }

    when (feel) {
        Feel.SAD -> {
            val cx = if (left) w * 0.24f else w * 0.76f
            val sob = 0.025f * sin(t * 9f) * (0.5f + 0.5f * sin(t * 0.7f))
            val breathe = 0.012f * sin(t * 1.6f)
            shadow(cx, 0.32f * u)
            figure(
                Fig(cx, ground - 0.07f * u, face, u,
                    torso = 0.75f + sob + breathe, headTilt = 0.55f,
                    thighA = 2.25f, shinA = 0.15f, thighB = 2.05f, shinB = 0.05f,
                    armA1 = 1.1f, armA2 = 2.5f, armB1 = 0.9f, armB2 = 2.2f),
                col,
            )
        }
        Feel.JOY -> {
            val cx = if (left) w * 0.24f else w * 0.76f
            val bps = 1.8f + 0.5f * (m.pace - 1f)
            val ph = t * bps * tau
            val hop = abs(sin(ph / 2f))
            shadow(cx, (0.3f - 0.08f * hop) * u)
            figure(
                Fig(cx + 0.04f * u * sin(ph / 2f), ground - 0.47f * u - 0.07f * u * hop, face, u,
                    torso = 0.06f * sin(ph / 2f), headTilt = 0.1f * sin(ph),
                    thighA = 0.35f * sin(ph / 2f) + 0.1f, shinA = 0.35f * sin(ph / 2f) - 0.35f * hop,
                    thighB = -0.35f * sin(ph / 2f) - 0.1f, shinB = -0.35f * sin(ph / 2f) - 0.2f * hop,
                    armA1 = 2.7f + 0.35f * sin(ph), armA2 = 2.9f + 0.4f * sin(ph),
                    armB1 = 2.7f - 0.35f * sin(ph), armB2 = 2.9f - 0.4f * sin(ph)),
                col,
            )
        }
        Feel.CALM -> {
            val cx = w * (0.18f + 0.64f * (if (left) sp else 1f - sp))
            val ph = t * 0.95f * tau
            val s = sin(ph)
            shadow(cx, 0.28f * u)
            figure(
                Fig(cx, ground - 0.47f * u + 0.008f * u * abs(cos(ph)), face, u,
                    torso = 0.05f, headTilt = -0.03f,
                    thighA = 0.5f * s, shinA = 0.5f * s - 0.35f * (0.5f + 0.5f * cos(ph)),
                    thighB = -0.5f * s, shinB = -0.5f * s - 0.35f * (0.5f - 0.5f * cos(ph)),
                    armA1 = -0.45f * s, armA2 = -0.45f * s + 0.2f,
                    armB1 = 0.45f * s, armB2 = 0.45f * s + 0.2f),
                col,
            )
        }
        Feel.ENERGY -> {
            val cx = w * (-0.05f + 1.1f * (if (left) sp else 1f - sp))
            val ph = t * 2.6f * m.pace.coerceIn(0.8f, 1.5f) * tau
            val s = sin(ph)
            val c2 = cos(ph)
            shadow(cx, 0.34f * u)
            figure(
                Fig(cx, ground - 0.45f * u - 0.03f * u * abs(c2), face, u,
                    torso = 0.32f, headTilt = -0.12f,
                    thighA = 0.95f * s + 0.15f, shinA = 0.95f * s - 0.9f * (0.5f + 0.5f * c2) - 0.2f,
                    thighB = -0.95f * s + 0.15f, shinB = -0.95f * s - 0.9f * (0.5f - 0.5f * c2) - 0.2f,
                    armA1 = -0.9f * s + 0.4f, armA2 = -0.9f * s + 1.7f,
                    armB1 = 0.9f * s + 0.4f, armB2 = 0.9f * s + 1.7f),
                col,
            )
        }
        Feel.LOVE -> {
            val cx = if (left) w * 0.26f else w * 0.74f
            val sway = sin(t * 1.1f)
            val gap = 0.20f * u
            shadow(cx, 0.5f * u)
            val lean = 0.10f + 0.03f * sway
            // dua orang berhadapan, berpelukan sambil berayun pelan
            figure(
                Fig(cx - gap + 0.02f * u * sway, ground - 0.47f * u, 1f, u,
                    torso = lean, headTilt = 0.15f,
                    thighA = 0.04f * sway, shinA = 0f, thighB = -0.04f * sway, shinB = 0f,
                    armA1 = 1.25f, armA2 = 1.55f, armB1 = 0.9f, armB2 = 1.2f),
                col,
            )
            figure(
                Fig(cx + gap + 0.02f * u * sway, ground - 0.47f * u, -1f, u * 0.93f,
                    torso = lean + 0.03f, headTilt = 0.2f,
                    thighA = -0.04f * sway, shinA = 0f, thighB = 0.04f * sway, shinB = 0f,
                    armA1 = 1.25f, armA2 = 1.55f, armB1 = 0.9f, armB2 = 1.2f),
                col,
            )
        }
    }
}

private fun lerpTint(a: Color, b: Color, t: Float): Color =
    Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, a.alpha)
