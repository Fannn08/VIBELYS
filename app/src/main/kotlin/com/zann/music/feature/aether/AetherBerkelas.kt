// BERKELAS: the lyrics moving through the places a phone shows words in (a code editor, a note, a player card, a calendar,
// a chat, a lock screen, the night sky), changing scene as the song goes on, each word coming in as it is sung.
package com.zann.music.feature.aether

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.zann.music.feature.aether.kit.Sans
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

private enum class Scene { CODE, NOTES, CARD, CALENDAR, CHAT, LOCK, SKY, DOC, ICON, WIDGET, FIGURE, FOCUS, STACK, POP, NIGHT }

/** The order the scenes come in (the same for every song, so a song always plays through the same places). */
private val Order = listOf(Scene.CODE, Scene.FOCUS, Scene.NOTES, Scene.CARD, Scene.POP, Scene.ICON, Scene.STACK, Scene.WIDGET, Scene.NIGHT, Scene.CALENDAR, Scene.CHAT, Scene.FIGURE, Scene.DOC, Scene.LOCK, Scene.SKY)

/** Words that call for each big sign (the sign with the most of them in a part is the one drawn). */
private val GlyphKeys: List<Pair<Glyph, List<String>>> =
    listOf(
        Glyph.BROKEN to listOf("broken", "hurt", "goodbye", "pain", "leave", "left", "lost", "patah", "luka", "sakit", "pergi", "hilang", "tinggal"),
        Glyph.HEART to listOf("love", "heart", "kiss", "darling", "baby", "cinta", "sayang", "hati", "rindu", "peluk", "kasih"),
        Glyph.DROP to listOf("cry", "tears", "rain", "drown", "sad", "sadness", "hujan", "tangis", "sedih", "tenggelam"),
        Glyph.FLAME to listOf("fire", "burn", "hot", "anger", "angry", "flame", "api", "bakar", "marah", "panas", "membara"),
        Glyph.MOON to listOf("night", "moon", "dream", "sky", "star", "stars", "malam", "mimpi", "langit", "bintang", "bulan"),
    )

/** Words that bring each place to mind (English and Indonesian); a word matches by its start when it is 4 letters or more. */
private val Words: Map<Scene, List<String>> =
    mapOf(
        Scene.CHAT to listOf("say", "said", "tell", "told", "talk", "call", "phone", "text", "message", "hello", "whisper", "answer", "listen", "ask", "bilang", "kata", "telepon", "telpon", "pesan", "ngomong", "panggil", "jawab", "dengar", "tanya", "bisik"),
        Scene.CODE to listOf("code", "error", "system", "loop", "break", "fix", "never", "always", "delete", "reset", "true", "false", "kode", "hapus", "ulang", "salah", "mesin"),
        Scene.NOTES to listOf("write", "wrote", "written", "letter", "paper", "page", "remember", "forget", "memory", "diary", "pen", "story", "tulis", "surat", "kenang", "ingat", "lupa", "kertas", "cerita", "kisah", "kenangan"),
        Scene.CARD to listOf("song", "sing", "music", "dance", "melody", "beat", "rhythm", "radio", "vinyl", "play", "lagu", "nyanyi", "musik", "dansa", "irama", "putar", "nada"),
        Scene.CALENDAR to listOf("day", "today", "tomorrow", "yesterday", "week", "month", "year", "time", "date", "forever", "january", "february", "march", "april", "june", "july", "august", "september", "october", "november", "december", "monday", "friday", "sunday", "hari", "besok", "kemarin", "minggu", "bulan", "tahun", "waktu", "selamanya", "senin", "jumat"),
        Scene.LOCK to listOf("alone", "lonely", "empty", "quiet", "door", "home", "wait", "still", "silent", "sendiri", "sepi", "kosong", "pulang", "rumah", "menunggu", "tunggu", "sunyi", "diam", "sunyi"),
        Scene.SKY to listOf("star", "stars", "sky", "moon", "night", "dream", "light", "sun", "heaven", "universe", "space", "fly", "bintang", "langit", "bulan", "malam", "mimpi", "cahaya", "surga", "terbang", "angkasa"),
        Scene.DOC to listOf("rose", "roses", "red", "flower", "flowers", "bloom", "petal", "garden", "dress", "wine", "perfect", "house", "mawar", "merah", "bunga", "taman", "mekar", "gaun", "indah", "sempurna"),
        Scene.ICON to GlyphKeys.flatMap { it.second }.distinct(),
        Scene.STACK to listOf("never", "always", "only", "everything", "nothing", "forever", "every", "nobody", "everyone", "tidak", "selalu", "hanya", "semua", "selamanya", "setiap", "jangan"),
        Scene.NIGHT to listOf("rain", "night", "alone", "lonely", "tears", "cry", "dark", "sleep", "cold", "hujan", "malam", "sendiri", "sepi", "tangis", "gelap", "dingin", "sedih", "tidur"),
        Scene.POP to listOf("yes", "please", "hey", "oh", "iya", "tolong", "halo", "hai", "okay", "maybe"),
        Scene.WIDGET to listOf("less", "more", "focus", "know", "known", "wish", "need", "want", "maybe", "enough", "everything", "nothing", "tahu", "ingin", "butuh", "cukup", "semua", "tidak", "lebih", "kurang", "mungkin"),
        Scene.FIGURE to listOf("floor", "fall", "fell", "falling", "down", "drop", "tired", "sleep", "passed", "drunk", "collapse", "lying", "jatuh", "lantai", "tidur", "lelah", "rebah", "tumbang", "terjatuh", "capek", "mabuk", "pingsan"),
    )

