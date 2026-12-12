package com.zann.music.feature.vsocial

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.zann.engine.video.YtVideoCard
import com.zann.engine.video.YtVideoSearch
import com.zann.music.R
import com.zann.music.graph
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.launch

/** A row of chips of the picker: each one is a YouTube search, because YouTube has no "home" without an account. */
private class PickerCategory(val label: Int, val query: String, val live: Boolean = false)

private val Categories = listOf(
    PickerCategory(R.string.nbp_c_all, "video populer hari ini"),
    PickerCategory(R.string.nbp_c_live, "live", live = true),
    PickerCategory(R.string.nbp_c_music, "lagu terbaru"),
    PickerCategory(R.string.nbp_c_gaming, "gameplay"),
    PickerCategory(R.string.nbp_c_news, "berita terkini"),
    PickerCategory(R.string.nbp_c_sport, "highlight olahraga"),
    PickerCategory(R.string.nbp_c_film, "trailer film"),
    PickerCategory(R.string.nbp_c_comedy, "komedi lucu"),
    PickerCategory(R.string.nbp_c_tech, "review teknologi"),
    PickerCategory(R.string.nbp_c_cook, "resep masakan"),
    PickerCategory(R.string.nbp_c_learn, "tutorial belajar"),
)

/**
 * Full-screen YouTube browser for the host of a Nobar: search box, category chips and a list of video cards, like the
 * "Beranda YouTube" of VIBELYS 2.1.17. Picking a card calls [onPick]; the caller loads it for the whole room.
 */
@Composable
internal fun VsNobarPicker(onDismiss: () -> Unit, onPick: (YtVideoCard) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val search = remember { YtVideoSearch(context.graph.youtube.innerTube) }

    var text by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf<String?>(null) }
    var category by remember { mutableStateOf(0) }
    var videos by remember { mutableStateOf(emptyList<YtVideoCard>()) }
    var token by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var generation by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()

    fun loadFirst() {
        generation += 1
        val gen = generation
        loading = true
        loadingMore = false
        failed = false
        token = null
        videos = emptyList()
        val q = searching
        val c = Categories[category]
        scope.launch {
            val page = runCatching { if (q != null) search.search(q) else search.search(c.query, c.live) }.getOrNull()
            if (gen != generation) return@launch
            if (page == null || page.videos.isEmpty()) failed = true
            if (page != null) {
                videos = page.videos
                token = page.continuation
            }
            loading = false
        }
    }

    fun loadMore() {
        val t = token ?: return
        if (loading || loadingMore) return
        val gen = generation
        loadingMore = true
        scope.launch {
            val page = runCatching { search.more(t) }.getOrNull()
            if (gen != generation) return@launch
            if (page == null) {
                token = null
            } else {
                val known = videos.mapTo(HashSet()) { it.id }
                videos = videos + page.videos.filter { known.add(it.id) }
                token = page.continuation
            }
            loadingMore = false
        }
    }

    fun submit() {
        val q = text.trim()
        if (q.isEmpty()) return
        searching = q
        loadFirst()
    }

    LaunchedEffect(Unit) { loadFirst() }

    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, videos.size, token) { if (nearEnd && videos.isNotEmpty()) loadMore() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding().padding(top = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Text("✕", color = p.text, fontSize = 18.sp)
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle = TextStyle(color = p.text, fontSize = 15.sp),
                    cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.surfaceHigh).padding(horizontal = 16.dp, vertical = 11.dp)) {
                            if (text.isEmpty()) Text(stringResource(R.string.nbp_search), color = p.faint, fontSize = 14.sp, maxLines = 1)
                            inner()
                        }
                    },
                )
                Pill(stringResource(R.string.nbp_go)) { submit() }
            }

            LazyRow(
                Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(Categories) { index, c ->
                    val on = searching == null && category == index
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (on) p.accent else p.surfaceHigh)
                            .clickable {
                                category = index
                                searching = null
                                text = ""
                                loadFirst()
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(stringResource(c.label), color = if (on) p.onAccent else p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }

            Box(Modifier.fillMaxWidth().weight(1f)) {
                when {
                    loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = p.accent)
                    failed && videos.isEmpty() -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.nbp_empty), color = p.muted, fontSize = 14.sp)
                        Box(Modifier.padding(top = 10.dp)) { Pill(stringResource(R.string.nbp_retry)) { loadFirst() } }
                    }
                    else -> LazyColumn(Modifier.fillMaxSize(), state = listState) {
                        items(videos, key = { it.id }) { v -> VideoCard(v) { onPick(v) } }
                        if (loadingMore) item(key = "more") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(24.dp), color = p.accent, strokeWidth = 2.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoCard(v: YtVideoCard, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(bottom = 16.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(p.surface)) {
            AsyncImage(v.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            val badge = if (v.live) "LIVE" else v.duration
            if (badge != null) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(6.dp))
                        .background(if (v.live) Color(0xFFE5252A) else Color(0xCC000000)).padding(horizontal = 6.dp, vertical = 2.dp),
                ) { Text(badge, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(p.surfaceHigh), contentAlignment = Alignment.Center) {
                if (v.channelAvatar != null) AsyncImage(v.channelAvatar, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Text(v.channel.take(1).uppercase(), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(v.title, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val info = listOfNotNull(v.channel.takeIf { it.isNotBlank() }, v.views, v.published).joinToString(" · ")
                Text(info, color = p.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}
