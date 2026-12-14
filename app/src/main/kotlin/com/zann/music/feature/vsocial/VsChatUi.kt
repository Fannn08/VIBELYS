package com.zann.music.feature.vsocial

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** true selama ruang chat terbuka: pemutar mini disembunyikan, musik tetap jalan. */
object ChatChrome {
    var open by mutableStateOf(false)
}

private val Mine = Color(0xFF005C4B)
private val Theirs = Color(0xFF202C33)
private val Bar = Color(0xFF1F2C34)
private val Ink = Color(0xFFE9EDEF)
private val Soft = Color(0xFF8696A0)
private val Green = Color(0xFF00A884)

private val walls = listOf(
    "gelap" to listOf(Color(0xFF0B141A), Color(0xFF0B141A)),
    "senja" to listOf(Color(0xFF2B1B3F), Color(0xFF7A3E55)),
    "laut" to listOf(Color(0xFF062235), Color(0xFF0F5E6E)),
    "sakura" to listOf(Color(0xFF3A1C32), Color(0xFF8C4A6B)),
    "hutan" to listOf(Color(0xFF0C1F17), Color(0xFF24533B)),
    "emas" to listOf(Color(0xFF100F0B), Color(0xFF4A3A16)),
)

private val emojis = ("😀 😁 😂 🤣 😊 😇 🙂 😉 😍 🥰 😘 😋 😜 🤪 🤗 🤭 🤔 🤨 😐 🙄 😏 😴 🤤 😷 🥵 🥶 🥳 😎 🤓 😕 😮 😳 🥺 😢 😭 😱 😤 😡 🤬 💀 " +
    "👻 👽 🤖 💩 😺 😸 😻 🙈 🙉 🙊 👍 👎 👌 ✌️ 🤞 🤙 👋 👏 🙌 🙏 💪 🫶 ❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💔 💕 💖 ✨ ⭐ 🔥 💯 🎉 🎵 🎧 🌸 🌙 ☕ 🍜").split(" ")

private val builtIn = listOf("👋" to "Halo!", "😂" to "Wkwkwk", "🥰" to "Sayang", "😭" to "Huhu", "👍" to "Siap!", "😴" to "Ngantuk", "🔥" to "Gas!", "🙏" to "Makasih", "🎧" to "Dengerin ini", "🤔" to "Hmm", "😡" to "Kesel", "🌙" to "Met bobo")

// musik dijeda selama merekam / memutar voice note, lalu lanjut sendiri
private val focusListener = AudioManager.OnAudioFocusChangeListener { }

@Suppress("DEPRECATION")
private fun holdAudio(c: Context, hold: Boolean) {
    val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    if (hold) am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
    else am.abandonAudioFocus(focusListener)
}

private fun stickerDir(c: Context) = File(c.filesDir, "stickers").apply { mkdirs() }
private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
private fun Bitmap.bytes(format: Bitmap.CompressFormat, quality: Int) = ByteArrayOutputStream().also { compress(format, quality, it) }.toByteArray()

private fun decode(c: Context, uri: Uri, max: Int): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val k = minOf(1f, max.toFloat() / maxOf(info.size.width, info.size.height))
            d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
        }
    } else {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        val s = BitmapFactory.Options().apply { inSampleSize = (maxOf(o.outWidth, o.outHeight) / max).coerceAtLeast(1) }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, s) }
    }
}.getOrNull()

private fun outlined(canvas: Canvas, text: String, y: Float, size: Float) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = size; isFakeBoldText = true }
    val w = p.measureText(text)
    if (w > 360f) p.textSize = size * 360f / w
    p.style = Paint.Style.STROKE; p.strokeWidth = 12f; p.color = android.graphics.Color.WHITE
    canvas.drawText(text, 192f, y, p)
    p.style = Paint.Style.FILL; p.color = 0xFF1B1B26.toInt()
    canvas.drawText(text, 192f, y, p)
}

/** Stiker 384 px: foto (dipotong persegi, sudut bulat, garis putih) atau emoji besar, dengan tulisan. */
private fun makeSticker(photo: Bitmap?, emoji: String, label: String): Bitmap {
    val out = Bitmap.createBitmap(384, 384, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    if (photo != null) {
        val side = minOf(photo.width, photo.height)
        val square = Bitmap.createBitmap(photo, (photo.width - side) / 2, (photo.height - side) / 2, side, side)
        val box = RectF(10f, 10f, 374f, 374f)
        val path = Path().apply { addRoundRect(box, 70f, 70f, Path.Direction.CW) }
        c.save(); c.clipPath(path); c.drawBitmap(square, null, box, Paint(Paint.FILTER_BITMAP_FLAG)); c.restore()
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 14f; color = android.graphics.Color.WHITE })
    } else {
        c.drawText(emoji, 192f, 235f, Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 210f })
    }
    if (label.isNotBlank()) outlined(c, label, 355f, 54f)
    return out
}

