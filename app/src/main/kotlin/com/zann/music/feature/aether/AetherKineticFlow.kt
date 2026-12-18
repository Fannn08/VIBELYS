// The flow of Kinetic Lyric Styles: what a song is like decides how its lyric video goes. A song's words (and its title, its pace)
// are read once into a profile (dark and regretful, a story told, calm and tender, or fierce), and the profile with the song's own
// seed decide the colours, the camera, how a scene changes into the next, which scenes the song is made of and in what order, so two
// songs never come out the same. Within a song the words of each part still call for their own scene (a question for the search
// bar, code words for the editor, rain for the night). All of it is a function of the song's clock, so it follows every seek.
package com.zann.music.feature.aether

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/** The kinds of song, by the way they should feel. */
internal enum class KProfile { DARK, STORY, CALM, ENERGY }

/** The scenes a Kinetic lyric video is made of. */
internal enum class KScene { IDE, SEARCH, NOTES, POP, PAPER, FLIP, SCRIPT, FOCUS, STACK, NIGHT, DOC }

/** Everything that makes one song's lyric video different from another's. */
internal class KTheme(
    val profile: KProfile,
    val seed: Int,
    val accent: Color,
    val accent2: Color,
    val bg: Color,
    val bg2: Color,
    val pace: Float,
    val energy: Float,
    val tilt: Float,
    val transitionMs: Long,
    val sceneLines: Int,
    val sceneMs: Long,
    val weights: Map<KScene, Int>,
)

private fun hit(token: String, key: String) = token == key || (key.length >= 4 && token.startsWith(key))

private val DarkWords = listOf("code", "error", "regret", "should", "shouldve", "wouldve", "couldve", "sorry", "wish", "ghost", "dead", "die", "died", "dark", "cold", "never", "lie", "lies", "lied", "pain", "hurt", "broken", "blame", "ashamed", "guilt", "function", "return", "else", "null", "delete", "kode", "salah", "sesal", "menyesal", "maaf", "mati", "gelap", "dingin", "bohong", "luka", "sakit")
private val CalmWords = listOf("love", "soft", "softly", "slow", "slowly", "gentle", "dream", "hold", "kiss", "heart", "stars", "moon", "sleep", "home", "warm", "peace", "calm", "sweet", "angel", "forever", "cinta", "lembut", "pelan", "mimpi", "peluk", "hati", "bintang", "bulan", "tidur", "rumah", "hangat", "damai", "tenang", "manis", "selamanya", "sayang", "rindu")
private val EnergyWords = listOf("now", "go", "come", "hey", "jump", "party", "fire", "dance", "loud", "bang", "boom", "wild", "fight", "scream", "run", "ayo", "bangun", "teriak", "lari", "loncat", "dansa", "pesta", "api", "keras", "cepat", "liar")

/** A palette for each of three kinds of look, per profile: (accent, second accent, background top, background bottom). */
private val Palettes: Map<KProfile, List<List<Long>>> =
    mapOf(
        KProfile.DARK to listOf(
            listOf(0xFF61AFEF, 0xFFFF4D8D, 0xFF070A12, 0xFF10172A),
            listOf(0xFF7EE787, 0xFFFFA657, 0xFF06100C, 0xFF0F1E18),
            listOf(0xFFD2A8FF, 0xFF79C0FF, 0xFF0B0714, 0xFF1A1030),
        ),
        KProfile.STORY to listOf(
            listOf(0xFF0A84FF, 0xFFFF375F, 0xFF0B0B0F, 0xFF1A1020),
            listOf(0xFFFF9F0A, 0xFF30D158, 0xFF0F0B08, 0xFF22160C),
            listOf(0xFFBF5AF2, 0xFF64D2FF, 0xFF0A0A14, 0xFF1B1530),
        ),
        KProfile.CALM to listOf(
            listOf(0xFFFFB38A, 0xFFFF7A9C, 0xFF2B1B3D, 0xFFF2874B),
            listOf(0xFF9BD7FF, 0xFFB69CFF, 0xFF1E2A4A, 0xFFF4A582),
            listOf(0xFFFFD6A5, 0xFFE59CFF, 0xFF33263B, 0xFFE8A0BF),
        ),
        KProfile.ENERGY to listOf(
            listOf(0xFFFF3B30, 0xFFFFD60A, 0xFF120405, 0xFF3B0A0F),
            listOf(0xFFFF2D55, 0xFF0A84FF, 0xFF08040F, 0xFF2A0B2E),
            listOf(0xFFFFCC00, 0xFFFF3B30, 0xFF0D0A02, 0xFF2E2208),
        ),
    )

