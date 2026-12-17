package com.nanzbeatles.nanas.vibelys

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanzbeatles.nanas.R
import kotlin.math.cos
import kotlin.math.sin

/** Pembuka: titik-titik berkumpul, logo muncul, lalu nama VIBELYS. */
@Composable
fun VibelysSplash() {
    var done by rememberSaveable { mutableStateOf(false) }
    if (done) return
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        t.animateTo(1f, tween(3400, easing = LinearEasing))
        done = true
    }
    val res = LocalContext.current.resources
    // titik diambil dari bagian emas logo asli, jadi partikel membentuk logo yang sama
    val dots = remember {
        val bmp = BitmapFactory.decodeResource(res, R.drawable.vibelys_logo)
        buildList {
            for (y in 0 until 64) for (x in 0 until 64) {
                val c = bmp.getPixel(x * bmp.width / 64, y * bmp.height / 64)
                if (android.graphics.Color.red(c) > 100) add(Offset(x / 64f, y / 64f))
            }
        }
    }
    fun phase(a: Float, b: Float): Float {
        val x = ((t.value - a) / (b - a)).coerceIn(0f, 1f)
        return x * x * (3 - 2 * x)
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = 1f - phase(0.86f, 1f)
                scaleX = 1f + 0.12f * phase(0.86f, 1f)
                scaleY = scaleX
            }
            .background(Color(0xFF100F0B))
            .pointerInput(Unit) { detectTapGestures { done = true } },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val gather = phase(0.02f, 0.42f)
            val fade = 1f - phase(0.44f, 0.58f)
            val side = 220.dp.toPx()
            dots.forEachIndexed { n, d ->
                val angle = n * 2.39996f
                val far = 120.dp.toPx() + (n % 23) * 14.dp.toPx()
                val from = Offset(center.x + far * cos(angle), center.y + far * sin(angle))
                val to = Offset(center.x + (d.x - 0.5f) * side, center.y + (d.y - 0.5f) * side)
                drawCircle(Color(0xFFD4AF5A).copy(alpha = fade * phase(0f, 0.1f)), 1.4.dp.toPx(), from + (to - from) * gather)
            }
        }
        Image(
            painterResource(R.drawable.vibelys_logo),
            contentDescription = "VIBELYS",
            modifier = Modifier.size(220.dp).graphicsLayer {
                alpha = phase(0.38f, 0.58f)
                scaleX = 0.8f + 0.2f * phase(0.38f, 0.65f)
                scaleY = scaleX
            },
        )
        Text(
            "Vibelys",
            color = Color.White, fontFamily = FontFamily.Cursive, fontSize = 56.sp,
            modifier = Modifier.offset(y = 145.dp).graphicsLayer {
                alpha = phase(0.55f, 0.75f)
                translationY = 40f * (1f - alpha)
            },
        )
    }
}
