// The AETHER player style: black room, the cover, the song's name, a half dial standing on the foot of the screen (a red hand
// at how far the song has got, drag round the marks to seek) with its ring of keys, and the lyrics as a sky of stars.
// Ported from AETHER 3.1.1 (GPL-3.0, ui/player/NowPlaying.kt: Stage, RingControls); joined to VIBELYS's player, queue, menu and likes.
package com.zann.music.feature.aether

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.zann.music.AppGraph
import com.zann.music.R
import com.zann.music.core.feature.LocalPlayerSheet
import com.zann.music.feature.aether.kit.ClockDial
import com.zann.music.feature.aether.kit.Haptics
import com.zann.music.feature.aether.kit.Ink
import com.zann.music.feature.aether.kit.LocalHaptics
import com.zann.music.feature.aether.kit.Sans
import com.zann.music.feature.aether.kit.Txt
import com.zann.music.feature.aether.kit.Type
import com.zann.music.feature.aether.kit.retained
import com.zann.music.feature.appearance.LookPrefs
import com.zann.music.feature.playback.PlaybackPrefs
import com.zann.music.playback.VideoFinder
import com.zann.music.ui.player.VideoLayer
import com.zann.music.ui.player.VideoMode
import com.zann.music.playback.PlayerConnection
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.nav.Route
import com.zann.music.ui.player.PlaybackDialogsHost
import com.zann.music.ui.player.PlayerMenuHost
import com.zann.music.ui.player.PlayerSheetState
import com.zann.music.ui.player.QualityLabel
import com.zann.music.ui.player.SheetEffects
import com.zann.music.ui.player.rememberLiked
import com.zann.music.ui.player.rememberQueueSheet
import com.zann.music.ui.player.toggleLike
import com.zann.music.ui.theme.MenuAnchor
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A place on the screen: its top-left corner and its size. */
private class Spot(val x: Dp, val y: Dp, val w: Dp, val h: Dp)

private fun Modifier.at(spot: Spot): Modifier = this.offset(spot.x, spot.y).size(spot.w, spot.h)

/**
 * Where everything stands, worked out once from the screen. From the foot up: the dial, the ring of keys, the song; the
 * cover takes what is left.
 */
private class Stage(w: Dp, h: Dp, top: Dp, bottom: Dp) {
    private val edge = 20.dp
    val close = Spot(edge, top + 6.dp, 44.dp, 44.dp)
    val youtube = Spot(w - edge - 44.dp, top + 6.dp, 44.dp, 44.dp)
    val cast = Spot(w - edge - 44.dp * 2 - 10.dp, top + 6.dp, 44.dp, 44.dp)
    val heading = Spot(edge + 98.dp, top + 6.dp, w - (edge + 98.dp) * 2, 44.dp)
    private val radius = minOf((w - edge * 2) / 2, h * 0.2f)
    val dial = Spot(w / 2 - radius - 14.dp, h - bottom - radius - 20.dp, (radius + 14.dp) * 2, radius + 20.dp)
    private val pivotY = h - bottom - 6.dp
    val key = 52.dp
    val previous = Spot(w / 2 - radius * 0.47f - key / 2, pivotY - 36.dp - key / 2, key, key)
    val next = Spot(w / 2 + radius * 0.47f - key / 2, pivotY - 36.dp - key / 2, key, key)
    val ringInner = radius + 18.dp
    val ringOuter = radius + 66.dp

    /** Where the band starts above the horizontal, either side (radians): its ends stay 10 dp in from the screen's. */
    val ringReach = acos(((w / 2 - 10.dp) / ringOuter).coerceIn(0f, 0.97f)).coerceAtLeast(0.3f)
    val ring = Spot(0.dp, pivotY - ringOuter - 10.dp, w, ringOuter + 10.dp)
    val song = Spot(edge, ring.y + 10.dp - 8.dp - 96.dp, w - edge * 2, 96.dp)
    val cover: Spot

    /** Where a music video plays: the screen's full width, 16:9, where the cover's middle is (edge to edge, as in AETHER). */
    val screen: Spot

