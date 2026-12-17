/**
 * NanzBeatles Project (C) 2026
 *
 * Layar Poster Musik Favorit: pilih mode -> pilih lagu dari daftar putar -> foto -> hapus background/koreksi
 * -> background -> editor bebas -> simpan/bagikan.
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.nanzbeatles.nanas.poster

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.*
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.Player
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.nanzbeatles.nanas.LocalPlayerAwareWindowInsets
import com.nanzbeatles.nanas.LocalPlayerConnection
import com.nanzbeatles.nanas.R
import com.nanzbeatles.nanas.extensions.toMediaItem
import com.nanzbeatles.nanas.models.MediaMetadata
import com.nanzbeatles.nanas.playback.queues.ListQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private fun stepTitle(step: PosterStep) = when (step) {
    PosterStep.MODE -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Create Poster", "Buat Poster")
    PosterStep.SONGS -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Select Playlist Songs", "Pilih lagu daftar putar")
    PosterStep.PHOTOS -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Select Photos", "Pilih foto")
    PosterStep.CUTOUT -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Remove Background", "Hapus background")
    PosterStep.BACKGROUND -> "Background"
    PosterStep.EDITOR -> com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Edit Poster", "Edit poster")
}

@Composable
fun PosterScreen(
    navController: NavController,
    viewModel: PosterViewModel = hiltViewModel(),
) {
    val vm = viewModel
    val activeLocaleTag = com.nanzbeatles.nanas.utils.AppLocaleManager.currentLanguageTag
    @Suppress("UNUSED_VARIABLE")
    val localeObserver = activeLocaleTag
    LaunchedEffect(Unit) {
        vm.loadPlaylistSongsIfNeeded()
    }
    BackHandler {
        if (!vm.back()) navController.navigateUp()
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stepTitle(vm.step)) },
            navigationIcon = {
                IconButton(onClick = { if (!vm.back()) navController.navigateUp() }) {
                    Icon(
                        painterResource(R.drawable.arrow_back),
                        contentDescription = com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Back", "Kembali")
                    )
                }
            },
            actions = {
                if (vm.step == PosterStep.EDITOR) {
                    IconButton(onClick = { vm.undo() }, enabled = vm.canUndo) {
                        Icon(Icons.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = { vm.redo() }, enabled = vm.canRedo) {
                        Icon(Icons.Rounded.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = { vm.resetLayout() }) {
                        Icon(
                            Icons.Rounded.RestartAlt,
                            contentDescription = com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Reset layout", "Reset tata letak")
                        )
                    }
                }
            },
        )
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                )
        ) {
            when (vm.step) {
                PosterStep.MODE -> ModeStep(vm)
                PosterStep.SONGS -> SongsStep(vm)
                PosterStep.PHOTOS -> PhotosStep(vm)
                PosterStep.CUTOUT -> CutoutStep(vm)
                PosterStep.BACKGROUND -> BackgroundStep(vm)
                PosterStep.EDITOR -> EditorStep(vm)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 1. Pilih mode
// ---------------------------------------------------------------------------------------------

@Composable
private fun ModeStep(vm: PosterViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            com.nanzbeatles.nanas.utils.AppLocaleManager.localized(
                "Create a poster from playlist \"${vm.playlistName}\" in Photo, Live Photo, or Video (.MP4 + audio) format.",
                "Buat poster dari daftar putar \"${vm.playlistName}\" dalam format Foto, Foto Live, atau Video (.MP4 + lagu)."
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(
            onClick = { vm.selectMode(PosterMode.COLLAGE, output = PosterOutputFormat.PHOTO) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized(
                        "Mode 1: Cards + Collage (Photo)",
                        "Mode 1: Kartu + Kolase (Foto)"
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized(
                        "3 zig-zag music cards with your cutout photo layered over a blurred 3-photo collage. Fully customizable.",
                        "3 kartu pemutar musik bergaya zig-zag, foto kamu (background dihapus presisi) menimpa kartu, di atas kolase 3 foto buram. Semua elemen bebas diatur."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Card(
            onClick = { vm.selectMode(PosterMode.PHOTO3D, output = PosterOutputFormat.PHOTO) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized(
                        "Mode 2: Photo Poster (PNG)",
                        "Mode 2: Poster Foto (PNG)"
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized(
                        "Full-resolution static poster with Glassmorphism or 3D Acrylic cards, subject-background separation, and flexible aspect ratios.",
                        "Poster gambar statis resolusi penuh dengan kartu Glassmorphism transparan atau Akrilik 3D. Mendukung pemisahan karakter & background serta bebas ganti rasio."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Card Theme:", "Pilih Tema Kartu:"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Mode2CardTheme.entries.forEach { theme ->
                        FilterChip(
                            selected = vm.mode2CardTheme == theme,
                            onClick = {
                                vm.selectMode(
                                    PosterMode.PHOTO3D,
                                    output = PosterOutputFormat.PHOTO,
                                    cardTheme = theme,
                                )
                            },
                            label = { Text(theme.label) },
                        )
                    }
                }
            }
        }
        Card(
            onClick = { vm.selectMode(PosterMode.PHOTO3D, output = PosterOutputFormat.FOTO_LIVE) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized(
                        "Mode 2: Live Photo (Motion Photo .JPG)",
                        "Mode 2: Foto Live (Motion Photo .JPG)"
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized(
                        "Motion Photo (.JPG • 3.2s • 30fps) with floating wave motion, 3D flip, subtle background zoom, and glass sparkle effects.",
                        "Motion Photo (.JPG • 3,2 detik • 30fps) dengan efek gelombang melayang halus, flip 3D, zoom halus background foto, serta tampilan kaca transparan & kilau bintang khusus di kartu."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Animation Mode:", "Pilih Mode Animasi:"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FotoLiveAnimMode.entries.forEach { anim ->
                        FilterChip(
                            selected = vm.fotoLiveAnimMode == anim,
                            onClick = {
                                vm.selectMode(
                                    PosterMode.PHOTO3D,
                                    output = PosterOutputFormat.FOTO_LIVE,
                                    cardTheme = vm.mode2CardTheme,
                                    animMode = anim,
                                )
                            },
                            label = { Text(anim.label) },
                        )
                    }
                }
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Card Theme:", "Pilih Tema Kartu:"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Mode2CardTheme.entries.forEach { theme ->
                        FilterChip(
                            selected = vm.mode2CardTheme == theme,
                            onClick = {
                                vm.selectMode(
                                    PosterMode.PHOTO3D,
                                    output = PosterOutputFormat.FOTO_LIVE,
                                    cardTheme = theme,
                                    animMode = vm.fotoLiveAnimMode,
                                )
                            },
                            label = { Text(theme.label) },
                        )
                    }
                }
            }
        }
        Card(
            onClick = {
                vm.selectMode(
                    PosterMode.PHOTO3D,
                    output = PosterOutputFormat.VIDEO,
                    cardTheme = Mode2CardTheme.GLASSMORPHISM,
                    animMode = FotoLiveAnimMode.WAVE,
                )
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        com.nanzbeatles.nanas.utils.AppLocaleManager.localized(
                            "Mode 2: Video Poster (MP4 + Song)",
                            "Mode 2: Poster Video (MP4 + Lagu)"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized(
                        "Render HD/Full HD .MP4 video (30fps) with floating glass cards, slow photo zoom, custom song soundtrack, duration & lyrics preview.",
                        "Render video .MP4 HD/Full HD (30fps) dengan kartu kaca transparan bergelombang halus, animasi zoom sangat pelan pada foto, serta bebas pilih lagu pengiring, durasi & pratinjau lirik."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Video Animation Mode:", "Pilih Mode Animasi Video:"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FotoLiveAnimMode.entries.forEach { anim ->
                        FilterChip(
                            selected = vm.fotoLiveAnimMode == anim,
                            onClick = {
                                vm.selectMode(
                                    PosterMode.PHOTO3D,
                                    output = PosterOutputFormat.VIDEO,
                                    cardTheme = vm.mode2CardTheme,
                                    animMode = anim,
                                )
                            },
                            label = { Text(anim.label) },
                        )
                    }
                }
                Text(
                    com.nanzbeatles.nanas.utils.AppLocaleManager.localized("Video Card Theme:", "Pilih Tema Kartu Video:"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Mode2CardTheme.entries.forEach { theme ->
                        FilterChip(
                            selected = vm.mode2CardTheme == theme,
                            onClick = {
                                vm.selectMode(
                                    PosterMode.PHOTO3D,
                                    output = PosterOutputFormat.VIDEO,
                                    cardTheme = theme,
                                    animMode = vm.fotoLiveAnimMode,
                                )
                            },
                            label = { Text(theme.label) },
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 2. Pilih lagu dari daftar putar (tanpa kolom pencarian, langsung daftar lagu playlist)
// ---------------------------------------------------------------------------------------------

@Composable
private fun SongsStep(vm: PosterViewModel) {
    val songs by vm.playlistSongs.collectAsState()

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Daftar putar: ${vm.playlistName}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            when {
                !vm.hasMaxSongs -> "Pilih lagu dari daftar putar ini (${vm.selectedSongs.size} dipilih • Tanpa batas maksimal)"
                vm.minSongs == vm.maxSongs -> "Pilih ${vm.maxSongs} lagu dari daftar putar ini (${vm.selectedSongs.size}/${vm.maxSongs})"
                else -> "Pilih ${vm.minSongs} sampai ${vm.maxSongs} lagu dari daftar putar ini (${vm.selectedSongs.size}/${vm.maxSongs})"
            },
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        if (vm.playlistLoading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (songs.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "Daftar putar ini belum memiliki lagu. Tambahkan lagu ke daftar putar terlebih dahulu.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(songs, key = { it.id }) { song ->
                    val checked = vm.selectedSongs.any { it.id == song.id }
                    val orderIdx = vm.selectedSongs.indexOfFirst { it.id == song.id }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.toggleSong(song) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = song.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Text(
                                song.artist,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (orderIdx >= 0) {
                            Box(
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${orderIdx + 1}",
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Checkbox(checked = checked, onCheckedChange = { vm.toggleSong(song) })
                    }
                }
            }
        }
        Button(
            onClick = { vm.confirmSongs() },
            enabled = vm.selectedSongs.size in vm.minSongs..vm.maxSongs && !vm.cardsLoading,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
        ) {
            if (vm.cardsLoading) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(if (vm.mode == PosterMode.PHOTO3D) "Lanjut ke Editor" else "Lanjut")
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 3. Foto orang
// ---------------------------------------------------------------------------------------------

@Composable
private fun PhotosStep(vm: PosterViewModel) {
    val multiPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(PosterMetrics.MAX_PHOTOS)
    ) { uris -> vm.addPhotos(uris) }
    val singlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) vm.addPhotos(listOf(uri)) }

    val single = vm.maxPhotos == 1
    fun launchPicker() {
        val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        if (single) singlePicker.launch(req) else multiPicker.launch(req)
    }

    val loading = vm.photos.any { it.status == SlotStatus.LOADING }
    val ready = vm.readyPhotos.size

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (single) {
                "Pilih 1 foto terbaik. Foto akan ditingkatkan ke HD terlebih dahulu, lalu karakter dan background dipisahkan otomatis."
            } else {
                "Tambahkan minimal 1 foto (maksimal ${PosterMetrics.MAX_PHOTOS} foto). " +
                    "Foto otomatis dibuat HD terlebih dahulu sebelum penghapusan background."
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            vm.photos.forEach { slot ->
                Box(
                    Modifier
                        .size(104.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    AsyncImage(
                        model = slot.uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    when (slot.status) {
                        SlotStatus.LOADING -> Box(
                            Modifier
                                .fillMaxSize()
                                .background(Color(0x99000000)),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp, color = Color.White) }
                        SlotStatus.ERROR -> Box(
                            Modifier
                                .fillMaxSize()
                                .background(Color(0xCC000000))
                                .clickable { vm.retry(slot) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Coba lagi", tint = Color.White)
                        }
                        SlotStatus.DONE -> Unit
                    }
                    IconButton(
                        onClick = { vm.removePhoto(slot) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(32.dp),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Hapus", tint = Color.White)
                    }
                }
            }
            if (vm.photos.size < vm.maxPhotos) {
                Box(
                    Modifier
                        .size(104.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(12.dp))
                        .clickable { launchPicker() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah foto")
                }
            }
        }
        vm.photoValidationMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        vm.photos.firstOrNull { it.error != null }?.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        vm.photos.firstOrNull { !it.notice.isNullOrBlank() }?.notice?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (loading) {
            val activeMsg = vm.photos.firstOrNull { it.status == SlotStatus.LOADING }?.statusMessage
                ?: "Membuat foto HD & memproses pemisahan karakter... mohon tunggu sebentar."
            Text(activeMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        } else {
            val hdEngines = vm.photos.mapNotNull { it.hdEngineLabel }.distinct()
            val cutoutEngines = vm.photos.mapNotNull { it.engineLabel }.distinct()
            if (hdEngines.isNotEmpty() || cutoutEngines.isNotEmpty()) {
                val summary = buildList {
                    if (hdEngines.isNotEmpty()) add("HD: ${hdEngines.joinToString(", ")}")
                    if (cutoutEngines.isNotEmpty()) add("Potong: ${cutoutEngines.joinToString(", ")}")
                }.joinToString(" • ")
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        var showRemoveBgDialog by remember { mutableStateOf(false) }
        var keyDraft by remember(vm.removeBgApiKey) { mutableStateOf(vm.removeBgApiKey) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (vm.removeBgApiKey.isNotBlank()) {
                    "remove.bg API aktif (${vm.removeBgApiKey.take(4)}••••)"
                } else {
                    "Mode tanpa API key (BRIA RMBG-1.4 / iLoveIMG / BiRefNet)"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                keyDraft = vm.removeBgApiKey
                showRemoveBgDialog = true
            }) {
                Text(if (vm.removeBgApiKey.isNotBlank()) "Ubah API Key" else "API Key remove.bg")
            }
        }
        if (showRemoveBgDialog) {
            AlertDialog(
                onDismissRequest = { showRemoveBgDialog = false },
                title = { Text("API Key remove.bg (Opsional)") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Endpoint api.remove.bg mewajibkan API key. Biarkan kosong jika ingin tetap memakai AI gratis tanpa API key (BRIA RMBG-1.4, iLoveIMG & BiRefNet).",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedTextField(
                            value = keyDraft,
                            onValueChange = { keyDraft = it },
                            label = { Text("X-Api-Key remove.bg") },
                            placeholder = { Text("Kosongkan untuk tanpa API key") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val changed = keyDraft.trim() != vm.removeBgApiKey
                        vm.updateRemoveBgApiKey(keyDraft)
                        showRemoveBgDialog = false
                        if (changed && keyDraft.isNotBlank() && vm.photos.isNotEmpty()) {
                            vm.photos.forEach { if (it.status != SlotStatus.LOADING) vm.retry(it) }
                        }
                    }) { Text("Simpan") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        vm.updateRemoveBgApiKey("")
                        keyDraft = ""
                        showRemoveBgDialog = false
                    }) { Text("Hapus Key") }
                },
            )
        }

        Button(
            onClick = {
                if (ready >= 1) {
                    vm.currentPhoto = 0
                    vm.goTo(PosterStep.CUTOUT)
                } else {
                    vm.goTo(PosterStep.BACKGROUND)
                }
            },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (ready >= 1) "Lanjut" else "Lanjut (Tanpa foto)") }
    }
}

// ---------------------------------------------------------------------------------------------
// 4. Hapus background + koreksi manual
// ---------------------------------------------------------------------------------------------

@Composable
private fun CutoutStep(vm: PosterViewModel) {
    val ready = vm.photos.filter { it.original != null }
    if (ready.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Belum ada foto yang siap. Kembali dan tambahkan foto.")
            OutlinedButton(onClick = { vm.back() }) {
                Text("Kembali")
            }
        }
        return
    }
    val index = vm.currentPhoto.coerceIn(0, ready.lastIndex)
    val slot = ready[index]
    val editor = slot.editor
    val isReprocessing = slot.status == SlotStatus.LOADING

    var erase by remember(slot.id) { mutableStateOf(true) }
    var brushDp by remember(slot.id) { mutableFloatStateOf(28f) }
    var hardness by remember(slot.id) { mutableFloatStateOf(0.7f) }
    var revision by remember(slot.id, editor) { mutableIntStateOf(0) }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        if (ready.size > 1) {
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ready.forEachIndexed { i, _ ->
                    FilterChip(
                        selected = i == index,
                        onClick = { vm.currentPhoto = i },
                        label = { Text("Foto ${i + 1}") },
                    )
                }
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
        ) {
            val original = slot.original
            if (original != null) {
                CutoutBrushCanvas(
                    editor = editor,
                    original = original,
                    showOriginal = slot.keepOriginal || editor == null,
                    erase = erase,
                    brushDp = brushDp,
                    hardness = hardness,
                    revision = revision,
                    onChanged = { revision++ },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (isReprocessing) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xAA000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        CircularProgressIndicator(color = Color.White)
                        Text(
                            text = slot.statusMessage ?: "Memproses AI...",
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = slot.engineLabel?.let { "Diproses oleh: $it" } ?: "Belum diproses",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { vm.retry(slot) },
                    enabled = !isReprocessing,
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Coba Ulang AI")
                }
            }
            slot.notice?.let {
                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = slot.keepOriginal,
                    onCheckedChange = { if (editor != null) slot.keepOriginal = it },
                    enabled = editor != null && !isReprocessing,
                )
                Spacer(Modifier.width(8.dp))
                Text("Pakai foto asli (tanpa hapus background)", style = MaterialTheme.typography.bodyMedium)
            }
            slot.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (editor != null && !slot.keepOriginal) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(selected = erase, onClick = { erase = true }, label = { Text("Hapus") })
                    FilterChip(selected = !erase, onClick = { erase = false }, label = { Text("Pulihkan") })
                    IconButton(
                        onClick = { editor.undo(); revision++ },
                        enabled = revision >= 0 && editor.canUndo && !isReprocessing,
                    ) { Icon(Icons.Rounded.Undo, contentDescription = "Undo") }
                    IconButton(
                        onClick = { editor.redo(); revision++ },
                        enabled = revision >= 0 && editor.canRedo && !isReprocessing,
                    ) { Icon(Icons.Rounded.Redo, contentDescription = "Redo") }
                    IconButton(
                        onClick = {
                            editor.resetToAuto()
                            revision++
                        },
                        enabled = !isReprocessing,
                    ) { Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset ke hasil otomatis") }
                }
                SliderRow("Ukuran kuas", brushDp, 8f..80f, onChange = { brushDp = it })
                SliderRow("Kekerasan kuas", hardness, 0f..1f, onChange = { hardness = it })
            }
        }

        Button(
            onClick = { vm.finishCutouts() },
            enabled = !isReprocessing,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        ) {
            Text(
                if (vm.mode == PosterMode.PHOTO3D || vm.returnToEditorFromCutout) {
                    "Terapkan ke Editor"
                } else {
                    "Lanjut"
                }
            )
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onFinished: (() -> Unit)? = null,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            onValueChangeFinished = onFinished,
        )
    }
}

/** Kanvas kuas: latar kotak-kotak, satu jari melukis, dua jari zoom/geser. */
@Composable
private fun CutoutBrushCanvas(
    editor: CutoutEditor?,
    original: Bitmap,
    showOriginal: Boolean,
    erase: Boolean,
    brushDp: Float,
    hardness: Float,
    revision: Int,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val brushPx = with(density) { brushDp.dp.toPx() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var cursor by remember { mutableStateOf<Offset?>(null) }
    val imgW = editor?.width ?: original.width
    val imgH = editor?.height ?: original.height
    val canPaint = editor != null && !showOriginal

    Canvas(
        modifier = modifier
            .pointerInput(editor, canPaint, erase, brushPx, hardness) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val viewW = size.width.toFloat()
                    val viewH = size.height.toFloat()
                    val fit = min(viewW / imgW, viewH / imgH)
                    val center = Offset(viewW / 2f, viewH / 2f)

                    fun toImage(p: Offset): Offset {
                        val s = fit * zoom
                        val tl = Offset(center.x - imgW * s / 2f + pan.x, center.y - imgH * s / 2f + pan.y)
                        return Offset((p.x - tl.x) / s, (p.y - tl.y) / s)
                    }

                    fun paintAt(p: Offset) {
                        val ed = editor ?: return
                        val ip = toImage(p)
                        val r = (brushPx / 2f) / (fit * zoom)
                        ed.brush(ip.x, ip.y, r, hardness, erase)
                    }

                    var multi = false
                    var started = false
                    var last = down.position
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            multi = true
                            cursor = null
                            val zc = event.calculateZoom()
                            val pc = event.calculatePan()
                            val cc = event.calculateCentroid()
                            val newZoom = (zoom * zc).coerceIn(1f, 8f)
                            val ratio = newZoom / zoom
                            val v = cc - center
                            pan = if (newZoom <= 1.01f) Offset.Zero
                            else Offset(
                                v.x * (1 - ratio) + pan.x * ratio + pc.x,
                                v.y * (1 - ratio) + pan.y * ratio + pc.y,
                            )
                            zoom = newZoom
                            event.changes.forEach { it.consume() }
                        } else if (!multi && pressed.size == 1 && canPaint) {
                            val c = pressed[0]
                            if (!started) {
                                editor?.beginStroke()
                                started = true
                                paintAt(last)
                            }
                            val rScreen = brushPx / 2f
                            val dist = hypot(c.position.x - last.x, c.position.y - last.y)
                            val step = max(1f, rScreen * 0.35f)
                            val n = max(1, ceil(dist / step).toInt())
                            for (k in 1..n) {
                                val t = k / n.toFloat()
                                paintAt(Offset(last.x + (c.position.x - last.x) * t, last.y + (c.position.y - last.y) * t))
                            }
                            last = c.position
                            cursor = c.position
                            onChanged()
                            c.consume()
                        }
                    } while (event.changes.any { it.pressed })
                    cursor = null
                    if (started) onChanged()
                }
            }
    ) {
        @Suppress("UNUSED_VARIABLE") val rev = revision
        val fit = min(size.width / imgW, size.height / imgH)
        val s = fit * zoom
        val dw = imgW * s
        val dh = imgH * s
        val tl = Offset(size.width / 2f - dw / 2f + pan.x, size.height / 2f - dh / 2f + pan.y)

        // latar kotak-kotak
        drawRect(Color(0xFFBDBDBD))
        val tile = 12.dp.toPx()
        var y = 0f
        var row = 0
        while (y < size.height) {
            var x = if (row % 2 == 0) tile else 0f
            while (x < size.width) {
                drawRect(Color(0xFFE6E6E6), Offset(x, y), Size(tile, tile))
                x += tile * 2f
            }
            y += tile
            row++
        }

        val bmp = if (showOriginal || editor == null) original else editor.bitmap
        drawImage(
            image = bmp.asImageBitmap(),
            dstOffset = IntOffset(tl.x.toInt(), tl.y.toInt()),
            dstSize = IntSize(dw.toInt().coerceAtLeast(1), dh.toInt().coerceAtLeast(1)),
        )

        cursor?.let {
            drawCircle(Color.White, radius = brushPx / 2f, center = it, style = Stroke(width = 2.dp.toPx()))
            drawCircle(Color.Black, radius = brushPx / 2f + 2.dp.toPx(), center = it, style = Stroke(width = 1.dp.toPx()))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 5. Background
// ---------------------------------------------------------------------------------------------

@Composable
private fun BackgroundStep(vm: PosterViewModel) {
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(PosterMetrics.MAX_BACKGROUNDS)
    ) { uris -> vm.addBackgrounds(uris) }
    val singleBgPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) vm.setCustomMode2Background(uri) }
    var blur by remember { mutableFloatStateOf(vm.bgBlur) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (vm.mode == PosterMode.PHOTO3D) {
                "Default background Mode 2 memakai latar foto asli bila foto ditambahkan (hitam saat tanpa foto), dan tetap bebas diganti."
            } else {
                "Background foto bersifat opsional. Jika tidak menambahkan foto, poster memakai background bawaan hitam (#000000)."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (vm.mode == PosterMode.PHOTO3D) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = vm.mode2BgChoice == Mode2BackgroundChoice.ORIGINAL_PHOTO,
                    onClick = { vm.selectMode2BackgroundChoice(Mode2BackgroundChoice.ORIGINAL_PHOTO) },
                    label = { Text("Latar Foto Asli") },
                )
                FilterChip(
                    selected = vm.mode2BgChoice == Mode2BackgroundChoice.BLACK_DEFAULT,
                    onClick = { vm.selectMode2BackgroundChoice(Mode2BackgroundChoice.BLACK_DEFAULT) },
                    label = { Text("Hitam") },
                )
                FilterChip(
                    selected = vm.mode2BgChoice == Mode2BackgroundChoice.CUSTOM_PHOTO,
                    onClick = { vm.selectMode2BackgroundChoice(Mode2BackgroundChoice.CUSTOM_PHOTO) },
                    label = { Text("Foto Lain") },
                )
                FilterChip(
                    selected = vm.mode2BgChoice == Mode2BackgroundChoice.SOLID_COLOR,
                    onClick = { vm.selectMode2BackgroundChoice(Mode2BackgroundChoice.SOLID_COLOR) },
                    label = { Text("Warna polos") },
                )
                FilterChip(
                    selected = vm.mode2BgChoice == Mode2BackgroundChoice.GRADIENT,
                    onClick = { vm.selectMode2BackgroundChoice(Mode2BackgroundChoice.GRADIENT) },
                    label = { Text("Gradasi") },
                )
            }

            when (vm.mode2BgChoice) {
                Mode2BackgroundChoice.BLACK_DEFAULT -> {
                    Text(
                        "Memakai latar belakang bawaan Hitam Murni (#000000).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Mode2BackgroundChoice.ORIGINAL_PHOTO -> {
                    val previewBmp = vm.readyPhotos.firstOrNull()?.let { it.cleanBackground ?: it.original }
                    if (previewBmp != null) {
                        androidx.compose.foundation.Image(
                            bitmap = previewBmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(120.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                    Text(
                        "Memakai latar foto asli yang sudah dibersihkan dari subjek.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Mode2BackgroundChoice.CUSTOM_PHOTO -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val customBmp = vm.customMode2Bg
                        if (customBmp != null) {
                            Box(
                                Modifier
                                    .size(104.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            ) {
                                androidx.compose.foundation.Image(
                                    bitmap = customBmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                IconButton(
                                    onClick = { vm.clearCustomMode2Background() },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(32.dp),
                                ) { Icon(Icons.Rounded.Close, contentDescription = "Hapus", tint = Color.White) }
                            }
                        }
                        Box(
                            Modifier
                                .size(104.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(12.dp))
                                .clickable {
                                    singleBgPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Add, contentDescription = "Pilih foto background") }
                    }
                    if (vm.customMode2Bg == null) {
                        Text(
                            "Belum memilih foto background — akan memakai Hitam (#000000) bawaan jika langsung lanjut.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Mode2BackgroundChoice.SOLID_COLOR -> SolidColorPresetRow(
                    selectedColor = vm.solidColor,
                    onSelect = { vm.solidColor = it },
                )
                Mode2BackgroundChoice.GRADIENT -> GradientPresetRow(
                    selectedIndex = vm.gradientIndex,
                    onSelect = { vm.gradientIndex = it },
                )
            }
        } else {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = vm.bgMode == BackgroundMode.SOLID && vm.solidColor == SOLID_BG_PRESETS[0],
                    onClick = { vm.useDefaultBlackBackground() },
                    label = { Text("Bawaan Hitam") },
                )
                FilterChip(
                    selected = vm.bgMode == BackgroundMode.PHOTO,
                    onClick = { vm.bgMode = BackgroundMode.PHOTO },
                    label = { Text("Foto (Opsional)") },
                )
                FilterChip(
                    selected = vm.bgMode == BackgroundMode.SOLID && vm.solidColor != SOLID_BG_PRESETS[0],
                    onClick = { vm.bgMode = BackgroundMode.SOLID },
                    label = { Text("Warna polos") },
                )
                FilterChip(
                    selected = vm.bgMode == BackgroundMode.GRADIENT,
                    onClick = { vm.bgMode = BackgroundMode.GRADIENT },
                    label = { Text("Gradasi") },
                )
            }

            when (vm.bgMode) {
                BackgroundMode.PHOTO -> {
                    Text(
                        "Opsional: pilih 1 sampai ${PosterMetrics.MAX_BACKGROUNDS} foto untuk kolase background, " +
                            "atau langsung lanjut menggunakan background hitam bawaan.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        vm.bgBlurred.forEachIndexed { i, bmp ->
                            Box(
                                Modifier
                                    .size(100.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            ) {
                                androidx.compose.foundation.Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                IconButton(
                                    onClick = { vm.removeBackgroundPhoto(i) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(32.dp),
                                ) { Icon(Icons.Rounded.Close, contentDescription = "Hapus", tint = Color.White) }
                            }
                        }
                        if (vm.bgCount < PosterMetrics.MAX_BACKGROUNDS) {
                            Box(
                                Modifier
                                    .size(100.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(12.dp))
                                    .clickable {
                                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Add, contentDescription = "Tambah background") }
                        }
                    }
                    if (vm.bgCount > 0) {
                        Text("Tingkat blur", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = blur,
                            onValueChange = { blur = it },
                            onValueChangeFinished = { vm.applyBlur(blur) },
                        )
                    }
                    if (vm.bgLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Memproses background...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                BackgroundMode.SOLID -> SolidColorPresetRow(
                    selectedColor = vm.solidColor,
                    onSelect = { vm.solidColor = it },
                )
                BackgroundMode.GRADIENT -> GradientPresetRow(
                    selectedIndex = vm.gradientIndex,
                    onSelect = { vm.gradientIndex = it },
                )
            }
        }

        val ctaText = if (vm.effectiveBgMode == BackgroundMode.SOLID && vm.effectiveSolidColor == SOLID_BG_PRESETS[0]) {
            "Lanjut (Background Hitam)"
        } else {
            "Lanjut ke editor"
        }
        Button(
            onClick = { vm.enterEditor() },
            enabled = vm.canContinueFromBackground() && !vm.bgLoading,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(ctaText) }
    }
}

@Composable
private fun SolidColorPresetRow(
    selectedColor: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SOLID_BG_PRESETS.forEach { c ->
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .border(
                        if (selectedColor == c) 3.dp else 1.dp,
                        if (selectedColor == c) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        CircleShape,
                    )
                    .clickable { onSelect(c) }
            )
        }
    }
}

@Composable
private fun GradientPresetRow(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GRADIENT_BG_PRESETS.forEachIndexed { i, (a, b) ->
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(Color(a), Color(b))))
                    .border(
                        if (selectedIndex == i) 3.dp else 1.dp,
                        if (selectedIndex == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        CircleShape,
                    )
                    .clickable { onSelect(i) }
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 6. Editor + export
// ---------------------------------------------------------------------------------------------

@Composable
private fun EditorStep(vm: PosterViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Bitmap?>(null) }
    var pendingLiveVideo by remember { mutableStateOf<File?>(null) }
    var pendingPosterVideo by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }

    val isFotoLive = vm.isFotoLiveMode
    val isVideoMode = vm.isVideoMode
    val isAnimatedMode = isFotoLive || isVideoMode

    var livePhotoTimeSec by remember { mutableStateOf<Float?>(null) }
    var targetFrameSeq by remember { mutableIntStateOf(0) }
    val recordedFrameSeq = remember { java.util.concurrent.atomic.AtomicInteger(0) }
    var isPreviewingLivePhoto by remember { mutableStateOf(false) }
    var isExportingLivePhoto by remember { mutableStateOf(false) }
    var liveExportProgress by remember { mutableFloatStateOf(0f) }
    var exportStageText by remember { mutableStateOf<String?>(null) }
    var showVideoAudioDialog by remember { mutableStateOf(false) }
    var previewJob by remember { mutableStateOf<Job?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val bmp = pending
        val motionJpg = pendingLiveVideo
        val posterMp4 = pendingPosterVideo
        pending = null
        pendingLiveVideo = null
        pendingPosterVideo = null
        if (granted && bmp != null) {
            vm.save(bmp) { result -> message = resultMessage(result); busy = false }
        } else if (granted && motionJpg != null) {
            vm.saveLivePhotoFile(motionJpg) { result ->
                message = resultMessage(result)
                busy = false
                isExportingLivePhoto = false
                exportStageText = null
            }
        } else if (granted && posterMp4 != null) {
            vm.savePosterVideoFile(posterMp4) { result ->
                message = resultMessage(result)
                busy = false
                isExportingLivePhoto = false
                exportStageText = null
            }
        } else {
            busy = false
            isExportingLivePhoto = false
            exportStageText = null
            message = "Izin penyimpanan ditolak. Gunakan tombol Bagikan, atau izinkan penyimpanan di pengaturan."
        }
    }

    suspend fun capture(): Bitmap? = try {
        layer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
    } catch (_: Exception) {
        null
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        livePhotoTimeSec = null
        isPreviewingLivePhoto = false
    }

    fun playLivePhotoPreview() {
        if (!isAnimatedMode || isExportingLivePhoto) return
        previewJob?.cancel()
        vm.select(null)
        vm.prepareLivePhotoMode2()
        previewJob = scope.launch {
            isPreviewingLivePhoto = true
            try {
                livePhotoTimeSec = 0f
                val startNs = withFrameNanos { it }
                if (isVideoMode) {
                    val loopDurSec = vm.videoDurationSec.coerceIn(3, 300).toFloat()
                    while (true) {
                        val nowNs = withFrameNanos { it }
                        val elapsedSec = ((nowNs - startNs).coerceAtLeast(0L).toDouble() / 1_000_000_000.0).toFloat()
                        livePhotoTimeSec = elapsedSec % loopDurSec
                    }
                } else {
                    val durationNs = PosterLivePhotoSpec.DURATION_MS * 1_000_000L
                    while (true) {
                        val nowNs = withFrameNanos { it }
                        val elapsedNs = (nowNs - startNs).coerceAtLeast(0L)
                        if (elapsedNs >= durationNs) break
                        val sec = (elapsedNs.toDouble() / 1_000_000_000.0).toFloat()
                        livePhotoTimeSec = if (sec >= PosterLivePhotoSpec.SETTLED_STATIC_SEC) null else sec
                    }
                }
            } finally {
                livePhotoTimeSec = null
                isPreviewingLivePhoto = false
            }
        }
    }

    fun togglePreview() {
        if (isPreviewingLivePhoto) stopPreview() else playLivePhotoPreview()
    }

    // Putar pratinjau otomatis saat masuk / beralih ke Mode Foto Live atau Video
    LaunchedEffect(vm.outputFormat, vm.mode) {
        if (vm.isFotoLiveMode || vm.isVideoMode) {
            playLivePhotoPreview()
        } else {
            stopPreview()
        }
    }

    // Jika user memilih elemen untuk digeser/edit saat pratinjau Video sedang berjalan, jeda pratinjau agar mudah diatur
    LaunchedEffect(vm.selectedId) {
        if (vm.selectedId != null && vm.isVideoMode && isPreviewingLivePhoto) {
            stopPreview()
        }
    }

    fun doExportMotionPhoto(shareAfter: Boolean) {
        if (busy || isExportingLivePhoto) return
        stopPreview()
        busy = true
        isExportingLivePhoto = true
        liveExportProgress = 0f
        exportStageText = "Merender Foto Live resolusi penuh..."
        vm.select(null)
        vm.prepareLivePhotoMode2()

        scope.launch {
            val (origW, origH) = vm.targetExportResolution()
            val tempJpegFile = vm.createTempLivePhotoFile()

            val result = PosterLiveVideoExporter.exportMotionPhotoNative(
                outputJpegFile = tempJpegFile,
                origWidth = origW,
                origHeight = origH,
                renderStillBitmap = { targetW, targetH ->
                    val renderer = withContext(Dispatchers.Main) {
                        vm.createNativeRenderer(
                            width = targetW,
                            height = targetH,
                            loopContinuous = false,
                            animDurationSec = PosterLivePhotoSpec.DURATION_SEC,
                        )
                    }
                    try {
                        renderer.renderStaticBitmap()
                    } finally {
                        renderer.release()
                    }
                },
                createMicroVideoSession = { videoW, videoH ->
                    val renderer = withContext(Dispatchers.Main) {
                        vm.createNativeRenderer(
                            width = videoW,
                            height = videoH,
                            loopContinuous = false,
                            animDurationSec = PosterLivePhotoSpec.DURATION_SEC,
                        )
                    }
                    object : PosterLiveVideoExporter.NativeLivePhotoRenderSession {
                        override suspend fun renderFrame(
                            canvas: android.graphics.Canvas,
                            frameIndex: Int,
                            totalFrames: Int,
                            timeSec: Float?,
                        ) {
                            renderer.renderFrame(canvas = canvas, timeSec = timeSec)
                        }

                        override fun release() {
                            renderer.release()
                        }
                    }
                },
                onProgress = { p ->
                    liveExportProgress = p
                    exportStageText = "Merender Foto Live HD (${(p * 100).toInt()}%)..."
                },
            )

            val outFile = result.getOrNull()
            if (outFile == null) {
                busy = false
                isExportingLivePhoto = false
                exportStageText = null
                message = result.exceptionOrNull()?.message ?: "Gagal membuat Foto Live / Motion Photo"
                return@launch
            }

            if (shareAfter) {
                busy = false
                isExportingLivePhoto = false
                exportStageText = null
                val uri = vm.shareLivePhotoFile(outFile)
                if (uri == null) {
                    message = "Gagal menyiapkan Foto Live untuk dibagikan"
                } else {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Bagikan Foto Live (Motion Photo .JPG)"))
                }
            } else {
                vm.saveLivePhotoFile(outFile) { saveRes ->
                    if (saveRes is PosterSaveResult.NeedsPermission) {
                        pendingLiveVideo = outFile
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                    } else {
                        busy = false
                        isExportingLivePhoto = false
                        exportStageText = null
                        message = resultMessage(saveRes)
                    }
                }
            }
        }
    }

    fun doExportPosterVideo(shareAfter: Boolean) {
        if (busy || isExportingLivePhoto) return
        stopPreview()
        busy = true
        isExportingLivePhoto = true
        liveExportProgress = 0f
        exportStageText = "Menyiapkan render video ${vm.videoQuality.label}..."
        vm.select(null)
        vm.prepareLivePhotoMode2()

        scope.launch {
            // 1. Siapkan audio (lagu pilihan / tanpa audio)
            val audioResult = vm.resolveVideoAudioFile { stage, prog ->
                exportStageText = stage
                liveExportProgress = prog
            }
            if (audioResult.isFailure && vm.videoAudioSource == VideoAudioSource.SONG) {
                val err = audioResult.exceptionOrNull()?.message ?: "Gagal memuat audio lagu"
                busy = false
                isExportingLivePhoto = false
                exportStageText = null
                message = "Gagal menyiapkan lagu pengiring: $err. Coba lagi atau ubah sumber audio."
                return@launch
            }
            val audioFile = audioResult.getOrNull()

            val (origW, origH) = vm.targetExportResolution()
            val tempMp4File = vm.createTempPosterVideoFile()
            val durSec = vm.videoDurationSec.coerceIn(3, 300).toFloat()
            val quality = vm.videoQuality

            // 2. Render 100% off-screen pada resolusi penuh (1080p Full HD / 720p HD) tanpa VSync stall
            val result = PosterLiveVideoExporter.exportPosterVideoNative(
                outputFile = tempMp4File,
                origWidth = origW,
                origHeight = origH,
                durationSec = durSec,
                quality = quality,
                audioFile = audioFile,
                createFrameSession = { videoW, videoH ->
                    val renderer = withContext(Dispatchers.Main) {
                        vm.createNativeRenderer(
                            width = videoW,
                            height = videoH,
                            loopContinuous = true,
                            animDurationSec = durSec,
                        )
                    }
                    object : PosterLiveVideoExporter.NativeVideoRenderSession {
                        override suspend fun renderFrame(
                            canvas: android.graphics.Canvas,
                            frameIndex: Int,
                            totalFrames: Int,
                            timeSec: Float,
                        ) {
                            renderer.renderFrame(canvas = canvas, timeSec = timeSec)
                        }

                        override fun release() {
                            renderer.release()
                        }
                    }
                },
                onProgress = { stage, p ->
                    exportStageText = stage
                    liveExportProgress = (0.18f + p * 0.82f).coerceIn(0f, 1f)
                },
            )

            val outFile = result.getOrNull()
            if (outFile == null) {
                busy = false
                isExportingLivePhoto = false
                exportStageText = null
                message = result.exceptionOrNull()?.message ?: "Gagal merender video poster"
                return@launch
            }

            if (shareAfter) {
                busy = false
                isExportingLivePhoto = false
                exportStageText = null
                val uri = vm.sharePosterVideoFile(outFile)
                if (uri == null) {
                    message = "Gagal menyiapkan video untuk dibagikan"
                } else {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "video/mp4"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Bagikan Poster Video (.MP4)"))
                }
            } else {
                vm.savePosterVideoFile(outFile) { saveRes ->
                    if (saveRes is PosterSaveResult.NeedsPermission) {
                        pendingPosterVideo = outFile
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                    } else {
                        busy = false
                        isExportingLivePhoto = false
                        exportStageText = null
                        message = resultMessage(saveRes)
                    }
                }
            }
        }
    }

    suspend fun renderStaticExportBitmap(): Bitmap? {
        if (vm.mode != PosterMode.PHOTO3D) {
            withFrameNanos { }
            return capture()
        }
        vm.select(null)
        vm.prepareLivePhotoMode2()
        val (origW, origH) = vm.targetExportResolution()
        val renderer = vm.createNativeRenderer(
            width = origW,
            height = origH,
            loopContinuous = false,
            animDurationSec = PosterLivePhotoSpec.DURATION_SEC,
        )
        return try {
            withContext(Dispatchers.Default) {
                renderer.renderStaticBitmap()
            }
        } catch (_: Throwable) {
            null
        } finally {
            renderer.release()
        }
    }

    fun doSaveStatic() {
        if (busy) return
        stopPreview()
        busy = true
        scope.launch {
            val bmp = renderStaticExportBitmap()
            if (bmp == null) {
                busy = false
                message = "Gagal membuat gambar poster"
                return@launch
            }
            vm.save(bmp) { result ->
                if (result is PosterSaveResult.NeedsPermission) {
                    pending = bmp
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                        permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    }
                } else {
                    message = resultMessage(result)
                    busy = false
                }
            }
        }
    }

    fun doShareStatic() {
        if (busy) return
        stopPreview()
        busy = true
        scope.launch {
            val bmp = renderStaticExportBitmap()
            if (bmp == null) {
                busy = false
                message = "Gagal membuat gambar poster"
                return@launch
            }
            vm.share(bmp) { uri ->
                busy = false
                if (uri == null) {
                    message = "Gagal menyiapkan gambar untuk dibagikan"
                } else {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Bagikan poster"))
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            val availW = maxWidth
            val availH = maxHeight
            val posterW = min(availW.value, availH.value * vm.effectiveAspectRatio).dp
            Box(contentAlignment = Alignment.Center) {
                PosterEditorSurface(
                    vm = vm,
                    captureLayer = layer,
                    modifier = Modifier.width(posterW),
                    livePhotoTimeSec = livePhotoTimeSec,
                    animDurationSec = if (isVideoMode) vm.videoDurationSec.toFloat() else PosterLivePhotoSpec.DURATION_SEC,
                    loopContinuous = isVideoMode,
                    frameSeq = targetFrameSeq,
                    onFrameRecorded = { seq -> recordedFrameSeq.set(seq) },
                )

                // Badge interaktif untuk Foto Live / Video
                if (isAnimatedMode) {
                    Surface(
                        onClick = ::togglePreview,
                        shape = RoundedCornerShape(50),
                        color = if (isPreviewingLivePhoto) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
                        } else {
                            Color.Black.copy(alpha = 0.62f)
                        },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (isVideoMode) {
                                Icon(
                                    if (isPreviewingLivePhoto) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            } else {
                                Canvas(Modifier.size(14.dp)) {
                                    val c = Offset(size.width / 2f, size.height / 2f)
                                    drawCircle(
                                        color = Color(0xFFFFD54F),
                                        radius = size.minDimension * 0.22f,
                                        center = c,
                                    )
                                    drawCircle(
                                        color = Color.White,
                                        radius = size.minDimension * 0.44f,
                                        center = c,
                                        style = Stroke(width = 1.4.dp.toPx()),
                                    )
                                }
                            }
                            Text(
                                text = when {
                                    isVideoMode -> "VIDEO • ${vm.videoDurationSec}s"
                                    isPreviewingLivePhoto -> "LIVE • 30FPS"
                                    else -> "FOTO LIVE"
                                },
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // Bar ringkas format output (Foto | Foto Live | Video) + tombol cepat Audio/Durasi untuk Video
        if (vm.mode == PosterMode.PHOTO3D) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                    modifier = if (isVideoMode) Modifier else Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PosterOutputFormat.entries.forEach { fmt ->
                            val selected = vm.outputFormat == fmt
                            Surface(
                                onClick = { if (!busy) vm.changeOutputFormat(fmt) },
                                shape = RoundedCornerShape(11.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = if (isVideoMode) Modifier else Modifier.weight(1f),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(
                                        horizontal = if (isVideoMode) 11.dp else 8.dp,
                                        vertical = 7.dp,
                                    ),
                                ) {
                                    Text(
                                        text = fmt.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
                if (isVideoMode) {
                    val qualShort = if (vm.videoQuality == PosterVideoQuality.FHD_1080) "1080p" else "720p"
                    val audioBadge = when (vm.videoAudioSource) {
                        VideoAudioSource.SONG -> {
                            val title = vm.videoAudioSong?.title ?: vm.cards.firstOrNull()?.song?.title ?: "Pilih Lagu"
                            val short = if (title.length > 12) "${title.take(12)}…" else title
                            "$short • ${vm.videoDurationSec}d • $qualShort"
                        }
                        VideoAudioSource.MUTE -> "Bisu • ${vm.videoDurationSec}d • $qualShort"
                    }
                    Surface(
                        onClick = { if (!busy) showVideoAudioDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = audioBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (isExportingLivePhoto && !exportStageText.isNullOrBlank()) {
            Text(
                text = exportStageText.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        val processingPhoto = vm.photos.firstOrNull { it.status == SlotStatus.LOADING }
        val failedPhoto = vm.photos.firstOrNull { it.status == SlotStatus.ERROR }
        if (processingPhoto != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text(
                            text = processingPhoto.statusMessage ?: "Memproses foto...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
                }
            }
        } else if (failedPhoto != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = failedPhoto.error ?: "Foto gagal diproses",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = { vm.retry(failedPhoto) }) { Text("Coba Lagi") }
                    TextButton(
                        onClick = {
                            vm.removePhotoFromEditor(vm.photos.indexOf(failedPhoto).coerceAtLeast(0))
                        },
                    ) { Text("Hapus") }
                }
            }
        }

        EditorPanel(
            vm = vm,
            onReplayPreview = ::playLivePhotoPreview,
        )
        Surface(
            tonalElevation = 4.dp,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        when {
                            isVideoMode -> doExportPosterVideo(shareAfter = true)
                            isFotoLive -> doExportMotionPhoto(shareAfter = true)
                            else -> doShareStatic()
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            isVideoMode -> "Bagikan Video"
                            isFotoLive -> "Bagikan FotoLive"
                            else -> "Bagikan"
                        }
                    )
                }
                Button(
                    onClick = {
                        when {
                            isVideoMode -> doExportPosterVideo(shareAfter = false)
                            isFotoLive -> doExportMotionPhoto(shareAfter = false)
                            else -> doSaveStatic()
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        if (isExportingLivePhoto) {
                            Spacer(Modifier.width(8.dp))
                            Text("${(liveExportProgress * 100).toInt()}%")
                        }
                    } else {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                isVideoMode -> "Simpan Video"
                                isFotoLive -> "Simpan FotoLive"
                                else -> "Simpan"
                            }
                        )
                    }
                }
            }
        }
    }

    if (showVideoAudioDialog) {
        VideoAudioDurationDialog(
            vm = vm,
            onDismiss = { showVideoAudioDialog = false },
        )
    }

    if (message != null) {
        AlertDialog(
            onDismissRequest = { message = null },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
            title = { Text("Poster") },
            text = { Text(message.orEmpty()) },
        )
    }
}

private fun formatSecMmSs(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

private fun formatSpeedX(speed: Float): String =
    String.format(java.util.Locale.US, "%.1fx", speed)

private enum class PosterPreviewSnippet { NONE, START, FULL, END }

@Composable
private fun PosterLyricEndpointRow(
    badgeText: String,
    badgeColor: Color,
    badgeTextColor: Color,
    lyricText: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = badgeColor,
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeTextColor,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Text(
            text = lyricText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun VideoAudioDurationDialog(
    vm: PosterViewModel,
    onDismiss: () -> Unit,
) {
    val playerConnection = LocalPlayerConnection.current
    val allPlaylistSongs by vm.playlistSongs.collectAsState()
    val candidateSongs = remember(vm.selectedSongs.toList(), allPlaylistSongs) {
        val seen = LinkedHashSet<String>()
        val list = ArrayList<PosterSong>()
        vm.selectedSongs.forEach { if (seen.add(it.id)) list.add(it) }
        allPlaylistSongs.forEach { if (seen.add(it.id)) list.add(it) }
        list
    }
    val activeSong = vm.videoAudioSong ?: candidateSongs.firstOrNull()

    var previewSnippet by remember { mutableStateOf(PosterPreviewSnippet.NONE) }
    var previewStartMs by remember { mutableLongStateOf(0L) }
    var previewStopMs by remember { mutableLongStateOf(0L) }
    var previewPosMs by remember { mutableLongStateOf(0L) }

    fun stopAudioPreview() {
        if (previewSnippet != PosterPreviewSnippet.NONE) {
            playerConnection?.player?.pause()
            previewSnippet = PosterPreviewSnippet.NONE
        }
    }

    fun startAudioSnippet(
        snippet: PosterPreviewSnippet,
        song: PosterSong,
        fromMs: Long,
        toMs: Long,
    ) {
        val conn = playerConnection ?: return
        val player = conn.player
        if (previewSnippet == snippet) {
            stopAudioPreview()
            return
        }
        val safeFrom = fromMs.coerceAtLeast(0L)
        val safeTo = toMs.coerceAtLeast(safeFrom + 800L)
        previewStartMs = safeFrom
        previewStopMs = safeTo
        previewPosMs = safeFrom

        if (player.currentMediaItem?.mediaId != song.id) {
            val meta = MediaMetadata(
                id = song.id,
                title = song.title,
                artists = listOf(MediaMetadata.Artist(id = null, name = song.artist)),
                duration = song.durationSec.coerceAtLeast(1),
                thumbnailUrl = song.thumbnailUrl,
            )
            conn.playQueue(
                ListQueue(
                    title = song.title,
                    items = listOf(meta.toMediaItem()),
                    startIndex = 0,
                    position = safeFrom,
                )
            )
        } else {
            player.seekTo(safeFrom)
        }
        player.play()
        previewSnippet = snippet
    }

    LaunchedEffect(activeSong?.id, vm.videoAudioSource) {
        stopAudioPreview()
        if (vm.videoAudioSource == VideoAudioSource.SONG && activeSong != null) {
            if (vm.videoAudioSong == null) {
                vm.selectVideoAudioSong(activeSong)
            } else {
                vm.loadLyricsForVideoSong(activeSong)
            }
        }
    }

    LaunchedEffect(previewSnippet, previewStartMs, previewStopMs, activeSong?.id) {
        if (previewSnippet == PosterPreviewSnippet.NONE) return@LaunchedEffect
        val targetSongId = activeSong?.id ?: run {
            previewSnippet = PosterPreviewSnippet.NONE
            return@LaunchedEffect
        }
        delay(80L)
        var ensuredSeek = false
        var ticksSinceReady = 0
        var waitTicks = 0
        while (previewSnippet != PosterPreviewSnippet.NONE) {
            val player = playerConnection?.player ?: break
            val sameSong = player.currentMediaItem?.mediaId == targetSongId
            val state = player.playbackState

            if (!sameSong || state == Player.STATE_BUFFERING || state == Player.STATE_IDLE) {
                waitTicks++
                if (sameSong && !player.playWhenReady && waitTicks > 12) {
                    previewSnippet = PosterPreviewSnippet.NONE
                    break
                }
                if (waitTicks > 150) {
                    previewSnippet = PosterPreviewSnippet.NONE
                    break
                }
                delay(50L)
                continue
            }

            if (!ensuredSeek) {
                if (kotlin.math.abs(player.currentPosition - previewStartMs) > 1200L) {
                    player.seekTo(previewStartMs)
                    ensuredSeek = true
                    ticksSinceReady = 0
                    delay(60L)
                    continue
                }
                ensuredSeek = true
            }

            ticksSinceReady++
            val cur = player.currentPosition.coerceAtLeast(0L)
            previewPosMs = cur

            val pastStop = cur >= previewStopMs && (ticksSinceReady >= 4 || cur < previewStopMs + 1500L)
            if (pastStop || state == Player.STATE_ENDED) {
                player.pause()
                previewSnippet = PosterPreviewSnippet.NONE
                break
            }

            if (!player.playWhenReady) {
                previewSnippet = PosterPreviewSnippet.NONE
                break
            }
            delay(40L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (previewSnippet != PosterPreviewSnippet.NONE) {
                playerConnection?.player?.pause()
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            stopAudioPreview()
            onDismiss()
        },
        title = { Text("Audio, Lirik & Kualitas Video") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Kualitas Video (.MP4)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Kualitas Render (.MP4)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PosterVideoQuality.entries.forEach { qual ->
                            FilterChip(
                                selected = vm.videoQuality == qual,
                                onClick = { vm.videoQuality = qual },
                                label = { Text(qual.label) },
                            )
                        }
                    }
                }

                // 2. Sumber Audio
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Sumber Audio",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoAudioSource.entries.forEach { src ->
                            FilterChip(
                                selected = vm.videoAudioSource == src,
                                onClick = {
                                    if (src == VideoAudioSource.MUTE) stopAudioPreview()
                                    vm.videoAudioSource = src
                                    if (src == VideoAudioSource.SONG && activeSong != null) {
                                        vm.selectVideoAudioSong(activeSong)
                                    }
                                },
                                label = { Text(src.label) },
                            )
                        }
                    }
                }

                // 3. Durasi, Preview Awal/Akhir & Lirik
                if (vm.videoAudioSource == VideoAudioSource.SONG && activeSong != null) {
                    val songDurFloat = activeSong.durationSec.coerceAtLeast(3).toFloat()
                    val clampedStart = vm.videoAudioStartSec.coerceIn(0f, (songDurFloat - 3f).coerceAtLeast(0f))
                    val clampedEnd = vm.videoAudioEndSec.coerceIn((clampedStart + 3f).coerceAtMost(songDurFloat), songDurFloat)
                    val startInt = clampedStart.roundToInt()
                    val endInt = clampedEnd.roundToInt()
                    val startMs = (clampedStart * 1000L).toLong()
                    val endMs = (clampedEnd * 1000L).toLong().coerceAtLeast(startMs + 3000L)
                    val selDurationSec = (endInt - startInt).coerceAtLeast(3)

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Rentang Klip Lagu",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "${formatSecMmSs(startInt)} – ${formatSecMmSs(endInt)} (${selDurationSec}d)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            // 4 Preset Durasi
                            val presets = listOf(
                                15 to "15d",
                                30 to "30d",
                                60 to "60d",
                                -1 to "Penuh",
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                presets.forEach { (dur, label) ->
                                    val isSelected = if (dur == -1) {
                                        clampedStart <= 1f && clampedEnd >= minOf(songDurFloat, 300f) - 1f
                                    } else {
                                        selDurationSec == dur
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                stopAudioPreview()
                                                vm.applyVideoDurationPreset(dur)
                                            },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surface,
                                        border = if (isSelected) null else BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        ),
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 7.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }

                            RangeSlider(
                                value = clampedStart..clampedEnd,
                                onValueChange = { range ->
                                    if (range.endInclusive - range.start >= 3f) {
                                        stopAudioPreview()
                                        vm.updateVideoClipRange(range.start, range.endInclusive)
                                    }
                                },
                                valueRange = 0f..songDurFloat,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            // Tombol Audio Preview AWAL, KLIP PENUH, dan AKHIR agar tahu persis mulai & berhenti musik
                            val canPreviewAudio = playerConnection != null
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val startActive = previewSnippet == PosterPreviewSnippet.START
                                val fullActive = previewSnippet == PosterPreviewSnippet.FULL
                                val endActive = previewSnippet == PosterPreviewSnippet.END

                                Surface(
                                    onClick = {
                                        if (canPreviewAudio) {
                                            val previewEnd = minOf(endMs, startMs + 3500L)
                                            startAudioSnippet(PosterPreviewSnippet.START, activeSong, startMs, previewEnd)
                                        }
                                    },
                                    enabled = canPreviewAudio,
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (startActive) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surface,
                                    border = if (startActive) null else BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(
                                            if (startActive) Icons.Rounded.Stop else Icons.Rounded.FastRewind,
                                            contentDescription = null,
                                            tint = if (startActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            if (startActive) "Henti" else "Tes Awal",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (startActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }

                                Surface(
                                    onClick = {
                                        if (canPreviewAudio) {
                                            startAudioSnippet(PosterPreviewSnippet.FULL, activeSong, startMs, endMs)
                                        }
                                    },
                                    enabled = canPreviewAudio,
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (fullActive) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.weight(1.1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(
                                            if (fullActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = if (fullActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            if (fullActive) "Henti" else "Putar Klip",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (fullActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                        )
                                    }
                                }

                                Surface(
                                    onClick = {
                                        if (canPreviewAudio) {
                                            val previewFrom = maxOf(startMs, endMs - 3500L)
                                            startAudioSnippet(PosterPreviewSnippet.END, activeSong, previewFrom, endMs)
                                        }
                                    },
                                    enabled = canPreviewAudio,
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (endActive) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surface,
                                    border = if (endActive) null else BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(
                                            if (endActive) Icons.Rounded.Stop else Icons.Rounded.FastForward,
                                            contentDescription = null,
                                            tint = if (endActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            if (endActive) "Henti" else "Tes Akhir",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (endActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }

                            if (previewSnippet != PosterPreviewSnippet.NONE) {
                                val span = (previewStopMs - previewStartMs).coerceAtLeast(1L)
                                val frac = ((previewPosMs - previewStartMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                                val tag = when (previewSnippet) {
                                    PosterPreviewSnippet.START -> "Awal Klip"
                                    PosterPreviewSnippet.FULL -> "Seluruh Klip"
                                    PosterPreviewSnippet.END -> "Akhir Klip"
                                    PosterPreviewSnippet.NONE -> ""
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            "▶ Memutar $tag",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            "${formatSecMmSs((previewPosMs / 1000L).toInt())} / ${formatSecMmSs((previewStopMs / 1000L).toInt())}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(frac.coerceAtLeast(0.02f))
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(MaterialTheme.colorScheme.primary),
                                        )
                                    }
                                }
                            }

                            // Pratinjau Lirik AWAL & AKHIR + Daftar Lirik Selalu Terbuka
                            val lyrics = vm.videoSongLyrics
                            val playingLyricIdx = remember(lyrics, previewPosMs, previewSnippet) {
                                if (previewSnippet == PosterPreviewSnippet.NONE || lyrics.isEmpty()) -1
                                else lyrics.indexOfLast { it.time <= previewPosMs }.let { if (it >= 0) it else 0 }
                            }
                            val startLyricText = remember(lyrics, clampedStart, vm.videoSongLyricsLoading) {
                                when {
                                    vm.videoSongLyricsLoading -> "Mencari lirik..."
                                    lyrics.isEmpty() -> "(Lirik instrumental / tidak ditemukan)"
                                    else -> lyrics.findLast { it.time <= startMs }?.text
                                        ?: lyrics.firstOrNull()?.text
                                        ?: "(Lirik instrumental / tidak ditemukan)"
                                }
                            }
                            val endLyricText = remember(lyrics, clampedEnd, vm.videoSongLyricsLoading) {
                                when {
                                    vm.videoSongLyricsLoading -> "Mencari lirik..."
                                    lyrics.isEmpty() -> "(Lirik instrumental / tidak ditemukan)"
                                    else -> lyrics.findLast { it.time <= endMs }?.text
                                        ?: lyrics.lastOrNull()?.text
                                        ?: "(Lirik instrumental / tidak ditemukan)"
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (vm.videoSongLyricsLoading) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 2.dp)
                                            Text(
                                                "Mencari lirik lagu...",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    } else {
                                        val statusText = when {
                                            lyrics.isEmpty() -> "Lirik belum tersedia"
                                            vm.videoSongLyricsSynced -> "Lirik Sinkron${vm.videoSongLyricsProvider?.let { " • $it" }.orEmpty()}"
                                            else -> "Lirik Teks${vm.videoSongLyricsProvider?.let { " • $it" }.orEmpty()}"
                                        }
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (lyrics.isNotEmpty()) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = !vm.videoSongLyricsLoading) {
                                                vm.loadLyricsForVideoSong(activeSong, force = true)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Refresh,
                                            contentDescription = "Muat ulang lirik",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            "Muat Ulang",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }

                                PosterLyricEndpointRow(
                                    badgeText = "AWAL ${formatSecMmSs(startInt)}",
                                    badgeColor = MaterialTheme.colorScheme.primaryContainer,
                                    badgeTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    lyricText = startLyricText,
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                )
                                PosterLyricEndpointRow(
                                    badgeText = "AKHIR ${formatSecMmSs(endInt)}",
                                    badgeColor = MaterialTheme.colorScheme.secondaryContainer,
                                    badgeTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    lyricText = endLyricText,
                                )

                                if (lyrics.isNotEmpty()) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                    )
                                    Text(
                                        "Ketuk baris lirik untuk memindah titik AWAL (${lyrics.size} baris):",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 84.dp, max = 160.dp)
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        lyrics.forEachIndexed { idx, entry ->
                                            val secF = (entry.time / 1000f).coerceIn(0f, (songDurFloat - 3f).coerceAtLeast(0f))
                                            val isPlayingLine = idx == playingLyricIdx
                                            val isInClipRange = entry.time in startMs..endMs
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(
                                                        when {
                                                            isPlayingLine -> MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                                            isInClipRange -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
                                                            else -> Color.Transparent
                                                        }
                                                    )
                                                    .clickable {
                                                        stopAudioPreview()
                                                        val keepDur = (clampedEnd - clampedStart).coerceAtLeast(3f)
                                                        val newEnd = (secF + keepDur).coerceAtMost(songDurFloat)
                                                        vm.updateVideoClipRange(secF, newEnd)
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    if (isPlayingLine) "▶ ${formatSecMmSs(secF.roundToInt())}"
                                                    else if (vm.videoSongLyricsSynced) formatSecMmSs(secF.roundToInt())
                                                    else "•",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = if (isPlayingLine) FontWeight.Bold else FontWeight.SemiBold,
                                                )
                                                Text(
                                                    entry.text,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = if (isPlayingLine) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Daftar Lagu Pengiring
                    Text(
                        "Pilih Lagu Pengiring:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    candidateSongs.forEach { song ->
                        val selected = activeSong.id == song.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    stopAudioPreview()
                                    vm.selectVideoAudioSong(song)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = song.thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                Text(
                                    "${song.artist} • ${formatSecMmSs(song.durationSec)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (selected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                } else {
                    // Tanpa lagu (Mute) -> durasi bebas 3..120 detik
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Durasi Video (.MP4)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    "${vm.videoDurationSec} detik",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(10, 15, 30, 60).forEach { sec ->
                                    FilterChip(
                                        selected = vm.videoDurationSec == sec,
                                        onClick = { vm.updateVideoDurationSec(sec) },
                                        label = { Text("${sec}d") },
                                    )
                                }
                            }
                            Slider(
                                value = vm.manualVideoDurationSec.coerceIn(3, 120).toFloat(),
                                onValueChange = { vm.manualVideoDurationSec = it.roundToInt().coerceIn(3, 120) },
                                valueRange = 3f..120f,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    stopAudioPreview()
                    onDismiss()
                }
            ) { Text("Selesai") }
        },
    )
}

private fun resultMessage(result: PosterSaveResult): String = when (result) {
    is PosterSaveResult.Success -> "Poster tersimpan di ${result.label}"
    PosterSaveResult.NeedsPermission -> "Izin penyimpanan diperlukan untuk menyimpan poster"
    is PosterSaveResult.Failed -> "Gagal menyimpan: ${result.message}"
}

private enum class EditorTab(val label: String) {
    EDIT("Edit"),
    EFFECTS("Efek"),
    STICKER("Stiker"),
    CANVAS("Kanvas"),
}

@Composable
private fun CompactSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onFinished: (() -> Unit)? = null,
    onBadgeClick: (() -> Unit)? = null,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = if (onBadgeClick != null) Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onBadgeClick) else Modifier,
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            onValueChangeFinished = onFinished,
        )
    }
}

@Composable
private fun CompactSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun EditorPanel(
    vm: PosterViewModel,
    onReplayPreview: () -> Unit = {},
) {
    val sel = vm.selected
    var selectedTab by remember { mutableStateOf(EditorTab.EDIT) }
    var showFinePosition by remember { mutableStateOf(false) }
    var showTilt3D by remember { mutableStateOf(false) }
    val customBgPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) vm.setCustomMode2Background(uri)
    }
    val editorPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) vm.addPhotosFromEditor(listOf(uri))
    }
    val editorOriginalBgPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) vm.setAndAttachPhotoInEditor(uri, useOriginalAsBg = true)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 190.dp, max = 235.dp)
            .background(MaterialTheme.colorScheme.surface),
    ) {
        TabRow(
            selectedTabIndex = selectedTab.ordinal,
            modifier = Modifier.fillMaxWidth(),
        ) {
            EditorTab.entries.forEach { tab ->
                val icon = when (tab) {
                    EditorTab.EDIT -> Icons.Rounded.Tune
                    EditorTab.EFFECTS -> Icons.Rounded.AutoAwesome
                    EditorTab.STICKER -> Icons.Rounded.Star
                    EditorTab.CANVAS -> Icons.Rounded.AspectRatio
                }
                Tab(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = tab.label,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                )
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            when (selectedTab) {
                EditorTab.EDIT -> {
                    val hasReadyPhoto = vm.photos.any { it.original != null }
                    val isPhotoLoading = vm.photos.any { it.status == SlotStatus.LOADING }
                    val cutoutElements = vm.elements.filter { it.kind == ElementKind.CUTOUT }
                    val activeCutoutIndex = if (sel?.kind == ElementKind.CUTOUT) sel.refIndex else 0
                    val canAddPhoto = !isPhotoLoading && (
                        (vm.mode == PosterMode.PHOTO3D && (!hasReadyPhoto || cutoutElements.isEmpty())) ||
                            (vm.mode != PosterMode.PHOTO3D && vm.photos.size < vm.maxPhotos)
                    )
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        // Layer switcher pills + aksi foto opsional di satu baris
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (canAddPhoto) {
                                AssistChip(
                                    onClick = {
                                        editorPhotoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.AddPhotoAlternate,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = { Text("Tambah Foto", maxLines = 1) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        leadingIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                )
                            } else if (hasReadyPhoto && !isPhotoLoading && vm.mode == PosterMode.PHOTO3D) {
                                AssistChip(
                                    onClick = {
                                        editorPhotoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.AddPhotoAlternate,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = { Text("Ganti Foto", maxLines = 1) },
                                )
                            }
                            cutoutElements.forEachIndexed { idx, el ->
                                val label = if (cutoutElements.size == 1) "Karakter" else "Karakter ${idx + 1}"
                                FilterChip(
                                    selected = sel?.id == el.id,
                                    onClick = { vm.select(el.id) },
                                    label = { Text(label, maxLines = 1) },
                                )
                            }
                            if (hasReadyPhoto && !isPhotoLoading) {
                                AssistChip(
                                    onClick = { vm.openCutoutEditorFromEditor(activeCutoutIndex) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.AutoFixHigh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = { Text("Kuas Cutout", maxLines = 1) },
                                )
                                AssistChip(
                                    onClick = { vm.removePhotoFromEditor(activeCutoutIndex) },
                                    label = { Text("Hapus Foto", maxLines = 1) },
                                )
                            }
                            val bgElements = vm.elements.filter { it.kind == ElementKind.BACKGROUND }
                            bgElements.forEachIndexed { idx, el ->
                                val label = if (bgElements.size == 1) "BG" else "BG ${idx + 1}"
                                FilterChip(
                                    selected = sel?.id == el.id,
                                    onClick = { vm.select(el.id) },
                                    label = { Text(label, maxLines = 1) },
                                )
                            }
                            val cardElements = vm.elements.filter { it.kind == ElementKind.CARD }
                            cardElements.forEachIndexed { idx, el ->
                                val songTitle = vm.cards.getOrNull(el.refIndex)?.song?.title
                                val shortTitle = songTitle?.take(10)?.let { if (songTitle.length > 10) "$it…" else it } ?: "Kartu ${idx + 1}"
                                FilterChip(
                                    selected = sel?.id == el.id,
                                    onClick = { vm.select(el.id) },
                                    label = { Text(shortTitle, maxLines = 1) },
                                )
                            }
                            val stickerElements = vm.elements.filter { it.kind == ElementKind.STICKER }
                            stickerElements.forEachIndexed { idx, el ->
                                FilterChip(
                                    selected = sel?.id == el.id,
                                    onClick = { vm.select(el.id) },
                                    label = { Text("Stiker ${idx + 1}", maxLines = 1) },
                                )
                            }
                        }

                        if (sel == null) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = if (!hasReadyPhoto && !isPhotoLoading) {
                                        "Ketuk kartu di poster untuk mengatur posisi & rotasi, atau tambahkan foto karakter jika diinginkan."
                                    } else {
                                        "Ketuk elemen di poster (atau pilih layer di atas) untuk mengatur ukuran, putaran, dan warna."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (canAddPhoto) {
                                    OutlinedButton(
                                        onClick = {
                                            editorPhotoPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                    ) {
                                        Icon(
                                            Icons.Rounded.AddPhotoAlternate,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Tambah Foto (HD + Hapus BG)")
                                    }
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = when (sel.kind) {
                                        ElementKind.CARD -> "Kartu Lagu"
                                        ElementKind.CUTOUT -> "Karakter"
                                        ElementKind.BACKGROUND -> "Background"
                                        ElementKind.STICKER -> "Stiker Bintang"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { vm.resetSelectedElement() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset elemen", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { vm.bringForward() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Maju layer", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { vm.sendBackward() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Mundur layer", modifier = Modifier.size(18.dp))
                                }
                                if (sel.kind != ElementKind.CARD) {
                                    IconButton(onClick = { vm.flipSelected() }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Rounded.Flip, contentDescription = "Balik", modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = { vm.deleteSelected() }, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Hapus",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            CompactSliderRow(
                                label = "Ukuran",
                                valueText = "${(sel.scale * 100).roundToInt()}%",
                                value = sel.scale,
                                range = 0.15f..3.5f,
                                onChange = { vm.setSelectedScale(it) },
                            )
                            CompactSliderRow(
                                label = "Putar",
                                valueText = "${sel.rotation.roundToInt()}°",
                                value = sel.rotation.coerceIn(-180f, 180f),
                                range = -180f..180f,
                                onChange = { vm.setSelectedRotation(it) },
                            )

                            if (sel.kind == ElementKind.CARD) {
                                val card = vm.cards.getOrNull(sel.refIndex)
                                if (card != null) {
                                    Row(
                                        Modifier
                                            .horizontalScroll(rememberScrollState())
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FilterChip(
                                            selected = card.color == null,
                                            onClick = { vm.updateCardColor(sel.refIndex, null) },
                                            label = { Text("Otomatis") },
                                        )
                                        CARD_COLOR_PRESETS.forEach { c ->
                                            Box(
                                                Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(c))
                                                    .border(
                                                        if (card.color == c) 3.dp else 1.dp,
                                                        if (card.color == c) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.outline,
                                                        CircleShape,
                                                    )
                                                    .clickable { vm.updateCardColor(sel.refIndex, c) },
                                            )
                                        }
                                    }
                                    CompactSliderRow(
                                        label = "Progress Lagu",
                                        valueText = "${(card.progress * 100).roundToInt()}%",
                                        value = card.progress,
                                        range = 0f..1f,
                                        onChange = { vm.updateCardProgress(sel.refIndex, it) },
                                    )
                                }

                                Column(modifier = Modifier.fillMaxWidth().animateContentSize()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { showTilt3D = !showTilt3D }
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "Kemiringan 3D (X/Y)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Icon(
                                            if (showTilt3D) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    if (showTilt3D) {
                                        CompactSliderRow(
                                            label = "Miring Kiri / Kanan",
                                            valueText = "${sel.rotY.roundToInt()}°",
                                            value = sel.rotY.coerceIn(-70f, 70f),
                                            range = -70f..70f,
                                            onChange = { vm.setSelectedTiltY(it) },
                                        )
                                        CompactSliderRow(
                                            label = "Miring Atas / Bawah",
                                            valueText = "${sel.rotX.roundToInt()}°",
                                            value = sel.rotX.coerceIn(-70f, 70f),
                                            range = -70f..70f,
                                            onChange = { vm.setSelectedTiltX(it) },
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.fillMaxWidth().animateContentSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showFinePosition = !showFinePosition }
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "Posisi Presisi (X / Y)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Icon(
                                        if (showFinePosition) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                if (showFinePosition) {
                                    CompactSliderRow(
                                        label = "Posisi X",
                                        valueText = "${(sel.cx * 100).roundToInt()}%",
                                        value = sel.cx.coerceIn(-0.5f, 1.5f),
                                        range = -0.5f..1.5f,
                                        onChange = { vm.setSelectedX(it) },
                                    )
                                    CompactSliderRow(
                                        label = "Posisi Y",
                                        valueText = "${(sel.cy * 100).roundToInt()}%",
                                        value = sel.cy.coerceIn(-0.5f, 1.5f),
                                        range = -0.5f..1.5f,
                                        onChange = { vm.setSelectedY(it) },
                                    )
                                }
                            }
                        }
                    }
                }

                EditorTab.EFFECTS -> {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (vm.mode == PosterMode.PHOTO3D) {
                            Text("Gaya Kartu", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Mode2CardTheme.entries.forEach { theme ->
                                    val selected = vm.mode2CardTheme == theme
                                    Surface(
                                        onClick = { vm.mode2CardTheme = theme },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                text = theme.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }

                            if (vm.isFotoLiveMode || vm.isVideoMode) {
                                Text("Gerakan Kartu", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    FotoLiveAnimMode.entries.forEach { anim ->
                                        val selected = vm.fotoLiveAnimMode == anim
                                        Surface(
                                            onClick = {
                                                vm.fotoLiveAnimMode = anim
                                                onReplayPreview()
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Box(Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = anim.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (vm.fotoLiveAnimMode != FotoLiveAnimMode.FLIPPED) {
                                    CompactSliderRow(
                                        label = "Kecepatan Wave (ketuk angka = 1.0x)",
                                        valueText = formatSpeedX(vm.waveSpeed),
                                        value = vm.waveSpeed.coerceIn(0.3f, 2.5f),
                                        range = 0.3f..2.5f,
                                        onChange = { vm.waveSpeed = (kotlin.math.round(it * 10f) / 10f).coerceIn(0.3f, 2.5f) },
                                        onFinished = onReplayPreview,
                                        onBadgeClick = {
                                            vm.waveSpeed = 1.0f
                                            onReplayPreview()
                                        },
                                    )
                                }
                                if (vm.fotoLiveAnimMode != FotoLiveAnimMode.WAVE) {
                                    CompactSliderRow(
                                        label = "Kecepatan Flip (ketuk angka = 1.0x)",
                                        valueText = formatSpeedX(vm.flipSpeed),
                                        value = vm.flipSpeed.coerceIn(0.4f, 2.5f),
                                        range = 0.4f..2.5f,
                                        onChange = { vm.flipSpeed = (kotlin.math.round(it * 10f) / 10f).coerceIn(0.4f, 2.5f) },
                                        onFinished = onReplayPreview,
                                        onBadgeClick = {
                                            vm.flipSpeed = 1.0f
                                            onReplayPreview()
                                        },
                                    )
                                }
                                CompactSwitchRow(
                                    label = "Kamera zoom pelan + gelombang tipis (0,5×)",
                                    checked = vm.bgBreathZoom,
                                    onCheckedChange = {
                                        vm.bgBreathZoom = it
                                        onReplayPreview()
                                    },
                                )
                            }
                        }

                        CompactSwitchRow(
                            label = "Efek shine pada kartu kaca",
                            checked = vm.posterShine,
                            onCheckedChange = { vm.posterShine = it },
                        )
                        CompactSwitchRow(
                            label = "Kilau bintang di sudut kartu",
                            checked = vm.sparkle,
                            onCheckedChange = { vm.sparkle = it },
                        )
                    }
                }

                EditorTab.STICKER -> {
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Ketuk stiker untuk menambah ke poster:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyRow(
                            Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(STAR_STICKER_RES) { idx, resId ->
                                Card(
                                    onClick = {
                                        vm.addSticker(idx)
                                        selectedTab = EditorTab.EDIT
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.size(64.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .padding(6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Image(
                                            painter = painterResource(resId),
                                            contentDescription = "Stiker bintang ${idx + 1}",
                                            modifier = Modifier.size(48.dp),
                                            contentScale = ContentScale.Fit,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                EditorTab.CANVAS -> {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Rasio Poster", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PosterAspect.entries.forEach { a ->
                                FilterChip(
                                    selected = vm.aspect == a,
                                    onClick = { vm.changeAspect(a) },
                                    label = { Text(a.label) },
                                )
                            }
                        }

                        Text("Background (Opsional)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        if (vm.mode == PosterMode.PHOTO3D) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = vm.mode2BgChoice == Mode2BackgroundChoice.ORIGINAL_PHOTO,
                                    onClick = {
                                        if (vm.readyPhotos.isNotEmpty()) {
                                            vm.selectMode2BackgroundChoice(Mode2BackgroundChoice.ORIGINAL_PHOTO)
                                        } else {
                                            editorOriginalBgPhotoPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            if (vm.readyPhotos.isNotEmpty()) {
                                                "Latar Foto Asli"
                                            } else {
                                                "Latar Foto Asli (+Foto)"
                                            }
                                        )
                                    },
                                )
                                FilterChip(
                                    selected = vm.mode2BgChoice == Mode2BackgroundChoice.BLACK_DEFAULT,
                                    onClick = { vm.selectMode2BackgroundChoice(Mode2BackgroundChoice.BLACK_DEFAULT) },
                                    label = { Text("Hitam") },
                                )
                                FilterChip(
                                    selected = vm.mode2BgChoice == Mode2BackgroundChoice.CUSTOM_PHOTO,
                                    onClick = {
                                        if (vm.customMode2Bg != null) {
                                            vm.selectMode2BackgroundChoice(Mode2BackgroundChoice.CUSTOM_PHOTO)
                                        } else {
                                            customBgPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                    },
                                    label = { Text("Foto Lain") },
                                )
                                FilterChip(
                                    selected = vm.mode2BgChoice == Mode2BackgroundChoice.GRADIENT,
                                    onClick = { vm.selectMode2BackgroundChoice(Mode2BackgroundChoice.GRADIENT) },
                                    label = { Text("Gradasi") },
                                )
                            }
                            if (vm.mode2BgChoice == Mode2BackgroundChoice.ORIGINAL_PHOTO && vm.readyPhotos.isEmpty()) {
                                Text(
                                    "Default background memakai foto asli (tampil hitam sebelum foto ditambahkan).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        customBgPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(if (vm.customMode2Bg == null) "Tambah Foto Background" else "Ganti Foto Background")
                                }
                                if (vm.mode2BgChoice != Mode2BackgroundChoice.BLACK_DEFAULT) {
                                    TextButton(onClick = { vm.useDefaultBlackBackground() }) {
                                        Text("Hitam")
                                    }
                                }
                            }
                        } else {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = vm.bgMode == BackgroundMode.SOLID && vm.solidColor == SOLID_BG_PRESETS[0],
                                    onClick = { vm.useDefaultBlackBackground() },
                                    label = { Text("Bawaan Hitam") },
                                )
                                FilterChip(
                                    selected = vm.bgMode == BackgroundMode.PHOTO,
                                    onClick = {
                                        if (vm.bgBlurred.isNotEmpty()) {
                                            vm.bgMode = BackgroundMode.PHOTO
                                            vm.syncMode1BackgroundLayers()
                                        } else {
                                            customBgPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                    },
                                    label = { Text("Foto Background") },
                                )
                                FilterChip(
                                    selected = vm.bgMode == BackgroundMode.GRADIENT,
                                    onClick = {
                                        vm.bgMode = BackgroundMode.GRADIENT
                                        vm.syncMode1BackgroundLayers()
                                    },
                                    label = { Text("Gradasi") },
                                )
                            }
                        }
                        if ((vm.mode == PosterMode.PHOTO3D && vm.mode2BgChoice == Mode2BackgroundChoice.GRADIENT) ||
                            (vm.mode != PosterMode.PHOTO3D && vm.bgMode == BackgroundMode.GRADIENT)
                        ) {
                            GradientPresetRow(
                                selectedIndex = vm.gradientIndex,
                                onSelect = { vm.gradientIndex = it },
                            )
                        }
                    }
                }
            }
        }
    }
}
