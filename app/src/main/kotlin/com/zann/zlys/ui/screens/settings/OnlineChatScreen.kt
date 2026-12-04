// OnlineChatScreen.kt
//
// Cari teman, tambah teman, dan chat teks dengan api streak (muncul dari 3 hari berturut-turut kedua orang saling
// kirim pesan). Data ada di online/OnlineAccount.kt; centang dan tag teman dibaca langsung dari profil mereka.

package com.zann.zlys.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.combinedClickable
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import com.zann.zlys.LocalPlayerAwareWindowInsets
import com.zann.zlys.online.ChatMessage
import com.zann.zlys.online.ChatMeta
import com.zann.zlys.online.OnlineAccount
import com.zann.zlys.online.OnlineFriend
import com.zann.zlys.online.OnlineProfile
import com.zann.zlys.online.OnlineResult
import com.zann.zlys.ui.component.OnlineAvatar
import com.zann.zlys.ui.component.OnlineNameRow
import com.zann.zlys.ui.component.OnlineProfileView
import com.zann.zlys.ui.component.VoiceBubble
import com.zann.zlys.ui.component.VoiceRecorder
import com.zann.zlys.ui.component.StreakBadge
import com.zann.zlys.ui.component.rememberMyOnlineProfile
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val OnlineChatRoute = "online_chat"

@Composable
fun OnlineChatScreen(navController: NavController) {
    val me = rememberMyOnlineProfile()
    var chatUid by rememberSaveable { mutableStateOf<String?>(null) }
    var chatName by rememberSaveable { mutableStateOf("") }
    var profileUid by rememberSaveable { mutableStateOf<String?>(null) }

    val inChat = me != null && chatUid != null && profileUid == null
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .imePadding()
            .padding(horizontal = if (inChat) 0.dp else 20.dp, vertical = if (inChat) 0.dp else 12.dp),
    ) {
        when {
            me == null -> {
                TextButton(onClick = { navController.navigateUp() }) { Text("Kembali") }
                Text("Masuk dulu lewat Akun online untuk memakai teman dan chat.", color = Color.White)
            }
            profileUid != null -> {
                val uid = profileUid.orEmpty()
                BackHandler { profileUid = null }
                val shown by remember(uid) { OnlineAccount.observeProfile(uid) }.collectAsState(initial = null)
                val friends by remember(me.uid) { OnlineAccount.observeFriends(me.uid) }.collectAsState(initial = emptyList())
                val scope = rememberCoroutineScope()
                shown?.let { p ->
                    OnlineProfileView(
                        profile = p,
                        isFriend = friends.any { it.uid == p.uid },
                        isMe = p.uid == me.uid,
                        onBack = { profileUid = null },
                        onChat = { chatName = p.username; chatUid = p.uid; profileUid = null },
                        onAdd = { scope.launch { OnlineAccount.addFriend(me, p) } },
                    )
                } ?: Text("Memuat profil...", color = Color.White)
            }
            chatUid != null -> {
                BackHandler { chatUid = null }
                ChatView(
                    me = me,
                    otherUid = chatUid.orEmpty(),
                    otherName = chatName,
                    onBack = { chatUid = null },
                    onOpenProfile = { profileUid = it },
                )
            }
            else -> FriendsView(
                me = me,
                onOpenProfile = { profileUid = it },
                onBack = { navController.navigateUp() },
                onOpenChat = { uid, name ->
                    chatName = name
                    chatUid = uid
                },
            )
        }
    }
}