/** How often each scene comes in a song of each profile (a part whose words call for a scene gets that scene's weight raised). */
private val Weights: Map<KProfile, Map<KScene, Int>> =
    mapOf(
        KProfile.DARK to mapOf(KScene.IDE to 6, KScene.STACK to 2, KScene.FLIP to 2, KScene.NIGHT to 2, KScene.FOCUS to 1, KScene.POP to 1, KScene.NOTES to 1),
        KProfile.STORY to mapOf(KScene.NOTES to 3, KScene.SEARCH to 3, KScene.POP to 3, KScene.PAPER to 2, KScene.FLIP to 2, KScene.FOCUS to 2, KScene.STACK to 1, KScene.SCRIPT to 1),
        KProfile.CALM to mapOf(KScene.SCRIPT to 4, KScene.DOC to 3, KScene.FOCUS to 3, KScene.NIGHT to 2, KScene.NOTES to 2, KScene.SEARCH to 1),
        KProfile.ENERGY to mapOf(KScene.FLIP to 4, KScene.PAPER to 3, KScene.STACK to 3, KScene.POP to 2, KScene.IDE to 1, KScene.SEARCH to 1, KScene.FOCUS to 1),
    )

/** Words that call for each scene. */
private val SceneWords: Map<KScene, List<String>> =
    mapOf(
        KScene.IDE to listOf("code", "error", "regret", "should", "shouldve", "wouldve", "function", "return", "if", "else", "never", "null", "delete", "true", "false", "loop", "kode", "salah", "hapus"),
        KScene.SEARCH to listOf("why", "what", "how", "who", "where", "search", "google", "find", "look", "ask", "cari", "kenapa", "mengapa", "apa", "siapa", "bagaimana", "gimana", "dimana"),
        KScene.NOTES to listOf("write", "wrote", "written", "letter", "remember", "forget", "memory", "diary", "story", "tulis", "surat", "ingat", "lupa", "kenang", "cerita"),
        KScene.POP to listOf("say", "said", "tell", "told", "talk", "call", "hey", "hello", "please", "yes", "bilang", "kata", "telepon", "halo", "hai", "iya"),
        KScene.PAPER to listOf("paper", "page", "red", "rose", "blood", "kertas", "merah", "mawar", "darah"),
        KScene.FLIP to listOf("never", "always", "forever", "now", "run", "fall", "break", "nothing", "everything", "selalu", "sekarang", "jatuh", "lari", "patah"),
        KScene.SCRIPT to listOf("love", "dream", "sky", "star", "stars", "moon", "heaven", "kiss", "christmas", "cinta", "mimpi", "langit", "bintang", "bulan", "surga"),
        KScene.STACK to listOf("only", "every", "nobody", "everyone", "hanya", "semua", "setiap", "jangan"),
        KScene.NIGHT to listOf("rain", "night", "alone", "lonely", "cry", "tears", "dark", "sleep", "hujan", "malam", "sendiri", "sepi", "tangis", "gelap", "tidur"),
        KScene.DOC to listOf("rose", "roses", "flower", "flowers", "bloom", "petal", "garden", "dress", "mawar", "bunga", "taman", "mekar"),
    )