    init {
        val areaTop = close.y + close.h + 16.dp
        val areaH = (song.y - 8.dp - areaTop).coerceAtLeast(120.dp)
        val side = minOf(w - 60.dp, areaH)
        // seperti AETHER: sampul selebar layar, tepi ke tepi, mulai dari atas layar dan memudar ke hitam di bawahnya (tanpa terpotong)
        cover = Spot(0.dp, 0.dp, w, w)
        screen = Spot(0.dp, (w - w * 9f / 16f) / 2 + top * 0.4f, w, w * 9f / 16f)
    }
}

/**
 * The full player in AETHER's style. Same inputs and same job as the VIBELYS full player (the host picks one by the
 * setting "Gaya pemutar"): it uses the app's own queue sheet, menu, likes, lyrics store and sleep-timer dialogs.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AetherPlayer(
    player: PlayerConnection,
    graph: AppGraph,
    sheet: PlayerSheetState,
    open: (Route) -> Unit,
    onCollapse: () -> Unit,
) {
    val item = player.current
    val keepOn by graph.prefs.state(LookPrefs.KeepScreenOn)
    val scope = rememberCoroutineScope()
    val queue = rememberQueueSheet()
    val view = LocalView.current
    val haptics = remember(view) { Haptics(view) }
    var showMenu by remember { mutableStateOf(false) }
    var menuAnchor by remember { mutableStateOf<MenuAnchor?>(null) }
    var lyricsOpen by remember { mutableStateOf(false) }
    val lyricsView by graph.prefs.state(AetherPrefs.LyricsView)
    // the video key: the song's music video in place of its cover (VIBELYS's own video mode: found, kept in step with the audio)
    val videoEnabled by graph.prefs.state(PlaybackPrefs.VideoMode)
    val videoDefault by graph.prefs.state(PlaybackPrefs.VideoDefault)
    val videoAble = item != null && videoEnabled && VideoFinder.eligible(item)
    val videoOn = videoAble && item != null && VideoMode.isVideo(item.mediaId, videoDefault)
    val videoShown = androidx.compose.animation.core.animateFloatAsState(if (videoOn) 1f else 0f, tween(320), label = "video")
    val sheetView = LocalPlayerSheet.current
    val hidden = sheetView?.hidden?.value == true

    // the player stays composed after closing (hidden): each opening starts fresh, with the lyrics page and the menu shut
    LaunchedEffect(sheetView) {
        val h = sheetView?.hidden ?: return@LaunchedEffect
        snapshotFlow { h.value }.collect { isHidden ->
            if (isHidden) {
                showMenu = false
                lyricsOpen = false
            }
        }
    }
    SheetEffects(sheet, player, keepOn, false, blockBack = showMenu || lyricsOpen)
    LaunchedEffect(item == null) {
        showMenu = false
        lyricsOpen = false
    }

    // where the song is, read a few times a second; the dial carries it on between reads
    val position = remember { mutableStateOf(player.positionMs()) }
    LaunchedEffect(hidden, item?.mediaId) {
        if (hidden) return@LaunchedEffect
        while (true) {
            position.value = player.positionMs()
            kotlinx.coroutines.delay(if (player.isPlaying) 200L else 400L)
        }
    }

    val dragState = rememberDraggableState { d -> sheet.dragBy(-d) }
    CompositionLocalProvider(LocalHaptics provides haptics) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Ink.Black)
                .onPlaced { sheet.sheetCoords = it }
                // the open player takes every touch; vertical drags move the sheet
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .draggable(dragState, Orientation.Vertical, onDragStopped = { v -> sheet.release(-v) }),
        ) {
            val topInset = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
            val bottomInset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
            CoverLight(item?.mediaMetadata?.artworkUri, Modifier.fillMaxSize())
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val stage = remember(maxWidth, maxHeight, topInset, bottomInset) { Stage(maxWidth, maxHeight, topInset, bottomInset + 14.dp) }
                val moreBox = remember { arrayOfNulls<LayoutCoordinates>(1) }
                // the menu opens below the top key; the ring's "more" key opens the same one
                val openMenu: () -> Unit = {
                    val c = moreBox[0]
                    menuAnchor = if (c != null && c.isAttached) c.positionOnScreen().let { tl -> MenuAnchor(tl.x, tl.y, tl.x + c.size.width, tl.y + c.size.height) } else null
                    showMenu = true
                }

                // the cover: swipe sideways to change the song
                Box(
                    Modifier
                        .at(stage.cover)
                        .graphicsLayer {
                            alpha = 1f - videoShown.value
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    0f to Color.Black,
                                    0.6f to Color.Black,
                                    1f to Color.Transparent,
                                ),
                                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                            )
                        }
                        .background(Color(0xFF111111))
                        .pointerInput(item?.mediaId) {
                            var total = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { total = 0f },
                                onHorizontalDrag = { change, dx ->
                                    total += dx
                                    change.consume()
                                },
                                onDragEnd = {
                                    if (total > 120.dp.toPx() && player.hasPrevious) player.previous()
                                    else if (total < -120.dp.toPx() && player.hasNext) player.next()
                                },
                            )
                        },
                ) {
                    // skipping: the next cover wipes up from the bottom over the old one; going back, the other cover wipes down from the top
                    WipeCover(item?.mediaMetadata?.artworkUri, player.index, Modifier.fillMaxSize())
                }

                // the video: the screen's full width, edge to edge, over where the cover stands; the cover gives way to it
                if (!hidden && item != null && videoOn) {
                    val made = remember(item.mediaId) { booleanArrayOf(false) }
                    if (sheetView == null || sheetView.atRest.value) made[0] = true
                    if (made[0]) Box(Modifier.at(stage.screen).background(Color.Black)) { VideoLayer(player, item, Modifier.fillMaxSize(), bare = true) }
                }

                // the top: close, "Now playing n of m", more
                KeyCircle(AuIcons.ChevronDown, stringResource(R.string.aether_close), 44.dp, 22.dp, onCollapse, Modifier.at(stage.close))
                Column(Modifier.at(stage.heading), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Txt(stringResource(R.string.now_playing), Type.Label, color = Ink.Grey, upper = true, maxLines = 1)
                    if (player.queue.isNotEmpty()) {
                        Txt(stringResource(R.string.aether_n_of_m, player.index + 1, player.queue.size), Type.Label, color = Ink.Dim, upper = true, maxLines = 1)
                    }
                }
                // where the music plays, and the song on YouTube (the menu opens under the second)
                val context = LocalContext.current
                KeyCircle(com.zann.music.feature.aether.kit.AetherIcons.Cast, stringResource(R.string.aether_cast), 44.dp, 21.dp, { openOutputs(context) }, Modifier.at(stage.cast))
                KeyCircle(
                    com.zann.music.feature.aether.kit.AetherIcons.YouTube,
                    stringResource(R.string.aether_video),
                    44.dp,
                    22.dp,
                    {
                        if (item != null && !videoEnabled && VideoFinder.eligible(item)) {
                            // "Mode video" mati di pengaturan: nyalakan dan langsung tampilkan videonya
                            graph.prefs.put(PlaybackPrefs.VideoMode, true)
                            VideoMode.choose(graph, item.mediaId, true)
                        } else if (item != null && videoAble) VideoMode.choose(graph, item.mediaId, !videoOn)
                        else com.zann.music.ui.components.Toasts.show(context.getString(R.string.aether_no_video))
                    },
                    Modifier.at(stage.youtube).onGloballyPositioned { moreBox[0] = it },
                    dim = !videoAble,
                    lit = videoOn,
                )

                // the song: its name in the wide capitals (what qualifies it on a line of its own), who made it, what the decoder measured
                Column(Modifier.at(stage.song), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    val (name, aside) = remember(item?.mediaMetadata?.title) { splitTitle(item?.mediaMetadata?.title?.toString().orEmpty()) }
                    val artist = item?.mediaMetadata?.artist?.toString().orEmpty()
                    Drift(moving = !hidden) {
                        Txt(name, Type.TitleSmall.copy(fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = 0.06.em), upper = true, maxLines = 1, align = TextAlign.Center)
                    }
                    if (aside != null) {
                        Spacer(Modifier.height(2.dp))
                        Drift(moving = !hidden) { Txt(aside, Type.Meta, color = Ink.Grey, maxLines = 1) }
                    }
                    Spacer(Modifier.height(5.dp))
                    Drift(moving = !hidden) { Txt(artist, Type.Body, color = Ink.Grey, maxLines = 1) }
                    Spacer(Modifier.height(7.dp))
                    QualityLabel(player, player.durationMs, Type.Label, Ink.Dim, Ink.Dim)
                }

                // the foot: the dial, the ring of keys round it, previous and next
                ClockDial(
                    position = position,
                    durationMs = player.durationMs,
                    playing = player.isPlaying,
                    onSeek = { player.seekTo(it) },
                    running = !hidden && !lyricsOpen,
                    modifier = Modifier.at(stage.dial),
                )
                val liked = rememberLiked(graph, item)
                RingControls(
                    stage = stage,
                    player = player,
                    liked = liked,
                    onLike = { if (item != null) toggleLike(graph, item, !liked) },
                    onLyrics = { if (item != null) lyricsOpen = true },
                    onQueue = { scope.launch { queue.open() } },
                    onMore = openMenu,
                )
                KeyCircle(AuIcons.Previous, stringResource(R.string.look_previous), stage.key, 22.dp, { haptics.strong(); player.previous() }, Modifier.at(stage.previous), dim = !player.hasPrevious)
                KeyCircle(AuIcons.Next, stringResource(R.string.look_next), stage.key, 22.dp, { haptics.strong(); player.next() }, Modifier.at(stage.next), dim = !player.hasNext)

                // the words, full screen over everything; pulled down to go
                AnimatedVisibility(
                    visible = lyricsOpen && item != null,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    if (item != null) {
                        val own = com.zann.music.core.feature.PlayerSlots.lyrics
                        // "Gaya lirik": the AETHER sky, or VIBELYS's own lyrics view full screen
                        if (lyricsView == LyricsView.VIBELYS && own != null) VibelysLyricsOverlay(player, own, onClose = { lyricsOpen = false })
                        else AetherLyricsStage(player, graph, item, onClose = { lyricsOpen = false })
                    }
                }
            }
            PlaybackDialogsHost(player)
            PlayerMenuHost(player, graph, item, showMenu, menuAnchor, onDismiss = { showMenu = false }, open = open)
        }
    }
}

/**
 * A round key drawn as AETHER's glass over black: a frosted fill lit from above, a lens rim (light gathered at the upper
 * left and lower right edges), and a swell under the finger.
 */
