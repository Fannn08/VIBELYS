package com.zann.music.feature.aether

import com.zann.music.core.settings.Pref

/** Which full player the app shows: VIBELYS's own, or the AETHER one (dial and lyrics sky). Chosen in Pengaturan > Tampilan. */
enum class PlayerStyle { VIBELYS, AETHER }

/** Which lyrics view opens from the player: VIBELYS's lyrics, the AETHER lyrics sky, BERKELAS (the lyrics moving through many looks), or Kinetic Lyric Styles (six kinetic styles that follow the song's mood). Independent of [PlayerStyle]. */
enum class LyricsView { VIBELYS, AETHER, BERKELAS, KINETIC }

object AetherPrefs {

    /** Key name is permanent. */
    val LyricsView = Pref.enum("lyrics_view_style", com.zann.music.feature.aether.LyricsView.VIBELYS)


    /** Key name is permanent. */
    val Style = Pref.enum("player_style", PlayerStyle.VIBELYS)
}
