package com.zann.music.ui.screens.room

import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.zann.music.data.youtube.YtCategories
import com.zann.music.data.youtube.YtChannelRef
import com.zann.music.data.youtube.YtFormat
import com.zann.music.data.youtube.YtVideo
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraBackground
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraSurfaceElevated
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextFaint
import com.zann.music.ui.theme.VyoraTextMuted

/**
 * Beranda YouTube layar penuh untuk Nobar, dibuka dari tombol Nobar di Live Room (menggantikan kolom tempel tautan).
 * Dialog dibuat tanpa lebar bawaan dan edge-to-edge supaya terlihat seperti layar sendiri; tombol Back HP menutupnya.
 */
@Composable
fun YouTubeHomeDialog(onDismiss: () -> Unit, onPick: (YtVideo) -> Unit, onOpenChannel: (YtChannelRef) -> Unit = {}) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
                WindowCompat.setDecorFitsSystemWindows(window, false)
            }
            onDispose { }
        }
        YouTubeHomeScreen(onBack = onDismiss, onPick = onPick, onOpenChannel = onOpenChannel)
    }
}

/**
 * Isi Beranda YouTube: kolom cari di atas, chip kategori mendatar, lalu daftar kartu video
 * (thumbnail + durasi / lencana LANGSUNG, judul, nama channel, jumlah tonton). Menggulir sampai dekat ujung
 * memuat halaman berikutnya. Mengetuk kartu memanggil [onPick]; Host-lah yang memutar video untuk semua orang.
 * Mengetuk foto profil atau nama channel pada kartu memanggil [onOpenChannel] (halaman video khusus channel itu).
 */
@Composable
fun YouTubeHomeScreen(
    onBack: () -> Unit,
    onPick: (YtVideo) -> Unit,
    onOpenChannel: (YtChannelRef) -> Unit = {},
    modifier: Modifier = Modifier,
    vm: YouTubeHomeViewModel = viewModel(key = "yt-nobar-home"),
) {
    val s by vm.state.collectAsState()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var fieldFocused by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) { vm.start() }
    // Ganti kategori / pencarian: mulai lagi dari atas.
    LaunchedEffect(s.category.id, s.searching) { listState.scrollToItem(0) }

    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - LOAD_MORE_AHEAD
        }
    }
    LaunchedEffect(nearEnd, s.videos.size) { if (nearEnd) vm.loadMore() }

    val showSuggestions = fieldFocused && s.query.isNotBlank() && s.suggestions.isNotEmpty()

    fun search(text: String) {
        vm.submit(text)
        focus.clearFocus()
        keyboard?.hide()
    }

    Column(
        modifier.fillMaxSize().background(VyoraBackground).statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { focus.clearFocus(); onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = VyoraText)
            }
            SearchField(
                value = s.query,
                onValueChange = vm::onQueryChange,
                onSearch = { search(s.query) },
                onClear = vm::clearSearch,
                onFocusChange = { fieldFocused = it },
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = vm::refresh) {
                Icon(Icons.Filled.Refresh, contentDescription = "Muat ulang", tint = VyoraTextMuted)
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        ) {
            items(YtCategories.ALL_LIST, key = { it.id }) { cat ->
                CategoryChip(
                    label = cat.label,
                    selected = s.searching == null && s.category.id == cat.id,
                    onClick = { focus.clearFocus(); vm.selectCategory(cat) },
                )
            }
        }

        val searching = s.searching
        if (searching != null && !showSuggestions) {
            Text(
                "Hasil untuk \u201C$searching\u201D",
                color = VyoraTextMuted, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                showSuggestions -> SuggestionList(s.suggestions, onPick = { search(it) })
                s.loading && s.videos.isEmpty() -> SkeletonList()
                s.error && s.videos.isEmpty() -> MessageState(
                    title = "Video YouTube belum bisa dimuat",
                    body = "Periksa koneksi internet, lalu coba lagi.",
                    action = "Coba lagi",
                    onAction = vm::retry,
                )
                s.videos.isEmpty() -> MessageState(
                    title = if (searching != null) "Tidak ada video untuk \u201C$searching\u201D" else "Belum ada video di kategori ini",
                    body = "Coba kata kunci atau kategori lain.",
                )
                else -> {
                    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
                        items(s.videos, key = { it.id }) { video ->
                            YtVideoCard(
                                video,
                                onClick = { focus.clearFocus(); onPick(video) },
                                onChannelClick = { focus.clearFocus(); onOpenChannel(YtChannelRef.of(video)) },
                            )
                        }
                        if (s.loadingMore) {
                            item(key = "loading-more") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(24.dp), color = VyoraAccent, strokeWidth = 2.dp)
                                }
                            }
                        }
                    }
                    if (s.loading) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter), color = VyoraAccent)
                    }
                }
            }
        }
    }
}

