package com.zann.music.feature.discord

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.zann.music.AppGraph
import com.zann.music.R
import com.zann.music.core.SecureBox
import com.zann.music.core.feature.Feature
import com.zann.music.core.feature.FeatureScreen
import com.zann.music.core.feature.PlayerPlugin
import com.zann.music.core.feature.ScreenScope
import com.zann.music.core.feature.SettingsGroup
import com.zann.music.core.feature.SettingsPage
import com.zann.music.data.discord.DiscordAccount
import com.zann.music.data.discord.DiscordAuthState
import com.zann.music.data.discord.DiscordPresence
import com.zann.music.data.discord.PresenceTrack
import com.zann.music.data.settings.DiscordActivityKind
import com.zann.music.data.settings.DiscordOnlineStatus
import com.zann.music.data.settings.SettingsRepository
import com.zann.music.playback.EXTRA_ARTIST_ID
import com.zann.music.playback.EXTRA_ARTIST_IDS
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.nav.Route
import com.zann.music.ui.settings.SettingsCard
import com.zann.music.ui.settings.SettingsRow
import com.zann.music.ui.settings.SettingsSection
import com.zann.music.ui.theme.LocalPalette

object DiscordFeature : Feature {
    override val id = "discord"
    private const val SCREEN = "vibelys_discord"

    override fun onAppStart(context: Context, graph: AppGraph) {
        SecureBox.init(context)
        SettingsRepository.init(context)
        DiscordAccount.init(context)
    }

    override fun playerPlugin(): PlayerPlugin = object : PlayerPlugin {
        override fun onPlayerCreated(context: Context, graph: AppGraph, player: ExoPlayer) {
            player.addListener(object : Player.Listener {
                override fun onEvents(p: Player, events: Player.Events) {
                    if (events.containsAny(
                            Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                            Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_MEDIA_METADATA_CHANGED, Player.EVENT_POSITION_DISCONTINUITY,
                        )
                    ) DiscordPresence.update(trackOf(p))
                }
            })
        }

        override fun onPlayerReleased() = DiscordPresence.stop()
    }

    private fun trackOf(p: Player): PresenceTrack? {
        val item = p.currentMediaItem ?: return null
        if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) return null
        val m = p.mediaMetadata
        val title = m.title?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val start = System.currentTimeMillis() - p.currentPosition.coerceAtLeast(0L)
        // the first artist's YouTube Music id, for the artist's photo ("Foto artis" in the status pictures)
        val extras = item.mediaMetadata.extras
        val artistId =
            extras?.getString(EXTRA_ARTIST_ID)?.takeIf { it.isNotBlank() }
                ?: extras?.getString(EXTRA_ARTIST_IDS)?.split(',')?.firstOrNull { it.isNotBlank() }
        return PresenceTrack(
            title = title,
            artist = m.artist?.toString().orEmpty(),
            startedAt = start,
            endsAt = if (p.duration > 0) start + p.duration else 0L,
            album = m.albumTitle?.toString().orEmpty(),
            artworkUrl = m.artworkUri?.toString(),
            artistId = artistId,
            youtubeId = item.mediaId.takeIf { Regex("[A-Za-z0-9_-]{11}").matches(it) },
            paused = !p.playWhenReady,
        )
    }

    override fun screens(): Map<String, FeatureScreen> = mapOf(SCREEN to FeatureScreen { DiscordPage(it) })

    /** Pengaturan > Layanan > Integrasi (susunan VIBELYS 2.1.19). */
    @Composable
    private fun IntegrationsPage(screen: ScreenScope) {
        SettingsSection(R.string.settings_integrations) {
            SettingsCard {
                SettingsRow(
                    stringResource(R.string.dc_title),
                    subtitle = stringResource(if (SettingsRepository.current.discordPresence) R.string.integrations_on else R.string.integrations_off),
                    icon = AuIcons.Link,
                    onClick = { screen.open(Route.Feature(SCREEN)) },
                )
            }
        }
    }

    override fun settingsPages(): List<SettingsPage> = listOf(
        SettingsPage(
            id = "integrations",
            group = SettingsGroup.DATA,
            title = R.string.settings_integrations,
            icon = AuIcons.Link,
            order = 90,
            rows = listOf(R.string.dc_title),
        ) { s -> IntegrationsPage(s.screen) },
        SettingsPage(
            id = "discord",
            group = SettingsGroup.ACCOUNT,
            title = R.string.dc_title,
            icon = AuIcons.User,
            order = 30,
            rows = listOf(R.string.dc_title),
        ) { s ->
            Row(Modifier.fillMaxWidth().clickable { s.screen.open(Route.Feature(SCREEN)) }.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Text(stringResource(R.string.dc_title), color = LocalPalette.current.text, fontSize = 16.sp)
            }
        },
    )
}
