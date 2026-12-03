package com.zann.music.ui.screens.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zann.music.data.friends.FriendsApi

/** Foto profil pengguna lain dari server VIBELYS; kalau belum ada foto, tampil huruf pertama username. */
@Composable
fun UserAvatar(
    username: String, av: Long, size: Dp, modifier: Modifier = Modifier, zoomable: Boolean = false,
    /** Kunci animasi pengguna + daftar hibah admin miliknya: kalau valid, aura animasinya ikut menyelimuti avatar. */
    fx: String? = null, effects: List<String> = emptyList(),
) {
    val anim = com.zann.music.data.profile.ProfileFx.fromKey(fx).takeIf { it != com.zann.music.data.profile.ProfileFx.NONE && it.grantKey in effects }
    if (anim != null) {
        com.zann.music.ui.components.AvatarFx(anim, size, modifier) { UserAvatarBody(username, av, size, Modifier, zoomable) }
    } else {
        UserAvatarBody(username, av, size, modifier, zoomable)
    }
}

@Composable
private fun UserAvatarBody(username: String, av: Long, size: Dp, modifier: Modifier, zoomable: Boolean) {
    val url = FriendsApi.avatarUrl(username, av)
    var viewing by remember { mutableStateOf(false) }
    Box(
        modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
            .then(if (zoomable && url != null) Modifier.clickable { viewing = true } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(username.take(1).uppercase(), color = Color.White, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold)
        if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
    }
    if (viewing && url != null) {
        com.zann.music.ui.components.PhotoViewer(model = url, onDismiss = { viewing = false })
    }
}
