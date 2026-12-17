package com.zann.music.feature.kinetic

/** Satu baris lirik; startMs/endMs boleh null (lagu tanpa timestamp). */
data class KineticLine(val text: String, val startMs: Long? = null, val endMs: Long? = null)

/**
 * Gaya lirik. Nama-namanya dipakai juga oleh LockLyricStyle (pengaturan layar kunci), jadi
 * jangan diganti tanpa mengubah enum itu.
 */
enum class KineticStyle {
    /** Editor kode: ketik per karakter, autocomplete, tilt 3D. */
    CODE,
    /** Chat bubble berurutan, indikator mengetik, blur gerak. */
    CHAT,
    /** Serif di latar terang, kelopak dan debu jatuh pelan. */
    EDITORIAL,
    /** Baris aktif menonjol, tetangga memudar, kata kunci beraksen. */
    ACTIVE,
    /** Satu baris dipecah jadi blok tipis dan tebal bertingkat. */
    STACK,
    /** Catatan diketik lalu berganti ke layar kunci: jam dua warna, stickman, hujan. */
    NOTES_LOCK,
    /** Aplikasi catatan gelap: paragraf menumpuk, kata terakhir masih redup. */
    NOTES,
    /** Jendela browser melayang 3D, kolom cari mengetik, saran otomatis. */
    BROWSER,
    /** Kertas bergaris, huruf merah tebal menghantam dengan blur gerak. */
    PAPER,
    /** Kolom cari video, hasilnya muncul sebagai tulisan tangan di langit senja. */
    SEARCH,
    /** Huruf putih raksasa per frasa, flip 3D, bayangan cermin. */
    BOLD,
    /** Majalah zine: kertas, foto halftone, lingkaran spidol, huruf raksasa. */
    ZINE,
}

/** Satu baris lirik dengan waktu yang sudah lengkap. [end] = sampai kapan baris ditampilkan. */
internal class Cue(val text: String, val start: Long, val end: Long, val nextStart: Long) {
    val words: List<String> = text.split(' ').filter { it.isNotBlank() }

    /** Waktu ketik kumulatif (0..1) setelah n karakter; ada jeda di spasi dan tanda baca supaya terasa manusiawi. */
    private val typeCum: FloatArray = run {
        val w = FloatArray(text.length)
        var sum = 0f
        val h = text.hashCode().toLong()
        for (k in text.indices) {
            val c = text[k]
            val base = when (c) {
                ' ' -> 1.5f
                ',', ';', ':' -> 3.2f
                '.', '!', '?', '…' -> 4.2f
                else -> 1f
            }
            sum += base * (0.8f + 0.4f * hash01(h, k))
            w[k] = sum
        }
        if (sum > 0f) for (k in w.indices) w[k] /= sum
        w
    }

    /** Jumlah karakter yang sudah terketik pada kemajuan ketik [f] (0..1). */
    fun typedCount(f: Float): Int {
        if (f >= 1f) return text.length
        var n = 0
        while (n < typeCum.size && typeCum[n] <= f) n++
        if (n in 1 until text.length && text[n - 1].isHighSurrogate()) n++
        return n.coerceIn(0, text.length)
    }
}

internal class Timeline(
    val cues: List<Cue>,
    val mood: Mood,
    val scenes: List<Scene>,
    private val sceneOf: IntArray,
) {
    /** Indeks baris aktif; -1 bila lagu belum sampai baris pertama. Aman untuk seek. */
    fun indexAt(ms: Long): Int {
        var lo = 0
        var hi = cues.lastIndex
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (cues[mid].start <= ms) { found = mid; lo = mid + 1 } else hi = mid - 1
        }
        return found
    }

    fun sceneIndex(i: Int): Int = sceneOf[i.coerceIn(0, sceneOf.lastIndex)]
    fun scene(i: Int): Scene = scenes[sceneIndex(i)]
}

/** Mengisi timestamp kosong secara merata (interpolasi di antara yang diketahui) dan menjaga urutan naik. */
internal fun buildTimeline(lines: List<KineticLine>, durationMs: Long, songKey: String, only: KineticStyle?): Timeline {
    val src = lines.filter { it.text.isNotBlank() }
    val total = durationMs.takeIf { it > 0 } ?: (src.size * 3500L)
    val starts = LongArray(src.size)
    var i = 0
    var prev = 0L
    while (i < src.size) {
        val known = src[i].startMs
        if (known != null) { starts[i] = known; prev = known; i++; continue }
        var j = i
        while (j < src.size && src[j].startMs == null) j++
        val next = if (j < src.size) src[j].startMs!! else total
        val from = if (i == 0) 0L else prev
        val gaps = ((j - i) + if (i == 0) 0 else 1).coerceAtLeast(1)
        for (k in i until j) starts[k] = from + (next - from) * (k - i + if (i == 0) 0 else 1) / gaps
        i = j
    }
    for (n in 1 until starts.size) if (starts[n] < starts[n - 1]) starts[n] = starts[n - 1]
    val cues = src.mapIndexed { n, l ->
        val nextStart = if (n < src.lastIndex) starts[n + 1] else maxOf(total, starts[n] + 3000)
        val end = (l.endMs ?: nextStart).coerceIn(starts[n] + 200, maxOf(nextStart, starts[n] + 200))
        Cue(l.text.trim(), starts[n], end, maxOf(nextStart, starts[n] + 200))
    }
    return direct(cues, songKey.ifBlank { src.joinToString("|") { it.text } }, only)
}
