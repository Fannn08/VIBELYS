package com.zann.music.data.youtube

import java.net.URI

/**
 * Foto profil (avatar) channel YouTube: memilih ukuran yang pas, membersihkan alamatnya, dan menjaga agar hanya host
 * gambar milik Google / YouTube yang pernah dimuat. Murni (tanpa Android) supaya mudah dites.
 *
 * Alamat avatar dikirim Host ke server lalu dibuka oleh SEMUA anggota room. Tanpa batas host, Host bisa menyelipkan
 * alamat pelacak yang membocorkan IP anggota. Aturan host di sini SAMA dengan `cleanAvatar` di admin-server/src/room.js.
 */
object YtAvatars {
    /** Panjang maksimum alamat avatar. Sama dengan `WATCH_AVATAR_MAX` di server. */
    const val MAX_URL = 400

    /** Sisi (px) yang dituju untuk avatar bulat 34-36 dp di layar padat. */
    const val TARGET_PX = 96

    /** Hasil NewPipe sering hanya 68 px: dinaikkan sampai ukuran ini kalau alamatnya memuat `=sNN`. */
    const val SHARP_PX = 176

    /** Domain induk yang diterima (sub-domain ikut, mis. yt3.ggpht.com, lh3.googleusercontent.com, i.ytimg.com). */
    private val TRUSTED = listOf("ggpht.com", "googleusercontent.com", "ytimg.com")

    private val SIZE_PARAM = Regex("=s(\\d+)(?=-|$)")

    /** Satu pilihan gambar dari ekstraktor. [height] / [width] <= 0 = ukuran tidak diketahui. */
    data class Candidate(val url: String, val height: Int = 0, val width: Int = 0)

    /**
     * Alamat bersih yang aman dimuat, atau null: https saja (`//host` dan `http://` dinaikkan ke https), tanpa
     * spasi / karakter kontrol, tanpa user:password, port 443 saja, host harus milik Google / YouTube.
     */
    fun clean(raw: String?): String? {
        var u = raw?.trim().orEmpty()
        if (u.isEmpty()) return null
        u = when {
            u.startsWith("//") -> "https:$u"
            u.startsWith("http://", ignoreCase = true) -> "https://" + u.substring("http://".length)
            else -> u
        }
        if (u.length > MAX_URL) return null
        if (u.any { it.isISOControl() || it.isWhitespace() }) return null
        val uri = try { URI(u) } catch (_: Exception) { return null }
        if (uri.scheme?.lowercase() != "https" || uri.userInfo != null) return null
        if (uri.port != -1 && uri.port != 443) return null
        val host = uri.host?.lowercase() ?: return null
        return if (TRUSTED.any { host == it || host.endsWith(".$it") }) u else null
    }

    /** true kalau [clean] menerima alamatnya. */
    fun isTrusted(raw: String?): Boolean = clean(raw) != null

    /**
     * Pilih satu alamat dari [candidates]: yang terkecil dengan sisi >= [TARGET_PX]; kalau semuanya lebih kecil,
     * yang terbesar. Tanpa ukuran, ambil yang terakhir (biasanya terbesar). Alamat tidak tepercaya dibuang.
     * Hasilnya ditajamkan lewat [sharpen]. Kosong = null.
     */
    fun pick(candidates: List<Candidate>): String? {
        val ok = candidates.mapNotNull { c -> clean(c.url)?.let { c.copy(url = it) } }
        if (ok.isEmpty()) return null
        val sized = ok.filter { maxOf(it.height, it.width) > 0 }
        val chosen = if (sized.isEmpty()) {
            ok.last().url
        } else {
            val side = { c: Candidate -> maxOf(c.height, c.width) }
            (sized.filter { side(it) >= TARGET_PX }.minByOrNull(side) ?: sized.maxByOrNull(side))!!.url
        }
        return sharpen(chosen)
    }

    /**
     * `...=s68-c-k-c0x00ffffff-no-rj` -> `...=s176-c-k-...`. Hanya menaikkan, tidak pernah menurunkan, dan alamat
     * tanpa parameter `=sNN` dibiarkan.
     */
    fun sharpen(url: String): String {
        val m = SIZE_PARAM.find(url) ?: return url
        val now = m.groupValues[1].toIntOrNull() ?: return url
        if (now >= SHARP_PX) return url
        return url.replaceRange(m.range, "=s$SHARP_PX")
    }

    /**
     * Pengingat avatar per channel. Hasil pencarian YouTube kadang tidak memuat avatar untuk sebagian video; kalau
     * video lain dari channel yang sama (di halaman ini atau halaman sebelumnya) punya, avatarnya dipinjam.
     * Kunci = id channel kalau ada, kalau tidak nama channel (huruf kecil).
     */
    class Memory(private val max: Int = 400) {
        private val map = object : LinkedHashMap<String, String>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > max
        }

        @Synchronized
        fun fill(videos: List<YtVideo>): List<YtVideo> {
            for (v in videos) {
                val a = v.channelAvatar ?: continue
                val k = key(v) ?: continue
                map[k] = a
            }
            return videos.map { v ->
                if (v.channelAvatar != null) return@map v
                val borrowed = key(v)?.let { map[it] } ?: return@map v
                v.copy(channelAvatar = borrowed)
            }
        }

        private fun key(v: YtVideo): String? =
            v.channelId?.takeIf { it.isNotBlank() }?.let { "id:$it" }
                ?: v.channel.trim().lowercase().takeIf { it.isNotEmpty() }?.let { "n:$it" }
    }
}
