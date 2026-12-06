package com.zann.music.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.zann.music.data.profile.ProfileFx
import com.zann.music.data.room.MemberStyle
import com.zann.music.ui.screens.friends.UserAvatar

/**
 * Foto profil pengguna lain lengkap dengan bingkai ([MemberStyle.frame]) dan aura animasi ([MemberStyle.fx]).
 * Kotak komponen selalu [size] x [size]; aura memancar keluar dari kotak itu (boleh melewati batasnya).
 * Tanpa bingkai dan aura, hasilnya sama dengan [UserAvatar] biasa.
 */
@Composable
fun StyledAvatar(
    username: String,
    av: Long,
    size: Dp,
    style: MemberStyle,
    modifier: Modifier = Modifier,
) {
    val inset = avatarFrameInset(style.frame, size)
    val photo = size - inset * 2
    val framed: @Composable () -> Unit = {
        FramedAvatar(style.frame, size) { UserAvatar(username, av, photo) }
    }
    if (style.fx != ProfileFx.NONE) {
        AvatarFx(style.fx, size, modifier) { framed() }
    } else {
        Box(modifier) { framed() }
    }
}
