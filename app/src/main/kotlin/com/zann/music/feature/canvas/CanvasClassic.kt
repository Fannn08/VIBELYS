package com.zann.music.feature.canvas

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.Normalizer
import java.util.Locale

/** Hasil pencarian Canvas terakhir, ditampilkan di bawah sakelar "Sampul animasi dari Spotify". */
internal object CanvasStatus {
    private val flow = MutableStateFlow("")
    val text: StateFlow<String> = flow

    fun set(value: String) {
        flow.value = value
    }
}

/** Pencocokan judul + artis seperti VIBELYS 2.1.19 (MotionMatch). */
internal object ClassicMatch {
    /** Judul harus cocok dan artisnya beririsan. */
    const val ACCEPT = 65

    private val noise = Regex(
        "\\s*[(\\[][^)\\]]*(official|video|audio|lyric|lirik|visualizer|mv|m/v|live|remaster|feat|ft\\.|with )[^)\\]]*[)\\]]",
        RegexOption.IGNORE_CASE,
    )
    private val feat = Regex("\\s+(feat\\.?|ft\\.?|featuring|with)\\s+.*$", RegexOption.IGNORE_CASE)
    private val splitter = Regex("\\s*(,|&| x | and |feat\\.?|ft\\.?|·)\\s*", RegexOption.IGNORE_CASE)

    private fun normalize(s: String): String {
        val plain = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return plain.lowercase(Locale.ROOT)
            .replace(noise, "")
            .replace(feat, "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
    }

    private fun artists(s: String) = s.split(splitter).map(::normalize).filter { it.isNotEmpty() }

    fun score(title: String, artist: String, candTitle: String, candArtist: String, durationMs: Long, candMs: Long): Int {
        val t = normalize(title)
        val ct = normalize(candTitle)
        if (t.isEmpty() || ct.isEmpty()) return 0
        var score = when {
            t == ct -> 60
            ct.startsWith(t) || t.startsWith(ct) -> 45
            t in ct || ct in t -> 35
            else -> return 0
        }
        val mine = artists(artist)
        val theirs = artists(candArtist)
        score += when {
            mine.isEmpty() -> 0
            mine.firstOrNull() == theirs.firstOrNull() -> 30
            mine.any { a -> theirs.any { b -> a == b || a in b || b in a } } -> 22
            else -> -40
        }
        if (durationMs > 0 && candMs > 0) {
            val diff = kotlin.math.abs(durationMs - candMs)
            score += when {
                diff <= 3_000 -> 10
                diff <= 10_000 -> 4
                diff > 25_000 -> -25
                else -> 0
            }
        }
        return score.coerceIn(0, 100)
    }
}