@Composable
private fun KeyCircle(icon: ImageVector, label: String, size: Dp, iconSize: Dp, onClick: () -> Unit, modifier: Modifier = Modifier, dim: Boolean = false, lit: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val swell by androidx.compose.animation.core.animateFloatAsState(if (pressed) 1.1f else 1f, androidx.compose.animation.core.spring(0.62f, 380f), label = "swell")
    Box(
        modifier
            .graphicsLayer {
                scaleX = swell
                scaleY = swell
            }
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .clip(CircleShape)
            .background(Brush.verticalGradient(if (lit) listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.22f)) else listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.08f))))
            .border(
                0.9.dp,
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.65f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.42f))),
                CircleShape,
            )
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Ink.White.copy(alpha = if (dim) 0.38f else 0.92f), modifier = Modifier.size(iconSize))
    }
}

/**
 * The cover's light behind everything, as in AETHER: a few dozen pixels of the cover, blurred by being stretched over the
 * screen, faint, and gone to black down it. It crossfades when the song changes.
 */
@Composable
private fun CoverLight(art: android.net.Uri?, modifier: Modifier) {
    Box(modifier) {
        androidx.compose.animation.Crossfade(art, animationSpec = tween(700), label = "light") { uri ->
            if (uri != null) {
                AsyncImage(
                    model = coil3.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current).data(uri).size(32, 32).build(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.34f },
                )
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.2f), 0.5f to Color.Black.copy(alpha = 0.6f), 1f to Color.Black)))
    }
}

