package com.zann.music.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zann.music.R
import com.zann.music.data.importer.SoundCloudImport
import com.zann.music.ui.components.VyoraTextField
import com.zann.music.ui.components.formatDuration
import com.zann.music.ui.design.GlassButton
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted

/** How many "not found" titles are listed after an import (the rest are only counted). */
private const val MISSING_SHOWN = 12

/**
 * Import from SoundCloud, in the Library menu. Paste a playlist / album / track link, look at the original cover,
 * titles, artists and order first, then import: each song is matched on YouTube Music and saved as a playlist.
 */
@Composable
fun SoundCloudImportScreen(onBack: () -> Unit, onOpenPlaylist: (String) -> Unit) {
    val state by SoundCloudImport.state.collectAsState()
    var url by rememberSaveable { mutableStateOf("") }
    val busy = state is SoundCloudImport.State.Reading || state is SoundCloudImport.State.Matching

    SettingsPage(title = stringResource(R.string.sc_title), onBack = { SoundCloudImport.reset(); onBack() }) {
        item(key = "intro") {
            Text(
                stringResource(R.string.sc_intro), color = VyoraTextMuted,
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        val showForm = state is SoundCloudImport.State.Idle || state is SoundCloudImport.State.Reading || state is SoundCloudImport.State.Failed
        if (showForm) {
            item(key = "form") {
                SettingsGroup(footer = stringResource(R.string.sc_footer)) {
                    SettingsControlRow(divider = false) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val error = (state as? SoundCloudImport.State.Failed)?.reason?.let { r ->
                                stringResource(
                                    when (r) {
                                        SoundCloudImport.Reason.BAD_LINK -> R.string.sc_bad_link
                                        SoundCloudImport.Reason.PROFILE -> R.string.sc_profile
                                        SoundCloudImport.Reason.NOT_FOUND -> R.string.sc_not_found
                                        SoundCloudImport.Reason.EMPTY -> R.string.sc_empty
                                        SoundCloudImport.Reason.NETWORK -> R.string.sc_network
                                        SoundCloudImport.Reason.NO_MATCH -> R.string.sc_no_match
                                    }
                                )
                            }
                            VyoraTextField(
                                url, { url = it; if (!busy) SoundCloudImport.reset() }, stringResource(R.string.sc_link),
                                placeholder = "https://soundcloud.com/…", keyboardType = KeyboardType.Uri, error = error,
                            )
                            if (state is SoundCloudImport.State.Reading) {
                                Text(stringResource(R.string.sc_reading), color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall)
                                LinearProgressIndicator(Modifier.fillMaxWidth(), color = VyoraAccent)
                            }
                            GlassButton(
                                stringResource(R.string.sc_find),
                                { SoundCloudImport.load(url) },
                                Modifier.fillMaxWidth(),
                                icon = Icons.Default.Search,
                                enabled = !busy && url.isNotBlank(),
                            )
                        }
                    }
                }
            }
        }

        // Preview (also stays visible while matching, so the progress sits under the cover).
        val listing = when (val s = state) {
            is SoundCloudImport.State.Preview -> s.listing
            is SoundCloudImport.State.Matching -> s.listing
            else -> null
        }
        if (listing != null) {
            item(key = "head") { ListingHeader(listing) }
            item(key = "action") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (val s = state) {
                        is SoundCloudImport.State.Matching -> {
                            Text(
                                stringResource(R.string.sc_matching, s.done, s.listing.tracks.size),
                                color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall,
                            )
                            LinearProgressIndicator(
                                progress = { if (s.listing.tracks.isEmpty()) 0f else s.done / s.listing.tracks.size.toFloat() },
                                modifier = Modifier.fillMaxWidth(), color = VyoraAccent,
                            )
                        }
                        else -> {
                            GlassButton(
                                stringResource(R.string.sc_import), { SoundCloudImport.startImport() },
                                Modifier.fillMaxWidth(), icon = Icons.Default.Download,
                            )
                            GlassButton(stringResource(R.string.sc_other), { SoundCloudImport.discardPreview() }, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            if (!listing.single) {
                item(key = "tracks_title") {
                    Text(
                        stringResource(R.string.sc_tracks), color = VyoraTextMuted, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    )
                }
            }
            itemsIndexed(listing.tracks, key = { i, _ -> "t$i" }) { i, t -> TrackRow(i + 1, t, showNumber = !listing.single) }
        }

        (state as? SoundCloudImport.State.Done)?.let { d ->
            item(key = "done") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.sc_done, d.name, d.matched, d.total), color = VyoraText, style = MaterialTheme.typography.bodyMedium)
                    GlassButton(
                        stringResource(R.string.sc_open), { SoundCloudImport.reset(); onOpenPlaylist(d.playlistId) },
                        Modifier.fillMaxWidth(), icon = Icons.Default.LibraryMusic,
                    )
                    if (d.missing.isNotEmpty()) {
                        Text(stringResource(R.string.sc_missing), color = VyoraTextMuted, style = MaterialTheme.typography.labelLarge)
                        d.missing.take(MISSING_SHOWN).forEach { t ->
                            Text(
                                if (t.artist.isBlank()) t.title else "${t.artist} – ${t.title}",
                                color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (d.missing.size > MISSING_SHOWN) {
                            Text(stringResource(R.string.sc_more, d.missing.size - MISSING_SHOWN), color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    GlassButton(stringResource(R.string.sc_other), { SoundCloudImport.reset() }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** Original cover, name, owner and size of the playlist / album / track being imported. */
@Composable
private fun ListingHeader(l: SoundCloudImport.Listing) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(l.cover, 104.dp, 12.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                l.name.ifBlank { "SoundCloud" }, color = VyoraText, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            if (l.owner.isNotBlank()) {
                Text(l.owner, color = VyoraTextMuted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                if (l.single) stringResource(R.string.sc_single)
                else stringResource(R.string.sc_summary, l.tracks.size, formatDuration(l.totalSec)),
                color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun TrackRow(number: Int, t: SoundCloudImport.Track, showNumber: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showNumber) {
            Text(
                number.toString(), color = VyoraTextMuted, fontSize = 13.sp,
                modifier = Modifier.width(30.dp),
            )
        }
        Cover(t.cover, 46.dp, 6.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, color = VyoraText, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (t.artist.isNotBlank()) {
                Text(t.artist, color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (t.durationSec > 0) {
            Spacer(Modifier.width(8.dp))
            Text(formatDuration(t.durationSec), color = VyoraTextMuted, fontSize = 12.sp)
        }
    }
}

/** Square cover with a plain tile behind it (shown while it loads and when a track has no art). */
@Composable
private fun Cover(url: String?, size: Dp, corner: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(corner)).background(VyoraTextMuted.copy(alpha = 0.18f))) {
        if (!url.isNullOrBlank()) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        }
    }
}
