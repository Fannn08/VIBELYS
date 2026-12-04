package com.zann.music.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zann.music.data.friends.FriendUser
import com.zann.music.data.friends.FriendsApi
import com.zann.music.data.listen.ListenTogether
import com.zann.music.ui.theme.SystemColors
import com.zann.music.ui.theme.VyoraGroupedCell
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Dengar bersama: undang teman, lalu lagu dan posisi host ikut diputar di perangkat teman. */
@Composable
fun ListenTogetherScreen(onBack: () -> Unit) {
    val st by ListenTogether.status.collectAsState()
    val scope = rememberCoroutineScope()
    var friends by remember { mutableStateOf<List<FriendUser>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ListenTogether.start()
        friends = withContext(Dispatchers.IO) { FriendsApi.list()?.friends.orEmpty() }
        loaded = true
    }

    SettingsPage(title = "Dengar bersama", onBack = onBack) {
        // Undangan masuk untuk tamu yang belum menerima.
        if (st.role == "guest" && !st.accepted) {
            item(key = "invite") {
                SettingsGroup(header = "Undangan", footer = "Lagu dan posisi akan mengikuti host sampai kamu keluar.") {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "@${st.host ?: "teman"} mengajakmu dengar bersama",
                            color = VyoraText, fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ListenButton("Terima", SystemColors.Green, Modifier.weight(1f)) {
                                scope.launch { ListenTogether.join(st.host ?: return@launch) }
                            }
                            ListenButton("Tolak", SystemColors.Red, Modifier.weight(1f)) {
                                scope.launch { ListenTogether.leave() }
                            }
                        }
                    }
                }
            }
        }

        // Ruang yang sedang berjalan (atau menunggu tamu menerima).
        if (st.role == "host" || (st.role == "guest" && st.accepted)) {
            item(key = "room") {
                SettingsGroup(header = "Sedang dengar bersama") {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        val s = st.state
                        if (s != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(VyoraGroupedCell),
                                ) {
                                    if (s.artwork != null) AsyncImage(model = s.artwork, contentDescription = null, modifier = Modifier.fillMaxWidth().height(56.dp))
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(s.title, color = VyoraText, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                    Text(s.artist, color = VyoraTextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        } else {
                            Text("Menunggu host memutar lagu", color = VyoraTextMuted, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            if (st.role == "host") "Kamu host. Lagu kamu diikuti @${st.guest ?: "teman"}."
                            else "Host: @${st.host ?: "-"}. Lagu mengikuti host.",
                            color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall,
                        )
                        ListenButton("Keluar dari dengar bersama", SystemColors.Red, Modifier.fillMaxWidth()) {
                            scope.launch { ListenTogether.leave() }
                        }
                    }
                }
            }
        }
        if (st.role == "host" && st.guest != null && !st.accepted) {
            item(key = "pending") {
                SettingsGroup(footer = "Menunggu @${st.guest} menerima undangan.") {
                    Text("Undangan terkirim", color = VyoraTextMuted, modifier = Modifier.padding(16.dp))
                }
            }
        }

        // Undang teman, hanya kalau belum ada ruang.
        if (st.role == "none") {
            item(key = "friends_header") {
                SettingsGroup(
                    header = "Undang teman",
                    footer = if (loaded && friends.isEmpty()) "Tambahkan teman dulu di Teman untuk mengundang mereka." else null,
                ) {
                    friends.forEachIndexed { i, f ->
                        SettingsNavRow(
                            title = "@${f.username}",
                            icon = Icons.Default.Person, iconTint = SystemColors.Purple,
                            value = "Undang",
                            onClick = { scope.launch { ListenTogether.invite(f.username) } },
                            divider = i != friends.lastIndex,
                        )
                    }
                }
            }
        }
        item(key = "hint") {
            SettingsGroup(footer = "Dengar bersama berjalan saat aplikasi terbuka di kedua perangkat.") {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(SystemColors.Blue), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(Icons.Default.Groups, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("Pendengar ikut lagu dan posisi host", color = VyoraText, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun ListenButton(text: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.9f))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, fontWeight = FontWeight.SemiBold) }
}
