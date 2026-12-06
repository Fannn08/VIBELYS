package com.zann.music.data.room

enum class NameError { EMPTY }

enum class PasswordError { TOO_SHORT }

/**
 * Aturan Live Room yang murni (tanpa Android) supaya mudah dites.
 *
 * PENTING: pengecekan izin di sini hanya untuk UX (menyembunyikan tombol, menolak lebih awal).
 * Penegakan sebenarnya HARUS di server: tiap endpoint kick / mute / transfer memeriksa bahwa pemanggil adalah Host.
 */
object RoomRules {
    const val NAME_MAX = 40
    const val PASSWORD_MIN = 4
    const val PASSWORD_MAX = 32

    /** Nama bebas (emoji, spasi, huruf apa saja), tetapi dirapikan: spasi ganda jadi satu, karakter kontrol dibuang. */
    fun cleanName(raw: String): String =
        raw.replace(Regex("\\s+"), " ")
            .filterNot { it.isISOControl() }
            .trim()
            .take(NAME_MAX)
            .trim()

    fun nameError(raw: String): NameError? = if (cleanName(raw).isEmpty()) NameError.EMPTY else null

    fun passwordError(raw: String): PasswordError? = if (raw.length < PASSWORD_MIN) PasswordError.TOO_SHORT else null

    /** Pencarian di daftar Gabung Room: cocok ke nama room atau username Host, tidak peka huruf besar/kecil. "@dimas" juga boleh. */
    fun filterRooms(rooms: List<RoomSummary>, query: String): List<RoomSummary> {
        val q = query.trim()
        if (q.isEmpty()) return rooms
        val h = q.removePrefix("@")
        return rooms.filter { it.name.contains(q, ignoreCase = true) || (h.isNotEmpty() && it.host.contains(h, ignoreCase = true)) }
    }

    // ---- Hak akses Host ----

    private fun isSame(a: RoomMember, b: RoomMember) = a.username.equals(b.username, ignoreCase = true)

    private fun hostOver(actor: RoomMember?, target: RoomMember) = actor != null && actor.isHost && !isSame(actor, target)

    /** Host boleh mengeluarkan siapa pun selain dirinya sendiri. */
    fun canKick(actor: RoomMember?, target: RoomMember): Boolean = hostOver(actor, target)

    /** Host boleh membisukan / mengizinkan mic peserta lain secara paksa. */
    fun canHostMute(actor: RoomMember?, target: RoomMember): Boolean = hostOver(actor, target)

    /** Host boleh menyerahkan kontrol (peran Host) ke peserta lain. */
    fun canTransferControl(actor: RoomMember?, target: RoomMember): Boolean = hostOver(actor, target)
}