/** A title's own name, and what qualifies it: trailing brackets ("(feat. ...)", "- Remastered 2011") on a line of their own. */
internal fun splitTitle(title: String): Pair<String, String?> {
    var name = title.trim()
    val asides = ArrayList<String>()
    while (true) {
        val m = Regex("""\s*[(\[]([^()\[\]]+)[)\]]\s*$""").find(name) ?: break
        val rest = name.substring(0, m.range.first).trim()
        if (rest.isEmpty()) break
        asides.add(0, m.groupValues[1].trim())
        name = rest
    }
    val dash = Regex("""\s+-\s+((?:\d{4}\s+)?(?:Remaster(?:ed)?|Live|Radio Edit|Acoustic|Mono|Stereo)[^-]*)$""", RegexOption.IGNORE_CASE).find(name)
    if (dash != null && dash.range.first > 0) {
        asides.add(0, dash.groupValues[1].trim())
        name = name.substring(0, dash.range.first).trim()
    }
    return name to asides.takeIf { it.isNotEmpty() }?.joinToString("  ·  ")
}

/** One line that drifts sideways when too long to show (pausing at the start), fading at its edges; a line that fits sits still and centred. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Drift(modifier: Modifier = Modifier, moving: Boolean = true, content: @Composable () -> Unit) {
    val reduce = com.zann.music.feature.aether.kit.LocalReduceMotion.current || !moving
    Box(
        modifier
            .fillMaxWidth()
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val fade = 18.dp.toPx().coerceAtMost(size.width / 4f)
                drawRect(
                    Brush.horizontalGradient(0f to Color.Transparent, fade / size.width to Color.Black, 1f - fade / size.width to Color.Black, 1f to Color.Transparent),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            if (reduce) Modifier.padding(horizontal = 18.dp)
            else Modifier.padding(horizontal = 18.dp).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1600, repeatDelayMillis = 2600, spacing = androidx.compose.foundation.MarqueeSpacing(56.dp), velocity = 28.dp),
        ) { content() }
    }
}

private class RingKey(val icon: ImageVector, val label: String, val on: Boolean = false, val primary: Boolean = false, val onClick: () -> Unit)

/**
 * The housing round the dial: a band of seven keys just outside its marks. Shuffle, like, lyrics, play/pause (the crown,
 * faintly lit), up next, repeat, more. A point of light sits under each key that is on.
 */