/** Reads a song into its profile and its look. The same song always gives the same theme. */
internal fun themeOf(lines: List<SkyLine>, song: SongTag): KTheme {
    val tokens = lines.flatMap { l -> l.units.map { wordKey(it.text) } }.filter { it.isNotEmpty() }
    val titleTokens = (song.title + " " + song.artist).split(' ').map { wordKey(it) }.filter { it.isNotEmpty() }
    fun score(keys: List<String>): Float {
        val inWords = tokens.count { t -> keys.any { hit(t, it) } }
        val inTitle = titleTokens.count { t -> keys.any { hit(t, it) } }
        return (inWords + 3 * inTitle) * 10f / max(8, tokens.size)
    }
    val span = max(1f, (lines.last().endMs - lines.first().startMs) / 1000f)
    val rate = tokens.size / span
    var dark = score(DarkWords)
    var calm = score(CalmWords)
    var energy = score(EnergyWords)
    // the pace of the words: sung fast, a song leans fierce; sung slowly, tender
    if (rate > 3.2f) energy += 2f
    if (rate < 1.7f) calm += 1.5f
    val story = 1.1f
    val profile =
        when (maxOf(dark, calm, energy, story)) {
            dark -> KProfile.DARK
            energy -> KProfile.ENERGY
            calm -> KProfile.CALM
            else -> KProfile.STORY
        }
    val seed = abs((song.title + "|" + song.artist).hashCode())
    val p = Palettes.getValue(profile)[seed % 3]
    val feel = feelOf(lines)
    val (pace, power, tilt) =
        when (profile) {
            KProfile.DARK -> Triple(feel.pace * 1.0f, feel.energy * 1.0f, 1.0f)
            KProfile.STORY -> Triple(feel.pace * 1.0f, feel.energy * 0.9f, 0.85f)
            KProfile.CALM -> Triple(feel.pace * 0.7f, feel.energy * 0.45f, 0.4f)
            KProfile.ENERGY -> Triple(feel.pace * 1.25f, feel.energy * 1.25f, 1.2f)
        }
    val (lines4, ms, transition) =
        when (profile) {
            KProfile.DARK -> Triple(4, 12_000L, 420L)
            KProfile.STORY -> Triple(3, 9_000L, 520L)
            KProfile.CALM -> Triple(5, 16_000L, 950L)
            KProfile.ENERGY -> Triple(3, 8_000L, 380L)
        }
    return KTheme(
        profile = profile,
        seed = seed,
        accent = Color(p[0]),
        accent2 = Color(p[1]),
        bg = Color(p[2]),
        bg2 = Color(p[3]),
        pace = pace.coerceIn(0.5f, 1.6f),
        energy = power.coerceIn(0.3f, 1.6f),
        tilt = tilt,
        transitionMs = transition,
        sceneLines = lines4,
        sceneMs = (ms / feel.pace.coerceAtLeast(0.7f)).toLong(),
        weights = Weights.getValue(profile),
    )
}

/** The lines cut into parts, each a scene. */
private fun kineticCuts(lines: List<SkyLine>, theme: KTheme): List<IntRange> {
    val out = ArrayList<IntRange>()
    var from = 0
    for (i in 1..lines.size) {
        if (i == lines.size || i - from >= theme.sceneLines || lines[i].startMs - lines[from].startMs >= theme.sceneMs) {
            out += from until i
            from = i
        }
    }
    return out
}

/** The scene, the colours and the key word of one part. */
private class KPlan(val scene: KScene, val accent: Color, val accent2: Color, val keyword: String?)

/**
 * The scene for each part: drawn by chance from the song's profile (the chance is the song's own, so it is always the same one),
 * each scene's weight raised by what the words of the part call for, never the same as the part before and, if it can be helped, not
 * the one before that either.
 */
private fun kineticPlans(lines: List<SkyLine>, cuts: List<IntRange>, theme: KTheme): List<KPlan> {
    val out = ArrayList<KPlan>()
    cuts.forEachIndexed { k, r ->
        val tokens = r.flatMap { i -> lines[i].units.map { u -> wordKey(u.text) } }.filter { it.isNotEmpty() }
        val hits = SceneWords.mapValues { (_, keys) -> tokens.count { t -> keys.any { hit(t, it) } } }
        // a question calls for the search bar
        val asks = r.count { lines[it].units.lastOrNull()?.text?.endsWith("?") == true }
        val raised = theme.weights.mapValues { (s, w) -> w + 4 * (hits[s] ?: 0) + if (s == KScene.SEARCH) 4 * asks else 0 }
        val recent = out.takeLast(2).map { it.scene }
        val pool = raised.filter { it.key != recent.lastOrNull() }.ifEmpty { raised }.let { p -> p.filter { it.key !in recent }.ifEmpty { p } }
        val rnd = Random(theme.seed * 31 + k * 7919)
        var x = rnd.nextInt(max(1, pool.values.sum()))
        var scene = pool.keys.first()
        for ((s, w) in pool) {
            x -= w
            if (x < 0) {
                scene = s
                break
            }
        }
        val keyword = tokens.firstOrNull { t -> SceneWords[scene].orEmpty().any { hit(t, it) } } ?: tokens.filter { it.length >= 5 }.maxByOrNull { it.length }
        val warm = tokens.any { t -> listOf("love", "heart", "cinta", "sayang", "kiss").any { hit(t, it) } }
        val accent = if (warm && theme.profile != KProfile.DARK) Color(0xFFFF4D6D) else if (k % 2 == 0) theme.accent else theme.accent2
        out += KPlan(scene, accent, if (k % 2 == 0) theme.accent2 else theme.accent, keyword)
    }
    return out
}