/** What the words feel like, and the colour that goes with it. */
private val Moods: List<Pair<Color, List<String>>> =
    listOf(
        Color(0xFFFF4D6D) to listOf("love", "heart", "kiss", "darling", "baby", "cinta", "sayang", "hati", "rindu", "peluk", "kasih"),
        Color(0xFF6C8CFF) to listOf("cry", "tears", "rain", "pain", "hurt", "goodbye", "broken", "sad", "lonely", "hujan", "sedih", "luka", "sakit", "tangis", "pergi", "hilang", "patah"),
        Color(0xFFFF9F0A) to listOf("fire", "burn", "hot", "anger", "angry", "api", "bakar", "marah", "panas"),
        Color(0xFFB388FF) to listOf("night", "dream", "sky", "star", "stars", "moon", "malam", "mimpi", "langit", "bintang", "bulan"),
        Color(0xFF30D158) to listOf("green", "spring", "grow", "free", "alive", "hijau", "tumbuh", "bebas", "hidup"),
    )

private fun hit(token: String, key: String) = token == key || (key.length >= 4 && token.startsWith(key))

/** The scene for a stretch of lines, the colour of what it says, the word that carries it (shown large where a scene has room for one), and the sign for it. */
private class Plan(val scene: Scene, val accent: Color, val keyword: String?, val glyph: Glyph)

private fun plan(lines: List<SkyLine>, cuts: List<IntRange>): List<Plan> {
    val out = ArrayList<Plan>()
    cuts.forEachIndexed { k, r ->
        val tokens = r.flatMap { i -> lines[i].units.map { u -> wordKey(u.text) } }.filter { it.isNotEmpty() }
        val prev = out.lastOrNull()?.scene
        val scores = Scene.entries.associateWith { sc -> tokens.count { t -> Words[sc].orEmpty().any { hit(t, it) } } }
        // the scene the words speak of most; when they speak of none (or of the one just shown), the next in the usual order
        val chosen = scores.entries.filter { it.value > 0 && it.key != prev }.sortedByDescending { it.value }.firstOrNull()?.key
            ?: Order.filter { it != prev }.let { it[k % it.size] }
        // talking parts alternate between bubbles going back and forth and phrases popping in
        val scene = if (chosen == Scene.CHAT && k % 2 == 1) Scene.POP else chosen
        val moodOf = Moods.maxByOrNull { (_, keys) -> tokens.count { t -> keys.any { hit(t, it) } } }?.takeIf { (_, keys) -> tokens.any { t -> keys.any { hit(t, it) } } }
        val glyphScores = GlyphKeys.map { (g, keys) -> g to tokens.count { t -> keys.any { hit(t, it) } } }
        val glyph = glyphScores.maxByOrNull { it.second }?.takeIf { it.second > 0 }?.first ?: Glyph.entries[k % Glyph.entries.size]
        // the word of the part: the one the scene is about; else the one the mood is about; else the longest word
        val keyword = tokens.firstOrNull { t -> Words[scene].orEmpty().any { hit(t, it) } }
            ?: moodOf?.second?.let { keys -> tokens.firstOrNull { t -> keys.any { hit(t, it) } } }
            ?: tokens.filter { it.length >= 5 }.maxByOrNull { it.length }
        val red = Color(0xFFE0245E)
        out += Plan(scene, moodOf?.first ?: if (scene == Scene.DOC) red else Color(0xFF0A84FF), keyword, glyph)
    }
    return out
}