@Composable
private fun RingControls(stage: Stage, player: PlayerConnection, liked: Boolean, onLike: () -> Unit, onLyrics: () -> Unit, onQueue: () -> Unit, onMore: () -> Unit) {
    val playing = player.isPlaying || player.playWhenReady
    val keys =
        listOf(
            RingKey(AuIcons.Shuffle, stringResource(R.string.shuffle), on = player.shuffle) { player.toggleShuffle() },
            RingKey(if (liked) AuIcons.HeartFilled else AuIcons.Heart, stringResource(R.string.look_like), on = liked, onClick = onLike),
            RingKey(AuIcons.Lyrics, stringResource(R.string.aether_lyrics), onClick = onLyrics),
            RingKey(if (playing) AuIcons.Pause else AuIcons.Play, stringResource(if (playing) R.string.aether_pause else R.string.aether_play), primary = true) { player.toggle() },
            RingKey(AuIcons.Queue, stringResource(R.string.aether_up_next), onClick = onQueue),
            RingKey(
                if (player.repeatMode == Player.REPEAT_MODE_ONE) AuIcons.RepeatOne else AuIcons.Repeat,
                stringResource(R.string.aether_repeat),
                on = player.repeatMode != Player.REPEAT_MODE_OFF,
            ) { player.cycleRepeat() },
            RingKey(AuIcons.More, stringResource(R.string.look_player_menu), onClick = onMore),
        )
    val reach = stage.ringReach
    val slot = (PI.toFloat() - 2f * reach) / keys.size

    // angles are measured from the right, upward, as on a dial; key i is centred at this one
    fun angleOf(i: Int) = PI.toFloat() - reach - (i + 0.5f) * slot
    Box(Modifier.at(stage.ring)) {
        // the housing never moves: a picture of itself, kept
        Canvas(Modifier.fillMaxSize().retained()) {
            val c = Offset(size.width / 2f, size.height)
            val ri = stage.ringInner.toPx()
            val ro = stage.ringOuter.toPx()
            val startDeg = -(180f - reach * 180f / PI.toFloat())
            val sweepDeg = 180f - 2f * reach * 180f / PI.toFloat()
            val p = keys.indexOfFirst { it.primary }
            if (p >= 0) {
                val a0 = PI.toFloat() - reach - p * slot
                val a1 = a0 - slot
                val segment =
                    Path().apply {
                        arcTo(Rect(c, ro), -a0 * 180f / PI.toFloat(), (a0 - a1) * 180f / PI.toFloat(), forceMoveTo = true)
                        arcTo(Rect(c, ri), -a1 * 180f / PI.toFloat(), -(a0 - a1) * 180f / PI.toFloat(), forceMoveTo = false)
                        close()
                    }
                drawPath(segment, Ink.White.copy(alpha = 0.06f))
                drawArc(Ink.White.copy(alpha = 0.5f), -a0 * 180f / PI.toFloat(), (a0 - a1) * 180f / PI.toFloat(), false, Offset(c.x - ro, c.y - ro), Size(ro * 2, ro * 2), style = Stroke(1.4.dp.toPx()))
            }
            drawArc(Ink.White.copy(alpha = 0.16f), startDeg, sweepDeg, false, Offset(c.x - ro, c.y - ro), Size(ro * 2, ro * 2), style = Stroke(0.8.dp.toPx()))
            drawArc(Ink.White.copy(alpha = 0.11f), startDeg, sweepDeg, false, Offset(c.x - ri, c.y - ri), Size(ri * 2, ri * 2), style = Stroke(0.8.dp.toPx()))
            for (b in 0..keys.size) {
                val a = PI.toFloat() - reach - b * slot
                val dir = Offset(cos(a), -sin(a))
                val end = b == 0 || b == keys.size
                val inset = if (end) 0f else 7.dp.toPx()
                drawLine(Ink.White.copy(alpha = if (end) 0.24f else 0.17f), c + dir * (ri + inset), c + dir * (ro - inset), strokeWidth = 0.8.dp.toPx())
            }
            keys.forEachIndexed { i, k ->
                if (k.on) {
                    val a = angleOf(i)
                    drawCircle(Ink.White, radius = 1.6.dp.toPx(), center = c + Offset(cos(a), -sin(a)) * (ri + 7.dp.toPx()))
                }
            }
        }
        val mid = (stage.ringInner + stage.ringOuter) / 2
        keys.forEachIndexed { i, k ->
            val a = angleOf(i)
            Box(
                Modifier
                    .offset(x = stage.ring.w / 2 + mid * cos(a) - 24.dp, y = stage.ring.h - mid * sin(a) - 24.dp)
                    .size(48.dp)
                    .semantics {
                        role = Role.Button
                        contentDescription = k.label
                    }
                    .clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = k.onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    k.icon,
                    null,
                    tint = if (k.primary || k.on) Ink.White else Ink.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(if (k.primary) 24.dp else 19.dp),
                )
            }
        }
    }
}

