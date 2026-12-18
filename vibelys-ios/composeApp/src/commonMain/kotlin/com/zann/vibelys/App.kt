package com.zann.vibelys

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.zann.engine.YouTubeMusic
import com.zann.engine.net.BrowserAgents
import com.zann.engine.net.InnerTube
import io.ktor.client.HttpClient

private const val ChromeAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

/**
 * Stage 3 of VIBELYS on iPhone: search (YouTube Music, with the engine of the Android app), playing the song found (AAC audio from
 * the Apple clients of YouTube, through AVPlayer), time-synced lyrics from LRCLIB in the six lyric styles, and playlists kept on the phone.
 */
@Composable
fun App(player: SongPlayer, client: HttpClient, store: KeyValueStore) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        val scope = rememberCoroutineScope()
        val ctrl =
            remember {
                BrowserAgents.source = { name -> if (name == BrowserAgents.CHROME_140 || name == BrowserAgents.CHROME_142) ChromeAgent else null }
                Controller(player, YouTubeMusic(InnerTube(client)), LyricsApi(client), PlaylistStore(store), scope)
            }
        val clock = rememberSongClock(player, 180_000L)
        var tab by remember { mutableStateOf(0) }
        var addTarget by remember { mutableStateOf<Song?>(null) }

        DisposableEffect(player) { onDispose { player.release() } }

        Box(Modifier.fillMaxSize().background(Color.Black).safeContentPadding()) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        0 -> SearchScreen(ctrl) { addTarget = it }
                        1 -> PlaylistsScreen(ctrl)
                        else -> NowPlayingScreen(ctrl, clock)
                    }
                }
                if (tab != 2) MiniBar(ctrl, clock) { tab = 2 }
                TabBar(tab) { tab = it }
            }
            addTarget?.let { song -> AddToPlaylistSheet(ctrl, song) { addTarget = null } }
        }
    }
}
