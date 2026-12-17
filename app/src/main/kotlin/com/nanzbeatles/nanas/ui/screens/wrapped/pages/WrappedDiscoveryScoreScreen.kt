/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas.ui.screens.wrapped.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanzbeatles.nanas.ui.screens.wrapped.components.AnimatedBackground
import com.nanzbeatles.nanas.ui.screens.wrapped.components.ShapeType
import com.nanzbeatles.nanas.ui.theme.bbh_bartle

@Composable
fun WrappedDiscoveryScoreScreen(
    discoveryScore: Int,
    uniqueArtistCount: Int,
    isVisible: Boolean
) {
    val animatedScore = remember { Animatable(0f) }

    LaunchedEffect(isVisible, discoveryScore) {
        if (isVisible && discoveryScore > 0) {
            animatedScore.animateTo(
                targetValue = discoveryScore.toFloat(),
                animationSpec = tween(1500, easing = FastOutSlowInEasing)
            )
        }
    }

    val verdict = when {
        discoveryScore >= 20 -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Extraordinary Music Explorer", "Penjelajah Musik Luar Biasa")
        discoveryScore >= 10 -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Adventurous Listener", "Pendengar Petualang")
        discoveryScore >= 5 -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Curious Explorer", "Penjelajah Penasaran")
        discoveryScore >= 1 -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Branching Out", "Mulai Mencoba Hal Baru")
        else -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Loyal to Your Favorites", "Setia pada Favorit Anda")
    }

    val subtitle = when {
        discoveryScore >= 20 -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("You're always on the hunt for new music!", "Anda selalu mencari musik baru!")
        discoveryScore >= 10 -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("You love discovering fresh new sounds", "Anda suka menemukan suara-suara baru")
        discoveryScore >= 5 -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("A healthy mix of new and familiar tunes", "Perpaduan sehat antara yang baru dan yang sudah dikenal")
        discoveryScore >= 1 -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("You discovered a few new artists this month", "Anda menemukan beberapa artis baru bulan ini")
        else -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("You know what you love and stick with it", "Anda tahu apa yang Anda sukai dan tetap setia")
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedBackground(shapeTypes = listOf(ShapeType.Circle))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Discovery Score", "Skor Penemuan"),
                style = MaterialTheme.typography.headlineSmall.copy(
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = animatedScore.value.toInt().toString(),
                style = TextStyle(
                    fontFamily = com.nanzbeatles.nanas.ui.theme.LocalResolvedFonts.current.display.fontFamily,
                    fontSize = 96.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            )

            Text(
                text = com.nanzbeatles.nanas.utils.AppLocaleManager.localized("new artists discovered", "artis baru ditemukan"),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = Color.White.copy(alpha = 0.7f)
                )
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = verdict,
                style = MaterialTheme.typography.headlineSmall.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = com.nanzbeatles.nanas.utils.AppLocaleManager.localized(
                    "Out of $uniqueArtistCount total artists listened to",
                    "Dari total $uniqueArtistCount artis yang didengarkan"
                ),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Color.White.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center
                )
            )
        }
    }
}
