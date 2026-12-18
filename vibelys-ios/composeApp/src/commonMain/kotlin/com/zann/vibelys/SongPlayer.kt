package com.zann.vibelys

/**
 * What the screen needs from a music player, with no word of any platform in it. On the iPhone it is [IosSongPlayer] (AVPlayer);
 * the next stage's sources (search, playlists) only have to call [load] with something else.
 */
interface SongPlayer {
    /** Where the music is now, in milliseconds (0 until a song is loaded). */
    val positionMs: Long

    /** How long the song is, in milliseconds (0 until the player knows). */
    val durationMs: Long

    /** True while the music is sounding or about to. */
    val playing: Boolean

    /** [source] is either a web address (starts with "http") or the name of a file inside the app, such as "demo.wav". */
    fun load(source: String)

    fun play()

    fun pause()

    fun seekTo(ms: Long)

    fun release()
}