private suspend fun sendMedia(c: Context, to: String, kind: String, mime: String, data: String, dur: Int): Boolean =
    VsApi.call(c, "chat/send") { put("to", to); put("kind", kind); put("mime", mime); put("data", data); put("dur", dur) }?.has("message") == true

private suspend fun mediaFile(c: Context, with: String, id: Long): File? {
    val f = File(c.cacheDir, "chat_media_$id")
    if (f.length() > 0) return f
    val data = VsApi.call(c, "chat/media") { put("with", with); put("id", id) }?.optString("data").orEmpty()
    if (data.isEmpty()) return null
    return withContext(Dispatchers.IO) { runCatching { f.apply { writeBytes(Base64.decode(data, Base64.DEFAULT)) } }.getOrNull() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VsChat(peer: VsUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val server = remember(peer.username) { mutableStateListOf<VsMessage>() }
    var receipts by remember { mutableStateOf<Map<Long, Pair<Boolean, Boolean>>>(emptyMap()) }
    var gone by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var hidden by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var status by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var panel by remember { mutableStateOf("") } // "", "emoji", "stiker"
    var menu by remember { mutableStateOf<VsMessage?>(null) }
    val outbox = remember(peer.username) { mutableStateListOf<VsMessage>() } // teks yang belum sampai
    var wallMenu by remember { mutableStateOf(false) }
    // salinan di HP supaya wallpaper langsung tampil, juga saat offline
    val wallPrefs = remember { context.getSharedPreferences("vs_chat_wall", Context.MODE_PRIVATE) }
    val wallFile = remember(peer.username) { File(context.filesDir, "chat_wall_${peer.username.lowercase()}.jpg") }
    var wallName by remember { mutableStateOf(wallPrefs.getString(peer.username, null) ?: "gelap") }
    var wallImage by remember { mutableStateOf(runCatching { wallFile.takeIf { it.exists() }?.readBytes() }.getOrNull()) }
    var wallTick by remember { mutableStateOf(0) }
    var newSticker by remember { mutableStateOf<Uri?>(null) }
    var stickerText by remember { mutableStateOf("") }
    var stickerTick by remember { mutableStateOf(0) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var seconds by remember { mutableStateOf(0) }
    val voiceFile = remember { File(context.cacheDir, "chat_rec.m4a") }
    val list = rememberLazyListState()

    DisposableEffect(Unit) {
        ChatChrome.open = true
        onDispose { ChatChrome.open = false; runCatching { recorder?.release() }; holdAudio(context, false) }
    }

    suspend fun refresh() {
        val t = VsApi.messages(context, peer.username, server.maxOfOrNull { it.id } ?: 0L, true)
        if (t == null) { status = "Kamu sedang offline"; return }
        if (status == "Kamu sedang offline") status = ""
        val have = server.map { it.id }.toSet()
        server.addAll(t.messages.filter { it.id !in have })
        receipts = receipts + t.receipts
        gone = gone + t.gone
        hidden = hidden + t.hidden
    }
    LaunchedEffect(peer.username) { while (true) { refresh(); delay(3_000) } }
    LaunchedEffect(peer.username, wallTick) {
        while (true) {
            VsApi.call(context, "chat/wall/get") { put("with", peer.username) }?.let { r ->
                wallName = r.optJSONObject("wall")?.optString("preset").orEmpty().ifEmpty { "gelap" }
                val d = r.optString("data")
                wallImage = if (d.isEmpty()) null else runCatching { Base64.decode(d, Base64.DEFAULT) }.getOrNull()
                wallPrefs.edit().putString(peer.username, wallName).apply()
                val img = wallImage
                withContext(Dispatchers.IO) { runCatching { if (img == null) wallFile.delete() else wallFile.writeBytes(img) } }
            }
            delay(60_000)
        }
    }

    fun media(kind: String, mime: String, make: () -> String?, dur: Int = 0) {
        status = "Mengirim…"
        scope.launch {
            val data = withContext(Dispatchers.IO) { runCatching(make).getOrNull() }
            status = if (data != null && sendMedia(context, peer.username, kind, mime, data, dur)) "" else "Gagal mengirim, coba lagi"
            refresh()
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) media("image", "image/jpeg", { decode(context, uri, 1280)?.bytes(Bitmap.CompressFormat.JPEG, 72)?.let(::b64) })
    }
    val pickSticker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) { newSticker = uri; stickerText = "" } }
    val pickWall = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            status = "Memasang wallpaper…"
            val data = withContext(Dispatchers.IO) { decode(context, uri, 1280)?.bytes(Bitmap.CompressFormat.JPEG, 65)?.let(::b64) }
            val ok = data != null && VsApi.call(context, "chat/wall/set") { put("with", peer.username); put("data", data) } != null
            status = if (ok) "" else "Wallpaper gagal dipasang"
            wallTick++
        }
    }

    fun sendText(m: VsMessage) {
        scope.launch {
            val sent = VsApi.send(context, peer.username, m.text)
            val i = outbox.indexOfFirst { it.localId == m.localId }
            if (sent != null) {
                if (i >= 0) outbox.removeAt(i)
                if (server.none { it.id == sent.id }) server.add(sent)
            } else if (i >= 0) outbox[i] = m.copy(pending = false, failed = true)
        }
    }

    fun startRecording() {
        holdAudio(context, true)
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        val ok = runCatching {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(24_000)
            r.setAudioSamplingRate(22_050)
            r.setOutputFile(voiceFile.absolutePath)
            r.prepare(); r.start()
        }.isSuccess
        if (ok) { seconds = 0; recorder = r } else { r.release(); holdAudio(context, false); status = "Mikrofon tidak bisa dipakai" }
    }
    fun stopRecording(send: Boolean) {
        val r = recorder ?: return
        recorder = null
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        holdAudio(context, false)
        val dur = seconds.coerceAtLeast(1)
        if (send && ok) media("voice", "audio/mp4", { b64(voiceFile.readBytes()) }, dur)
    }
    LaunchedEffect(recorder) { while (recorder != null) { delay(1_000); seconds++; if (seconds >= 175) stopRecording(true) } }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) startRecording() }

    val shown = server.filter { it.id !in hidden }.sortedBy { it.id } + outbox
    BackHandler(enabled = panel.isNotEmpty() || recorder != null) { if (recorder != null) stopRecording(false) else panel = "" }
    LaunchedEffect(shown.size) { if (shown.isNotEmpty()) list.scrollToItem(shown.size - 1) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(status, color = Soft, fontSize = 12.sp)
            Text("🖼 Wallpaper", color = Green, fontSize = 13.sp, modifier = Modifier.clickable { wallMenu = true }.padding(6.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(Brush.verticalGradient(walls.firstOrNull { it.first == wallName }?.second ?: walls[0].second))) {
            wallImage?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) }
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(shown, key = { if (it.id > 0) it.id else -it.localId }) { m ->
                    val deleted = m.deleted || m.id in gone
                    val day = SimpleDateFormat("d MMMM yyyy", Locale("id")).format(Date(m.ts))
                    val before = shown.getOrNull(shown.indexOf(m) - 1)
                    if (before == null || SimpleDateFormat("d MMMM yyyy", Locale("id")).format(Date(before.ts)) != day) {
                        Box(Modifier.fillMaxWidth().padding(6.dp), contentAlignment = Alignment.Center) {
                            Text(day, color = Soft, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Bar).padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                    val sticker = m.kind == "sticker" && !deleted
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (m.mine) Alignment.CenterEnd else Alignment.CenterStart) {
                        Column(
                            Modifier.widthIn(max = 280.dp)
                                .clip(RoundedCornerShape(topStart = if (m.mine) 14.dp else 2.dp, topEnd = if (m.mine) 2.dp else 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                                .background(if (sticker) Color.Transparent else if (m.mine) Mine else Theirs)
                                .combinedClickable(onClick = { if (m.failed) { val i = outbox.indexOfFirst { it.localId == m.localId }; if (i >= 0) { outbox[i] = m.copy(pending = true, failed = false); sendText(outbox[i]) } } }, onLongClick = { if (!deleted && m.id > 0) menu = m })
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            when {
                                deleted -> Text("🚫 Pesan ini dihapus", color = Soft, fontSize = 14.sp)
                                m.kind == "image" || m.kind == "sticker" -> {
                                    ChatPicture(peer.username, m.media, sticker) { menu = m }
                                    if (m.text.isNotBlank()) Text(m.text, color = Ink, fontSize = 15.sp)
                                }
                                m.kind == "voice" -> VoiceBubble(peer.username, m.media, m.dur) { status = it }
                                else -> Text(m.text, color = Ink, fontSize = 15.sp)
                            }
                            val read = receipts[m.id]?.second == true || m.read
                            val delivered = receipts[m.id]?.first == true || m.delivered
                            Row(Modifier.align(Alignment.End)) {
                                Text(clock(m.ts), color = Soft, fontSize = 11.sp)
                                if (m.mine) Text(if (m.pending) " ⏱" else if (m.failed) " ! ketuk untuk kirim ulang" else if (read || delivered) " ✓✓" else " ✓", color = if (read) Color(0xFF53BDEB) else Soft, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.Bottom) {
            if (recorder != null) {
                RoundButton("✕", Bar) { stopRecording(false) }
                Text("🔴 Merekam %d:%02d".format(seconds / 60, seconds % 60), color = Ink, modifier = Modifier.weight(1f).padding(14.dp))
            } else {
                Row(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(Bar).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("😊", fontSize = 22.sp, modifier = Modifier.clickable { focus.clearFocus(); panel = if (panel == "emoji") "" else "emoji" }.padding(8.dp))
                    BasicTextField(
                        value = text, onValueChange = { text = it.take(1000) }, maxLines = 5,
                        textStyle = TextStyle(color = Ink, fontSize = 16.sp), cursorBrush = SolidColor(Green),
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                        decorationBox = { inner -> Box { if (text.isEmpty()) Text("Ketik pesan", color = Soft, fontSize = 16.sp); inner() } },
                    )
                    Text("🩷", fontSize = 20.sp, modifier = Modifier.clickable { focus.clearFocus(); panel = if (panel == "stiker") "" else "stiker" }.padding(8.dp))
                    Text("📷", fontSize = 20.sp, modifier = Modifier.clickable { pickPhoto.launch("image/*") }.padding(8.dp))
                }
            }
            Spacer(Modifier.width(6.dp))
            val typing = text.isNotBlank() && recorder == null
            RoundButton(if (typing || recorder != null) "➤" else "🎤", Green) {
                when {
                    recorder != null -> stopRecording(true)
                    typing -> {
                        val m = VsMessage(0L, true, text.trim(), System.currentTimeMillis(), localId = System.nanoTime(), pending = true)
                        text = ""
                        outbox.add(m)
                        sendText(m)
                    }
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> startRecording()
                    else -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }

        if (panel == "emoji") {
            LazyVerticalGrid(GridCells.Adaptive(44.dp), Modifier.fillMaxWidth().height(240.dp).background(Bar)) {
                items(emojis) { e -> Text(e, fontSize = 26.sp, modifier = Modifier.clickable { text = (text + e).take(1000) }.padding(8.dp)) }
            }
        }
        if (panel == "stiker") {
            val own = remember(stickerTick) { stickerDir(context).listFiles()?.sortedByDescending { it.lastModified() }.orEmpty() }
            Column(Modifier.fillMaxWidth().height(240.dp).background(Bar).padding(8.dp)) {
                Text("＋ Buat stiker dari foto", color = Green, modifier = Modifier.clickable { pickSticker.launch("image/*") }.padding(8.dp))
                if (own.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(own) { f ->
                        AsyncImage(f, null, modifier = Modifier.size(72.dp).clickable { media("sticker", "image/webp", { b64(f.readBytes()) }) })
                    }
                }
                LazyVerticalGrid(GridCells.Adaptive(80.dp), Modifier.fillMaxSize()) {
                    items(builtIn) { (emoji, label) ->
                        Column(
                            Modifier.clickable { media("sticker", "image/png", { b64(makeSticker(null, emoji, label).bytes(Bitmap.CompressFormat.PNG, 100)) }) }.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(emoji, fontSize = 34.sp)
                            Text(label, color = Ink, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    newSticker?.let { uri ->
        Dialog(onDismissRequest = { newSticker = null }) {
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Bar).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AsyncImage(uri, null, contentScale = ContentScale.Crop, modifier = Modifier.size(200.dp).clip(RoundedCornerShape(36.dp)))
                BasicTextField(
                    value = stickerText, onValueChange = { stickerText = it.take(20) }, singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = 16.sp), cursorBrush = SolidColor(Green), modifier = Modifier.padding(16.dp),
                    decorationBox = { inner -> Box { if (stickerText.isEmpty()) Text("Tulisan stiker (opsional)", color = Soft); inner() } },
                )
                Text("Simpan stiker", color = Green, modifier = Modifier.clickable {
                    val label = stickerText.trim()
                    newSticker = null
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val photo = decode(context, uri, 1024) ?: return@runCatching
                                @Suppress("DEPRECATION")
                                File(stickerDir(context), "${System.currentTimeMillis()}.webp").writeBytes(makeSticker(photo, "", label).bytes(Bitmap.CompressFormat.WEBP, 85))
                            }
                        }
                        stickerTick++
                    }
                }.padding(10.dp))
            }
        }
    }

    if (wallMenu) Dialog(onDismissRequest = { wallMenu = false }) {
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Bar).padding(vertical = 8.dp)) {
            MenuItem("Pilih dari galeri") { wallMenu = false; pickWall.launch("image/*") }
            walls.forEach { (name, _) ->
                MenuItem(name.replaceFirstChar { it.uppercase() }) {
                    wallMenu = false
                    scope.launch { VsApi.call(context, "chat/wall/set") { put("with", peer.username); put("preset", name) }; wallTick++ }
                }
            }
        }
    }

    menu?.let { target ->
        Dialog(onDismissRequest = { menu = null }) {
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Bar).padding(vertical = 8.dp)) {
                MenuItem("Hapus untuk saya") {
                    menu = null
                    scope.launch { if (VsApi.delete(context, peer.username, target.id, false)) hidden = hidden + target.id }
                }
                if (target.mine) MenuItem("Hapus untuk semua") {
                    menu = null
                    scope.launch { if (VsApi.delete(context, peer.username, target.id, true)) gone = gone + target.id }
                }
            }
        }
    }
}

@Composable
private fun RoundButton(label: String, color: Color, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(color).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontSize = 20.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatPicture(with: String, id: Long, sticker: Boolean, onLongClick: () -> Unit) {
    val context = LocalContext.current
    var file by remember(id) { mutableStateOf<File?>(null) }
    var full by remember { mutableStateOf(false) }
    LaunchedEffect(id) { file = mediaFile(context, with, id) }
    val f = file
    if (f == null) {
        Text("Memuat…", color = Soft, fontSize = 13.sp, modifier = Modifier.padding(24.dp))
    } else {
        AsyncImage(
            f, null, contentScale = if (sticker) ContentScale.Fit else ContentScale.Crop,
            modifier = Modifier.size(if (sticker) 140.dp else 240.dp).clip(RoundedCornerShape(10.dp))
                .combinedClickable(onClick = { if (!sticker) full = true }, onLongClick = onLongClick),
        )
        if (full) Dialog(onDismissRequest = { full = false }) { AsyncImage(f, null, modifier = Modifier.fillMaxWidth().clickable { full = false }) }
    }
}

@Composable
private fun VoiceBubble(with: String, id: Long, dur: Int, onError: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember(id) { mutableStateOf<MediaPlayer?>(null) }
    var progress by remember(id) { mutableStateOf(0f) }
    DisposableEffect(id) { onDispose { if (player != null) holdAudio(context, false); player?.release(); player = null } }
    LaunchedEffect(player) {
        while (true) {
            val p = player ?: break
            progress = runCatching { p.currentPosition.toFloat() / p.duration.coerceAtLeast(1) }.getOrDefault(0f)
            delay(150)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (player == null) "▶" else "⏸", color = Ink, fontSize = 22.sp, modifier = Modifier.clickable {
            val now = player
            if (now != null) { now.release(); player = null; progress = 0f; holdAudio(context, false) }
            else scope.launch {
                val f = mediaFile(context, with, id) ?: return@launch onError("Pesan suara gagal dimuat")
                runCatching {
                    MediaPlayer().apply {
                        setDataSource(f.absolutePath)
                        setOnCompletionListener { it.release(); player = null; progress = 0f; holdAudio(context, false) }
                        prepare(); holdAudio(context, true); start()
                    }
                }.onSuccess { player = it }.onFailure { onError("Pesan suara gagal diputar") }
            }
        }.padding(8.dp))
        Box(Modifier.width(150.dp).height(4.dp).clip(CircleShape).background(Soft.copy(alpha = 0.4f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(Green))
        }
        Text(" %d:%02d".format(dur / 60, dur % 60), color = Soft, fontSize = 12.sp)
    }
}
