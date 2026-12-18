package com.zann.vibelys

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Grey = Color(0xFF8E8E93)
private val Panel = Color(0xFF1C1C1E)

fun timeText(ms: Long): String {
    val s = ms / 1000
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

@Composable
private fun Label(text: String, size: Int = 15, color: Color = Color.White, bold: Boolean = false, maxLines: Int = 1) {
    BasicText(
        text,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(color = color, fontFamily = FontFamily.SansSerif, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, fontSize = size.sp),
    )
}

@Composable
private fun Pill(text: String, filled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(18.dp)).background(if (filled) Color.White else Panel).clickable { onClick() }.padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, 14, if (filled) Color.Black else Color.White, bold = true)
    }
}

@Composable
private fun TextInput(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, onDone: () -> Unit = {}) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = Color.White, fontFamily = FontFamily.SansSerif, fontSize = 16.sp),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onDone() }, onDone = { onDone() }),
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(Panel).padding(horizontal = 14.dp, vertical = 12.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Label(hint, 16, Grey)
                inner()
            }
        },
    )
}

@Composable
private fun SongRow(song: Song, active: Boolean, onClick: () -> Unit, actionText: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(song.title, 16, if (active) Color(0xFF61AFEF) else Color.White, bold = true)
            Label(listOf(song.artist, if (song.durationSec > 0) timeText(song.durationSec * 1000L) else "").filter { it.isNotEmpty() }.joinToString(" · "), 13, Grey)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.clip(RoundedCornerShape(14.dp)).clickable { onAction() }.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Label(actionText, 18, Color.White, bold = true)
        }
    }
}

@Composable
fun SearchScreen(ctrl: Controller, onAdd: (Song) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            TextInput(ctrl.query, { ctrl.query = it }, "Cari lagu atau artis", Modifier.weight(1f), onDone = { ctrl.search() })
            Spacer(Modifier.width(8.dp))
            Pill("Cari") { ctrl.search() }
        }
        when {
            ctrl.searching -> Box(Modifier.padding(16.dp)) { Label("Mencari...", 15, Grey) }
            ctrl.searchMessage != null -> Box(Modifier.padding(16.dp)) { Label(ctrl.searchMessage.orEmpty(), 15, Grey, maxLines = 3) }
            ctrl.results.isEmpty() -> Box(Modifier.padding(16.dp)) { Label("Ketik judul lagu atau nama artis, lalu ketuk Cari.", 15, Grey, maxLines = 3) }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(ctrl.results) { i, song ->
                SongRow(song, song.videoId == ctrl.current?.videoId, { ctrl.playQueue(ctrl.results, i) }, "＋") { onAdd(song) }
            }
        }
    }
}

@Composable
fun PlaylistsScreen(ctrl: Controller) {
    var openId by remember { mutableStateOf<Int?>(null) }
    var newName by remember { mutableStateOf("") }
    val open = ctrl.playlists.firstOrNull { it.id == openId }
    if (open == null) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                TextInput(newName, { newName = it }, "Nama daftar putar baru", Modifier.weight(1f), onDone = {
                    ctrl.createPlaylist(newName)
                    newName = ""
                })
                Spacer(Modifier.width(8.dp))
                Pill("Buat") {
                    ctrl.createPlaylist(newName)
                    newName = ""
                }
            }
            if (ctrl.playlists.isEmpty()) {
                Box(Modifier.padding(16.dp)) { Label("Belum ada daftar putar. Buat satu di atas, lalu tambahkan lagu dari tab Cari dengan tombol ＋.", 15, Grey, maxLines = 4) }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(ctrl.playlists) { list ->
                    Row(Modifier.fillMaxWidth().clickable { openId = list.id }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Label(list.name, 17, bold = true)
                            Label("${list.songs.size} lagu", 13, Grey)
                        }
                        Pill("Hapus", filled = false) { ctrl.deletePlaylist(list.id) }
                    }
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("‹ Kembali", filled = false) { openId = null }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) { Label(open.name, 18, bold = true) }
                if (open.songs.isNotEmpty()) Pill("Putar semua") { ctrl.playQueue(open.songs, 0) }
            }
            if (open.songs.isEmpty()) {
                Box(Modifier.padding(16.dp)) { Label("Daftar ini masih kosong.", 15, Grey) }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(open.songs) { i, song ->
                    SongRow(song, song.videoId == ctrl.current?.videoId, { ctrl.playQueue(open.songs, i) }, "✕") { ctrl.removeFromPlaylist(open.id, song.videoId) }
                }
            }
        }
    }
}

