package com.zann.music.feature.vsocial

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun jpeg(context: Context, uri: Uri): ByteArray? = runCatching {
    // ImageDecoder (rotasi EXIF otomatis) baru ada di Android 9; Android 8 memakai BitmapFactory
    val bitmap = if (android.os.Build.VERSION.SDK_INT < 28) {
        context.contentResolver.openInputStream(uri)!!.use {
            android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 })!!
        }
    } else ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = minOf(1f, 1280f / maxOf(info.size.width, info.size.height))
        d.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
    }
    listOf(75, 60, 45, 30).firstNotNullOfOrNull { q ->
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray().takeIf { it.size <= 150_000 }
    }
}.getOrNull()

/** Tombol kirim foto dari galeri; teks di kolom ketik ikut sebagai keterangan. */
@Composable
internal fun VsRoomPhotoButton(room: String, caption: String, onSent: (VsRoomMsg) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val tasks = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val note by rememberUpdatedState(caption)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) tasks.launch {
            busy = true
            val bytes = withContext(Dispatchers.IO) { jpeg(context, uri) }
            val r = bytes?.let {
                VsRoomApi.call(context, "chat/image") {
                    put("room", room); put("data", Base64.encodeToString(it, Base64.NO_WRAP)); put("mime", "image/jpeg")
                    put("text", note.trim()); put("cid", UUID.randomUUID().toString())
                }
            }
            val msg = r?.value?.optJSONObject("msg")?.let(VsRoomApi::parseChat)
            if (msg != null) onSent(msg) else onError(r?.error ?: "unknown")
            busy = false
        }
    }
    Text(if (busy) "\u23F3" else "\uD83D\uDDBC", fontSize = 22.sp, modifier = Modifier.clickable(enabled = !busy) { pick.launch("image/*") }.padding(8.dp))
}

/** Foto di gelembung chat; ketuk untuk melihat penuh. */
@Composable
internal fun VsRoomPhoto(room: String, media: Long) {
    val context = LocalContext.current
    var bytes by remember(room, media) { mutableStateOf<ByteArray?>(null) }
    var failed by remember(room, media) { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    LaunchedEffect(room, media) {
        val data = VsRoomApi.call(context, "chat/media") { put("room", room); put("id", media) }.value?.optString("data")
        bytes = data?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
        failed = bytes == null
    }
    val image = bytes
    if (image == null) Box(Modifier.size(200.dp, 120.dp)) { Text(if (failed) "\uD83D\uDDBC \u2715" else "\u2026") }
    else AsyncImage(image, null, contentScale = ContentScale.Crop, modifier = Modifier.size(220.dp).clip(RoundedCornerShape(12.dp)).clickable { full = true })
    if (full && image != null) Dialog(onDismissRequest = { full = false }) {
        AsyncImage(image, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().clickable { full = false })
    }
}
