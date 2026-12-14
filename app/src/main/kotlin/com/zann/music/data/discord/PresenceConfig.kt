package com.zann.music.data.discord

/** How the rotating artwork turns: one full turn every [secondsPerTurn], drawn at [fps]. */
data class SpinStyle(val secondsPerTurn: Int, val fps: Int)

/** What a status picture shows. Discord shows the big one as a square and the small one as a circle. */
enum class PresenceImage(val forLargeImage: Boolean) {
    OFF(false),
    ARTWORK(true),
    ARTIST(true),
    APP_LOGO(true),
    SPINNING_ARTIST(false),
    SPINNING_ARTWORK(false),
    /** a picture picked from the phone, put on a free host for Discord like the rotating ones */
    CUSTOM(true),
    ;

    val isRotating: Boolean get() = this == SPINNING_ARTIST || this == SPINNING_ARTWORK

    /** The picture is the artist's photo (still or turning), which has to be looked up for the playing song. */
    val usesArtist: Boolean get() = this == ARTIST || this == SPINNING_ARTIST

    companion object {
        val ForLarge = entries.filter { it.forLargeImage }
        val ForSmall = entries
    }
}

/** What a status button opens. */
enum class PresenceButtonTarget { NONE, SONG, VIBELYS }

/** Where a button takes whoever presses it, and the words on it. */
data class PresenceButton(val text: String, val target: PresenceButtonTarget)

/** The words the person can drop into any status line or button, and Discord's length rules. */
object PresenceText {
    const val AppName = "VIBELYS"

    /** the placeholder, and what it means, in the order the Discord page lists them */
    val Placeholders = listOf("{name}", "{artist}", "{album}", "{app}")

    fun fill(template: String, title: String, artist: String, album: String): String = template
        .replace("{name}", title)
        .replace("{artist}", artist)
        .replace("{album}", album)
        .replace("{app}", AppName)

    /**
     * A filled-in line as Discord takes it: null when there is nothing left to show (so the line is left off),
     * padded when it is one letter (Discord turns those down), cut at Discord's limit.
     */
    fun line(template: String, title: String, artist: String, album: String, maxLength: Int = 128): String? {
        val text = fill(template, title, artist, album).trim().replace(Whitespace, " ")
        return when {
            text.isEmpty() -> null
            text.length == 1 -> text + Blank
            text.length > maxLength -> text.take(maxLength - 1).trimEnd() + "…"
            else -> text
        }
    }

    private val Whitespace = Regex("\\s+")

    /** an empty-looking character that still counts as one, for Discord's two-letter minimum */
    private const val Blank = "⠀"
}

object PresenceImages {
    // bump with the folder name in assets/discord: Discord keeps its own copy of each address
    private const val AssetsBase = "https://raw.githubusercontent.com/Fannn08/VIBELYS/main/assets/discord/v2"

    const val LogoUrl = "$AssetsBase/zlys.png"

    /** a local file or content:// cover can not be fetched by Discord */
    fun isWebImage(url: String) = url.startsWith("https://") || url.startsWith("http://")

    /** YouTube and Google hand out small thumbnails; Discord shows the big picture at up to 240px. */
    fun sized(url: String, size: Int = 512): String {
        if (!isWebImage(url)) return url
        return when {
            url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
                url.replace(Regex("=w\\d+-h\\d+[^?]*$"), "=w$size-h$size-l90-rj")
            url.contains("sndcdn.com") -> url.replace("-large.", "-t500x500.")
            else -> url
        }
    }
}
