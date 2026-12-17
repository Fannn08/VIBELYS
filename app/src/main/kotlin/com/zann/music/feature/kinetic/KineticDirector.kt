package com.zann.music.feature.kinetic

import androidx.compose.ui.graphics.Color

/** Watak lagu. Menentukan palet, tempo gerak, dan gaya mana yang sering muncul. */
internal enum class Archetype { CODE_DARK, STORY_POP, CALM, ENERGY, MELANCHOLY }

/** Cara berpindah antar-adegan. */
internal enum class Move { FLIP_Y, FLIP_X, SLIDE, ZOOM, WHIP }

internal class Mood(
    val archetype: Archetype,
    val accent: Color,
    val accent2: Color,
    /** 0.7..1.6: kecepatan ketik dan transisi. */
    val pace: Float,
    /** 0..1: 1 = gerak sangat halus. */
    val calm: Float,
    /** Pengali tilt kamera. */
    val tilt: Float,
    val seed: Long,
) {
    val dark: Color = Color(0xFF07070A).mix(accent, 0.10f)
    val ink: Color = accent.mix(Color.Black, 0.28f)
    fun rnd(a: Int, b: Int = 0): Float = hash01(seed, a, b)
}

/** Satu adegan = beberapa baris berurutan yang berbagi satu gaya. */
internal class Scene(
    val style: KineticStyle,
    val first: Int,
    val last: Int,
    /** Variasi tata letak dalam gaya (0..255), diturunkan dari lagu. */
    val variant: Int,
    /** Gerak masuk ke adegan ini. */
    val move: Move,
    val index: Int,
)

private val SAD = setOf(
    "sad", "cry", "tears", "alone", "lonely", "goodbye", "pain", "rain", "night", "lost", "broken", "empty", "gone", "miss", "hurt",
    "sedih", "tangis", "sendiri", "sepi", "hujan", "malam", "pergi", "luka", "rindu", "hilang", "kosong", "air", "mata", "sakit",
)
private val LOVE = setOf(
    "love", "heart", "kiss", "rose", "darling", "beautiful", "baby", "forever", "angel", "sweet", "touch",
    "cinta", "sayang", "hati", "indah", "kasih", "peluk", "manis", "bunga", "selamanya",
)
private val FIRE = setOf(
    "fire", "dance", "party", "run", "wild", "tonight", "burn", "jump", "loud", "crazy", "money", "gas",
    "api", "joget", "lari", "bebas", "pesta", "semangat", "gila", "naik", "hidup",
)
private val TECH = setOf(
    "code", "function", "return", "loop", "null", "error", "system", "debug", "signal", "online", "offline", "download", "update",
    "reset", "delete", "password", "logic", "program", "wifi", "kode", "sistem", "ulang", "console", "server", "bug",
)
private val DARK = setOf(
    "regret", "sorry", "wrong", "should", "shouldve", "guilty", "ghost", "dark", "devil", "demon", "lie", "lies",
    "liar", "fake", "mistake", "sesal", "maaf", "salah", "bohong", "dusta", "gelap", "bodoh", "janji", "andai",
)

private fun clean(w: String) = w.lowercase().filter { it.isLetter() }

private val STOP = setOf(
    "the", "and", "you", "your", "for", "with", "that", "this", "but", "not", "are", "was", "yang", "dan", "aku", "kamu", "dengan", "untuk", "ini", "itu",
)

/** Kata kunci: kata bernuansa emosi, kalau tidak ada maka kata terpanjang yang bukan kata sambung. */
internal fun keywordOf(text: String): String {
    val words = text.split(' ').filter { it.isNotBlank() }
    return words.firstOrNull { clean(it).let { c -> c in SAD || c in LOVE || c in FIRE || c in DARK } }
        ?: words.filter { clean(it) !in STOP }.maxByOrNull { clean(it).length }
        ?: words.maxByOrNull { clean(it).length }
        ?: ""
}

private fun seedOf(key: String): Long {
    var h = -3750763034362895579L
    for (c in key) { h = h xor c.code.toLong(); h *= 1099511628211L }
    return h
}

private val ACCENTS = mapOf(
    Archetype.CODE_DARK to listOf(0xFF5AA9FF, 0xFFFF4FD8, 0xFF7CFFB2, 0xFFFFC857),
    Archetype.STORY_POP to listOf(0xFF2F8CFF, 0xFFFF6B6B, 0xFF9B7BFF, 0xFF3DDBB0),
    Archetype.CALM to listOf(0xFFE0607E, 0xFF6FA88B, 0xFFF2A07B, 0xFF9E8CF0),
    Archetype.ENERGY to listOf(0xFFFF8A3D, 0xFFFF3B3B, 0xFFFFD23D, 0xFFFF3D9A),
    Archetype.MELANCHOLY to listOf(0xFF5AA9FF, 0xFF4FC3C8, 0xFF8E9BFF, 0xFFD9534F),
)

