package com.zann.music.feature.lyrics.story

import androidx.compose.ui.graphics.Color
import com.zann.engine.lyrics.LyricLine

enum class LyricMood(val accent: Color, val top: Color, val bottom: Color, val enterMs: Int, val calm: Float, val words: String) {
    SAD(Color(0xFF8FA9C4), Color(0xFF1B2430), Color(0xFF07090D), 650, 0.5f, "sad|sedih|galau|patah|hilang|pergi|air mata|menangis|kecewa|luka|rindu|sendiri|hujan|cry|tears|lonely|alone|broken|hurt|goodbye|miss you|pain"),
    NIGHT_CHILL(Color(0xFFB39DFF), Color(0xFF1A1440), Color(0xFF05040F), 480, 0.7f, "malam|bulan|bintang|senja|night|moon|star|midnight|lofi|chill|sleep|dream"),
    ROMANTIC(Color(0xFFFF8FAB), Color(0xFF3A1626), Color(0xFF10060B), 420, 0.8f, "cinta|sayang|kasih|peluk|bersamamu|love|darling|heart|kiss|forever"),
    ENERGETIC_DARK(Color(0xFFFF3B5C), Color(0xFF26050C), Color(0xFF000000), 180, 1.4f, "rock|metal|trap|drill|phonk|edm|fire|fight|kill|rage|party|dance|lawan|bakar"),
    DEFAULT_AESTHETIC(Color(0xFF6FE3C1), Color(0xFF10251F), Color(0xFF040807), 320, 1f, "")
}

object LyricMoodClassifier {
    /** Judul, artis, dan genre berbobot 4; tiap kata di lirik berbobot 1. */
    fun classify(meta: String, lyrics: String): LyricMood {
        val best = LyricMood.entries.filter { it.words.isNotEmpty() }.map { m ->
            val re = Regex("\\b(${m.words})\\b", RegexOption.IGNORE_CASE)
            m to re.findAll(meta).count() * 4 + re.findAll(lyrics).count()
        }.maxBy { it.second }
        return if (best.second >= 2) best.first else LyricMood.DEFAULT_AESTHETIC
    }
}

class LyricSyncEngine(source: List<LyricLine>, synced: Boolean, durationMs: Long) {
    private val lines = source.filter { !it.background && it.text.isNotBlank() && (!synced || it.startMs >= 0) }
    val texts = lines.map { it.text.trim() }
    private val starts: LongArray
    private val ends: LongArray

    init {
        val step = if (durationMs > 0 && lines.isNotEmpty()) durationMs / lines.size else 4000L
        starts = LongArray(lines.size) { if (synced) lines[it].startMs else it * step }
        ends = LongArray(lines.size) {
            val next = if (it + 1 < starts.size) starts[it + 1] else starts[it] + 6000
            val own = if (synced) lines[it].endMs else -1L
            (if (own > starts[it]) minOf(own, next) else next).coerceAtLeast(starts[it] + 1)
        }
    }

    /** Baris terakhir yang sudah mulai, atau -1 saat intro. */
    fun indexAt(ms: Long): Int {
        var lo = 0
        var hi = starts.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (starts[mid] <= ms) lo = mid + 1 else hi = mid - 1
        }
        return hi
    }

    fun progress(i: Int, ms: Long): Float =
        if (i < 0) 0f else ((ms - starts[i]).toFloat() / (ends[i] - starts[i])).coerceIn(0f, 1f)
}
