package com.zann.music.ui.screens.room

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zann.music.data.room.ChatMessage
import com.zann.music.data.room.RoomError
import com.zann.music.data.room.RoomResult
import com.zann.music.ui.screens.chat.ChatFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Hasil memuat foto chat Live Room. */
sealed interface RoomImageLoad {
    /** Foto siap ditampilkan dari [file] (berkas lokal kiriman sendiri, cache, atau hasil unduhan). */
    data class Ready(val file: File, val aspect: Float) : RoomImageLoad

    /** Server sudah menghapus foto ini (room hanya menyimpan foto terbaru). Tidak perlu dicoba lagi. */
    data object Gone : RoomImageLoad

    /** Gagal sementara (jaringan / berkas rusak): boleh dicoba lagi dengan mengetuk. */
    data object Failed : RoomImageLoad
}

/**
 * Berkas foto chat Live Room. Foto yang KITA kirim langsung dipakai dari berkas lokalnya; foto orang lain diunduh sekali
 * lalu disimpan di cacheDir/chat_media (dibersihkan otomatis oleh [ChatFiles.trim] setelah 14 hari, sama seperti chat teman).
 */
object RoomChatFiles {
    /** Berkas JPEG baru untuk foto yang akan dikirim. */
    internal fun newOutgoing(ctx: Context): File = ChatFiles.tempFile(ctx, "rl_${System.nanoTime()}.jpg")

    /** Rasio lebar/tinggi dibatasi supaya foto sangat lebar / sangat tinggi tidak merusak daftar chat. */
    private fun ratioOf(file: File): Float = ChatFiles.aspect(file).coerceIn(0.6f, 1.6f)

    private fun usable(file: File): Boolean = file.exists() && file.length() > 0L

    /** [fetch] mengunduh isi foto dari server (lihat [LiveRoomViewModel.chatImageBytes]). */
    suspend fun load(
        ctx: Context,
        m: ChatMessage,
        fetch: suspend (mediaId: Long) -> RoomResult<ByteArray>?,
    ): RoomImageLoad = withContext(Dispatchers.IO) {
        val local = m.localPath?.let { File(it) }
        if (local != null && usable(local)) return@withContext RoomImageLoad.Ready(local, ratioOf(local))
        if (m.mediaId <= 0L) return@withContext RoomImageLoad.Failed
        val cached = ChatFiles.tempFile(ctx, "rm_${m.mediaId}.jpg")
        if (usable(cached)) return@withContext RoomImageLoad.Ready(cached, ratioOf(cached))
        when (val r = fetch(m.mediaId)) {
            is RoomResult.Ok -> try {
                // Tulis ke berkas sementara lalu ganti nama: berkas cache tidak pernah setengah jadi.
                val part = File(cached.path + ".part")
                part.writeBytes(r.value)
                if (!part.renameTo(cached)) { part.delete(); throw IOException("rename gagal") }
                RoomImageLoad.Ready(cached, ratioOf(cached))
            } catch (e: IOException) {
                RoomImageLoad.Failed
            }
            is RoomResult.Fail -> if (r.error == RoomError.NOT_FOUND) RoomImageLoad.Gone else RoomImageLoad.Failed
            null -> RoomImageLoad.Failed
        }
    }
}

/**
 * Isi gelembung untuk pesan foto: gambar (ketuk untuk membuka layar penuh yang bisa di-zoom, lihat [onOpen]) dan keterangan
 * di bawahnya kalau ada. Selagi memuat tampil kotak kosong berukuran tetap supaya daftar tidak melompat; kalau gagal,
 * ketuk untuk mencoba lagi.
 */
@Composable
fun RoomImageBody(
    m: ChatMessage,
    textColor: Color,
    load: suspend (ChatMessage) -> RoomImageLoad,
    onOpen: (File) -> Unit,
) {
    var result by remember(m.key) { mutableStateOf<RoomImageLoad?>(null) }
    var attempt by remember(m.key) { mutableIntStateOf(0) }
    // Dimuat ulang saat id media / berkas lokal berubah (foto kiriman sendiri baru dikonfirmasi) atau pengguna mengetuk "coba lagi".
    LaunchedEffect(m.key, m.mediaId, m.localPath, attempt) {
        if (result !is RoomImageLoad.Ready) result = load(m)
    }
    val ready = result as? RoomImageLoad.Ready
    Column {
        Box(
            Modifier
                .width(IMAGE_WIDTH)
                .aspectRatio(ready?.aspect ?: 1f)
                .clip(RoundedCornerShape(12.dp))
                .background(textColor.copy(alpha = 0.08f))
                .clickable(enabled = result != null) {
                    when (val r = result) {
                        is RoomImageLoad.Ready -> onOpen(r.file)
                        RoomImageLoad.Failed -> { result = null; attempt++ }
                        else -> Unit
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (ready != null) {
                AsyncImage(
                    model = ready.file, contentDescription = "Foto dari ${m.user}",
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    when (result) {
                        RoomImageLoad.Gone -> "Foto sudah tidak tersedia"
                        RoomImageLoad.Failed -> "Foto tidak bisa dimuat.\nKetuk untuk coba lagi"
                        else -> "Memuat foto…"
                    },
                    color = textColor.copy(alpha = 0.7f), fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        if (m.text.isNotBlank()) {
            Text(m.text, color = textColor, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 4.dp))
        }
    }
}

/** Lebar foto di gelembung. Gelembung lebar maksimum 250 dp dengan padding 4 dp di tiap sisi. */
private val IMAGE_WIDTH = 240.dp
