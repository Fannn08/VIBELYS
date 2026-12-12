package com.zann.music.feature.vsocial

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.music.graph
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.launch

/** Pil "sedang di room" di atas halaman lain: ketuk untuk kembali, atau keluar dari room. */
@Composable
internal fun VsRoomMiniBar(modifier: Modifier, onOpen: () -> Unit) {
    val room = VsRoomSession.room ?: return
    val p = LocalPalette.current
    val context = LocalContext.current
    Row(
        modifier.statusBarsPadding().padding(8.dp).clip(RoundedCornerShape(50)).background(p.accent)
            .clickable(onClick = onOpen).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("\uD83C\uDF99 " + room.name, color = p.onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text(
            stringResource(R.string.vs_room_leave), color = p.onAccent, fontSize = 13.sp,
            modifier = Modifier.clickable {
                val id = room.id
                VsRoomSession.end()
                // scope aplikasi: pil ini hilang begitu sesi berakhir
                val app = context.applicationContext
                app.graph.scope.launch { VsRoomApi.leave(app, id) }
            }.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}
