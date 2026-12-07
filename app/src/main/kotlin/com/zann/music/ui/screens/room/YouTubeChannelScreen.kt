package com.zann.music.ui.screens.room

import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zann.music.data.youtube.YtChannelFormat
import com.zann.music.data.youtube.YtChannelRef
import com.zann.music.data.youtube.YtChannelSearch
import com.zann.music.data.youtube.YtFormat
import com.zann.music.data.youtube.YtVideo
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraBackground
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted

/**
 * Halaman video khusus satu channel, layar penuh, dibuka Host dengan mengetuk foto / nama channel (di Beranda YouTube
 * atau di Detail Nonton). Dialog dibuat seperti [YouTubeHomeDialog]; tombol Back HP menutupnya dan kembali ke layar
 * sebelumnya. Memilih video memanggil [onPick] dengan video yang SUDAH berisi nama + foto channel dari header, jadi
 * judul, channel, dan foto tersinkron ke seluruh anggota room lewat [LiveRoomViewModel.hostLoadYouTube].
 */
@Composable
fun YouTubeChannelDialog(ref: YtChannelRef, onDismiss: () -> Unit, onPick: (YtVideo) -> Unit) {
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
        YouTubeChannelScreen(ref = ref, onBack = onDismiss, onPick = onPick)
    }
}

/**
 * Isi halaman channel: header (foto profil, nama, jumlah subscriber kalau ada, tombol kembali + muat ulang), kolom cari
 * judul di dalam channel, lalu daftar video channel. Menggulir sampai dekat ujung memuat halaman berikutnya.
 */
@Composable
fun YouTubeChannelScreen(
    ref: YtChannelRef,
    onBack: () -> Unit,
    onPick: (YtVideo) -> Unit,
    modifier: Modifier = Modifier,
    vm: YouTubeChannelViewModel = viewModel(key = "yt-nobar-channel"),
) {
    val raw by vm.state.collectAsState()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    LaunchedEffect(ref.key) { vm.open(ref) }

    // Sebelum open() sempat jalan, state masih milik channel yang dibuka sebelumnya: jangan tampilkan itu sebentar.
    val s = if (raw.ref?.key == ref.key) raw else YouTubeChannelUiState(ref = ref)
    val visible = remember(s.videos, s.query) { YtChannelSearch.filter(s.videos, s.query) }
    val searching = YtChannelSearch.isActive(s.query)

    // Kata kunci berubah: mulai lagi dari atas.
    LaunchedEffect(s.query) { listState.scrollToItem(0) }

    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - LOAD_MORE_AHEAD
        }
    }
    LaunchedEffect(nearEnd, visible.size) { if (nearEnd) vm.loadMore() }

    val name = s.header?.name?.takeIf { it.isNotBlank() } ?: ref.name
    val avatar = s.header?.avatar ?: ref.avatar
    val subscribers = s.header?.let { YtChannelFormat.subscribers(it.subscribers) }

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
            ChannelAvatar(avatar, YtFormat.initial(name), 44.dp, initialSize = 18.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name.ifBlank { "Channel" },
                    color = VyoraText, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (subscribers != null) {
                    Text(
                        subscribers,
                        color = VyoraTextMuted, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
            }
            IconButton(onClick = vm::refresh) {
                Icon(Icons.Filled.Refresh, contentDescription = "Muat ulang", tint = VyoraTextMuted)
            }
        }

        SearchField(
            value = s.query,
            onValueChange = vm::onQueryChange,
            onSearch = { focus.clearFocus(); keyboard?.hide() },
            onClear = vm::clearQuery,
            onFocusChange = {},
            placeholder = "Cari video di channel ini",
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        )

        if (searching && s.videos.isNotEmpty()) {
            Text(
                if (visible.isEmpty()) "Tidak ada yang cocok di ${s.videos.size} video yang sudah dimuat"
                else "${visible.size} video cocok",
                color = VyoraTextMuted, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                s.loading && s.videos.isEmpty() -> SkeletonList()
                s.error && s.videos.isEmpty() -> MessageState(
                    title = "Video channel belum bisa dimuat",
                    body = "Periksa koneksi internet, lalu coba lagi.",
                    action = "Coba lagi",
                    onAction = vm::retry,
                )
                s.videos.isEmpty() -> MessageState(
                    title = "Channel ini belum punya video",
                    body = "Tidak ada video yang bisa diputar di channel ini.",
                )
                visible.isEmpty() -> when {
                    // Pencarian sedang memuat halaman berikutnya secara otomatis.
                    s.loadingMore -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp), color = VyoraAccent, strokeWidth = 2.dp)
                    }
                    s.canLoadMore -> MessageState(
                        title = "Belum ketemu di video yang sudah dimuat",
                        body = "Video yang lebih lama bisa dimuat dulu.",
                        action = "Muat video lebih banyak",
                        onAction = vm::searchDeeper,
                    )
                    else -> MessageState(
                        title = "Tidak ada video untuk \u201C${s.query.trim()}\u201D",
                        body = "Coba kata kunci lain.",
                    )
                }
                else -> {
                    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
                        items(visible, key = { it.id }) { video ->
                            YtVideoCard(video, onClick = { focus.clearFocus(); onPick(video) }, showChannel = false)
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