private fun weights(a: Archetype): Map<KineticStyle, Float> = when (a) {
    Archetype.CODE_DARK -> mapOf(
        KineticStyle.CODE to 5f, KineticStyle.NOTES to 1.2f, KineticStyle.STACK to 1.5f, KineticStyle.ACTIVE to 1.2f,
        KineticStyle.ZINE to 1f, KineticStyle.BOLD to 1f, KineticStyle.SEARCH to 0.8f, KineticStyle.CHAT to 0.6f, KineticStyle.NOTES_LOCK to 0.8f,
    )
    Archetype.STORY_POP -> mapOf(
        KineticStyle.NOTES to 2f, KineticStyle.BROWSER to 2.2f, KineticStyle.CHAT to 2.4f, KineticStyle.PAPER to 2f, KineticStyle.SEARCH to 1.8f,
        KineticStyle.BOLD to 2.2f, KineticStyle.CODE to 0.5f, KineticStyle.STACK to 1f, KineticStyle.ACTIVE to 1f, KineticStyle.EDITORIAL to 0.8f,
    )
    Archetype.CALM -> mapOf(
        KineticStyle.EDITORIAL to 3f, KineticStyle.ACTIVE to 2.5f, KineticStyle.PAPER to 2f, KineticStyle.NOTES to 1.8f, KineticStyle.NOTES_LOCK to 1.6f,
        KineticStyle.SEARCH to 0.8f, KineticStyle.CHAT to 0.8f, KineticStyle.BROWSER to 0.8f, KineticStyle.STACK to 0.5f,
    )
    Archetype.ENERGY -> mapOf(
        KineticStyle.BOLD to 4f, KineticStyle.STACK to 3f, KineticStyle.ZINE to 2f, KineticStyle.CHAT to 1.6f, KineticStyle.CODE to 1.2f,
        KineticStyle.PAPER to 1f, KineticStyle.SEARCH to 1f, KineticStyle.ACTIVE to 1f,
    )
    Archetype.MELANCHOLY -> mapOf(
        KineticStyle.NOTES_LOCK to 3f, KineticStyle.EDITORIAL to 2.2f, KineticStyle.ZINE to 2f, KineticStyle.NOTES to 2f, KineticStyle.ACTIVE to 1.6f,
        KineticStyle.CODE to 1.2f, KineticStyle.PAPER to 1f, KineticStyle.STACK to 0.6f,
    )
}

private fun openers(a: Archetype): List<KineticStyle> = when (a) {
    Archetype.CODE_DARK -> listOf(KineticStyle.CODE)
    Archetype.STORY_POP -> listOf(KineticStyle.NOTES, KineticStyle.NOTES, KineticStyle.CHAT)
    Archetype.CALM -> listOf(KineticStyle.EDITORIAL, KineticStyle.NOTES)
    Archetype.ENERGY -> listOf(KineticStyle.BOLD, KineticStyle.STACK)
    Archetype.MELANCHOLY -> listOf(KineticStyle.NOTES_LOCK, KineticStyle.EDITORIAL)
}

private fun moves(a: Archetype): List<Move> = when (a) {
    Archetype.CODE_DARK -> listOf(Move.FLIP_Y, Move.ZOOM, Move.FLIP_Y, Move.WHIP)
    Archetype.STORY_POP -> listOf(Move.FLIP_Y, Move.FLIP_X, Move.SLIDE, Move.ZOOM, Move.WHIP)
    Archetype.CALM -> listOf(Move.ZOOM, Move.SLIDE, Move.ZOOM)
    Archetype.ENERGY -> listOf(Move.WHIP, Move.FLIP_X, Move.SLIDE, Move.FLIP_Y)
    Archetype.MELANCHOLY -> listOf(Move.ZOOM, Move.SLIDE, Move.FLIP_X)
}

