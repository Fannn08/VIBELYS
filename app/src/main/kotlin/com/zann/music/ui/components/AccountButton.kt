package com.zann.music.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.zann.music.R
import com.zann.music.data.profile.ProfileExtras
import com.zann.music.data.profile.ProfileStore
import com.zann.music.ui.design.GlassIconButton
import com.zann.music.ui.design.glassClickable
import com.zann.music.ui.design.liquidFill
import com.zann.music.ui.theme.GlassFillStrong

/**
 * Tombol akun di Beranda/Pustaka. Memakai foto dari akun VIBELYS (profil pengguna), BUKAN foto akun YouTube Music.
 * Belum ada foto profil: huruf pertama username; belum masuk akun: ikon orang.
 */
@Composable
fun AccountButton(onClick: () -> Unit, size: Dp = 44.dp) {
    val profile by ProfileExtras.data.collectAsState()
    val profiles by ProfileStore.profiles.collectAsState()
    val activeId by ProfileStore.activeId.collectAsState()
    val me = profiles.firstOrNull { it.id == activeId }
    if (me == null) {
        GlassIconButton(Icons.Default.Person, stringResource(R.string.settings), onClick, size = size, iconSize = 22.dp)
        return
    }
    val context = LocalContext.current
    Box(
        Modifier
            .size(size)
            .glassClickable(pressedScale = 0.88f, onClick = onClick)
            .liquidFill(shape = CircleShape, fill = GlassFillStrong),
        contentAlignment = Alignment.Center,
    ) {
        // Aura efek profil ikut tampil di tombol ini dan memancar ke sekitarnya (beranda).
        AuraGlow(profile.activeFx, Modifier.requiredSize(size * 3f).align(Alignment.Center), strength = 0.9f)
        val frame = profile.activeFrame
        val photo = if (frame != com.zann.music.data.profile.AvatarFrame.NONE) size else size - 6.dp
        val photoInset = if (frame != com.zann.music.data.profile.AvatarFrame.NONE) avatarFrameInset(frame, size) else 0.dp
        if (profile.hasAvatar) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(ProfileExtras.avatarFile(context))
                    .memoryCacheKey("acc-avatar${ProfileStore.loadedSuffix}-${profile.imageVersion}")
                    .diskCachePolicy(CachePolicy.DISABLED)
                    .build(),
                contentDescription = stringResource(R.string.settings),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(photo).padding(photoInset).clip(CircleShape),
            )
        } else {
            Box(Modifier.size(photo).padding(photoInset).clip(CircleShape).glassClickable(pressedScale = 1f, onClick = onClick), contentAlignment = Alignment.Center) {
                Text(me.username.take(1).uppercase(), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp)
            }
        }
        // Bingkai eksklusif tampil juga di tombol profil beranda (kanan atas).
        AvatarFrameRing(frame, Modifier.size(size))
    }
}
