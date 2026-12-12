package com.zann.music.feature.vsocial

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.zann.music.R
import com.zann.music.graph
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Kategori beranda dan kata pencariannya, sama dengan 2.1.19. */
private val CATEGORIES = listOf(
    "Semua" to "trending indonesia", "Langsung" to "live streaming sekarang", "Musik" to "musik terbaru official video",
    "Gaming" to "gameplay gaming indonesia", "Berita" to "berita terkini hari ini", "Olahraga" to "highlight pertandingan olahraga",
    "Film & TV" to "film pendek terbaru", "Komedi" to "komedi lucu indonesia", "Teknologi" to "review teknologi gadget",
    "Masak" to "resep masakan mudah", "Belajar" to "tutorial belajar",
)

/**
 * Beranda dan halaman channel YouTube untuk nobar (Host). Datanya dari youtube.com ([YtWeb]).
 */
@Composable
internal fun VsNobarBrowse(onDismiss: () -> Unit, onPick: (YtItem) -> Unit) {
    val p = LocalPalette.current
    val http = LocalContext.current.graph.http
    val tasks = rememberCoroutineScope()
    var channel by remember { mutableStateOf<YtItem?>(null) } // video yang channelnya sedang dibuka
    var avatar by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var term by remember { mutableStateOf(CATEGORIES.first().second) }
    var videos by remember { mutableStateOf<List<YtItem>>(emptyList()) }
    var next by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(term, channel, attempt) {
        busy = true
        videos = emptyList()
        next = null
        try {
            val open = channel
            val page = withContext(Dispatchers.IO) {
                if (open == null) YtWeb.search(http, term, live = term == CATEGORIES[1].second)
                else YtWeb.channel(http, open.channelId!!, open.channel)
            }
            videos = page.items
            next = page.next
            avatar = page.avatar
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("VibelysNobar", "browse failed", e)
        }
        busy = false
    }

    fun more() {
        val token = next ?: return
        val from = term
        val open = channel
        next = null
        tasks.launch {
            val page = runCatching { withContext(Dispatchers.IO) { YtWeb.more(http, if (open == null) "search" else "browse", token) } }.getOrNull()
            if (from != term || channel != open) return@launch
            if (page == null) next = token
            else {
                val extra = if (open == null) page.items
                else page.items.map { it.copy(channel = open.channel, channelId = open.channelId, avatar = avatar) }
                videos = (videos + extra).distinctBy { it.videoId }
                next = page.next
            }
        }
    }

    // di channel, kolom cari menyaring video channel itu; di beranda, mencari di YouTube
    val shown = if (channel == null || query.isBlank()) videos else videos.filter { it.title.contains(query.trim(), ignoreCase = true) }
    fun back() { if (channel != null) { channel = null; query = "" } else onDismiss() }

    Dialog(onDismissRequest = { back() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(p.background).padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(channel?.channel ?: "YouTube", color = p.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Pill(stringResource(R.string.vs_cancel), strong = false) { back() }
            }
            BasicTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = 14.sp), cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (channel == null && query.isNotBlank()) term = query.trim() }),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.surfaceHigh).padding(horizontal = 16.dp, vertical = 11.dp)) {
                        if (query.isEmpty()) Text(stringResource(R.string.nb_search), color = p.faint, fontSize = 14.sp)
                        inner()
                    }
                },
            )
            if (channel == null) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CATEGORIES.forEach { (label, q) -> TabChip(label, term == q) { query = ""; term = q } }
            }
            if (busy) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
            else if (shown.isEmpty()) Column {
                Text(stringResource(R.string.nb_none), color = p.muted, fontSize = 13.sp)
                Pill(stringResource(R.string.nb_retry)) { attempt++ }
            }
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(shown, key = { it.videoId }) { t ->
                    Column(Modifier.fillMaxWidth().clickable { onPick(t) }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).background(p.surfaceHigh)) {
                            AsyncImage(t.thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            if (t.length.isNotEmpty()) Text(
                                t.length, color = androidx.compose.ui.graphics.Color.White, fontSize = 11.sp,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(6.dp))
                                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.75f)).padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Text(t.title, color = p.text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(
                            Modifier.clip(CircleShape).clickable(enabled = t.channelId != null && channel == null) { query = ""; channel = t },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(p.surfaceHigh), contentAlignment = Alignment.Center) {
                                Text(t.channel.take(1).uppercase(), color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                if (t.avatar != null) AsyncImage(t.avatar, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                            Text(
                                listOf(t.channel, t.meta).filter { it.isNotEmpty() }.joinToString(" \u00B7 "),
                                color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp),
                            )
                        }
                    }
                }
                if (next != null) item(key = "more-$next") { LaunchedEffect(next) { more() } }
            }
        }
    }
}