/** The lines cut into scenes: a scene lasts about this long, or this many lines, whichever comes first. */
private const val SCENE_MS = 11_000L
private const val SCENE_LINES = 4

private fun scenes(lines: List<SkyLine>, sceneMs: Long): List<IntRange> {
    val out = ArrayList<IntRange>()
    var from = 0
    for (i in 1..lines.size) {
        if (i == lines.size || i - from >= SCENE_LINES || lines[i].startMs - lines[from].startMs >= sceneMs) {
            out += from until i
            from = i
        }
    }
    return out
}

/** The lyrics page of BERKELAS: one scene at a time, the next coming in over it (fading and growing) when its lines begin. */
@Composable
internal fun BerkelasLyrics(lines: List<SkyLine>, position: State<Long>, clock: State<Long>, playing: Boolean, song: SongTag, modifier: Modifier = Modifier) {
    // how the song feels (its pace, its weight) sets how long a scene lasts and how the camera moves in it
    val feel = remember(lines) { feelOf(lines) }
    val cuts = remember(lines) { scenes(lines, (SCENE_MS / feel.pace).toLong()) }
    val plans = remember(lines, cuts) { plan(lines, cuts) }
    val now = clock.value
    // before the first line, when the song has some lead-in, the title card; after it, the scene whose lines have begun
    val intro = lines.first().startMs >= 2_500L
    val current = cuts.indexOfLast { lines[it.first].startMs <= now }.let { if (it < 0 && intro) -1 else it.coerceAtLeast(0) }
    val sceneStart = if (current >= 0) lines[cuts[current].first].startMs else 0L
    Box(modifier) {
    AnimatedContent(
        targetState = current,
        modifier = Modifier.fillMaxSize().cameraRig(now, now - sceneStart, lineKick(lines, now), feel.pace, feel.energy),
        transitionSpec = {
            (fadeIn(tween(520)) + scaleIn(tween(620), initialScale = 0.9f) + slideInVertically(tween(620)) { it / 14 }) togetherWith
                (fadeOut(tween(360)) + scaleOut(tween(480), targetScale = 1.08f))
        },
        label = "scene",
    ) { k ->
        if (k < 0) {
            TitleLyrics(song, clock, Modifier.fillMaxSize())
            return@AnimatedContent
        }
        val range = cuts.getOrNull(k) ?: return@AnimatedContent
        val part = lines.subList(range.first, range.last + 1)
        val plan = plans[k]
        when (plan.scene) {
            Scene.CODE -> CodeTypingLyrics(part, clock, song, Modifier.fillMaxSize(), plan.accent)
            Scene.FOCUS -> FocusLyrics(part, clock, Modifier.fillMaxSize(), plan.accent, plan.keyword)
            Scene.STACK -> StackLyrics(part, clock, Modifier.fillMaxSize(), plan.accent)
            Scene.POP -> PhrasePopLyrics(part, clock, Modifier.fillMaxSize(), plan.accent)
            Scene.NIGHT -> NightLyrics(part, clock, song, Modifier.fillMaxSize(), plan.accent)
            Scene.NOTES -> NotesLyrics(part, clock, Modifier.fillMaxSize())
            Scene.CARD -> CardLyrics(part, clock, song, Modifier.fillMaxSize(), plan.accent, plan.keyword)
            Scene.WIDGET -> WidgetLyrics(part, clock, song, Modifier.fillMaxSize(), plan.accent, plan.keyword)
            Scene.FIGURE -> FigureLyrics(part, clock, Modifier.fillMaxSize(), plan.accent, plan.keyword)
            Scene.DOC -> DocLyrics(part, clock, Modifier.fillMaxSize(), plan.accent, plan.keyword)
            Scene.ICON -> IconLyrics(part, clock, Modifier.fillMaxSize(), plan.accent, plan.keyword, plan.glyph)
            Scene.CALENDAR -> CalendarLyrics(part, clock, Modifier.fillMaxSize(), plan.accent, plan.keyword)
            Scene.CHAT -> ChatLyrics(part, clock, Modifier.fillMaxSize(), plan.accent)
            Scene.LOCK -> LockLyrics(part, clock, song, Modifier.fillMaxSize(), plan.accent)
            Scene.SKY -> LyricsSky(part, position, playing, Modifier.fillMaxSize())
        }
    }
    if (current >= 0) StreakOverlay(now - sceneStart, plans[current].accent, Modifier.fillMaxSize())
    }
}

