package com.zann.engine.lyrics.sources

import com.zann.engine.YouTubeMusic
import com.zann.engine.lyrics.LyricsHttp
import com.zann.engine.lyrics.LyricsSource

/** Every lyrics source Auvalys knows, ready to hand to [com.zann.engine.lyrics.LyricsFinder]. */
object LyricsSources {
    fun all(http: LyricsHttp, youtube: YouTubeMusic): List<LyricsSource> =
        listOf(
            BetterLyricsSource(http),
            BiniLyricsSource(http),
            LrcRedSource(http),
            LrcLibSource(http),
            SimpMusicSource(http),
            UnisonSource(http),
            KuGouSource(http),
            PaxsenixSource(http),
            LyricsPlusSource(http),
            ZemerSource(http),
            YouTubeSubtitlesSource(youtube, http),
            YouTubeMusicLyricsSource(youtube),
        )
}