private const val LOAD_MORE_AHEAD = 4

@Composable
internal fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Cari video YouTube",
) {
    Row(
        modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(VyoraSurfaceElevated).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = VyoraTextMuted, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, color = VyoraTextFaint, fontSize = 15.sp, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = VyoraText, fontSize = 15.sp),
                cursorBrush = SolidColor(VyoraAccent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth().onFocusChanged { onFocusChange(it.isFocused) },
            )
        }
        if (value.isNotEmpty()) {
            IconButton(onClick = onClear, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Hapus pencarian", tint = VyoraTextMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) VyoraAccent else VyoraSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Color.White else VyoraText,
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
    }
}

@Composable
private fun SuggestionList(suggestions: List<String>, onPick: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(suggestions, key = { it }) { text ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(text) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = VyoraTextMuted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(14.dp))
                Text(text, color = VyoraText, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Kartu video: thumbnail 16:9 (durasi atau LANGSUNG di pojok), lalu foto profil channel asli (huruf inisial hanya
 * kalau fotonya tidak ada / gagal dimuat), judul, dan baris info.
 *
 * [onChannelClick] != null: foto profil dan nama channel menjadi tombol sendiri (membuka halaman channel), terpisah dari
 * ketukan kartu yang memilih video. [showChannel] false (halaman channel): tanpa foto dan nama channel, baris info hanya
 * jumlah tonton + tanggal.
 */
@Composable
internal fun YtVideoCard(
    video: YtVideo,
    onClick: () -> Unit,
    onChannelClick: (() -> Unit)? = null,
    showChannel: Boolean = true,
) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(bottom = 18.dp)) {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp)).background(VyoraSurfaceElevated),
        ) {
            AsyncImage(
                model = video.thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            val badgeShape = RoundedCornerShape(6.dp)
            if (video.isLive) {
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(badgeShape).background(VyoraDestructive)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
                    Text("LANGSUNG", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                }
            } else if (video.durationSec > 0L) {
                Text(
                    YtFormat.duration(video.durationSec),
                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(badgeShape)
                        .background(Color.Black.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.Top) {
            if (showChannel) {
                ChannelAvatar(video.channelAvatar, YtFormat.initial(video.channel), 36.dp, onClick = onChannelClick)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    video.title,
                    color = VyoraText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (showChannel && onChannelClick != null && video.channel.isNotBlank()) {
                    // Nama channel = tombol sendiri; sisanya (tonton + tanggal) ikut ketukan kartu.
                    val stats = YtFormat.stats(video)
                    Row(Modifier.padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            video.channel,
                            color = VyoraTextMuted, fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(4.dp))
                                .clickable(onClick = onChannelClick).padding(vertical = 3.dp),
                        )
                        if (stats.isNotEmpty()) {
                            Text(
                                " \u2022 $stats",
                                color = VyoraTextMuted, fontSize = 12.sp,
                                maxLines = 1, softWrap = false,
                            )
                        }
                    }
                } else {
                    val meta = if (showChannel) YtFormat.meta(video) else YtFormat.stats(video)
                    if (meta.isNotEmpty()) {
                        Text(
                            meta,
                            color = VyoraTextMuted, fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Kerangka kartu berdenyut selagi halaman pertama dimuat. */
@Composable
internal fun SkeletonList() {
    val transition = rememberInfiniteTransition(label = "yt-skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.35f, targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "pulse",
    )
    Column(Modifier.fillMaxSize().padding(top = 4.dp)) {
        repeat(3) {
            Column(Modifier.fillMaxWidth().padding(bottom = 18.dp).alpha(pulse)) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).background(VyoraSurfaceElevated))
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp)) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(VyoraSurfaceElevated))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.fillMaxWidth(0.9f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(VyoraSurfaceElevated))
                        Box(Modifier.padding(top = 8.dp).fillMaxWidth(0.5f).height(11.dp).clip(RoundedCornerShape(4.dp)).background(VyoraSurfaceElevated))
                    }
                }
            }
        }
    }
}

@Composable
internal fun MessageState(title: String, body: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, color = VyoraText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(body, color = VyoraTextMuted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        if (action != null) {
            TextButton(onClick = onAction, modifier = Modifier.padding(top = 8.dp)) {
                Text(action, color = VyoraAccent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
