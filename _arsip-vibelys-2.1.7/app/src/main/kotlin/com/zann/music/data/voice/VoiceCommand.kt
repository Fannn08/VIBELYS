package com.zann.music.data.voice

/**
 * Mengubah kalimat ucapan jadi kata kunci lagu.
 * Contoh: "halo putarkan saya lagu dance monkey" -> "dance monkey".
 */
object VoiceCommand {
    private val drop = setOf(
        // sapaan dan kata sopan
        "halo", "hai", "hey", "hei", "tolong", "dong", "ya", "yuk", "mohon", "coba", "deh", "sih", "lah", "kan", "nih",
        // kata ganti
        "saya", "aku", "kamu", "kami", "kita", "gue", "gw", "gua", "mau", "bisa", "minta",
        // perintah putar
        "putarkan", "putarlah", "putarin", "putar", "mainkan", "mainin", "main", "dengarkan", "nyalakan", "play", "carikan", "cari",
        // kata benda pembungkus
        "lagu", "musik", "judul", "song",
    )

    /** Kata kunci pencarian dari kalimat ucapan. Kalau semua kata ternyata perintah, pakai kalimat asli. */
    fun songQuery(spoken: String): String {
        val words = spoken.lowercase()
            .split(Regex("\\s+"))
            .map { it.trim('.', ',', '!', '?', '"', '\'') }
            .filter { it.isNotBlank() && it !in drop }
        return words.joinToString(" ").ifBlank { spoken.trim() }
    }
}