/** The lyrics page of Kinetic Lyric Styles. */
@Composable
internal fun KineticLyrics(lines: List<SkyLine>, clock: State<Long>, song: SongTag, modifier: Modifier = Modifier) {
    val theme = remember(lines, song) { themeOf(lines, song) }
    val cuts = remember(lines, theme) { kineticCuts(lines, theme) }
    val plans = remember(lines, cuts, theme) { kineticPlans(lines, cuts, theme) }
    val now = clock.value
    // before the first line, when the song has some lead-in, the title card; after it, the part whose lines have begun
    val intro = lines.first().startMs >= 2_500L
    val current = cuts.indexOfLast { lines[it.first].startMs <= now }.let { if (it < 0 && intro) -1 else it.coerceAtLeast(0) }
    val sceneStart = if (current >= 0) lines[cuts[current].first].startMs else 0L
    // how far the change into this part has got (0 as it begins, 1 when it is done), from the clock: the part before is still there until then
    val p = if (current >= 0) ((now - sceneStart) / theme.transitionMs.toFloat()).coerceIn(0f, 1f) else 1f
    Box(modifier.background(Color.Black).cameraRig(now, now - sceneStart, lineKick(lines, now), theme.pace, theme.energy)) {
        if (current < 0) {
            TitleLyrics(song, clock, Modifier.fillMaxSize())
        } else {
            if (current >= 1 && p < 1f) {
                KineticPart(current - 1, lines, cuts, plans, theme, clock, song, phase = p, leaving = true)
            }
            KineticPart(current, lines, cuts, plans, theme, clock, song, phase = p, leaving = false)
            if (theme.profile == KProfile.ENERGY || theme.profile == KProfile.DARK) StreakOverlay(now - sceneStart, plans[current].accent, Modifier.fillMaxSize())
        }
    }
}

/** One part, with the way the song changes scenes: flipping over in 3D (story, fierce), sliding in turned (dark), or dissolving (calm). */
@Composable
private fun KineticPart(k: Int, lines: List<SkyLine>, cuts: List<IntRange>, plans: List<KPlan>, theme: KTheme, clock: State<Long>, song: SongTag, phase: Float, leaving: Boolean) {
    val range = cuts.getOrNull(k) ?: return
    val part = lines.subList(range.first, range.last + 1)
    val plan = plans[k]
    val e = phase * phase * (3f - 2f * phase)
    val maxBlur = when (theme.profile) { KProfile.CALM -> 3f; KProfile.STORY -> 10f; else -> 12f }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            cameraDistance = 16f * density
            when (theme.profile) {
                KProfile.STORY, KProfile.ENERGY -> {
                    rotationX = if (leaving) 70f * e else -70f * (1f - e)
                    alpha = if (leaving) 1f - e else e
                }
                KProfile.DARK -> {
                    translationX = if (leaving) -e * size.width * 0.35f else (1f - e) * size.width * 0.35f
                    rotationY = if (leaving) 25f * e else -25f * (1f - e)
                    alpha = if (leaving) 1f - e else 0.3f + 0.7f * e
                }
                KProfile.CALM -> {
                    alpha = if (leaving) 1f - e else e
                    val s = if (leaving) 1f else 0.98f + 0.02f * e
                    scaleX = s
                    scaleY = s
                }
            }
        }.softBlur((maxBlur * (if (leaving) e else 1f - e)).dp),
    ) {
        val full = Modifier.fillMaxSize()
        when (plan.scene) {
            KScene.IDE -> IdeLyrics(part, clock, song, theme, plan.accent, full)
            KScene.SEARCH -> SearchLyrics(part, clock, theme, plan.accent, full)
            KScene.NOTES -> NotesLyrics(part, clock, full)
            KScene.POP -> PhrasePopLyrics(part, clock, full, plan.accent)
            KScene.PAPER -> PaperLyrics(part, clock, theme, plan.accent, full)
            KScene.FLIP -> FlipLyrics(part, clock, theme, plan.accent, plan.keyword, full)
            KScene.SCRIPT -> ScriptLyrics(part, clock, theme, plan.accent, full)
            KScene.FOCUS -> FocusLyrics(part, clock, full, plan.accent, plan.keyword)
            KScene.STACK -> StackLyrics(part, clock, full, plan.accent)
            KScene.NIGHT -> NightLyrics(part, clock, song, full, plan.accent)
            KScene.DOC -> DocLyrics(part, clock, full, plan.accent, plan.keyword)
        }
    }
}