@Composable
private fun FriendsView(
    me: OnlineProfile,
    onBack: () -> Unit,
    onOpenChat: (uid: String, name: String) -> Unit,
    onOpenProfile: (uid: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val friends by remember(me.uid) { OnlineAccount.observeFriends(me.uid) }.collectAsState(initial = emptyList())
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<OnlineProfile>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }

    TextButton(onClick = onBack) { Text("Kembali") }
    Text("Teman dan chat", style = MaterialTheme.typography.headlineMedium, color = Color.White)
    Spacer(Modifier.height(8.dp))
    com.zann.zlys.ui.component.ChatNotifPicker()
    Spacer(Modifier.height(10.dp))

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Cari username") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = {
                if (searching) return@Button
                searching = true
                info = null
                scope.launch {
                    when (val r = OnlineAccount.searchUsers(query)) {
                        is OnlineResult.Ok -> {
                            results = r.value.filter { it.uid != me.uid }
                            if (results.isEmpty()) info = "Tidak ada hasil."
                        }
                        is OnlineResult.Err -> info = r.message
                    }
                    searching = false
                }
            },
            enabled = !searching && query.isNotBlank(),
        ) { Text(if (searching) "..." else "Cari") }
    }
    info?.let { Text(it, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(top = 6.dp)) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (results.isNotEmpty()) {
            item { Text("Hasil pencarian", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp) }
            items(results, key = { "r_" + it.uid }) { p ->
                val isFriend = friends.any { it.uid == p.uid }
                PersonRow(
                    onClick = { onOpenProfile(p.uid) },
                    name = OnlineNameRowSlot(p.username, p),
                    trailing = {
                        if (isFriend) {
                            OutlinedButton(onClick = { onOpenChat(p.uid, p.username) }) { Text("Chat") }
                        } else {
                            Button(onClick = {
                                scope.launch {
                                    when (val r = OnlineAccount.addFriend(me, p)) {
                                        is OnlineResult.Ok -> info = "${p.username} sekarang temanmu."
                                        is OnlineResult.Err -> info = r.message
                                    }
                                }
                            }) { Text("Tambah") }
                        }
                    },
                )
            }
        }
        item { Text("Teman (${friends.size})", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp) }
        if (friends.isEmpty()) {
            item { Text("Belum ada teman. Cari username di atas lalu tekan Tambah.", color = Color.White.copy(alpha = 0.8f)) }
        }
        items(friends, key = { "f_" + it.uid }) { f ->
            FriendRow(me = me, friend = f, onClick = { onOpenChat(f.uid, f.username) }, onProfile = { onOpenProfile(f.uid) })
        }
    }
}

/** Pembungkus kecil supaya PersonRow menerima nama + profil sebagai satu paket. */
private data class OnlineNameRowSlot(val name: String, val profile: OnlineProfile?)

@Composable
private fun PersonRow(
    onClick: (() -> Unit)?,
    name: OnlineNameRowSlot,
    subtitle: (@Composable () -> Unit)? = null,
    onAvatarClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    val animFx = com.zann.zlys.ui.fx.ProfileFx.fromKey(name.profile?.animActive)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))) {
    if (animFx != com.zann.zlys.ui.fx.ProfileFx.NONE) com.zann.zlys.ui.fx.FxField(animFx, Modifier.matchParentSize(), strength = 0.7f, intro = false)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnlineAvatar(name.profile, name.name, 44.dp, onClick = onAvatarClick)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            OnlineNameRow(name = name.name, profile = name.profile)
            subtitle?.invoke()
        }
        trailing()
    }
    }
}

@Composable
private fun FriendRow(me: OnlineProfile, friend: OnlineFriend, onClick: () -> Unit, onProfile: () -> Unit) {
    val profile by remember(friend.uid) { OnlineAccount.observeProfile(friend.uid) }.collectAsState(initial = null)
    val meta by remember(me.uid, friend.uid) { OnlineAccount.observeChatMeta(me.uid, friend.uid) }
        .collectAsState(initial = ChatMeta(0, null))
    PersonRow(
        onClick = onClick,
        name = OnlineNameRowSlot(profile?.username ?: friend.username, profile),
        onAvatarClick = onProfile,
        trailing = { StreakBadge(days = meta.streak) },
    )
}

private val ChatBg = Color(0xFF0B0B0F)
private val ChatBar = Color(0xFF15151A)
private val ChatMine = Color(0xFF4B3BA8)
private val ChatTheirs = Color(0xFF26262B)
private val ChatBlue = Color(0xFF53BDEB)
private const val ChatEmojis = "😀😁😂🤣😊😍😘😎🤔😢😭😡👍👎👏🙏💪🔥✨💯💜💔🎉🎶🎧🌙⭐🌸🍀☕🍕😴🤝🙌👀😅😇🥰😋🤗😬🙈"

private fun dayLabel(millis: Long): String {
    val d = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val today = java.time.LocalDate.now()
    return when (d) {
        today -> "Hari ini"
        today.minusDays(1) -> "Kemarin"
        else -> java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()).format(d)
    }
}

