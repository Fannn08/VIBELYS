package com.zann.music.ui.screens.room

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.zann.music.data.youtube.YtAvatars
import com.zann.music.ui.theme.VyoraAccent

/**
 * Foto profil channel YouTube berbentuk bulat (Coil). Dipakai di kartu video Beranda YouTube dan di Detail Nonton.
 *
 * Huruf [initial] HANYA tampil kalau tidak ada alamat gambar, alamatnya bukan milik Google / YouTube
 * ([YtAvatars.clean]), atau gambarnya gagal dimuat. Selama gambar dimuat yang terlihat hanya lingkaran berwarna
 * ([background]), bukan huruf, supaya tidak berkedip dari huruf ke foto.
 *
 * [onClick] (opsional) membuat foto bisa diketuk (mis. membuka halaman channel); bayangan ketukan ikut terpotong bulat.
 */
@Composable
fun ChannelAvatar(
    avatarUrl: String?,
    initial: String,
    size: Dp,
    modifier: Modifier = Modifier,
    background: Color = VyoraAccent.copy(alpha = 0.22f),
    initialSize: TextUnit = 15.sp,
    onClick: (() -> Unit)? = null,
) {
    val url = remember(avatarUrl) { YtAvatars.clean(avatarUrl) }
    var failed by remember(url) { mutableStateOf(false) }
    val base = modifier.size(size).clip(CircleShape).background(background)
    Box(
        if (onClick != null) base.clickable(onClick = onClick) else base,
        contentAlignment = Alignment.Center,
    ) {
        if (url == null || failed) {
            Text(initial, color = VyoraAccent, fontSize = initialSize, fontWeight = FontWeight.Bold)
        } else {
            val context = LocalContext.current
            val request = remember(url) { ImageRequest.Builder(context).data(url).crossfade(true).build() }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onError = { failed = true },
            )
        }
    }
}
