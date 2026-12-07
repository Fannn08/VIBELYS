package com.zann.music.data.room.watch

import android.os.SystemClock
import com.zann.music.data.room.LiveRoom
import java.net.URI
import kotlin.math.max

/** Jam monoton yang dipakai untuk semua hitungan posisi nobar. Bisa diganti di tes. */
object WatchClock {
    @Volatile
    var source: () -> Long = { SystemClock.elapsedRealtime() }
    fun now(): Long = source()
}

enum class WatchKind(val wire: String) {
    YOUTUBE("youtube"),
    DIRECT("direct");

    companion object {
        fun of(wire: String?): WatchKind? = values().firstOrNull { it.wire == wire }
    }
}

/**
 * Status nobar dari server. `pos_ms` dari server sudah dimajukan sampai saat respons dibuat, jadi
 * posisi sekarang = [posMs] + waktu sejak respons diterima ([receivedAt]) selama [playing].
 */
data class WatchState(
    /** Naik tiap perintah Host (load/play/pause/seek/clear). `sync` tidak menaikkannya. */
    val seq: Long,
    val kind: WatchKind,
    val url: String,
    val title: String,
    val playing: Boolean,
    val posMs: Long,
    /** [WatchClock.now] saat respons diterima. */
    val receivedAt: Long,
    /** Nama channel / pemilik video (Detail Nonton). Kosong untuk tautan langsung atau server lama. */
    val channel: String = "",
    /** Alamat foto profil channel (Detail Nonton). Kosong untuk tautan langsung, server lama, atau alamat tidak tepercaya. */
    val channelAvatar: String = "",
) {
    /** Identitas sumber. Perintah Host pada sumber yang sama tidak mengubahnya. */
    val sourceKey: String get() = kind.wire + "|" + url

    fun expectedPosMs(now: Long): Long = if (playing) posMs + max(0L, now - receivedAt) else posMs
}

/** Perintah Host ke `POST /v1/room/watch`. */
sealed interface WatchCommand {
    data class Load(
        val kind: WatchKind,
        val url: String,
        val title: String = "",
        val posMs: Long = 0L,
        val playing: Boolean = true,
        val channel: String = "",
        val channelAvatar: String = "",
    ) : WatchCommand

    data class Play(val posMs: Long) : WatchCommand
    data class Pause(val posMs: Long) : WatchCommand
    data class Seek(val posMs: Long) : WatchCommand

    /** Detak Host: posisi sebenarnya. Tidak menaikkan `seq`. */
    data class Sync(val posMs: Long) : WatchCommand
    object Clear : WatchCommand
}

/**
 * Hasil satu polling `state`.
 * [room] null = tidak ada perubahan room. [hasWatch] false = server tidak mengirim info nobar sama sekali
 * (server lama / tiruan tes); true dengan [watch] null = tidak ada nobar yang aktif.
 * [chat] = id pesan chat terbaru di room (0 = kosong); null = server lama tanpa chat.
 */
data class RoomPoll(
    val room: LiveRoom?,
    val hasWatch: Boolean = false,
    val watch: WatchState? = null,
    val chat: Long? = null,
)

/**
 * Pembaca tautan di sisi klien. Server tetap penentu akhir (`invalid_source`) dan memakai aturan yang SAMA
 * (lihat `parseSource` di admin-server/src/room.js).
 *
 * Tautan langsung: https publik, tanpa user:password, port 443 saja, host bukan YouTube. Ekstensi apa pun
 * diterima (.mp4 .mov .webm .mkv .m3u8 .ts ...) dan tautan tanpa ekstensi juga (stream), kecuali ekstensi yang
 * jelas bukan video ([BLOCKED_EXT]: skrip, gambar, arsip, program, dokumen). Halaman web (.html, .htm, atau
 * tanpa ekstensi) DITERIMA: saat diputar, [DirectStreamProbe] mengenalinya sebagai halaman lalu
 * [WebStreamSniffer] mencari alamat video aslinya.
 */
object WatchSources {
    data class Parsed(val kind: WatchKind, val url: String, val suggestedTitle: String, val suggestedChannel: String = "", val suggestedChannelAvatar: String = "")

    private val YT_ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val YT_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be")
    private val BLOCKED_EXT = setOf(
        "js", "mjs", "css", "json", "xml", "txt",
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "zip", "rar", "7z", "tar", "gz", "exe", "msi", "apk", "dmg", "iso", "bat", "sh",
        "jpg", "jpeg", "png", "gif", "webp", "svg", "bmp", "ico",
    )
    private const val MAX_URL = 2000

    fun parse(raw: String): Parsed? {
        val text = raw.trim()
        if (text.isEmpty() || text.length > MAX_URL) return null
        youtubeId(text)?.let { return Parsed(WatchKind.YOUTUBE, "https://www.youtube.com/watch?v=$it", "YouTube") }
        val u = uri(text) ?: return null
        val host = u.host?.lowercase() ?: return null
        if (u.scheme?.lowercase() != "https" || u.userInfo != null) return null
        if (u.port != -1 && u.port != 443) return null
        if (!host.contains('.') || host in YT_HOSTS) return null
        val path = u.path.orEmpty()
        val last = path.substringAfterLast('/')
        val ext = if ('.' in last) last.substringAfterLast('.').lowercase() else ""
        if (ext in BLOCKED_EXT) return null
        val title = last.takeIf { it.isNotBlank() }?.take(80) ?: host
        return Parsed(WatchKind.DIRECT, u.toString(), title)
    }

    /** ID video dari ID polos atau tautan YouTube (watch, youtu.be, shorts, embed, live). */
    fun youtubeId(raw: String): String? {
        val text = raw.trim()
        if (YT_ID.matches(text)) return text
        val u = uri(text) ?: return null
        val host = u.host?.lowercase() ?: return null
        if (u.scheme?.lowercase() != "https" || host !in YT_HOSTS || u.userInfo != null) return null
        val path = u.path.orEmpty()
        val id = when {
            host == "youtu.be" -> path.removePrefix("/").substringBefore('/')
            path == "/watch" -> queryParam(u.rawQuery, "v").orEmpty()
            else -> Regex("^/(?:shorts|embed|live)/([^/?#]+)").find(path)?.groupValues?.get(1).orEmpty()
        }
        return id.takeIf { YT_ID.matches(it) }
    }

    private fun uri(text: String): URI? = try { URI(text) } catch (_: Exception) { null }

    private fun queryParam(rawQuery: String?, key: String): String? =
        rawQuery?.split('&')?.firstNotNullOfOrNull { part ->
            val i = part.indexOf('=')
            if (i > 0 && part.substring(0, i) == key) part.substring(i + 1) else null
        }
}
