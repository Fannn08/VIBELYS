package com.zann.music.ui.screens.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.data.chat.ChatApi
import com.zann.music.data.chat.ChatMessage
import com.zann.music.data.chat.ChatRoomItem
import com.zann.music.data.chat.ChatStreak
import com.zann.music.data.friends.FriendUser
import com.zann.music.ui.components.LocalBottomBarInset
import com.zann.music.ui.screens.friends.UserAvatar
import com.zann.music.ui.screens.profile.TagChips
import com.zann.music.ui.screens.profile.VerifiedBadges
import com.zann.music.ui.screens.profile.checkCount
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val TickBlue = Color(0xFF34B7F1)
private val FlameOrange = Color(0xFFFF7A1A)

/** Streak minimum yang ditampilkan sebagai api (TikTok mulai menampilkan dari 3 hari). */
private const val FLAME_MIN_DAYS = 3

private fun timeText(ts: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))

private fun dayStart(ts: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ts; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun dayLabel(ts: Long): String {
    val diff = (dayStart(System.currentTimeMillis()) - dayStart(ts)) / 86_400_000L
    return when (diff) {
        0L -> "Hari ini"
        1L -> "Kemarin"
        else -> SimpleDateFormat("d MMMM yyyy", Locale("id", "ID")).format(Date(ts))
    }
}

private fun listTime(ts: Long): String {
    val diff = (dayStart(System.currentTimeMillis()) - dayStart(ts)) / 86_400_000L
    return when {
        diff <= 0L -> timeText(ts)
        diff == 1L -> "Kemarin"
        else -> SimpleDateFormat("d/M/yy", Locale.getDefault()).format(Date(ts))
    }
}

/**
 * Centang pesan ala WhatsApp: jam = sedang dikirim, ✓ = terkirim ke server, ✓✓ abu-abu = sampai di HP teman,
 * ✓✓ biru = sudah dibaca.
 */
@Composable
fun MessageTicks(m: ChatMessage, tint: Color, tickSize: Dp = 16.dp) {
    when {
        m.failed -> Text("!", color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        m.pending -> Text("⏱", color = tint, fontSize = 11.sp)
        else -> {
            val double = m.delivered || m.read
            val color = if (m.read) TickBlue else tint
            Canvas(Modifier.size(width = tickSize, height = tickSize * 0.62f)) {
                val w = this.size.width; val h = this.size.height
                val stroke = Stroke(width = h * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                fun check(dx: Float) = Path().apply {
                    moveTo(w * (0.04f + dx), h * 0.55f)
                    lineTo(w * (0.22f + dx), h * 0.92f)
                    lineTo(w * (0.58f + dx), h * 0.10f)
                }
                if (double) {
                    drawPath(check(0f), color, style = stroke)
                    drawPath(check(0.30f), color, style = stroke)
                } else {
                    drawPath(check(0.15f), color, style = stroke)
                }
            }
        }
    }
}

/** Api + jumlah hari streak (🔥 288). Jam pasir kalau streak hampir putus hari ini. */
@Composable
fun StreakBadge(s: ChatStreak, modifier: Modifier = Modifier, fontSize: Int = 13) {
    if (s.count < FLAME_MIN_DAYS) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(if (s.atRisk) "⏳" else "🔥", fontSize = fontSize.sp)
        Spacer(Modifier.width(2.dp))
        Text(
            s.count.toString(), color = if (s.atRisk) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f) else FlameOrange,
            fontSize = fontSize.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun NameLine(u: FriendUser, titleStyle: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(u.username, style = titleStyle, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        val n = checkCount(u.verified, u.checks)
        if (n > 0) { Spacer(Modifier.width(6.dp)); VerifiedBadges(n, 16.dp) }
    }
}

/** Daftar obrolan: avatar, nama + centang biru + tag, pesan terakhir dengan centang, jumlah belum dibaca, streak. */
@Composable
fun ChatListScreen(onBack: () -> Unit, onOpenChat: (String) -> Unit) {
    BackHandler(onBack = onBack)
    var rooms by remember { mutableStateOf<List<ChatRoomItem>?>(null) }
    var offline by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            ChatApi.rooms()?.let { rooms = it; offline = false } ?: run { offline = true }
            delay(5_000)
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp + LocalBottomBarInset.current),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹ Kembali") }
                Text("Pesan", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        if (offline) item { Text("Belum tersambung ke server VIBELYS. Pastikan internet aktif dan sudah masuk akun.", color = MaterialTheme.colorScheme.error) }
        val list = rooms
        if (list == null && !offline) item { Text("Memuat…", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
        if (list != null && list.isEmpty()) item {
            Text("Belum ada obrolan. Buka daftar Teman lalu ketuk Chat di samping nama temanmu.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        items(list.orEmpty(), key = { it.user.username }) { r -> RoomRow(r) { onOpenChat(r.user.username) } }
    }
}

@Composable
private fun RoomRow(r: ChatRoomItem, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(r.user.username, r.user.av, 52.dp, fx = r.user.fx, effects = r.user.effects)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NameLine(r.user, MaterialTheme.typography.titleMedium, Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(6.dp))
                StreakBadge(r.streak)
            }
            TagChips(r.user.tags, Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (r.last.mine) { MessageTicks(r.last, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), 15.dp); Spacer(Modifier.width(4.dp)) }
                Text(
                    r.last.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (r.unread > 0) 0.9f else 0.6f),
                    fontWeight = if (r.unread > 0) FontWeight.SemiBold else FontWeight.Normal,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(listTime(r.last.ts), style = MaterialTheme.typography.labelSmall, color = if (r.unread > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            if (r.unread > 0) {
                Spacer(Modifier.size(4.dp))
                Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary).widthIn(min = 20.dp).heightIn(min = 20.dp).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                    Text(if (r.unread > 99) "99+" else r.unread.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private sealed interface Row2 {
    data class Day(val label: String, val key: Long) : Row2
    data class Msg(val m: ChatMessage) : Row2
}

private fun buildRows(messages: List<ChatMessage>): List<Row2> {
    val out = ArrayList<Row2>(messages.size + 4)
    var lastDay = -1L
    for (m in messages) {
        val d = dayStart(m.ts)
        if (d != lastDay) { out += Row2.Day(dayLabel(m.ts), d); lastDay = d }
        out += Row2.Msg(m)
    }
    return out
}

/** Ruang chat satu teman, gaya WhatsApp. Pesan baru diambil tiap ±2,5 detik selama layar terbuka. */
@Composable
fun ChatRoomScreen(username: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var peer by remember(username) { mutableStateOf<FriendUser?>(null) }
    var messages by remember(username) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var streak by remember(username) { mutableStateOf(ChatStreak()) }
    var loaded by remember(username) { mutableStateOf(false) }
    var error by remember(username) { mutableStateOf<String?>(null) }
    var input by remember(username) { mutableStateOf("") }
    var localSeq by remember(username) { mutableStateOf(0L) }
    val listState = rememberLazyListState()

    fun applyServer(newMsgs: List<ChatMessage>, receipts: Map<Long, Pair<Boolean, Boolean>>) {
        val known = messages.filter { it.id > 0 }.associateBy { it.id }.toMutableMap()
        for (n in newMsgs) known[n.id] = n
        val merged = known.values.map { m ->
            receipts[m.id]?.let { (d, r) -> m.copy(delivered = d || m.delivered, read = r || m.read) } ?: m
        }.sortedBy { it.id }
        // Pesan lokal yang masih menunggu / gagal tetap di bawah.
        messages = merged + messages.filter { it.id <= 0 }
    }

    LaunchedEffect(username) {
        while (true) {
            val lastId = messages.filter { it.id > 0 }.maxOfOrNull { it.id } ?: 0L
            val t = ChatApi.messages(username, lastId, markRead = true)
            if (t == null) {
                if (!loaded) error = "Tidak bisa membuka chat. Pastikan internet aktif dan kalian sudah berteman."
            } else {
                error = null; loaded = true
                peer = t.peer; streak = t.streak
                applyServer(t.messages, t.receipts)
            }
            delay(2_500)
        }
    }

    fun doSend(text: String, localId: Long) {
        scope.launch {
            val r = ChatApi.send(username, text)
            messages = if (r == null) {
                messages.map { if (it.localId == localId) it.copy(pending = false, failed = true) else it }
            } else {
                streak = r.streak
                val withoutLocal = messages.filterNot { it.localId == localId }
                // Kalau polling sudah membawa pesan yang sama, jangan dobel.
                val base = withoutLocal.filter { it.id > 0 }
                val keep = withoutLocal.filter { it.id <= 0 }
                (if (base.any { it.id == r.message.id }) base else (base + r.message).sortedBy { it.id }) + keep
            }
        }
    }

    fun send() {
        val t = input.trim()
        if (t.isEmpty()) return
        input = ""
        localSeq += 1
        val id = localSeq
        messages = messages + ChatMessage(id = -id, mine = true, text = t, ts = System.currentTimeMillis(), localId = id, pending = true)
        doSend(t, id)
    }

    val rows = remember(messages) { buildRows(messages).asReversed() }
    // Tetap di pesan terbaru saat ada pesan baru.
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(0) }

    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val barInset = LocalBottomBarInset.current
    val bg = MaterialTheme.colorScheme.background

    Column(Modifier.fillMaxSize().background(bg).statusBarsPadding().imePadding()) {
        // Header
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹") }
            val p = peer
            UserAvatar(username, p?.av ?: 0L, 40.dp, fx = p?.fx, effects = p?.effects ?: emptyList())
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (p != null) NameLine(p, MaterialTheme.typography.titleMedium, Modifier.weight(1f, fill = false))
                    else Text(username, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.width(8.dp))
                    StreakBadge(streak, fontSize = 15)
                }
                if (p != null) TagChips(p.tags, Modifier.padding(top = 2.dp))
            }
        }
        if (streak.count > 0 || streak.meToday || streak.themToday) StreakBanner(username, streak)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                error != null && !loaded -> Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                !loaded -> Text("Memuat…", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(16.dp))
                messages.isEmpty() -> Text("Belum ada pesan. Sapa $username! Kirim pesan setiap hari berdua untuk membangun streak 🔥", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(24.dp))
                else -> LazyColumn(
                    state = listState, reverseLayout = true,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
                ) {
                    items(rows, key = { r -> when (r) { is Row2.Day -> "d${r.key}"; is Row2.Msg -> if (r.m.localId != 0L && r.m.id <= 0) "l${r.m.localId}" else "m${r.m.id}" } }) { r ->
                        when (r) {
                            is Row2.Day -> DayChip(r.label)
                            is Row2.Msg -> Bubble(r.m, onRetry = {
                                messages = messages.map { if (it.localId == r.m.localId) it.copy(failed = false, pending = true) else it }
                                doSend(r.m.text, r.m.localId)
                            })
                        }
                    }
                }
            }
        }

        // Kotak ketik
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp + if (imeOpen) 0.dp else barInset),
            verticalAlignment = Alignment.Bottom,
        ) {
            TextField(
                value = input, onValueChange = { input = it.take(1000) },
                placeholder = { Text("Ketik pesan") },
                modifier = Modifier.weight(1f).heightIn(max = 140.dp),
                shape = RoundedCornerShape(24.dp),
                colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent),
            )
            Spacer(Modifier.width(8.dp))
            val can = input.isNotBlank()
            Box(
                Modifier.size(50.dp).clip(CircleShape)
                    .background(if (can) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
                    .clickable(enabled = can) { send() },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(22.dp)) {
                    // Pesawat kertas sederhana.
                    val w = size.width; val h = size.height
                    val p = Path().apply {
                        moveTo(w * 0.05f, h * 0.08f); lineTo(w * 0.97f, h * 0.5f); lineTo(w * 0.05f, h * 0.92f)
                        lineTo(w * 0.22f, h * 0.5f); close()
                    }
                    drawPath(p, Color.White)
                }
            }
        }
    }
}

@Composable
private fun StreakBanner(username: String, s: ChatStreak) {
    val text = when {
        s.count > 0 && s.atRisk && s.meToday && !s.themToday -> "⏳ Streak ${s.count} hari hampir putus. Tunggu balasan $username hari ini."
        s.count > 0 && s.atRisk && !s.meToday -> "⏳ Streak ${s.count} hari hampir putus. Kirim pesan hari ini sebelum tengah malam."
        s.count > 0 && s.atRisk -> "⏳ Streak ${s.count} hari hampir putus. Balas $username hari ini."
        s.count > 0 -> "🔥 Streak ${s.count} hari bersama $username. Terbaik: ${maxOf(s.best, s.count)} hari."
        s.meToday && !s.themToday -> "Kirim pesan setiap hari berdua untuk memulai streak. Menunggu $username hari ini."
        else -> "Kirim pesan setiap hari berdua untuk memulai streak."
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp))
            .background(FlameOrange.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 8.dp),
    ) { Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)) }
}

@Composable
private fun DayChip(label: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(
            label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Bubble(m: ChatMessage, onRetry: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val mineBg = primary.copy(alpha = 0.30f)
    val theirBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val shape = if (m.mine) RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp) else RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
    val meta = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(shape).background(if (m.mine) mineBg else theirBg)
                .then(if (m.failed) Modifier.clickable(onClick = onRetry) else Modifier)
                .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
        ) {
            Text(m.text, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                if (m.failed) Text("Gagal terkirim. Ketuk untuk coba lagi  ", color = MaterialTheme.colorScheme.error, fontSize = 10.sp)
                Text(timeText(m.ts), color = meta, fontSize = 10.sp)
                if (m.mine) { Spacer(Modifier.width(4.dp)); MessageTicks(m, meta) }
            }
        }
    }
}
