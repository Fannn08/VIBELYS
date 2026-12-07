package com.zann.music.ui.screens.room

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.data.room.ChatMessage
import com.zann.music.data.room.ChatStatus
import com.zann.music.data.room.MemberStyle
import com.zann.music.ui.components.StyledAvatar
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraOnAccent
import com.zann.music.ui.theme.VyoraSurface
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ukuran foto profil di samping gelembung chat. */
private val CHAT_AVATAR = 34.dp

/**
 * Satu pesan chat: foto profil pengirim (dengan bingkai dan aura yang sedang aktif) di samping gelembung.
 * Pesan orang lain: foto di kiri. Pesan sendiri: foto di kanan. Nama hanya di awal rentetan satu pengirim ([showName]).
 *
 * @param av versi foto profil pengirim (0 = belum punya foto: tampil huruf pertama username).
 * @param style bingkai dan aura aktif pengirim; [MemberStyle.NONE] kalau belum diketahui / tidak punya.
 */
@Composable
fun ChatBubbleItem(
    m: ChatMessage,
    mine: Boolean,
    showName: Boolean,
    av: Long,
    style: MemberStyle,
    onRetry: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
    /** Memuat foto untuk pesan bergambar ([ChatMessage.isImage]); pesan teks tidak memakainya. */
    loadImage: suspend (ChatMessage) -> RoomImageLoad = { RoomImageLoad.Failed },
    /** Foto diketuk: buka layar penuh yang bisa di-zoom. */
    onOpenImage: (File) -> Unit = {},
) {
    val avatar: @Composable () -> Unit = {
        Box(Modifier.padding(top = if (showName) 8.dp else 0.dp).size(CHAT_AVATAR)) {
            StyledAvatar(m.user, av, CHAT_AVATAR, style)
        }
    }
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!mine) {
            avatar()
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f, fill = false), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            if (showName) {
                Text(
                    "@${m.user}", color = VyoraAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
                )
            }
            Box(
                Modifier.widthIn(max = 250.dp)
                    .clip(RoundedCornerShape(16.dp, 16.dp, if (mine) 4.dp else 16.dp, if (mine) 16.dp else 4.dp))
                    .background(if (mine) VyoraAccent else VyoraSurface)
                    .alpha(if (m.status == ChatStatus.SENDING) 0.6f else 1f)
                    // Foto hampir memenuhi gelembung (tepi tipis); teks tetap berpadding biasa.
                    .padding(horizontal = if (m.isImage) 4.dp else 12.dp, vertical = if (m.isImage) 4.dp else 8.dp),
            ) {
                val textColor = if (mine) VyoraOnAccent else VyoraText
                if (m.isImage) {
                    RoomImageBody(m, textColor, loadImage, onOpenImage)
                } else {
                    Text(m.text, color = textColor, fontSize = 15.sp)
                }
            }
            when (m.status) {
                ChatStatus.SENT -> {
                    val time = remember(m.ts) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.ts)) }
                    Text(time, color = VyoraTextMuted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                }
                ChatStatus.SENDING ->
                    Text("Mengirim…", color = VyoraTextMuted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                ChatStatus.FAILED -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Gagal terkirim", color = VyoraDestructive, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                    Text(
                        "Coba lagi", color = VyoraAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onRetry).padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                    Text(
                        "Hapus", color = VyoraTextMuted, fontSize = 12.sp,
                        modifier = Modifier.clickable(onClick = onDiscard).padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }
        if (mine) {
            Spacer(Modifier.width(8.dp))
            avatar()
        }
    }
}
