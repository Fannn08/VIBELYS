package com.zann.music.ui.screens.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.zann.music.data.chat.ChatMessage
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.BreakIterator

// ---------------------------------------------------------------------------------------------
// Penyimpanan stiker milik sendiri
// ---------------------------------------------------------------------------------------------

/** Stiker buatan sendiri disimpan permanen di filesDir/stickers (WebP 512x512, transparan). */
internal object StickerStore {
    const val OUT = 512
    const val MAX_COUNT = 60

    private fun dir(ctx: Context): File = File(ctx.filesDir, "stickers").apply { mkdirs() }

    fun list(ctx: Context): List<File> =
        dir(ctx).listFiles { f -> f.isFile && f.extension == "webp" }?.sortedByDescending { it.lastModified() }.orEmpty()

    /** Simpan [bytes] (WebP) sebagai stiker baru. null = sudah penuh. */
    fun save(ctx: Context, bytes: ByteArray): File? {
        if (list(ctx).size >= MAX_COUNT) return null
        return File(dir(ctx), "s_${System.nanoTime()}.webp").also { it.writeBytes(bytes) }
    }

    fun delete(f: File) { f.delete() }

    /** WebP (dengan alpha) yang cukup kecil untuk dikirim lewat server. null = gagal / terlalu besar. */
    @Suppress("DEPRECATION")
    fun encode(bmp: Bitmap): ByteArray? {
        val fmt = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        var q = 90
        while (true) {
            val out = ByteArrayOutputStream()
            if (!bmp.compress(fmt, q, out)) return null
            if (out.size() <= 300_000 || q <= 40) return out.toByteArray().takeIf { it.size <= 600_000 }
            q -= 15
        }
    }

    /** Gambar emoji besar di atas latar transparan, jadi stiker bawaan. */
    fun renderEmoji(emoji: String): Bitmap {
        val bmp = Bitmap.createBitmap(OUT, OUT, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = OUT * 0.78f; textAlign = Paint.Align.CENTER }
        val y = OUT / 2f - (p.ascent() + p.descent()) / 2f
        c.drawText(emoji, OUT / 2f, y, p)
        return bmp
    }
}

internal fun decodeStickerSource(ctx: Context, uri: Uri): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val longest = maxOf(info.size.width, info.size.height)
        if (longest > 1280) {
            val k = 1280f / longest
            d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
        }
    }
}.getOrNull()

/** Potong tepi transparan di sekeliling objek (untuk PNG/WebP hasil hapus latar). Tanpa alpha = tidak diubah. */
internal fun trimTransparent(src: Bitmap): Bitmap {
    if (!src.hasAlpha()) return src
    val w = src.width; val h = src.height
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    var minX = w; var minY = h; var maxX = -1; var maxY = -1
    for (y in 0 until h) for (x in 0 until w) {
        if ((px[y * w + x] ushr 24) > 16) {
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
        }
    }
    if (maxX < 0) return src
    val pad = (maxOf(maxX - minX, maxY - minY) * 0.04f).toInt()
    val l = (minX - pad).coerceAtLeast(0); val t = (minY - pad).coerceAtLeast(0)
    val r = (maxX + pad).coerceAtMost(w - 1); val b = (maxY + pad).coerceAtMost(h - 1)
    if ((r - l + 1) >= w * 0.97f && (b - t + 1) >= h * 0.97f) return src
    return Bitmap.createBitmap(src, l, t, r - l + 1, b - t + 1)
}

/** Hapus satu karakter terakhir (emoji gabungan dihitung satu). */
internal fun dropLastGrapheme(s: String): String {
    if (s.isEmpty()) return s
    val bi = BreakIterator.getCharacterInstance()
    bi.setText(s)
    bi.last()
    val start = bi.previous()
    return if (start == BreakIterator.DONE) "" else s.substring(0, start)
}

// ---------------------------------------------------------------------------------------------
// Editor crop stiker (otomatis / manual)
// ---------------------------------------------------------------------------------------------

