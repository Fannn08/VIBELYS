package com.zann.music.feature.vsocial

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.zann.engine.model.ArtistRef
import com.zann.engine.model.SearchFilter
import com.zann.engine.model.Thumbnail
import com.zann.engine.model.Track
import com.zann.engine.model.pick
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.graph
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class VsFav(val id: String, val title: String, val artist: String, val thumbnail: String)

private const val MAX_FAVORITES = 3

private fun VsFav.track() = Track(
    videoId = id,
    title = title,
    artists = if (artist.isBlank()) emptyList() else listOf(ArtistRef(artist)),
    thumbnails = if (thumbnail.isBlank()) emptyList() else listOf(Thumbnail(thumbnail)),
)

/** "LAGU FAVORIT" seperti 2.1.17: ketuk untuk memutar; di profil sendiri bisa ditambah dan dihapus (maksimal 3). */
@Composable
internal fun FavoritesBox(scope: ScreenScope, editable: Boolean, initial: List<VsFav>) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val tasks = rememberCoroutineScope()
    var favs by remember(initial) { mutableStateOf(initial) }
    var adding by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun save(next: List<VsFav>) {
        if (busy) return
        busy = true; failed = false
        tasks.launch {
            val ok = VsApi.patchProfile(context) {
                put("favorites", JSONArray(next.map { JSONObject().put("id", it.id).put("title", it.title).put("artist", it.artist).put("thumbnail", it.thumbnail) }))
            }
            if (ok) { favs = next; adding = false; query = ""; results = emptyList() } else failed = true
            busy = false
        }
    }
    fun search() {
        val q = query.trim()
        if (q.isEmpty() || busy) return
        busy = true; failed = false
        tasks.launch {
            results = runCatching {
                withContext(Dispatchers.IO) {
                    context.graph.youtube.search(q, SearchFilter.SONGS, withLogin = false).shelves.flatMap { it.items }.filterIsInstance<Track>().take(8)
                }
            }.getOrElse { failed = true; emptyList() }
            busy = false
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.vs_fav_title), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        if (favs.isEmpty()) Text(stringResource(R.string.vs_fav_empty), color = p.faint, fontSize = 13.sp)
        favs.forEachIndexed { i, f ->
            FavRow(f.title, f.artist, f.thumbnail, if (editable) "✕" else null, { save(favs.filterNot { it.id == f.id }) }) {
                scope.player.playList(favs.map { it.track() }, i)
            }
        }
        if (editable && favs.size < MAX_FAVORITES) {
            if (!adding) Pill(stringResource(R.string.vs_fav_add)) { adding = true }
            else {
                BasicTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    textStyle = TextStyle(color = p.text, fontSize = 14.sp), cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surfaceHigh).padding(12.dp)) {
                            if (query.isEmpty()) Text(stringResource(R.string.vs_fav_search), color = p.faint, fontSize = 13.sp)
                            inner()
                        }
                    },
                )
                results.filter { t -> favs.none { it.id == t.videoId } }.forEach { t ->
                    val artist = t.artists.joinToString { it.name }
                    val thumb = t.thumbnails.pick(240)?.url.orEmpty()
                    FavRow(t.title, artist, thumb, null, {}) { save(favs + VsFav(t.videoId, t.title, artist, thumb)) }
                }
            }
        }
        if (failed) Text(stringResource(R.string.vs_offline), color = p.error, fontSize = 13.sp)
    }
}

@Composable
private fun FavRow(title: String, artist: String, thumbnail: String, action: String?, onAction: () -> Unit, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surfaceHigh).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(p.surfaceHigher))
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (artist.isNotBlank()) Text(artist, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (action != null) Text(action, color = p.muted, fontSize = 16.sp, modifier = Modifier.clickable(onClick = onAction).padding(8.dp))
    }
}
