package com.zann.music.feature.kinetic

import androidx.compose.ui.graphics.Color

/** Satu baris lirik; startMs/endMs boleh null (lagu tanpa timestamp). */
data class KineticLine(val text: String, val startMs: Long? = null, val endMs: Long? = null)

enum class KineticStyle { CODE, CHAT, EDITORIAL, ACTIVE, STACK, NOTES_LOCK }

internal class Cue(val text: String, val start: Long, val end: Long, val section: Int)

internal class Mood(val accent: Color, val pace: Float, val order: List<KineticStyle>)

internal class Timeline(val cues: List<Cue>, val mood: Mood) {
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
    fun style(section: Int) = mood.order[section % mood.order.size]
    fun sectionRange(i: Int): IntRange {
        var a = i
        var b = i
        while (a > 0 && cues[a - 1].section == cues[i].section) a--
        while (b < cues.lastIndex && cues[b + 1].section == cues[i].section) b++
        return a..b
    }
}

private val SAD = setOf("sad", "cry", "tears", "alone", "lonely", "goodbye", "pain", "rain", "night", "lost", "broken", "sedih", "tangis", "sendiri", "sepi", "hujan", "malam", "pergi", "luka", "rindu", "hilang")
private val LOVE = setOf("love", "heart", "kiss", "rose", "darling", "beautiful", "cinta", "sayang", "hati", "indah", "kasih", "peluk")
private val FIRE = setOf("fire", "dance", "party", "run", "wild", "tonight", "burn", "api", "joget", "lari", "bebas", "pesta", "semangat")

private object Styles {
    val CODE = KineticStyle.CODE
    val CHAT = KineticStyle.CHAT
    val EDITORIAL = KineticStyle.EDITORIAL
    val ACTIVE = KineticStyle.ACTIVE
    val STACK = KineticStyle.STACK
    val NOTES_LOCK = KineticStyle.NOTES_LOCK
}

private fun clean(w: String) = w.lowercase().filter { it.isLetter() }

/** Kata kunci: kata bernuansa emosi, kalau tidak ada maka kata terpanjang. */
internal fun keywordOf(text: String): String {
    val words = text.split(' ').filter { it.isNotBlank() }
    return words.firstOrNull { clean(it).let { c -> c in SAD || c in LOVE || c in FIRE } }
        ?: words.maxByOrNull { clean(it).length } ?: ""
}

private fun moodOf(texts: List<String>, avgMs: Long): Mood {
    val words = texts.flatMap { it.split(' ') }.map(::clean)
    val sad = words.count { it in SAD }
    val love = words.count { it in LOVE }
    val fire = words.count { it in FIRE }
    val pace = (3500f / avgMs.coerceAtLeast(1)).coerceIn(0.7f, 1.6f)
    return with(Styles) {
        when {
            sad >= love && sad >= fire && sad > 0 -> Mood(Color(0xFF5AA9FF), pace * 0.8f, listOf(NOTES_LOCK, EDITORIAL, ACTIVE, STACK, CHAT, CODE))
            love >= fire && love > 0 -> Mood(Color(0xFFFF4D6D), pace, listOf(EDITORIAL, ACTIVE, CHAT, STACK, NOTES_LOCK, CODE))
            fire > 0 || pace > 1.2f -> Mood(Color(0xFFFF8A3D), pace * 1.2f, listOf(STACK, CODE, CHAT, ACTIVE, EDITORIAL, NOTES_LOCK))
            else -> Mood(Color(0xFF9B8CFF), pace, listOf(CODE, CHAT, EDITORIAL, ACTIVE, STACK, NOTES_LOCK))
        }
    }
}

/** Mengisi timestamp kosong secara merata (interpolasi di antara yang diketahui) dan membagi bagian. */
internal fun buildTimeline(lines: List<KineticLine>, durationMs: Long): Timeline {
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
        val gaps = (j - i) + if (i == 0) 0 else 1
        for (k in i until j) starts[k] = from + (next - from) * (k - i + if (i == 0) 0 else 1) / gaps
        i = j
    }
    var section = 0
    var count = 0
    val cues = src.mapIndexed { n, l ->
        val nextStart = if (n < src.lastIndex) starts[n + 1] else maxOf(total, starts[n] + 3000)
        val end = (l.endMs ?: nextStart).coerceIn(starts[n] + 200, maxOf(nextStart, starts[n] + 200))
        if (n > 0 && (count == 3 || starts[n] - (src[n - 1].endMs ?: starts[n]) > 4000)) { section++; count = 0 }
        count++
        Cue(l.text.trim(), starts[n], end, section)
    }
    val avg = if (cues.isEmpty()) 3500L else cues.sumOf { it.end - it.start } / cues.size
    return Timeline(cues, moodOf(cues.map { it.text }, avg))
}