internal enum class StickerShape(val label: String) { SQUARE("Persegi"), ROUNDED("Rounded"), CIRCLE("Bulat") }

private fun shapePath(shape: StickerShape, size: Float): Path = Path().apply {
    val r = Rect(0f, 0f, size, size)
    when (shape) {
        StickerShape.SQUARE -> addRect(r)
        StickerShape.ROUNDED -> addRoundRect(RoundRect(r, CornerRadius(size * 0.18f)))
        StickerShape.CIRCLE -> addOval(r)
    }
}

private fun renderCrop(bmp: Bitmap, view: Float, sc: Float, ox: Float, oy: Float, shape: StickerShape): Bitmap {
    val out = Bitmap.createBitmap(StickerStore.OUT, StickerStore.OUT, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(out)
    val o = StickerStore.OUT.toFloat()
    val clip = android.graphics.Path()
    val rect = RectF(0f, 0f, o, o)
    when (shape) {
        StickerShape.SQUARE -> clip.addRect(rect, android.graphics.Path.Direction.CW)
        StickerShape.ROUNDED -> clip.addRoundRect(rect, o * 0.18f, o * 0.18f, android.graphics.Path.Direction.CW)
        StickerShape.CIRCLE -> clip.addOval(rect, android.graphics.Path.Direction.CW)
    }
    c.clipPath(clip)
    val k = o / view
    val m = Matrix().apply { postScale(sc * k, sc * k); postTranslate(ox * k, oy * k) }
    c.drawBitmap(bmp, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    return out
}

@Composable
private fun CropChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Text(
        text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/**
 * Buat stiker dari foto galeri. "Otomatis": potong tepi transparan, atau ambil persegi di tengah.
 * Manual: geser dan cubit untuk zoom, pilih bentuk (persegi / rounded / bulat), lalu simpan.
 */
@Composable
internal fun StickerCropDialog(source: Bitmap, onSave: (Bitmap) -> Unit, onDismiss: () -> Unit) {
    val density = LocalDensity.current
    val viewDp = 300.dp
    val v = with(density) { viewDp.toPx() }
    var bmp by remember(source) { mutableStateOf(source) }
    var fit by remember(source) { mutableStateOf(false) }
    var shape by remember { mutableStateOf(StickerShape.ROUNDED) }
    var tick by remember(source) { mutableIntStateOf(0) }
    var sc by remember(source) { mutableFloatStateOf(1f) }
    var ox by remember(source) { mutableFloatStateOf(0f) }
    var oy by remember(source) { mutableFloatStateOf(0f) }

    fun minScale(): Float = if (fit) v / maxOf(bmp.width, bmp.height) else v / minOf(bmp.width, bmp.height)

    fun place(newScale: Float, cx: Float, cy: Float, dx: Float, dy: Float) {
        val min = minScale()
        val s = newScale.coerceIn(min, min * 6f)
        val k = s / sc
        var nx = cx - (cx - ox) * k + dx
        var ny = cy - (cy - oy) * k + dy
        val iw = bmp.width * s; val ih = bmp.height * s
        nx = if (iw >= v) nx.coerceIn(v - iw, 0f) else (v - iw) / 2f
        ny = if (ih >= v) ny.coerceIn(v - ih, 0f) else (v - ih) / 2f
        sc = s; ox = nx; oy = ny
    }

    LaunchedEffect(bmp, fit, tick) {
        val s = minScale()
        sc = s
        ox = (v - bmp.width * s) / 2f
        oy = (v - bmp.height * s) / 2f
    }

    val img = remember(bmp) { bmp.asImageBitmap() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.padding(16.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Buat stiker", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Geser dan cubit untuk mengatur bagian yang dipakai.", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Canvas(
                    Modifier.size(viewDp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2B2B2B))
                        .pointerInput(bmp, fit) {
                            detectTransformGestures { centroid, pan, zoom, _ -> place(sc * zoom, centroid.x, centroid.y, pan.x, pan.y) }
                        },
                ) {
                    clipRect {
                        withTransform({ translate(ox, oy); scale(sc, sc, Offset.Zero) }) { drawImage(img) }
                    }
                    val path = shapePath(shape, size.width)
                    clipPath(path, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.6f)) }
                    drawPath(path, Color.White.copy(alpha = 0.9f), style = Stroke(2.dp.toPx()))
                }
                val min = minScale()
                Slider(
                    value = (((sc / min) - 1f) / 5f).coerceIn(0f, 1f),
                    onValueChange = { place(min * (1f + 5f * it), v / 2f, v / 2f, 0f, 0f) },
                    modifier = Modifier.width(viewDp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StickerShape.values().forEach { s -> CropChip(s.label, shape == s) { shape = s } }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CropChip("Otomatis", false) {
                        val t = trimTransparent(source)
                        bmp = t
                        fit = t !== source
                        tick++
                    }
                    CropChip(if (fit) "Pas gambar" else "Isi penuh", fit) { fit = !fit }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Batal") }
                    TextButton(onClick = { onSave(renderCrop(bmp, v, sc, ox, oy, shape)) }) { Text("Simpan stiker") }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Panel emoji + stiker (muncul di bawah kotak ketik, menggantikan keyboard)
// ---------------------------------------------------------------------------------------------

private class EmojiCategory(val icon: String, val items: List<String>)

private fun e(s: String): List<String> = s.trim().split(" ").filter { it.isNotBlank() }

private val EmojiCategories = listOf(
    EmojiCategory("😀", e("😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 😘 😗 😙 😚 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🤩 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 😢 😭 😤 😠 😡 🤬 🤯 😳 😱 😨 😰 😥 😓 🤗 🤔 🤭 🤫 🤥 😶 😐 😑 😬 🙄 😯 😦 😧 😮 😲 😴 🤤 😪 😵 🤐 🤢 🤮 🤧 😷 🤒 🤕 😈 👿 👹 👺 💀 👻 👽 🤖 💩")),
    EmojiCategory("👍", e("👍 👎 👌 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ ✋ 🤚 🖐 🖖 👋 🤏 💪 🙏 🤝 👏 🙌 👐 🤲 ✍️ 💅 👀 👂 👃 👅 👄")),
    EmojiCategory("❤️", e("❤️ 🧡 💛 💚 💙 💜 🖤 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟 ✨ 🌟 ⭐ 🔥 💥 💫 💦 💯 🎉 🎊 🎁 🎈")),
    EmojiCategory("🐶", e("🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐔 🐧 🐦 🐤 🦆 🦉 🐺 🐗 🐴 🦄 🐝 🐛 🦋 🐌 🐞 🐢 🐍 🐙 🐠 🐬 🐳 🦈 🌸 🌹 🌻 🌲")),
    EmojiCategory("🍔", e("🍎 🍊 🍋 🍌 🍉 🍇 🍓 🍒 🍑 🥭 🍍 🥥 🥑 🍅 🥕 🌽 🍞 🧀 🍳 🥞 🍔 🍟 🍕 🌭 🌮 🍜 🍝 🍣 🍤 🍙 🍚 🍰 🎂 🍩 🍪 🍫 🍬 🍭 ☕ 🍵 🥤 🍺 🍷")),
    EmojiCategory("⚽", e("⚽ 🏀 🏈 ⚾ 🎾 🏐 🎱 🏓 🥊 🎮 🎲 🎯 🎵 🎶 🎤 🎧 🎸 🎹 🥁 🎷 🎺 🎻 🎬 🎨 📷 📱 💻 🚗 ✈️ 🚀 🏠 ⏰ 💡 📚 💰 🔔")),
)

private val BuiltInStickers = e("😂 😍 😭 😎 😡 😱 🤣 🥳 🤔 😴 🙏 👍 👏 💪 🔥 ❤️ 💔 🎉 🎶 🤝 😘 🤗 🙈 💩")

/**
 * Panel dua tab: Emoji (dimasukkan ke kotak ketik) dan Stiker (stikerku + bawaan; ketuk = kirim, tahan = hapus).
 * Tinggi panel disamakan dengan keyboard terakhir supaya layar tidak melompat.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EmojiStickerPanel(
    stickers: List<File>,
    onEmoji: (String) -> Unit,
    onBackspace: () -> Unit,
    onSendSticker: (File) -> Unit,
    onSendBuiltIn: (String) -> Unit,
    onCreate: () -> Unit,
    onDelete: (File) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    var tab by remember { mutableIntStateOf(0) }
    var category by remember { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf<File?>(null) }

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Emoji", "Stiker").forEachIndexed { i, label ->
                Text(
                    label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    color = if (tab == i) primary else onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { tab = i }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            if (tab == 0) {
                IconButton(onClick = onBackspace) {
                    Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Hapus", tint = onSurface.copy(alpha = 0.7f))
                }
            }
        }
        if (tab == 0) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                EmojiCategories.forEachIndexed { i, c ->
                    Text(
                        c.icon, fontSize = 20.sp,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .background(if (category == i) primary.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable { category = i }.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(44.dp), modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
            ) {
                items(EmojiCategories[category].items) { em ->
                    Box(Modifier.aspectRatio(1f).clickable { onEmoji(em) }, contentAlignment = Alignment.Center) {
                        Text(em, fontSize = 26.sp)
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(76.dp), modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "create") {
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(primary.copy(alpha = 0.14f)).clickable(onClick = onCreate),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.Add, contentDescription = "Buat stiker", tint = primary)
                            Text("Buat", fontSize = 11.sp, color = primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                items(stickers, key = { it.name }) { f ->
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp))
                            .combinedClickable(onClick = { onSendSticker(f) }, onLongClick = { deleting = f }),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(model = f, contentDescription = "Stiker", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
                    }
                }
                if (stickers.isEmpty()) {
                    item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "Belum ada stikermu. Ketuk Buat untuk membuat stiker dari foto galeri. Tahan stiker untuk menghapusnya.",
                            fontSize = 12.sp, color = onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                }
                item(key = "builtin-title", span = { GridItemSpan(maxLineSpan) }) {
                    Text("Bawaan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(top = 6.dp))
                }
                items(BuiltInStickers, key = { "b$it" }) { em ->
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp)).clickable { onSendBuiltIn(em) },
                        contentAlignment = Alignment.Center,
                    ) { Text(em, fontSize = 38.sp) }
                }
            }
        }
    }

    deleting?.let { f ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Hapus stiker?") },
            text = { Text("Stiker ini dihapus dari koleksimu. Pesan yang sudah terkirim tidak berubah.") },
            confirmButton = { TextButton(onClick = { deleting = null; onDelete(f) }) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Batal") } },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Stiker di dalam chat
// ---------------------------------------------------------------------------------------------

/** Stiker tanpa gelembung. Tahan untuk menyimpan stiker dari teman ke koleksimu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StickerBubbleBody(m: ChatMessage, peer: String, textColor: Color, onClick: () -> Unit, onSave: (File) -> Unit) {
    val ctx = LocalContext.current
    var file by remember(m.id, m.localPath) { mutableStateOf<File?>(null) }
    var failed by remember(m.id, m.localPath) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(m.id, m.localPath, m.mediaId) {
        val f = ChatFiles.fileFor(ctx, peer, m)
        if (f == null) failed = true else { file = f; failed = false }
    }
    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
        val f = file
        if (f != null) {
            AsyncImage(
                model = f, contentDescription = "Stiker", contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().combinedClickable(onClick = onClick, onLongClick = { menu = true }),
            )
        } else {
            Text(if (failed) "Stiker tidak bisa dimuat" else "Memuat stiker", color = textColor.copy(alpha = 0.7f), fontSize = 12.sp, textAlign = TextAlign.Center)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Simpan ke stikerku") }, onClick = { menu = false; file?.let(onSave) })
        }
    }
}