private fun archetypeOf(words: List<String>, pace: Float, wordsPerLine: Float, rng: Rng): Archetype {
    val tech = words.count { it in TECH || it in DARK }
    val sad = words.count { it in SAD }
    val love = words.count { it in LOVE }
    val fire = words.count { it in FIRE }
    val top = maxOf(sad, love, fire)
    return when {
        tech >= 3 && tech >= top -> Archetype.CODE_DARK
        top >= 2 && sad >= love && sad >= fire -> if (pace > 1.15f) Archetype.STORY_POP else Archetype.MELANCHOLY
        top >= 2 && love >= fire -> Archetype.CALM
        top >= 2 -> Archetype.ENERGY
        pace > 1.25f -> Archetype.ENERGY
        pace < 0.85f -> if (rng.float() < 0.5f) Archetype.CALM else Archetype.MELANCHOLY
        wordsPerLine >= 6f -> Archetype.STORY_POP
        else -> if (rng.float() < 0.7f) Archetype.STORY_POP else Archetype.CALM
    }
}

/** Menyusun watak, palet, dan alur adegan satu lagu. Hasilnya tetap sama untuk lagu yang sama. */
internal fun direct(cues: List<Cue>, key: String, only: KineticStyle?): Timeline {
    val seed = seedOf(key)
    val rng = Rng(seed)
    val words = cues.flatMap { it.text.split(' ') }.map(::clean).filter { it.isNotEmpty() }
    val slot = if (cues.size > 1) (cues.last().start - cues.first().start) / (cues.size - 1) else 3500L
    val pace = (3500f / slot.coerceAtLeast(1)).coerceIn(0.7f, 1.6f)
    val wpl = if (cues.isEmpty()) 0f else words.size.toFloat() / cues.size
    val arche = archetypeOf(words, pace, wpl, rng)
    val accents = ACCENTS.getValue(arche)
    val a1 = accents[(rng.float() * accents.size).toInt().coerceAtMost(accents.lastIndex)]
    val a2 = accents[(rng.float() * accents.size).toInt().coerceAtMost(accents.lastIndex)]
    val mood = Mood(
        archetype = arche,
        accent = Color(a1.toInt()),
        accent2 = Color(a2.toInt()),
        pace = when (arche) {
            Archetype.CALM -> pace * 0.8f
            Archetype.MELANCHOLY -> pace * 0.85f
            Archetype.ENERGY -> pace * 1.15f
            else -> pace
        }.coerceIn(0.7f, 1.7f),
        calm = when (arche) {
            Archetype.CALM -> 0.9f
            Archetype.MELANCHOLY -> 0.7f
            Archetype.STORY_POP -> 0.35f
            Archetype.CODE_DARK -> 0.3f
            Archetype.ENERGY -> 0.05f
        },
        tilt = when (arche) {
            Archetype.CALM -> 0.55f
            Archetype.MELANCHOLY -> 0.7f
            Archetype.STORY_POP -> 1f
            Archetype.CODE_DARK -> 1.15f
            Archetype.ENERGY -> 1.35f
        },
        seed = seed,
    )

    val w = weights(arche)
    val open = openers(arche)
    val mv = moves(arche)
    val (minLen, maxLen) = when (arche) {
        Archetype.CODE_DARK -> 3 to 4
        Archetype.STORY_POP -> 2 to 3
        Archetype.CALM -> 2 to 4
        Archetype.ENERGY -> 2 to 3
        Archetype.MELANCHOLY -> 3 to 4
    }
    val scenes = ArrayList<Scene>()
    val sceneOf = IntArray(cues.size)
    var start = 0
    val recent = ArrayList<KineticStyle>()
    while (start < cues.size) {
        var end = start
        val target = minLen + (rng.float() * (maxLen - minLen + 1)).toInt().coerceAtMost(maxLen - minLen)
        while (end + 1 < cues.size && end + 1 - start < target && cues[end + 1].start - cues[end].end <= 3500) end++
        val index = scenes.size
        val style = only ?: if (index == 0) open[(rng.float() * open.size).toInt().coerceAtMost(open.lastIndex)] else {
            val pool = w.keys.filter { it !in recent.takeLast(2) }.ifEmpty { w.keys.toList() }
            var sum = 0f
            for (s in pool) sum += w.getValue(s)
            var pick = rng.float() * sum
            var chosen = pool.last()
            for (s in pool) { pick -= w.getValue(s); if (pick <= 0f) { chosen = s; break } }
            chosen
        }
        recent.add(style)
        scenes.add(Scene(style, start, end, rng.int(256), mv[(rng.float() * mv.size).toInt().coerceAtMost(mv.lastIndex)], index))
        for (k in start..end) sceneOf[k] = index
        start = end + 1
    }
    return Timeline(cues, mood, scenes, sceneOf)
}
