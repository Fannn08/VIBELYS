package com.zann.music.data.room

/** Public = tanpa password, siapa saja bisa masuk. Private = wajib password. */
enum class RoomVisibility { PUBLIC, PRIVATE }

enum class RoomRole { HOST, PARTICIPANT }

data class RoomMember(
    val username: String,
    val role: RoomRole,
    /** Mic sedang mati (oleh peserta sendiri atau oleh Host). */
    val micMuted: Boolean = false,
    /** true = dibisukan paksa oleh Host: peserta tidak boleh membuka mic sendiri sampai Host mengizinkan lagi. */
    val mutedByHost: Boolean = false,
    /** Versi foto profil di server (0 = belum punya foto), dipakai UserAvatar. */
    val av: Long = 0L,
) {
    val isHost: Boolean get() = role == RoomRole.HOST
}

data class LiveRoom(
    val id: String,
    val name: String,
    val visibility: RoomVisibility,
    val host: String,
    val members: List<RoomMember>,
    /** Naik 1 tiap ada perubahan di server; dipakai polling supaya server bisa menjawab "tidak ada perubahan". */
    val rev: Long,
) {
    val isPrivate: Boolean get() = visibility == RoomVisibility.PRIVATE

    /** Username di VIBELYS tidak peka huruf besar/kecil. */
    fun member(username: String?): RoomMember? =
        username?.let { u -> members.firstOrNull { it.username.equals(u, ignoreCase = true) } }
}

/** Satu baris di daftar "Gabung Room". Tidak membawa daftar peserta; itu baru didapat setelah join. */
data class RoomSummary(
    val id: String,
    val name: String,
    val visibility: RoomVisibility,
    val host: String,
    val count: Int,
    val max: Int,
    /** Pengguna ini sudah menjadi anggota room tersebut (mis. app tertutup sebentar): boleh masuk lagi tanpa password. */
    val joined: Boolean = false,
) {
    val isPrivate: Boolean get() = visibility == RoomVisibility.PRIVATE
    val isFull: Boolean get() = count >= max
}

/** Tiket masuk server suara: URL LiveKit dan token berumur pendek dari server VIBELYS. */
data class VoiceTicket(val url: String, val token: String)

enum class RoomError {
    NETWORK, INVALID_NAME, INVALID_PASSWORD, WRONG_PASSWORD,
    FORBIDDEN, NOT_FOUND, KICKED, RATE_LIMITED, ROOM_LIMIT, VOICE_UNAVAILABLE,
    /** Tautan nobar ditolak server (bukan YouTube / tautan langsung yang diizinkan). */
    INVALID_SOURCE,
    /** Perintah nobar tanpa sumber yang sedang dimuat. */
    NO_SOURCE,
    /** Pesan chat ditolak server (kosong / karakter tidak sah). */
    INVALID_MESSAGE,
    /** Foto chat ditolak server (format / ukuran tidak sah). */
    INVALID_IMAGE,
    UNKNOWN,
}

sealed interface RoomResult<out T> {
    data class Ok<out T>(val value: T) : RoomResult<T>
    data class Fail(val error: RoomError) : RoomResult<Nothing>
}

/** Status satu pesan chat di HP ini. Pesan dari server selalu [SENT]; [SENDING] dan [FAILED] hanya untuk pesan milik sendiri. */
enum class ChatStatus { SENT, SENDING, FAILED }

/**
 * Satu pesan chat Live Room.
 * [id] = id dari server (naik terus per room); 0 untuk pesan lokal yang belum dikonfirmasi.
 * [ts] = waktu server dalam milidetik epoch (untuk pesan lokal: jam HP).
 * [cid] = id kiriman dari klien. Dipertahankan setelah terkonfirmasi supaya kunci baris di daftar tidak berubah.
 */
data class ChatMessage(
    val id: Long,
    val user: String,
    val text: String,
    val ts: Long,
    val cid: String? = null,
    val status: ChatStatus = ChatStatus.SENT,
    /** [ChatLog.KIND_TEXT] atau [ChatLog.KIND_IMAGE]. Untuk foto, [text] adalah keterangan (boleh kosong). */
    val kind: String = ChatLog.KIND_TEXT,
    /** Id foto di server (0 = pesan teks, atau foto yang masih dikirim). */
    val mediaId: Long = 0L,
    /** Berkas foto di HP ini untuk foto yang KITA kirim, supaya langsung tampil tanpa diunduh lagi. */
    val localPath: String? = null,
) {
    val isImage: Boolean get() = kind == ChatLog.KIND_IMAGE

    /** Kunci unik & stabil untuk LazyColumn. */
    val key: String get() = cid ?: "s$id"
}

/** Balasan `chat/list`: [last] = nilai `after` berikutnya (jangan dihitung sendiri dari pesan terakhir). */
data class ChatPage(val messages: List<ChatMessage>, val last: Long)