/** A player card: the record turning, the song's name, bars moving to the beat of the clock, the line below it lighting up. */
@Composable
internal fun CardLyrics(lines: List<SkyLine>, clock: State<Long>, song: SongTag, modifier: Modifier = Modifier, accent: Color = Color(0xFFFF4D6D), keyword: String? = null) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val turn by rememberInfiniteTransition(label = "disc").animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart), label = "turn")
    Column(modifier.padding(horizontal = 24.dp).padding(top = 104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color(0xFF1C1C1E)).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(104.dp).graphicsLayer { rotationZ = turn }.clip(CircleShape).background(Color(0xFF050505)), contentAlignment = Alignment.Center) {
                AsyncImage(song.art, null, contentScale = ContentScale.Crop, modifier = Modifier.size(76.dp).clip(CircleShape))
                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF050505)))
            }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                BasicText(song.title, maxLines = 1, style = TextStyle(color = Color.White, fontSize = 19.sp, fontFamily = Sans, fontWeight = FontWeight.W700))
                BasicText(song.artist, maxLines = 1, style = TextStyle(color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp, fontFamily = Sans))
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.height(36.dp)) {
                    repeat(16) { i ->
                        val h = 6f + 28f * abs(sin(now / 210f + i * 0.85f))
                        Box(Modifier.width(4.dp).height(h.dp).clip(RoundedCornerShape(2.dp)).background(accent))
                    }
                }
            }
        }
        Spacer(Modifier.height(34.dp))
        if (cur >= 0) {
            BasicText(
                sung(lines[cur], now, Color.White, current = Color.White, ahead = Color.White.copy(alpha = 0.25f), emphasis = keyword, emColor = accent),
                modifier = Modifier.fillMaxWidth(),
                style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = 31.sp, lineHeight = 40.sp),
            )
        }
    }
}

/** A calendar event: the line is the event's title, the words turning from grey to dark, the one being sung in blue. */
@Composable
internal fun CalendarLyrics(lines: List<SkyLine>, clock: State<Long>, modifier: Modifier = Modifier, accent: Color = Color(0xFF0A84FF), keyword: String? = null) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val date = remember { SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date()) }
    val blue = accent
    // the word that carries what the scene says, large behind the title; else the word being sung
    val big = keyword?.replaceFirstChar { it.uppercase() } ?: if (cur >= 0) lines[cur].units.lastOrNull { it.startMs <= now }?.text.orEmpty() else ""
    Box(modifier.padding(horizontal = 22.dp).padding(top = 120.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(blue))
                Spacer(Modifier.width(8.dp))
                BasicText("Going · Yes", style = TextStyle(color = Color(0xFF6E6E73), fontSize = 13.sp, fontFamily = Sans))
            }
            Spacer(Modifier.height(14.dp))
            if (cur >= 0) {
                BasicText(
                    sung(lines[cur], now, Color(0xFF1C1C1E), current = blue, ahead = Color(0xFFC7C7CC)),
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = 27.sp, lineHeight = 35.sp),
                )
            }
            Spacer(Modifier.height(12.dp))
            BasicText(big, maxLines = 1, style = TextStyle(color = blue.copy(alpha = 0.16f), fontSize = 54.sp, lineHeight = 58.sp, fontFamily = Sans, fontWeight = FontWeight.W700))
            Spacer(Modifier.height(10.dp))
            BasicText(date + " · All day", style = TextStyle(color = Color(0xFF6E6E73), fontSize = 14.sp, fontFamily = Sans))
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(blue).padding(horizontal = 22.dp, vertical = 9.dp)) { BasicText("Yes", style = TextStyle(color = Color.White, fontSize = 15.sp, fontFamily = Sans, fontWeight = FontWeight.W600)) }
                Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFF2F2F7)).padding(horizontal = 22.dp, vertical = 9.dp)) { BasicText("No", style = TextStyle(color = Color(0xFF1C1C1E), fontSize = 15.sp, fontFamily = Sans)) }
                Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFF2F2F7)).padding(horizontal = 22.dp, vertical = 9.dp)) { BasicText("Maybe", style = TextStyle(color = Color(0xFF1C1C1E), fontSize = 15.sp, fontFamily = Sans)) }
            }
        }
    }
}