/** Where the music plays: the phone's output picker (speakers, Bluetooth, cast devices), else its cast settings. */
private fun openOutputs(context: android.content.Context) {
    val tries =
        buildList {
            if (android.os.Build.VERSION.SDK_INT >= 29) add(android.content.Intent(android.provider.Settings.Panel.ACTION_VOLUME))
            add(android.content.Intent("android.settings.CAST_SETTINGS"))
        }
    for (intent in tries) {
        if (runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}

/** The part of the new cover that shows: from the bottom edge up (going on) or from the top edge down (going back). */
private class WipeShape(private val progress: Float, private val forward: Boolean) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val p = progress.coerceIn(0f, 1f)
        return androidx.compose.ui.graphics.Outline.Rectangle(
            if (forward) Rect(0f, size.height * (1f - p), size.width, size.height) else Rect(0f, 0f, size.width, size.height * p),
        )
    }
}

/** The cover, and the wipe that changes it (as AETHER's: a straight edge across, about a third of a second, in the direction of the skip). */
@Composable
private fun WipeCover(art: android.net.Uri?, index: Int, modifier: Modifier) {
    var under by remember { mutableStateOf(art) }
    var over by remember { mutableStateOf(art) }
    var forward by remember { mutableStateOf(true) }
    var lastIndex by remember { mutableStateOf(index) }
    val reveal = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(art, index) {
        if (art != over) {
            forward = index >= lastIndex
            under = over
            over = art
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(360, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            under = art
        }
        lastIndex = index
    }
    Box(modifier) {
        AsyncImage(under, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
        AsyncImage(
            over,
            null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                shape = WipeShape(reveal.value, forward)
                clip = true
            },
        )
    }
}
