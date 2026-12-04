// Kartu ID profil (diambil dari VIBELYS src-final): gelap di halaman profil, perak untuk varian silver.
package com.zann.music.ui.screens.profile

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zann.music.data.profile.ProfileTag
import kotlinx.coroutines.flow.first

/** Lebar banding tinggi kartu, dari desain (332 x 176). */
internal const val IdCardAspect = 1.89f

/** Nama yang tampil di kartu; kosong tampil sebagai {username}. */
internal fun idCardName(username: String): String = username.trim().ifEmpty { "{username}" }

/**
 * Kartu ID profil. Semua ukuran mengikuti lebar kartu, jadi sama baik di ponsel sempit maupun tablet.
 *
 * @param photo model gambar untuk Coil (mis. ImageRequest foto profil); null menampilkan huruf pertama nama.
 * @param verified centang verifikasi di samping nama.
 * @param tags tag akun (OWNER, DEVELOPER, ...); hanya tag pertama yang tampil di bawah nama.
 * @param marqueeRunning false menahan teks strip samping tetap diam.
 * @param pressed true saat jari menekan kartu: kartu menyala sedikit.
 */
@Composable
internal fun ProfileIdCard(
    username: String,
    photo: Any?,
    cardNumber: String,
    joinedText: String,
    modifier: Modifier = Modifier,
    silver: Boolean = false,
    showIdCardOf: Boolean = true,
    sheen: () -> Float = { 0.5f },
    onPhotoClick: (() -> Unit)? = null,
    marqueeRunning: () -> Boolean = { true },
    showEditHint: Boolean = false,
    pressed: () -> Boolean = { false },
    verified: Boolean = false,
    tags: List<ProfileTag> = emptyList(),
) {
    val name = idCardName(username)
    val shape = RoundedCornerShape(22.dp)
    val bodyText = if (silver) Color(0xFF111114) else Color.White
    val mutedText = if (silver) Color(0xFF3A3A40) else Color(0xFFB5B5B5)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(IdCardAspect)
            .clip(shape)
            .then(if (silver) Modifier.silverSurface(sheen) else Modifier.background(Color(0xFF2F2F2F)))
            .drawWithContent {
                drawContent()
                if (pressed()) drawRect(Color.White.copy(alpha = if (silver) 0.28f else 0.14f))
            },
    ) {
        val unit = maxWidth / 332f
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = unit * 22f, top = unit * 20f, end = unit * 12f, bottom = unit * 18f),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "PROFILE USR#$cardNumber",
                        color = mutedText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = (unit.value * 11f).sp,
                        maxLines = 1,
                    )
                    if (showEditHint) IdCardEditHint(mutedText, unit * 10f)
                }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(unit * 96f)
                            .clip(CircleShape)
                            .background(if (silver) Color(0xFF5A5A60) else Color(0xFF4F4F4F))
                            .then(if (onPhotoClick != null) Modifier.clickable(onClick = onPhotoClick) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (photo != null) {
                            AsyncImage(
                                model = photo,
                                contentDescription = "Foto profil",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                name.take(1).uppercase(),
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = (unit.value * 38f).sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.width(unit * 18f))
                    Column(modifier = Modifier.weight(1f)) {
                        if (showIdCardOf) {
                            Text(
                                "ID CARD OF",
                                color = mutedText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = (unit.value * 10f).sp,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Pensil disembunyikan kalau nama terpotong, supaya tidak menyempitkan nama panjang.
                            var nameCut by remember { mutableStateOf(false) }
                            Text(
                                text = name,
                                color = bodyText,
                                fontSize = (unit.value * 21f).sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { nameCut = it.hasVisualOverflow },
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (verified) {
                                Spacer(Modifier.width(unit * 6f))
                                VerifiedBadge(size = unit * 20f)
                            }
                            if (showEditHint && !nameCut) IdCardEditHint(bodyText.copy(alpha = 0.7f), unit * 12f)
                        }
                        if (tags.isNotEmpty()) {
                            Spacer(Modifier.height(unit * 3f))
                            TagChips(tags.take(1))
                            Spacer(Modifier.height(unit * 3f))
                        }
                        Text(
                            text = joinedText,
                            color = bodyText.copy(alpha = 0.85f),
                            fontSize = (unit.value * 10.5f).sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
            }
            IdCardMarqueeStrip(
                text = "$name`s CARD",
                color = if (silver) Color(0xFF2B2B30).copy(alpha = 0.75f) else Color(0xFF8A8A8A),
                background = if (silver) Color.Black.copy(alpha = 0.18f) else Color(0xFF1B1B1B),
                modifier = Modifier
                    .width(unit * 40f)
                    .fillMaxHeight(),
                fontSizeSp = unit.value * 17f,
                running = marqueeRunning,
            )
        }
    }
}

/** Pensil kecil tanpa lingkaran, tanda bahwa kartu bisa diedit. */
@Composable
private fun IdCardEditHint(tint: Color, size: Dp) {
    Icon(
        imageVector = Icons.Filled.Edit,
        contentDescription = null,
        tint = tint,
        modifier = Modifier
            .padding(start = size / 3f)
            .size(size),
    )
}

/** Satu putaran penuh teks strip samping. */
private const val MarqueePeriodNanos = 5_200_000_000f

/** Teks vertikal yang meluncur ke bawah terus-menerus; digambar (bukan recompose), diam saat running false. */
@Composable
internal fun IdCardMarqueeStrip(
    text: String,
    color: Color,
    background: Color,
    fontSizeSp: Float,
    modifier: Modifier = Modifier,
    running: () -> Boolean = { true },
) {
    val measurer = rememberTextMeasurer()
    val style = remember(color, fontSizeSp) {
        TextStyle(color = color, fontSize = fontSizeSp.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
    }
    val layout = remember(text, style) { measurer.measure("$text   ·   ", style) }
    var progress by remember { mutableFloatStateOf(0f) }
    val isRunning by rememberUpdatedState(running)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            if (!isRunning()) {
                snapshotFlow { isRunning() }.first { it }
                last = 0L
            }
            withInfiniteAnimationFrameNanos { now ->
                if (last != 0L) progress = (progress + (now - last) / MarqueePeriodNanos) % 1f
                last = now
            }
        }
    }
    Canvas(modifier = modifier.background(background)) {
        val step = layout.size.width.toFloat().coerceAtLeast(1f)
        // Diputar 90 derajat supaya sumbu-x teks menjalar ke bawah strip.
        rotate(90f, pivot = Offset.Zero) {
            translate(left = 0f, top = -size.width / 2f - layout.size.height / 2f) {
                var x = -step + progress * step
                while (x < size.height) {
                    drawText(layout, topLeft = Offset(x, 0f))
                    x += step
                }
            }
        }
    }
}

/** Perak tergosok dengan kilau diagonal lembut di posisi sheen (0..1 melintang kartu). */
private fun Modifier.silverSurface(sheen: () -> Float): Modifier = drawWithCache {
    val base = Brush.linearGradient(
        0f to Color(0xFFBFC1C6),
        0.35f to Color(0xFFE9EAEE),
        0.55f to Color(0xFFA9ABB2),
        0.8f to Color(0xFFD7D9DE),
        1f to Color(0xFF9C9EA5),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    // Serat horizontal halus yang membuatnya tampak seperti logam.
    val lines = (size.height / 3f).toInt()
    onDrawBehind {
        drawRect(base)
        for (i in 0 until lines) {
            val y = i * 3f
            drawLine(Color.White.copy(alpha = if (i % 2 == 0) 0.05f else 0.025f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        val center = sheen().coerceIn(-0.2f, 1.2f) * size.width
        drawRect(
            Brush.linearGradient(
                0f to Color.Transparent,
                0.5f to Color.White.copy(alpha = 0.55f),
                1f to Color.Transparent,
                start = Offset(center - size.width * 0.35f, 0f),
                end = Offset(center + size.width * 0.15f, size.height),
            ),
            blendMode = BlendMode.Screen,
        )
    }
}
