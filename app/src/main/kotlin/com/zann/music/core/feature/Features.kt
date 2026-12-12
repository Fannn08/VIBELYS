package com.zann.music.core.feature

/**
 * Every feature of the app. Add your feature object here (one line); the order matters for audio processors and for
 * Home sections.
 */
object Features {
    val all: List<Feature> by lazy {
        listOf<Feature>(
            // feature objects are listed here
            com.zann.music.feature.performance.PerfFeature,
            com.zann.music.feature.library.LibraryFeature,
            com.zann.music.feature.account.AccountFeature,
            com.zann.music.feature.explore.ExploreFeature,
            com.zann.music.ui.screens.home.HomeFeature,
            com.zann.music.ui.screens.pages.PagesFeature,
            com.zann.music.feature.podcasts.PodcastsFeature,
            com.zann.music.feature.you.YouFeature,
            com.zann.music.feature.sound.SoundFeature,
            com.zann.music.feature.playback.PlaybackFeature,
            com.zann.music.feature.spotify.SpotifyFeature,
            com.zann.music.feature.canvas.CanvasFeature,
            com.zann.music.feature.ambient.AmbientFeature,
            com.zann.music.feature.imports.ImportsFeature,
            com.zann.music.feature.sync.SyncFeature,
            com.zann.music.feature.appearance.AppearanceFeature,
            com.zann.music.feature.about.AboutFeature,
            com.zann.music.feature.about.CrashFeature,
            com.zann.music.feature.poster.PosterFeature,
            com.zann.music.feature.share.ShareFeature,
            com.zann.music.feature.widget.WidgetFeature,
            com.zann.music.feature.recognition.RecognitionFeature,
            com.zann.music.feature.update.UpdateFeature,
            com.zann.music.feature.lyrics.LyricsFeature,
            com.zann.music.feature.chord.ChordFeature,
            com.zann.music.feature.island.IslandFeature,
            com.zann.music.feature.lockscreen.LockScreenFeature,
            // Titik Temu dan Dengar Bersama (server VIBELYS) tidak didaftarkan lagi; kodenya dibuang di tahap 3
            com.zann.music.feature.account.vibelys.VibelysAccountFeature,
            com.zann.music.feature.vsocial.VsFeature,
            com.zann.music.feature.discord.DiscordFeature,
            com.zann.music.feature.seal.SealFeature,
        )
    }

    fun settingsPages(): List<SettingsPage> = all.flatMap { it.settingsPages() }.sortedWith(compareBy({ it.group.ordinal }, { it.order }))

    fun screen(id: String): FeatureScreen? = all.firstNotNullOfOrNull { it.screens()[id] }

    fun playerActions(): List<PlayerAction> = all.flatMap { it.playerActions() }

    fun playerPlugins(): List<PlayerPlugin> = all.mapNotNull { it.playerPlugin() }

    fun homeSections(): List<HomeSection> = all.flatMap { it.homeSections() }
}
