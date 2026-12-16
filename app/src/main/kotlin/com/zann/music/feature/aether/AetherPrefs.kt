package com.zann.music.feature.aether

import com.zann.music.core.settings.Pref

/** Which full player the app shows: VIBELYS's own, or the AETHER one (dial and lyrics sky). Chosen in Pengaturan > Tampilan. */
enum class PlayerStyle { VIBELYS, AETHER }

/** Which lyrics view opens from the player: VIBELYS's lyrics, or the AETHER lyrics sky. Independent of [PlayerStyle]. */
enum class LyricsView { VIBELYS, AETHER }

object AetherPrefs {
    /** Key name is permanent. */
    val LyricsView = Pref.enum("lyrics_view_style", com.zann.music.feature.aether.LyricsView.VIBELYS)


    /** Key name is permanent. */
    val Style = Pref.enum("player_style", PlayerStyle.VIBELYS)
}
