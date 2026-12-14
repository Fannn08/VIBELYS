package com.zann.music.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.zann.music.R
import kotlin.math.roundToInt

/**
 * Logo VIBELYS (headphone emas) untuk semua tempat yang dulu menggambar tanda VIBELYS: splash, loader, Tentang, poster.
 * Gambarnya dimuat sekali di [com.zann.music.VibelysApp.onCreate]; sebelum itu (pratinjau, tes) [drawVibelysMark] memakai
 * gambar vektor lama.
 */
internal object VibelysLogo {
    @Volatile
    var bitmap: ImageBitmap? = null
        private set

    fun init(context: Context) {
        if (bitmap != null) return
        bitmap =
            runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.vibelys_mark, BitmapFactory.Options().apply { inScaled = false })?.asImageBitmap()
            }.getOrNull()
    }

    /** Warna halaman standar (putih di gelap, tinta di terang) berarti logo emas asli; warna lain (poster, kartu) mewarnai logo. */
    fun isOriginal(color: Color): Boolean = color == VibelysMarkLook.OnDark || color == VibelysMarkLook.OnLight
}

/**
 * Menggambar logo VIBELYS dengan tengah kotak tanda lama di [centre], [scale] px per satuan kisi 512 (ukuran sama dengan tanda lama).
 * [arc] 0..1 dipakai sebagai kemunculan (alpha), [bars] sebagai denyut halus untuk loader.
 */
internal fun DrawScope.drawVibelysLogo(
    look: VibelysMark.Look,
    scale: Float,
    centre: Offset,
    arc: Float,
    bars: FloatArray?,
    alpha: Float,
): Boolean {
    val img = VibelysLogo.bitmap ?: return false
    val a = alpha * arc.coerceIn(0f, 1f)
    if (a <= 0f) return true
    val pulse = if (bars == null || bars.isEmpty()) 1f else 0.94f + 0.06f * (bars.average().toFloat().coerceIn(0f, 1.2f))
    // sesuai lebar kotak tanda lama (402 satuan); tinggi mengikuti rasio gambar
    val w = VibelysMark.BOX_W * scale * pulse
    val h = w * img.height / img.width
    val filter = if (VibelysLogo.isOriginal(look.color)) null else ColorFilter.tint(look.color, BlendMode.SrcIn)
    drawImage(
        image = img,
        dstOffset = IntOffset((centre.x - w / 2f).roundToInt(), (centre.y - h / 2f).roundToInt()),
        dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
        alpha = a.coerceIn(0f, 1f),
        colorFilter = filter,
        filterQuality = FilterQuality.High,
    )
    return true
}
