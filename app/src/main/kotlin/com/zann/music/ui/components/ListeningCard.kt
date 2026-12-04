package com.zann.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.ui.draw.clip

/**
 * Kartu "Sedang mendengarkan" ala Rich Presence Discord: sampul, judul, artis, dan equalizer yang bergerak
 * saat lagu diputar. Dipakai di profil sendiri dan di profil teman.
 */
@Composable
fun ListeningCard(
    title: String, artist: String, artwork: String?, playing: Boolean,
    modifier: Modifier = Modifier, compact: Boolean = false,
) {
    val accent = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceVariant
    val art = if (compact) 40.dp else 56.dp
    Row(
        modifier
            .clip(RoundedCornerShape(if (compact) 14.dp else 18.dp))
            .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.28f), surface.copy(alpha = 0.9f))))
            .padding(if (compact) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(art).clip(RoundedCornerShape(if (compact) 9.dp else 12.dp)).background(surface),
            contentAlignment = Alignment.Center,
        ) {
            if (artwork != null) {
                AsyncImage(model = artwork, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(if (compact) 10.dp else 12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "SEDANG MENDENGARKAN",
                color = accent, fontSize = if (compact) 9.sp else 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
            )
            Text(
                title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold,
                fontSize = if (compact) 14.sp else 16.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (artist.isNotBlank()) {
                Text(
                    artist, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = if (compact) 12.sp else 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Equalizer(playing = playing, color = accent, compact = compact)
    }
}

@Composable
private fun Equalizer(playing: Boolean, color: Color, compact: Boolean = false) {
    val t = rememberInfiniteTransition(label = "equalizer")
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(if (compact) 14.dp else 20.dp),
    ) {
        listOf(620, 470, 780).forEach { dur ->
            val h by t.animateFloat(
                0.25f, 1f,
                infiniteRepeatable(tween(dur, easing = LinearEasing), RepeatMode.Reverse),
                label = "bar",
            )
            Box(
                Modifier
                    .width(if (compact) 3.dp else 4.dp)
                    .fillMaxHeight(if (playing) h else 0.25f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color),
            )
        }
    }
}
