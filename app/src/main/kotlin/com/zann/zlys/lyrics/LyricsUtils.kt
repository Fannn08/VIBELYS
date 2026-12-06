package com.zann.zlys.lyrics

/**
 * Versi kecil dari LyricsUtils src-final: Crossmix hanya perlu tahu kapan setiap baris lirik mulai,
 * jadi cukup membaca lirik LRC bertanda waktu ("[mm:ss.xx]teks"). Pengurai lengkap (kuromoji, pinyin,
 * kata per kata) sengaja tidak dibawa.
 */
data class LyricsEntry(val time: Long, val text: String)

object LyricsUtils {
    private val Stamp = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parseLyrics(lyrics: String): List<LyricsEntry> {
        val out = ArrayList<LyricsEntry>()
        for (raw in lyrics.lineSequence()) {
            val stamps = Stamp.findAll(raw).toList()
            if (stamps.isEmpty()) continue
            val text = raw.substring(stamps.last().range.last + 1).trim()
            for (m in stamps) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) {
                    0 -> 0L
                    1 -> frac.toLong() * 100
                    2 -> frac.toLong() * 10
                    else -> frac.take(3).toLong()
                }
                out += LyricsEntry((min * 60 + sec) * 1000 + ms, text)
            }
        }
        return out.sortedBy { it.time }
    }
}