/**
 * Ruang chat bergaya WhatsApp: selebar layar, wallpaper, header dengan status (online / mengetik / terakhir dilihat),
 * gelembung dengan jam + centang, balas, tahan-lama untuk menu (salin / hapus), emoji, foto galeri + kamera.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.ChatView(
    me: OnlineProfile,
    otherUid: String,
    otherName: String,
    onBack: () -> Unit,
    onOpenProfile: (uid: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val recorder = remember { VoiceRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var recordMs by remember { mutableStateOf(0L) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { recorder.cancel() } }
    LaunchedEffect(recording) {
        val start = System.currentTimeMillis()
        while (recording) { recordMs = System.currentTimeMillis() - start; kotlinx.coroutines.delay(200) }
    }
    val micPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) recording = recorder.start() else error = "Izin mikrofon dibutuhkan untuk voice note." }
    val other by remember(otherUid) { OnlineAccount.observeProfile(otherUid) }.collectAsState(initial = null)
    val meta by remember(me.uid, otherUid) { OnlineAccount.observeChatMeta(me.uid, otherUid) }
        .collectAsState(initial = ChatMeta(0, null))
    var ready by remember(otherUid) { mutableStateOf(false) }
    LaunchedEffect(otherUid) {
        OnlineAccount.ensureChat(me.uid, otherUid)
        ready = true
    }
    val messages by remember(me.uid, otherUid, ready) {
        if (ready) OnlineAccount.observeMessages(me.uid, otherUid) else kotlinx.coroutines.flow.emptyFlow<List<ChatMessage>>()
    }.collectAsState(initial = emptyList())

    // pesan yang kusembunyikan "untuk saya" (disimpan di HP ini saja)
    val hiddenPrefs = remember { context.getSharedPreferences("chat_hidden", android.content.Context.MODE_PRIVATE) }
    val hiddenKey = "${me.uid}_$otherUid"
    var hidden by remember(hiddenKey) { mutableStateOf(hiddenPrefs.getStringSet(hiddenKey, emptySet()).orEmpty().toSet()) }
    val visible = remember(messages, hidden) { messages.filter { it.id !in hidden } }

    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<String?>(null) }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var menuFor by remember { mutableStateOf<ChatMessage?>(null) }
    var showEmoji by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(visible.size) {
        if (visible.isNotEmpty()) listState.animateScrollToItem(visible.lastIndex)
    }
    val nowTick by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(2000) }
    }

    // chat terbuka: tanpa notifikasi dari orang ini, pesannya ditandai dibaca
    androidx.compose.runtime.DisposableEffect(otherUid) {
        com.zann.zlys.ui.component.ChatNotifier.openChatUid = otherUid
        onDispose { if (com.zann.zlys.ui.component.ChatNotifier.openChatUid == otherUid) com.zann.zlys.ui.component.ChatNotifier.openChatUid = null }
    }
    LaunchedEffect(otherUid, messages.lastOrNull()?.id) {
        if (messages.lastOrNull()?.from == otherUid) OnlineAccount.markRead(me.uid, otherUid)
        com.zann.zlys.ui.component.ChatNotifier.cancel(context, listOf(me.uid, otherUid).sorted().joinToString("_"))
    }
    // indikator "sedang mengetik" untuk lawan bicara
    var typingSent by remember { mutableStateOf(false) }
    LaunchedEffect(text) {
        if (text.isBlank()) {
            if (typingSent) { typingSent = false; OnlineAccount.setTyping(me.uid, otherUid, false) }
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(500)
        typingSent = true
        OnlineAccount.setTyping(me.uid, otherUid, true)
        kotlinx.coroutines.delay(4000)
        typingSent = false
        OnlineAccount.setTyping(me.uid, otherUid, false)
    }

    fun sendPhoto(path: String) {
        sending = true
        error = null
        scope.launch {
            when (val r = OnlineAccount.sendImage(me.uid, otherUid, path)) {
                is OnlineResult.Ok -> Unit
                is OnlineResult.Err -> error = r.message
            }
            java.io.File(path).delete()
            sending = false
        }
    }
    val photoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val path = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val f = java.io.File(context.cacheDir, "chat_${System.currentTimeMillis()}.jpg")
                    context.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                    f.absolutePath
                }.getOrNull()
            }
            if (path == null) error = "Foto tidak bisa dibuka." else sendPhoto(path)
        }
    }
    var camFile by remember { mutableStateOf<java.io.File?>(null) }
    val camera = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.TakePicture(),
    ) { ok ->
        val f = camFile
        if (ok && f != null && f.exists()) sendPhoto(f.absolutePath) else f?.delete()
        camFile = null
    }
    fun openCamera() {
        val f = java.io.File(context.cacheDir, "images/chat_cam_${System.currentTimeMillis()}.jpg").also { it.parentFile?.mkdirs() }
        camFile = f
        camera.launch(androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", f))
    }
    val camPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) openCamera() else error = "Izin kamera dibutuhkan untuk memotret." }
    fun startCamera() {
        val declared = runCatching {
            context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_PERMISSIONS)
                .requestedPermissions.orEmpty().contains(android.Manifest.permission.CAMERA)
        }.getOrDefault(false)
        if (declared && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) camPermission.launch(android.Manifest.permission.CAMERA) else openCamera()
    }

    // ---- header: kembali, foto, nama + status, streak ----
    val status = when {
        meta.otherTypingAt > 0L && nowTick - meta.otherTypingAt < 6_000L -> "mengetik..."
        (other?.lastSeen ?: 0L) > 0L && nowTick - (other?.lastSeen ?: 0L) < 130_000L -> "online"
        (other?.lastSeen ?: 0L) > 0L -> {
            val ls = other?.lastSeen ?: 0L
            val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ls))
            "terakhir dilihat ${dayLabel(ls).lowercase()} $clock"
        }
        else -> ""
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().background(ChatBar).padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text("\u2039", color = Color.White, fontSize = 32.sp, modifier = Modifier.clickable(onClick = onBack).padding(horizontal = 6.dp))
        OnlineAvatar(other, other?.username ?: otherName, 40.dp, onClick = { onOpenProfile(otherUid) })
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).clickable { onOpenProfile(otherUid) }) {
            OnlineNameRow(name = other?.username ?: otherName, profile = other, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (status.isNotEmpty()) {
                Text(status, color = if (status == "online" || status == "mengetik...") Color(0xFF4FD6A0) else Color.White.copy(alpha = 0.55f), fontSize = 12.sp, maxLines = 1)
            }
        }
        StreakBadge(days = meta.streak)
    }

    // ---- daftar pesan di atas wallpaper ----
    LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth().background(ChatBg).drawBehind {
            val step = 44.dp.toPx()
            var row = 0
            var y = step / 2
            while (y < size.height) {
                var x = if (row % 2 == 0) step / 2 else step
                while (x < size.width) {
                    drawCircle(Color.White.copy(alpha = 0.045f), 2.dp.toPx(), Offset(x, y))
                    x += step
                }
                y += step * 0.8f
                row++
            }
        }.padding(horizontal = 8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp),
    ) {
        itemsIndexed(visible, key = { _, m -> m.id }) { index, m ->
            val mine = m.from == me.uid
            val prev = visible.getOrNull(index - 1)
            val newDay = m.atMillis > 0L && (prev == null || prev.atMillis <= 0L || dayLabel(prev.atMillis) != dayLabel(m.atMillis))
            val grouped = prev != null && prev.from == m.from && !newDay
            if (newDay) {
                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(
                        dayLabel(m.atMillis), color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = if (grouped) 2.dp else 8.dp),
                horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
            ) {
                val shape = RoundedCornerShape(
                    topStart = if (!mine && !grouped) 4.dp else 16.dp,
                    topEnd = if (mine && !grouped) 4.dp else 16.dp,
                    bottomStart = 16.dp, bottomEnd = 16.dp,
                )
                Column(
                    modifier = Modifier.widthIn(max = 300.dp).clip(shape)
                        .background(if (mine) ChatMine else ChatTheirs)
                        .combinedClickable(onClick = {}, onLongClick = { menuFor = m })
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    if (m.replyText != null) {
                        Column(
                            Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.25f)).padding(horizontal = 8.dp, vertical = 5.dp),
                        ) {
                            Text(if (m.replyFrom == me.uid) "Kamu" else (other?.username ?: otherName), color = Color(0xFFB9A8FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(m.replyText, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 2)
                        }
                    }
                    if (m.imageUrl != null) {
                        AsyncImage(
                            model = m.imageUrl, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.widthIn(max = 260.dp).heightIn(min = 140.dp, max = 320.dp).fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f))
                                .combinedClickable(onClick = { preview = m.imageUrl }, onLongClick = { menuFor = m }),
                        )
                    }
                    if (m.voiceUrl != null) VoiceBubble(m.voiceUrl, m.voiceMs, mine)
                    if (m.text.isNotBlank()) {
                        Text(m.text, color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(top = if (m.imageUrl != null) 6.dp else 0.dp))
                    }
                    Row(Modifier.align(Alignment.End).padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (m.atMillis > 0L) {
                            Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.atMillis)), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                        }
                        if (mine) {
                            val read = !m.pending && meta.otherReadAt > 0L && m.atMillis <= meta.otherReadAt
                            Text(
                                if (m.pending) " \u2713" else " \u2713\u2713",
                                color = if (read) ChatBlue else Color.White.copy(alpha = 0.6f),
                                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }

    // ---- menu tahan-lama pada pesan ----
    menuFor?.let { m ->
        val mine = m.from == me.uid
        androidx.compose.ui.window.Dialog(onDismissRequest = { menuFor = null }) {
            Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFF1E1E24)).padding(vertical = 8.dp).fillMaxWidth()) {
                @Composable
                fun Item(label: String, color: Color = Color.White, onClick: () -> Unit) {
                    Text(label, color = color, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable { menuFor = null; onClick() }.padding(horizontal = 20.dp, vertical = 14.dp))
                }
                Item("Balas") { replyTo = m }
                if (m.text.isNotBlank()) Item("Salin") { clipboard.setText(androidx.compose.ui.text.AnnotatedString(m.text)) }
                Item("Hapus untuk saya") {
                    hidden = hidden + m.id
                    hiddenPrefs.edit().putStringSet(hiddenKey, hidden).apply()
                }
                if (mine) Item("Hapus untuk semua", Color(0xFFFF5A5F)) {
                    scope.launch {
                        when (val r = OnlineAccount.deleteMessage(me.uid, otherUid, m.id)) {
                            is OnlineResult.Ok -> Unit
                            is OnlineResult.Err -> error = r.message
                        }
                    }
                }
            }
        }
    }
    preview?.let { url ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { preview = null }) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().clickable { preview = null })
        }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.background(ChatBar).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) }

    // ---- bilah bawah ----
    if (recording) {
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().background(ChatBar).padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text("\u25CF Merekam  %d:%02d".format(recordMs / 60000, (recordMs / 1000) % 60), color = Color(0xFFFF4D4D), modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { recorder.cancel(); recording = false }) { Text("Batal") }
            Button(onClick = {
                recording = false
                val rec = recorder.stop()
                if (rec == null) { error = "Rekaman terlalu pendek."; return@Button }
                sending = true
                scope.launch {
                    when (val r = OnlineAccount.sendVoice(me.uid, otherUid, rec.first, rec.second)) {
                        is OnlineResult.Ok -> Unit
                        is OnlineResult.Err -> error = r.message
                    }
                    rec.first.delete()
                    sending = false
                }
            }) { Text("Kirim") }
        }
        return
    }
    replyTo?.let { r ->
        Row(Modifier.fillMaxWidth().background(ChatBar).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.07f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text(if (r.from == me.uid) "Membalas dirimu" else "Membalas ${other?.username ?: otherName}", color = Color(0xFFB9A8FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(r.text.ifBlank { if (r.imageUrl != null) "Foto" else "Pesan suara" }, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 1)
            }
            Text("\u2715", color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp, modifier = Modifier.clickable { replyTo = null }.padding(start = 12.dp))
        }
    }
    if (showEmoji) {
        val emojis = remember { ChatEmojis.codePoints().toArray().map { String(Character.toChars(it)) } }
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.fillMaxWidth().background(ChatBar).padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            emojis.forEach { e -> Text(e, fontSize = 26.sp, modifier = Modifier.clip(CircleShape).clickable { text += e }.padding(6.dp)) }
        }
    }
    Row(
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().background(ChatBar).padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(Color(0xFF26262C)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("\u263A", color = if (showEmoji) Color(0xFFB9A8FF) else Color.White.copy(alpha = 0.7f), fontSize = 24.sp, modifier = Modifier.clickable { showEmoji = !showEmoji }.padding(end = 10.dp))
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) Text("Ketik pesan", color = Color.White.copy(alpha = 0.45f), fontSize = 16.sp)
                androidx.compose.foundation.text.BasicTextField(
                    value = text,
                    onValueChange = { text = it.take(1000) },
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                "\uD83D\uDCCE", fontSize = 21.sp,
                modifier = Modifier.padding(start = 10.dp).clickable(enabled = !sending) {
                    photoPicker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
            Text("\uD83D\uDCF7", fontSize = 21.sp, modifier = Modifier.padding(start = 10.dp).clickable(enabled = !sending) { startCamera() })
        }
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF6B4EFF)).clickable(enabled = !sending) {
                if (text.isNotBlank()) {
                    val body = text
                    val reply = replyTo
                    sending = true
                    error = null
                    scope.launch {
                        when (val r = OnlineAccount.sendMessage(me.uid, otherUid, body, reply)) {
                            is OnlineResult.Ok -> { text = ""; replyTo = null; showEmoji = false }
                            is OnlineResult.Err -> error = r.message
                        }
                        sending = false
                    }
                } else if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    recording = recorder.start().also { if (!it) error = "Tidak bisa memulai rekaman." }
                } else {
                    micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            Text(if (text.isBlank()) "\uD83C\uDF99" else "\u27A4", color = Color.White, fontSize = 20.sp)
        }
    }
}
