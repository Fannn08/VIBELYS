package com.zann.music.ui.screens.chat

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import android.graphics.Bitmap
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.zann.music.data.chat.ChatSendResult
import com.zann.music.data.chat.ChatWall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBars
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

/** Teks pengganti untuk pesan yang dihapus untuk semua. */
private const val DELETED_TEXT = "\uD83D\uDEAB Pesan ini telah dihapus"

/** Bentuk pesan setelah "Hapus untuk Semua": semua isi dibuang, tinggal penanda. */
private fun ChatMessage.asDeleted(): ChatMessage =
    copy(text = "", kind = "text", mediaId = 0L, dur = 0, localPath = null, deleted = true, failed = false, pending = false)

/**
 * Tekan lama (menu hapus) yang tetap jalan di atas foto / pesan suara / stiker yang punya klik sendiri: dipantau di tahap
 * Initial tanpa menelan sentuhan, dan baru "mengambil" sentuhan setelah tekan lama terpicu (supaya foto tidak ikut terbuka).
 * Geser (scroll) membatalkannya.
 */
private fun Modifier.longPressFirst(onLongPress: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop
        val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var stop = false
            while (!stop) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val c = event.changes.firstOrNull { it.id == down.id }
                stop = c == null || !c.pressed || (c.position - down.position).getDistance() > slop
            }
            true
        }
        if (ended == null) {
            onLongPress()
            var open = true
            while (open) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
                open = event.changes.any { it.pressed }
            }
        }
    }
}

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
    val shown = com.zann.music.data.contacts.rememberContactName(u.username)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(shown, style = titleStyle, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        val n = checkCount(u.verified, u.checks)
        if (n > 0) { Spacer(Modifier.width(6.dp)); VerifiedBadges(n, 16.dp, com.zann.music.ui.screens.profile.checkColorOf(u.checkColor)) }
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
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun RoomRow(r: ChatRoomItem, onClick: () -> Unit) {
    var renaming by remember(r.user.username) { mutableStateOf(false) }
    if (renaming) com.zann.music.ui.components.RenameContactDialog(r.user.username, onDismiss = { renaming = false })
    // Ketuk = buka chat; tekan lama = ganti nama kontak (lokal).
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = { renaming = true }).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
                    previewText(r.last), maxLines = 1, overflow = TextOverflow.Ellipsis,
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

/** Teks ringkas pesan terakhir di daftar obrolan. */
private fun previewText(m: ChatMessage): String = if (m.deleted) DELETED_TEXT else when (m.kind) {
    "image" -> if (m.text.isBlank()) "\uD83D\uDCF7 Foto" else "\uD83D\uDCF7 " + m.text
    "voice" -> "\uD83C\uDFA4 Pesan suara " + durText(m.dur)
    "sticker" -> "\uD83C\uDFF7 Stiker"
    else -> m.text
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

/**
 * Ruang chat satu teman, gaya WhatsApp: teks, foto, pesan suara (tahan tombol mic), dan wallpaper yang dipakai bersama
 * kedua pihak. Pesan baru diambil tiap ±2,5 detik selama layar terbuka.
 */
@Composable
fun ChatRoomScreen(username: String, onBack: () -> Unit, onOpenProfile: (String) -> Unit = {}) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    // Nama yang tampil: nama kontak lokal kalau ada (hanya di HP ini), kalau tidak username asli.
    val contactName = com.zann.music.data.contacts.rememberContactName(username)
    val scope = rememberCoroutineScope()
    var peer by remember(username) { mutableStateOf<FriendUser?>(null) }
    var messages by remember(username) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var streak by remember(username) { mutableStateOf(ChatStreak()) }
    var loaded by remember(username) { mutableStateOf(false) }
    var error by remember(username) { mutableStateOf<String?>(null) }
    var input by remember(username) { mutableStateOf("") }
    var localSeq by remember(username) { mutableStateOf(0L) }
    var wall by remember(username) { mutableStateOf(ChatWall()) }
    var wallImage by remember(username) { mutableStateOf<ImageBitmap?>(null) }
    var showWall by remember(username) { mutableStateOf(false) }
    var menuOpen by remember(username) { mutableStateOf(false) }
    var profileMenu by remember(username) { mutableStateOf(false) }
    var viewingAvatar by remember(username) { mutableStateOf<String?>(null) }
    var renaming by remember(username) { mutableStateOf(false) }
    var viewing by remember(username) { mutableStateOf<File?>(null) }
    var actionMsg by remember(username) { mutableStateOf<ChatMessage?>(null) }
    var hiddenLocal by remember(username) { mutableStateOf(setOf<Long>()) }
    val haptic = LocalHapticFeedback.current
    var pendingPhoto by remember(username) { mutableStateOf<ByteArray?>(null) }
    var camFile by remember(username) { mutableStateOf<File?>(null) }
    var recording by remember(username) { mutableStateOf(false) }
    var recMs by remember(username) { mutableStateOf(0) }
    val recorder = remember(username) { VoiceRecorder(ctx) }
    val listState = rememberLazyListState()

    fun toast(t: String) = Toast.makeText(ctx, t, Toast.LENGTH_SHORT).show()

    fun applyServer(
        newMsgs: List<ChatMessage>, receipts: Map<Long, Pair<Boolean, Boolean>>,
        gone: Set<Long> = emptySet(), hidden: Set<Long> = emptySet(),
    ) {
        val known = messages.filter { it.id > 0 }.associateBy { it.id }.toMutableMap()
        for (n in newMsgs) known[n.id] = n
        // "Hapus untuk Saya" (dari HP ini atau HP lain) menghilangkan pesan; "Hapus untuk Semua" menggantinya dengan penanda.
        val merged = known.values.filter { it.id !in hidden && it.id !in hiddenLocal }.map { m ->
            val withTicks = receipts[m.id]?.let { (d, r) -> m.copy(delivered = d || m.delivered, read = r || m.read) } ?: m
            if (m.id in gone && !withTicks.deleted) withTicks.asDeleted() else withTicks
        }.sortedBy { it.id }
        // Pesan lokal yang masih menunggu / gagal tetap di bawah.
        messages = merged + messages.filter { it.id <= 0 }
    }

    LaunchedEffect(username) { withContext(Dispatchers.IO) { ChatFiles.trim(ctx) } }

    DisposableEffect(username) {
        onDispose {
            recorder.cancel()
            VoicePlayer.stop()
        }
    }

    // Tandai room ini sedang terbuka: pesan dari teman ini tidak dibannerkan / dibunyikan lagi (sudah terlihat di layar).
    DisposableEffect(username) {
        com.zann.music.data.notify.ChatPresence.openRoom = username
        onDispose { if (com.zann.music.data.notify.ChatPresence.isOpen(username)) com.zann.music.data.notify.ChatPresence.openRoom = null }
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
                if (t.wall.ver >= wall.ver) wall = t.wall
                applyServer(t.messages, t.receipts, t.gone, t.hidden)
            }
            delay(2_500)
        }
    }

    // Wallpaper berupa foto: ambil (atau pakai cache) setiap kali versinya berubah, termasuk saat teman menggantinya.
    LaunchedEffect(username, wall.ver, wall.image) {
        wallImage = if (wall.image && wall.ver > 0L) ChatFiles.wallBitmap(ctx, username, wall.ver) else null
    }

    /** Pesan lokal yang gagal terkirim: cukup dibuang dari layar. Pesan yang sudah di server: sembunyikan untuk kita saja. */
    fun deleteForMe(m: ChatMessage) {
        if (m.id <= 0) { messages = messages.filterNot { it.localId == m.localId && it.id <= 0 }; return }
        hiddenLocal = hiddenLocal + m.id
        messages = messages.filterNot { it.id == m.id }
        scope.launch {
            if (!ChatApi.deleteMessage(username, m.id, forEveryone = false)) {
                // Gagal (offline): kembalikan pesannya.
                hiddenLocal = hiddenLocal - m.id
                val keep = messages.filter { it.id <= 0 }
                messages = (messages.filter { it.id > 0 } + m).distinctBy { it.id }.sortedBy { it.id } + keep
                toast("Gagal menghapus. Periksa internet lalu coba lagi.")
            }
        }
    }

    /** Hanya untuk pesan milik kita yang sudah di server: kedua pihak melihat "Pesan ini telah dihapus". */
    fun deleteForAll(m: ChatMessage) {
        if (!m.mine || m.id <= 0 || m.deleted) return
        messages = messages.map { if (it.id == m.id) it.asDeleted() else it }
        scope.launch {
            if (!ChatApi.deleteMessage(username, m.id, forEveryone = true)) {
                messages = messages.map { if (it.id == m.id) m else it }
                toast("Gagal menghapus untuk semua. Periksa internet lalu coba lagi.")
            }
        }
    }

    fun replaceLocal(localId: Long, r: ChatSendResult) {
        streak = r.streak
        val withoutLocal = messages.filterNot { it.localId == localId }
        // Kalau polling sudah membawa pesan yang sama, jangan dobel.
        val base = withoutLocal.filter { it.id > 0 }
        val keep = withoutLocal.filter { it.id <= 0 }
        messages = (if (base.any { it.id == r.message.id }) base else (base + r.message).sortedBy { it.id }) + keep
    }

    fun markFailed(localId: Long) {
        messages = messages.map { if (it.localId == localId) it.copy(pending = false, failed = true) else it }
    }

    fun doSend(text: String, localId: Long) {
        scope.launch {
            val r = ChatApi.send(username, text)
            if (r == null) markFailed(localId) else replaceLocal(localId, r)
        }
    }

    fun doSendMedia(m: ChatMessage) {
        scope.launch {
            val path = m.localPath
            val bytes = if (path == null) null else withContext(Dispatchers.IO) { runCatching { File(path).readBytes() }.getOrNull() }
            val r = if (bytes == null) null else ChatApi.sendMedia(
                username, m.kind, bytes, when (m.kind) { "voice" -> "audio/mp4"; "sticker" -> "image/webp"; else -> "image/jpeg" }, m.dur, m.text,
            )
            if (r == null) {
                markFailed(m.localId)
            } else {
                // Simpan salinan di cache dengan id server, supaya pesan kita sendiri tidak diunduh ulang.
                if (r.message.mediaId > 0L && path != null) {
                    withContext(Dispatchers.IO) {
                        runCatching { File(path).copyTo(ChatFiles.mediaFile(ctx, r.message.mediaId, m.kind), overwrite = true) }
                    }
                }
                replaceLocal(m.localId, r)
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

    fun sendMediaMessage(kind: String, file: File, dur: Int, caption: String) {
        localSeq += 1
        val id = localSeq
        val m = ChatMessage(
            id = -id, mine = true, text = caption, ts = System.currentTimeMillis(), localId = id, pending = true,
            kind = kind, dur = dur, localPath = file.absolutePath,
        )
        messages = messages + m
        doSendMedia(m)
    }

    fun sendPhoto(bytes: ByteArray, caption: String) {
        scope.launch {
            val f = withContext(Dispatchers.IO) {
                ChatFiles.tempFile(ctx, "img_${System.currentTimeMillis()}.jpg").also { it.writeBytes(bytes) }
            }
            sendMediaMessage("image", f, 0, caption)
        }
    }

    // --- Emoji & stiker ---
    var panel by remember(username) { mutableStateOf(false) }
    var stickers by remember(username) { mutableStateOf(StickerStore.list(ctx)) }
    var cropSource by remember(username) { mutableStateOf<Bitmap?>(null) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun togglePanel() {
        if (panel) {
            panel = false
            focusRequester.requestFocus()
            keyboard?.show()
        } else {
            panel = true
            keyboard?.hide()
        }
    }

    fun sendStickerBytes(bytes: ByteArray) {
        scope.launch {
            val f = withContext(Dispatchers.IO) {
                ChatFiles.tempFile(ctx, "stk_${System.nanoTime()}.webp").also { it.writeBytes(bytes) }
            }
            sendMediaMessage("sticker", f, 0, "")
        }
    }
    fun sendSticker(file: File) {
        scope.launch {
            val b = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() }
            if (b == null) toast("Stiker tidak bisa dibuka") else sendStickerBytes(b)
        }
    }
    fun sendBuiltIn(emoji: String) {
        scope.launch {
            val b = withContext(Dispatchers.Default) { StickerStore.encode(StickerStore.renderEmoji(emoji)) }
            if (b == null) toast("Stiker gagal dibuat") else sendStickerBytes(b)
        }
    }
    val pickStickerImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val bmp = withContext(Dispatchers.IO) { decodeStickerSource(ctx, uri) }
            if (bmp == null) toast("Gambar tidak bisa dibuka") else cropSource = bmp
        }
    }
    fun saveCroppedSticker(bmp: Bitmap) {
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                val bytes = StickerStore.encode(bmp)
                if (bytes == null) null else StickerStore.save(ctx, bytes)
            }
            when {
                saved == null -> toast("Stiker gagal disimpan. Koleksi penuh (maks ${StickerStore.MAX_COUNT}) atau gambar terlalu besar.")
                else -> { stickers = StickerStore.list(ctx); toast("Stiker disimpan") }
            }
            cropSource = null
        }
    }
    fun saveReceivedSticker(file: File) {
        scope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { StickerStore.save(ctx, file.readBytes()) }.getOrNull() }
            if (saved == null) toast("Koleksi stiker penuh") else { stickers = StickerStore.list(ctx); toast("Stiker disimpan") }
        }
    }

    // --- Foto: galeri & kamera ---
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val b = withContext(Dispatchers.IO) { prepareJpeg(ImageDecoder.createSource(ctx.contentResolver, uri), 1280, 72) }
            if (b == null) toast("Foto tidak bisa dibuka atau terlalu besar") else pendingPhoto = b
        }
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok: Boolean ->
        val f = camFile
        if (ok && f != null) scope.launch {
            val b = withContext(Dispatchers.IO) {
                val r = prepareJpeg(ImageDecoder.createSource(f), 1280, 72)
                f.delete()
                r
            }
            if (b == null) toast("Foto tidak bisa dibuka") else pendingPhoto = b
        }
    }
    fun openCamera() {
        val f = File(File(ctx.cacheDir, "shared").apply { mkdirs() }, "chat_cam.jpg")
        camFile = f
        runCatching { takePhoto.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)) }
            .onFailure { toast("Kamera tidak bisa dibuka") }
    }

    // --- Wallpaper bersama ---
    val pickWall = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val b = withContext(Dispatchers.IO) { prepareJpeg(ImageDecoder.createSource(ctx.contentResolver, uri), 1280, 65) }
            if (b == null) {
                toast("Foto tidak bisa dipakai sebagai wallpaper")
            } else {
                val w = ChatApi.setWall(username, image = b)
                if (w == null) {
                    toast("Gagal mengganti wallpaper. Cek koneksi internet.")
                } else {
                    withContext(Dispatchers.IO) { ChatFiles.saveWall(ctx, username, w.ver, b) }
                    wall = w
                }
            }
        }
    }
    fun setWallPreset(key: String) {
        scope.launch {
            val w = ChatApi.setWall(username, preset = key)
            if (w == null) toast("Gagal mengganti wallpaper. Cek koneksi internet.") else wall = w
        }
    }
    fun resetWall() {
        scope.launch {
            val w = ChatApi.setWall(username, reset = true)
            if (w == null) toast("Gagal menghapus wallpaper. Cek koneksi internet.") else wall = w
        }
    }

    // --- Pesan suara: tahan tombol mic untuk merekam, lepas untuk kirim ---
    fun hasMic() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted: Boolean ->
        toast(if (granted) "Mikrofon aktif. Tahan tombol mic untuk merekam." else "Izin mikrofon dibutuhkan untuk pesan suara.")
    }
    fun startRecording() {
        VoicePlayer.stop()
        if (recorder.start()) {
            recMs = 0
            recording = true
        } else {
            toast("Mikrofon tidak bisa dipakai sekarang")
        }
    }
    fun finishRecording(send: Boolean) {
        if (!recording) return
        recording = false
        if (!send) {
            recorder.cancel()
            return
        }
        val r = recorder.finish()
        if (r == null) {
            toast("Tahan tombol mic untuk merekam pesan suara")
            return
        }
        sendMediaMessage("voice", r.first, ((r.second + 500) / 1000).coerceAtLeast(1), "")
    }
    LaunchedEffect(recording) {
        while (recording) {
            recMs = recorder.elapsedMs()
            if (recMs >= 120_000) finishRecording(true)
            delay(200)
        }
    }

    val rows = remember(messages) { buildRows(messages).asReversed() }
    // Tetap di pesan terbaru saat ada pesan baru.
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(0) }

    // Jarak bawah dihitung sekali dari inset keyboard (bukan imePadding + padding lain), supaya kotak ketik pas di atas keyboard.
    val density = LocalDensity.current
    val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val barInset = LocalBottomBarInset.current
    var kbHeight by remember { mutableStateOf(300.dp) }
    LaunchedEffect(imeBottom) { if (imeBottom > 200.dp && !panel) kbHeight = minOf(imeBottom, 480.dp) }
    val bottomPad = if (panel) 0.dp else maxOf(imeBottom, barInset)
    BackHandler(enabled = panel) { panel = false }
    val bg = MaterialTheme.colorScheme.background
    val onSurface = MaterialTheme.colorScheme.onSurface
    val hasWall = wallVisible(wall, wallImage)
    val soft = if (hasWall) Color.White.copy(alpha = 0.85f) else onSurface.copy(alpha = 0.6f)

    Box(Modifier.fillMaxSize().background(bg)) {
        ChatWallLayer(wall, wallImage, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Header
            Row(
                Modifier.fillMaxWidth().background(if (hasWall) bg.copy(alpha = 0.94f) else Color.Transparent).padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack) { Text("‹") }
                val p = peer
                // Ketuk foto profil ATAU nama -> popup: Lihat Profil / Lihat Foto Profil.
                Box(Modifier.clip(CircleShape).clickable { profileMenu = true }) {
                    UserAvatar(username, p?.av ?: 0L, 40.dp, fx = p?.fx, effects = p?.effects ?: emptyList())
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { profileMenu = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (p != null) NameLine(p, MaterialTheme.typography.titleMedium, Modifier.weight(1f, fill = false))
                        else Text(contactName, style = MaterialTheme.typography.titleMedium, color = onSurface)
                        Spacer(Modifier.width(8.dp))
                        StreakBadge(streak, fontSize = 15)
                    }
                    if (contactName != username) Text("@$username", fontSize = 12.sp, color = onSurface.copy(alpha = 0.55f))
                    if (p != null) TagChips(p.tags, Modifier.padding(top = 2.dp))
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Menu chat") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Lihat profil") }, onClick = { menuOpen = false; onOpenProfile(username) })
                        DropdownMenuItem(text = { Text("Ganti nama kontak") }, onClick = { menuOpen = false; renaming = true })
                        DropdownMenuItem(text = { Text("Wallpaper chat") }, onClick = { menuOpen = false; showWall = true })
                    }
                }
            }
            if (streak.count > 0 || streak.meToday || streak.themToday) StreakBanner(username, streak)

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    error != null && !loaded -> Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                    !loaded -> Text("Memuat…", color = soft, modifier = Modifier.padding(16.dp))
                    messages.isEmpty() -> Text("Belum ada pesan. Sapa $contactName! Kirim pesan setiap hari berdua untuk membangun streak 🔥", color = soft, modifier = Modifier.padding(24.dp))
                    else -> LazyColumn(
                        state = listState, reverseLayout = true,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
                    ) {
                        items(rows, key = { r -> when (r) { is Row2.Day -> "d${r.key}"; is Row2.Msg -> if (r.m.localId != 0L && r.m.id <= 0) "l${r.m.localId}" else "m${r.m.id}" } }) { r ->
                            when (r) {
                                is Row2.Day -> DayChip(r.label, hasWall)
                                is Row2.Msg -> Bubble(
                                    r.m, peer = username, onWall = hasWall,
                                    onRetry = {
                                        messages = messages.map { if (it.localId == r.m.localId) it.copy(failed = false, pending = true) else it }
                                        if (r.m.kind == "text") doSend(r.m.text, r.m.localId) else doSendMedia(r.m)
                                    },
                                    onOpenImage = { viewing = it },
                                    onSaveSticker = { saveReceivedSticker(it) },
                                    onLongPress = {
                                        // Pesan yang masih dikirim belum bisa dihapus; yang gagal boleh dibuang.
                                        if (!r.m.pending) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            actionMsg = r.m
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Kotak ketik: [ketik pesan | galeri | kamera] + tombol kirim / mic
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp + bottomPad),
                verticalAlignment = Alignment.Bottom,
            ) {
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (recording) {
                        Row(Modifier.weight(1f).padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFFF3B30)))
                            Spacer(Modifier.width(8.dp))
                            Text(durText(recMs / 1000), color = onSurface, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "Lepas untuk kirim. Geser keluar untuk batal.", fontSize = 12.sp,
                                color = onSurface.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        IconButton(onClick = { togglePanel() }) {
                            Icon(
                                if (panel) Icons.Filled.Keyboard else Icons.Filled.EmojiEmotions,
                                contentDescription = if (panel) "Keyboard" else "Emoji dan stiker", tint = onSurface.copy(alpha = 0.7f),
                            )
                        }
                        TextField(
                            value = input, onValueChange = { input = it.take(1000) },
                            placeholder = { Text("Ketik pesan") },
                            modifier = Modifier.weight(1f).heightIn(max = 140.dp).focusRequester(focusRequester)
                                .pointerInput(Unit) {
                                    // Ketuk kotak ketik = tutup panel emoji, keyboard muncul lagi (tanpa menelan ketukan).
                                    awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); panel = false }
                                },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                            ),
                        )
                        IconButton(onClick = { pickPhoto.launch("image/*") }) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = "Kirim foto", tint = onSurface.copy(alpha = 0.7f))
                        }
                        IconButton(onClick = { openCamera() }) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = "Kamera", tint = onSurface.copy(alpha = 0.7f))
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                val can = input.isNotBlank()
                Box(
                    Modifier.size(50.dp).clip(CircleShape)
                        .background(if (recording) Color(0xFFFF3B30) else MaterialTheme.colorScheme.primary)
                        .pointerInput(can) {
                            detectTapGestures(
                                onTap = { if (can) send() },
                                onPress = {
                                    if (!can) {
                                        if (hasMic()) {
                                            startRecording()
                                            val released = tryAwaitRelease()
                                            finishRecording(released)
                                        } else {
                                            micPerm.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (can) {
                        Canvas(Modifier.size(22.dp)) {
                            // Pesawat kertas sederhana.
                            val w = size.width; val h = size.height
                            val p = Path().apply {
                                moveTo(w * 0.05f, h * 0.08f); lineTo(w * 0.97f, h * 0.5f); lineTo(w * 0.05f, h * 0.92f)
                                lineTo(w * 0.22f, h * 0.5f); close()
                            }
                            drawPath(p, Color.White)
                        }
                    } else {
                        Icon(Icons.Filled.Mic, contentDescription = "Tahan untuk merekam pesan suara", tint = Color.White)
                    }
                }
            }
            if (panel) {
                Box(Modifier.fillMaxWidth().height(kbHeight).background(MaterialTheme.colorScheme.surface)) {
                    EmojiStickerPanel(
                        stickers = stickers,
                        onEmoji = { input = (input + it).take(1000) },
                        onBackspace = { input = dropLastGrapheme(input) },
                        onSendSticker = { sendSticker(it) },
                        onSendBuiltIn = { sendBuiltIn(it) },
                        onCreate = { pickStickerImage.launch("image/*") },
                        onDelete = { StickerStore.delete(it); stickers = StickerStore.list(ctx) },
                        modifier = Modifier.fillMaxSize().padding(bottom = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }),
                    )
                }
            }
        }

        cropSource?.let { b -> StickerCropDialog(b, onSave = { saveCroppedSticker(it) }, onDismiss = { cropSource = null }) }

        if (showWall) {
            WallpaperDialog(
                current = wall,
                onPreset = { showWall = false; setWallPreset(it) },
                onGallery = { showWall = false; pickWall.launch("image/*") },
                onReset = { showWall = false; resetWall() },
                onDismiss = { showWall = false },
            )
        }
        pendingPhoto?.let { b ->
            PhotoSendDialog(b, onSend = { cap -> pendingPhoto = null; sendPhoto(b, cap) }, onDismiss = { pendingPhoto = null })
        }
        com.zann.music.ui.components.PhotoViewer(model = viewing, onDismiss = { viewing = null })

        // Popup profil (foto / nama diketuk), penampil foto profil layar penuh, dan ganti nama kontak lokal.
        if (profileMenu) {
            val pu = peer ?: FriendUser(username = username, verified = false, official = false, badges = emptyList())
            com.zann.music.ui.components.ProfileActionDialog(
                user = pu,
                onDismiss = { profileMenu = false },
                onViewProfile = { onOpenProfile(username) },
                onViewPhoto = {
                    val url = com.zann.music.data.friends.FriendsApi.avatarUrl(username, pu.av)
                    if (url != null) viewingAvatar = url else toast("$contactName belum memiliki foto profil.")
                },
            )
        }
        com.zann.music.ui.components.PhotoViewer(model = viewingAvatar, onDismiss = { viewingAvatar = null })
        if (renaming) com.zann.music.ui.components.RenameContactDialog(username, onDismiss = { renaming = false })

        actionMsg?.let { am ->
            AlertDialog(
                onDismissRequest = { actionMsg = null },
                title = { Text("Hapus pesan?") },
                text = {
                    Column {
                        TextButton(onClick = { actionMsg = null; deleteForMe(am) }) {
                            Text(if (am.id <= 0) "Hapus pesan" else "Hapus untuk Saya")
                        }
                        if (am.mine && am.id > 0 && !am.deleted) {
                            TextButton(onClick = { actionMsg = null; deleteForAll(am) }) {
                                Text("Hapus untuk Semua", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { actionMsg = null }) { Text("Batal") } },
            )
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
private fun DayChip(label: String, onWall: Boolean) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(
            label, fontSize = 12.sp, color = if (onWall) Color.White.copy(alpha = 0.9f) else onSurface.copy(alpha = 0.7f),
            modifier = Modifier.clip(RoundedCornerShape(10.dp))
                .background(if (onWall) Color.Black.copy(alpha = 0.45f) else onSurface.copy(alpha = 0.08f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Bubble(
    m: ChatMessage, peer: String, onWall: Boolean, onRetry: () -> Unit, onOpenImage: (File) -> Unit, onSaveSticker: (File) -> Unit,
    onLongPress: () -> Unit,
) {
    val longPress by rememberUpdatedState(onLongPress)
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val mineBg = if (onWall) primary.copy(alpha = 0.90f) else primary.copy(alpha = 0.30f)
    val theirBg = if (onWall) Color(0xE61F1F24) else onSurface.copy(alpha = 0.10f)
    val textColor = if (onWall) Color.White else onSurface
    val meta = if (onWall) Color.White.copy(alpha = 0.7f) else onSurface.copy(alpha = 0.55f)
    val accent = if (onWall && m.mine) Color.White.copy(alpha = 0.30f) else primary
    val shape = if (m.mine) RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp) else RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
    val isImage = !m.deleted && m.kind == "image"
    val isSticker = !m.deleted && m.kind == "sticker"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(shape).longPressFirst { longPress() }
                .then(if (isSticker) Modifier else Modifier.background(if (m.mine) mineBg else theirBg))
                .then(if (m.failed) Modifier.clickable(onClick = onRetry) else Modifier)
                .padding(
                    start = if (isImage) 4.dp else 10.dp, end = if (isImage) 4.dp else 8.dp,
                    top = if (isImage) 4.dp else 6.dp, bottom = 4.dp,
                ),
        ) {
            when {
                m.deleted -> Text(DELETED_TEXT, color = meta, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyLarge)
                else -> when (m.kind) {
                "image" -> ImageBubbleBody(m, peer, textColor, onOpenImage)
                "voice" -> VoiceBubbleBody(m, peer, textColor, accent)
                "sticker" -> StickerBubbleBody(m, peer, textColor, onClick = { if (m.failed) onRetry() }, onSave = onSaveSticker)
                else -> Text(m.text, color = textColor, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Row(
                Modifier.align(Alignment.End)
                    .then(if (isImage) Modifier.padding(end = 4.dp) else Modifier)
                    .then(if (isSticker && onWall) Modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 6.dp) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (m.failed) Text("Gagal terkirim. Ketuk untuk coba lagi  ", color = MaterialTheme.colorScheme.error, fontSize = 10.sp)
                Text(timeText(m.ts), color = meta, fontSize = 10.sp)
                if (m.mine && !m.deleted) { Spacer(Modifier.width(4.dp)); MessageTicks(m, meta) }
            }
        }
    }
}
