package com.zann.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zann.music.data.profile.AvatarFrame

/** Tebal cincin bingkai relatif terhadap diameter total (mengikuti contoh: sekitar 9%). */
private const val FRAME_THICKNESS = 0.092f

/** Tebal cincin untuk diameter [avatar]. Foto harus diberi jarak sebesar ini dari tepi luar. */
fun avatarFrameThickness(avatar: Dp): Dp = avatar * FRAME_THICKNESS

/** Jarak foto dari tepi kotak: cincin logam tebal, dekorasi (sakura/horor) hanya rim tipis. */
fun avatarFrameInset(frame: AvatarFrame, avatar: Dp): Dp = when {
    frame == AvatarFrame.NONE -> 0.dp
    frame.ring -> avatarFrameThickness(avatar) * 0.85f
    else -> avatar * 0.06f
}

// Warna cincin tembaga rose gold, diambil dari foto contoh: krem terang di kanan-bawah, tembaga di kiri, gelap di atas.
private val RoseCream = Color(0xFFF8EBDA)
private val RoseLight = Color(0xFFF2DFC6)
private val RoseCopper = Color(0xFFC08A73)
private val RoseGlow = Color(0xFFE9C9B0)
private val RoseDeep = Color(0xFFA87C68)
private val RoseShade = Color(0xFF947561)
private val RoseEdge = Color(0xFF6E4A3A)

/**
 * Cincin logam digambar tepat di tepi luar kotak [modifier] (berbentuk lingkaran, tidak melewati batas kotak).
 * Ada pantulan cahaya tipis yang berputar pelan supaya terasa seperti logam sungguhan.
 */
@Composable
fun AvatarFrameRing(frame: AvatarFrame, modifier: Modifier = Modifier, shine: Boolean = true) {
    if (frame == AvatarFrame.NONE) return
    if (!frame.ring) {
        AvatarDeco(frame, modifier)
        return
    }
    val spin by rememberInfiniteTransition(label = "frameShine").animateFloat(
        0f, 360f, infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart), label = "frameShineV",
    )
    Canvas(modifier) {
        val d = size.minDimension
        val c = Offset(size.width / 2f, size.height / 2f)
        val t = d * FRAME_THICKNESS
        val rMid = d / 2f - t / 2f
        val topLeft = Offset(c.x - rMid, c.y - rMid)
        val arcSize = androidx.compose.ui.geometry.Size(rMid * 2, rMid * 2)

        // Bayangan lembut di luar cincin (memberi kesan timbul).
        drawCircle(
            Brush.radialGradient(
                0.90f to Color.Transparent, 0.97f to Color.Black.copy(alpha = 0.28f), 1f to Color.Transparent,
                center = c, radius = d / 2f,
            ),
            radius = d / 2f, center = c,
        )

        // Badan logam: gradien sapuan, terang di kanan-bawah, tembaga di kiri, gelap di atas.
        val body = Brush.sweepGradient(
            0.000f to RoseCream, 0.125f to Color(0xFFF8EBDA), 0.250f to RoseLight, 0.375f to RoseCopper,
            0.500f to RoseGlow, 0.625f to RoseDeep, 0.750f to RoseShade, 0.875f to Color(0xFFB89580), 1.000f to RoseCream,
            center = c,
        )
        drawCircle(body, radius = rMid, center = c, style = Stroke(t))

        // Sisi bulat (bevel): garis tipis gelap di tepi luar dan dalam, garis terang di tengah.
        drawCircle(RoseEdge.copy(alpha = 0.55f), radius = d / 2f - t * 0.06f, center = c, style = Stroke(t * 0.12f))
        drawCircle(RoseEdge.copy(alpha = 0.60f), radius = d / 2f - t + t * 0.06f, center = c, style = Stroke(t * 0.12f))
        drawCircle(Color.White.copy(alpha = 0.22f), radius = rMid, center = c, style = Stroke(t * 0.22f))

        // Kilau tipis yang berputar pelan.
        if (shine) {
            rotate(spin, c) {
                drawArc(
                    Brush.sweepGradient(
                        0f to Color.Transparent, 0.04f to Color.White.copy(alpha = 0.75f), 0.09f to Color.Transparent, 1f to Color.Transparent,
                        center = c,
                    ),
                    startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    topLeft = topLeft, size = arcSize, style = Stroke(t * 0.55f),
                )
            }
        }
    }
}

/** Dekorasi bergerak yang menempel di foto dan boleh keluar dari batas lingkaran (gaya dekorasi avatar Discord). */
@Composable
private fun AvatarDeco(frame: AvatarFrame, modifier: Modifier) {
    val t by rememberInfiniteTransition(label = "deco").animateFloat(
        0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "decoT",
    )
    // Efek 3D baru digambar di kanvas 1.6x dari foto supaya partikelnya keluar dari tepi foto.
    // 10 bingkai Discord (Tahap 2, DiscordFrames.kt) juga memakai kanvas lebar.
    val wide = frame == AvatarFrame.STORM || frame == AvatarFrame.CUTE || frame == AvatarFrame.GOTHIC || frame == AvatarFrame.GHOST ||
        isDiscordFrame(frame)
    Canvas(if (wide) modifier.decoOverflow(1.6f) else modifier) {
        when (frame) {
            AvatarFrame.SAKURA_BLOOM -> drawSakuraDeco(center, size.minDimension, t)
            AvatarFrame.STORM -> drawStormDeco(t)
            AvatarFrame.CUTE -> drawCuteDeco(t)
            AvatarFrame.GOTHIC -> drawGothicDeco(t)
            AvatarFrame.GHOST -> drawGhostDeco(t)
            else -> drawDiscordFrame(frame, t)
        }
    }
}

/**
 * Foto profil bulat dengan bingkai. [content] (foto) otomatis diberi jarak sebesar tebal cincin
 * sehingga cincin tampil di sekeliling foto seperti pada contoh. Tanpa bingkai, [content] memenuhi kotak.
 */
@Composable
fun FramedAvatar(frame: AvatarFrame, size: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (frame == AvatarFrame.NONE) {
            Box(Modifier.size(size).clip(CircleShape)) { content() }
        } else {
            Box(Modifier.size(size).padding(avatarFrameInset(frame, size)).clip(CircleShape)) { content() }
            AvatarFrameRing(frame, Modifier.size(size))
        }
    }
}