/** A sheet over the screen: pick a playlist for [song], or make a new one with it. */
@Composable
fun AddToPlaylistSheet(ctrl: Controller, song: Song, onClose: () -> Unit) {
    var newName by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize().background(Color(0xAA000000)).clickable { onClose() }, contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(Panel).clickable { }.padding(16.dp)) {
            Label("Tambah ke daftar putar", 17, bold = true)
            Label(song.title, 13, Grey)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.horizontalScroll(rememberScrollState()).fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (list in ctrl.playlists) {
                        Pill(list.name, filled = list.songs.none { it.videoId == song.videoId }) {
                            ctrl.addToPlaylist(list.id, song)
                            onClose()
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextInput(newName, { newName = it }, "Atau buat daftar baru", Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Pill("Buat") {
                    ctrl.createPlaylist(newName, first = song)
                    onClose()
                }
            }
        }
    }
}

/** A thin bar for the song that is playing, shown on the Cari and Daftar putar tabs. */
@Composable
fun MiniBar(ctrl: Controller, clock: SongClock, onOpen: () -> Unit) {
    val song = ctrl.current ?: return
    Row(Modifier.fillMaxWidth().background(Panel).clickable { onOpen() }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(song.title, 15, bold = true)
            Label(if (ctrl.playStatus.isNotEmpty()) ctrl.playStatus else song.artist, 12, Grey)
        }
        Box(Modifier.clip(RoundedCornerShape(14.dp)).clickable { clock.toggle() }.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Label(if (clock.playing) "Jeda" else "Putar", 15, bold = true)
        }
    }
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    val names = listOf("Cari", "Daftar putar", "Memutar")
    Row(Modifier.fillMaxWidth().background(Color(0xFF101012)).padding(vertical = 6.dp)) {
        names.forEachIndexed { i, name ->
            Box(Modifier.weight(1f).clickable { onSelect(i) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Label(name, 14, if (i == selected) Color.White else Grey, bold = i == selected)
            }
        }
    }
}

private val StyleNames = listOf("Kode", "Fokus", "Flip", "Kinetik", "Bintang", "Klasik")

/** The lyric view of stage 2, now for the song that is really playing (lyrics from LRCLIB). */
@Composable
fun NowPlayingScreen(ctrl: Controller, clock: SongClock) {
    var style by remember { mutableStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    val now = if (dragging) dragValue.toLong() else clock.positionMs
    val total = maxOf(1L, clock.durationMs)
    val song = ctrl.current
    val lines = ctrl.lyrics

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
            Label(song?.title ?: "Belum ada lagu", 20, bold = true)
            Label(song?.artist ?: "Pilih lagu dari tab Cari atau Daftar putar.", 13, Grey)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StyleNames.forEachIndexed { i, name -> Pill(name, filled = i == style) { style = i } }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp)) {
            if (lines.isNotEmpty()) {
                when (style) {
                    0 -> CodeTypingLyrics(lines, now, Color(0xFF61AFEF), Modifier.fillMaxSize())
                    1 -> FocusLyrics(lines, now, Color(0xFFFF4D6D), Modifier.fillMaxSize())
                    2 -> FlipLyrics(lines, now, Color(0xFFFFD60A), Modifier.fillMaxSize())
                    3 -> KineticLyrics(lines, now, Color(0xFF7CFFB2), Modifier.fillMaxSize())
                    4 -> StarLyrics(lines, now, Color(0xFF8AB4FF), Modifier.fillMaxSize())
                    else -> ClassicLyrics(lines, now, Color(0xFFE8B84A), Modifier.fillMaxSize())
                }
            } else {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    val text = ctrl.playStatus.ifEmpty { ctrl.lyricsMessage.ifEmpty { "Pilih lagu untuk mulai." } }
                    Label(text, 16, Grey, maxLines = 4)
                }
            }
        }
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            if (ctrl.playStatus.isNotEmpty() && lines.isNotEmpty()) Label(ctrl.playStatus, 13, Grey)
            Slider(
                value = now.toFloat().coerceIn(0f, total.toFloat()),
                onValueChange = {
                    dragging = true
                    dragValue = it
                },
                onValueChangeFinished = {
                    clock.seekTo(dragValue.toLong())
                    dragging = false
                },
                valueRange = 0f..total.toFloat(),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Label(timeText(now), 14, Grey)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("⏮", filled = false) { ctrl.previous() }
                    Pill(if (clock.playing) "Jeda" else "Putar") { clock.toggle() }
                    Pill("⏭", filled = false) { ctrl.next() }
                }
                Label(timeText(total), 14, Grey)
            }
        }
    }
}
