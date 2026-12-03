package com.zann.music.ui.components

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.zann.music.R
import kotlin.math.max

/**
 * Sampul eksklusif "Gagak Bayangan": GIF hitam putih gagak beterbangan (res/raw/cover_crows.gif) diputar berulang,
 * lalu diberi vignette gelap dan semburat merah anggur tipis di bawah supaya menyatu dengan halaman profil.
 * Memakai ImageDecoder bawaan Android (minSdk 29), jadi tidak butuh pustaka tambahan.
 */
@Composable
fun CrowCover(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val drawable: Drawable? = remember {
        runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.resources, R.raw.cover_crows)) }.getOrNull()
    }
    DisposableEffect(drawable) {
        val anim = drawable as? AnimatedImageDrawable
        anim?.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        anim?.start()
        onDispose { anim?.stop() }
    }
    Box(modifier.background(Color.Black)) {
        if (drawable != null) {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageDrawable(drawable)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color.Black.copy(alpha = 0.16f))
            drawRect(
                Brush.radialGradient(
                    0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.62f),
                    center = center, radius = max(size.width, size.height) * 0.75f,
                ),
            )
            drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xFF7A0F2A).copy(alpha = 0.2f)))
        }
    }
}
