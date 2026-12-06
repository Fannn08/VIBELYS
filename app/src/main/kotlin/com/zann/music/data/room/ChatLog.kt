package com.zann.music.data.room

/**
 * Logika murni daftar pesan chat di HP ini (tanpa Android), supaya mudah dites.
 * Aturan daftar: pesan terkonfirmasi ([ChatStatus.SENT]) urut menurut id server, lalu pesan lokal yang
 * belum terkonfirmasi ([ChatStatus.SENDING] / [ChatStatus.FAILED]) menyusul di paling bawah sesuai urutan kirim.
 */
object ChatLog {
    /** Sama dengan riwayat yang disimpan server per room. */
    const val MAX_LOCAL = 200

    /** Batas panjang pesan (karakter) di server. */
    const val MAX_LENGTH = 400

    /** Jumlah pesan per halaman `chat/list` di server. Halaman penuh berarti mungkin masih ada lanjutannya. */
    const val PAGE_SIZE = 50

    fun pending(me: String, text: String, cid: String, now: Long) =
        ChatMessage(id = 0L, user = me, text = text, ts = now, cid = cid, status = ChatStatus.SENDING)

    private fun isLocal(m: ChatMessage) = m.status != ChatStatus.SENT

    /** Tambah pesan lokal baru di paling bawah. */
    fun append(current: List<ChatMessage>, pending: ChatMessage): List<ChatMessage> = current + pending

    /**
     * Gabungkan pesan dari `chat/list`. Pesan yang id-nya sudah ada dibuang (aman dipanggil berulang / tumpang tindih).
     * Kalau pesan milik [me] ikut datang lewat polling sebelum balasan `chat/send` tiba, pesan lokal yang cocok
     * (teks sama, masih [ChatStatus.SENDING]) diambil alih: baris tidak ganda dan kuncinya tidak berubah.
     */
    fun mergeServer(current: List<ChatMessage>, incoming: List<ChatMessage>, me: String?): List<ChatMessage> {
        if (incoming.isEmpty()) return current
        val confirmed = current.filterNot(::isLocal)
        val known = confirmed.mapTo(HashSet()) { it.id }
        val fresh = incoming.filter { known.add(it.id) }
        if (fresh.isEmpty()) return current
        var local = current.filter(::isLocal)
        val adopted = fresh.map { f ->
            if (me == null || !f.user.equals(me, ignoreCase = true)) return@map f
            val i = local.indexOfFirst { it.status == ChatStatus.SENDING && it.text.trim() == f.text.trim() }
            if (i < 0) {
                f
            } else {
                val p = local[i]
                local = local.filterIndexed { idx, _ -> idx != i }
                f.copy(cid = p.cid)
            }
        }
        return (confirmed + adopted).sortedBy { it.id }.takeLast(MAX_LOCAL) + local
    }

    /** Balasan `chat/send` tiba: ganti pesan lokal [cid] dengan versi server (kalau belum ada lewat polling). */
    fun confirm(current: List<ChatMessage>, cid: String, msg: ChatMessage): List<ChatMessage> {
        val rest = current.filterNot { it.cid == cid && isLocal(it) }
        val confirmed = rest.filterNot(::isLocal)
        val local = rest.filter(::isLocal)
        val list = if (confirmed.any { it.id == msg.id }) {
            confirmed
        } else {
            (confirmed + msg.copy(cid = cid, status = ChatStatus.SENT)).sortedBy { it.id }.takeLast(MAX_LOCAL)
        }
        return list + local
    }

    fun setStatus(current: List<ChatMessage>, cid: String, status: ChatStatus): List<ChatMessage> =
        current.map { if (it.cid == cid && isLocal(it)) it.copy(status = status) else it }

    /** Buang pesan lokal [cid] (dibatalkan pengguna / ditolak server). Pesan terkonfirmasi tidak pernah dibuang di sini. */
    fun remove(current: List<ChatMessage>, cid: String): List<ChatMessage> =
        current.filterNot { it.cid == cid && isLocal(it) }
}
