package com.zann.music.ui.screens.settings

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.music.data.settings.HomeStyle
import com.zann.music.data.settings.PlayerStyle
import com.zann.music.data.settings.PlaylistStyle
import com.zann.music.data.settings.SettingsRepository
import com.zann.zlys.ui.component.RemoteFocus
import com.zann.zlys.ui.component.pressBounce
import com.zann.zlys.ui.screens.audiolab.LabColors
import kotlinx.coroutines.launch

/*
 * Halaman "Kustomisasi" dari VIBELYS src-final: tiga kartu gaya (playlist, pemutar, beranda) dengan
 * pratinjau ponsel kecil di sudut kanan bawah. Geser untuk melihat, ketuk untuk memakai.
 */

private val PageMargin = 20.dp
private val CardShape = RoundedCornerShape(22.dp)
private val StyleCardHeight = 187.dp
private val CardTextInset = 22.dp
private val PreviewWidth = 133.dp
private val HighlightColor = Color.White.copy(alpha = 0.9f)

private val CardLabelStyle = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 14.sp, letterSpacing = (-0.03).em)
private val CardValueStyle = TextStyle(fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 34.sp, letterSpacing = (-0.045).em, color = Color.White)
private val CaptionStyle = TextStyle(fontWeight = FontWeight.Medium, fontSize = 10.sp, letterSpacing = (-0.01).em)

/** melebarkan isi sampai ke sisi layar, melewati bantalan 16dp halaman pengaturan */
private fun Modifier.bleedHorizontally(amount: Dp) = layout { measurable, constraints ->
    val extra = amount.roundToPx()
    val width = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

@Composable
fun StyleCustomizeScreen(onBack: () -> Unit) {
    val settings by SettingsRepository.settings.collectAsState()
    val context = LocalContext.current
    val soon = stringResource(R.string.customise_player_soon)
    SettingsPage(title = stringResource(R.string.customise_title), onBack = onBack) {
        item(key = "style_playlist") {
            Column(Modifier.padding(top = 18.dp)) {
                StylePagerSection(
                    category = stringResource(R.string.customise_playlist_styles),
                    styles = PlaylistStyle.entries,
                    selected = settings.playlistStyle,
                    nameOf = { it.displayName },
                    onSelect = { v -> SettingsRepository.update { it.copy(playlistStyle = v) } },
                    modifier = Modifier.bleedHorizontally(16.dp),
                ) { PlaylistStylePreview(it) }
            }
        }
        item(key = "style_player") {
            Column(Modifier.padding(top = 22.dp).bleedHorizontally(16.dp)) {
                Column(Modifier.padding(horizontal = PageMargin)) {
                    StyleCard(
                        category = stringResource(R.string.customise_player_styles),
                        title = settings.playerStyle.displayName,
                        highlighted = false,
                        onClick = { Toast.makeText(context, soon, Toast.LENGTH_SHORT).show() },
                    ) { PlayerStylePreview(settings.playerStyle) }
                    StyleCaption(stringResource(R.string.customise_player_caption))
                }
            }
        }
        item(key = "style_home") {
            Column(Modifier.padding(top = 22.dp)) {
                StylePagerSection(
                    category = stringResource(R.string.customise_home_styles),
                    styles = HomeStyle.entries,
                    selected = settings.homeStyle,
                    nameOf = { it.displayName },
                    onSelect = { v -> SettingsRepository.update { it.copy(homeStyle = v) } },
                    modifier = Modifier.bleedHorizontally(16.dp),
                ) { HomeStylePreview(it) }
            }
        }
    }
}

/** deretan kartu yang bisa digeser: menggeser hanya melihat, mengetuk memakai dan memberi garis tepi */
@Composable
private fun <T> StylePagerSection(
    category: String,
    styles: List<T>,
    selected: T,
    nameOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable BoxScope.(T) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = styles.indexOf(selected).coerceAtLeast(0)) { styles.size }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(start = PageMargin, end = PageMargin + 4.dp),
            pageSpacing = 16.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val style = styles[page]
            StyleCard(
                category = category,
                title = nameOf(style),
                highlighted = style == selected,
                onClick = {
                    if (style != selected) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(style)
                    }
                    if (pagerState.currentPage != page) scope.launch { pagerState.animateScrollToPage(page) }
                },
            ) { preview(style) }
        }
        StyleCaption(stringResource(R.string.customise_swipe_caption), Modifier.padding(start = PageMargin))
    }
}

@Composable
private fun StyleCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = CaptionStyle,
        color = Color.White.copy(alpha = 0.45f),
        modifier = modifier.padding(top = 10.dp),
    )
}

@Composable
private fun StyleCard(
    category: String,
    title: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    preview: @Composable BoxScope.() -> Unit,
) {
    val ring by animateColorAsState(
        targetValue = if (highlighted) HighlightColor else Color.Transparent,
        animationSpec = tween(220),
        label = "styleHighlight",
    )
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .pressBounce(interaction, pressedScale = 0.97f)
            .fillMaxWidth()
            .height(StyleCardHeight)
            .clip(CardShape)
            .background(LabColors.Card)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick),
    ) {
        PreviewFrame(modifier = Modifier.align(Alignment.BottomEnd), content = preview)
        Text(
            text = category,
            style = CardLabelStyle,
            color = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.padding(start = CardTextInset, top = CardTextInset),
        )
        // nama panjang mengecil agar muat di samping pratinjau, tidak patah di tengah kata
        BasicText(
            text = title,
            style = CardValueStyle,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 32.sp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = CardTextInset, bottom = 24.dp, end = PreviewWidth + 28.dp),
        )
        // digambar terakhir supaya garis tepi menutupi tepi pratinjau juga
        Box(modifier = Modifier.matchParentSize().border(2.dp, ring, CardShape))
    }
}

// ---- pratinjau: layar ponsel kecil yang mengintip dari kanan bawah kartu ----

private val FrameShape = RoundedCornerShape(topStart = 15.dp, topEnd = 15.dp)
private val FrameFill = Color(0xFF2B2B2D)
private val ArtFill = Brush.verticalGradient(listOf(Color(0xFF636365), Color(0xFF3F3F41)))
private val SoftArtFill = Brush.verticalGradient(listOf(Color(0xFF545456), FrameFill))
private val ArtLight = Color(0xFF7C7C7E)
private val Ink = Color.White.copy(alpha = 0.92f)
private val Bone = Color.White.copy(alpha = 0.2f)
private val BoneDim = Color.White.copy(alpha = 0.1f)
private val Pill = RoundedCornerShape(50)

private val SinkingFoot = Modifier.drawWithCache {
    val top = size.height * 0.72f
    val foot = Brush.verticalGradient(0f to Color.Transparent, 1f to LabColors.Card, startY = top, endY = size.height)
    onDrawWithContent {
        drawContent()
        drawRect(foot, topLeft = Offset(0f, top))
    }
}

@Composable
private fun PreviewFrame(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .padding(top = 23.dp, end = 18.dp)
            .width(PreviewWidth)
            .fillMaxHeight()
            .clip(FrameShape)
            .background(FrameFill)
            .then(SinkingFoot),
        content = content,
    )
}

@Composable
private fun PlaylistStylePreview(style: PlaylistStyle) {
    when (style) {
        PlaylistStyle.FLOW -> Box(Modifier.fillMaxSize().background(ArtFill)) {
            TitleBars(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 38.dp))
        }
        PlaylistStyle.CLASSIC -> Column(Modifier.fillMaxSize().background(SoftArtFill).padding(top = 14.dp)) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(78.dp)
                    .background(ArtLight, RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.height(10.dp))
            TitleBars(Modifier.padding(start = 12.dp))
        }
        PlaylistStyle.MINIMAL -> Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 16.dp)) {
            Bar(56.dp, 7.dp)
            Spacer(Modifier.height(5.dp))
            Bar(26.dp, 8.dp)
            Spacer(Modifier.height(12.dp))
            repeat(4) {
                TrackRow()
                Spacer(Modifier.height(7.dp))
            }
        }
    }
}

@Composable
private fun PlayerStylePreview(style: PlayerStyle) {
    when (style) {
        PlayerStyle.IPOD -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(12.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(58.dp).background(Color.White.copy(alpha = 0.85f), RoundedCornerShape(6.dp)))
            Spacer(Modifier.height(12.dp))
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(70.dp).background(Bone, CircleShape)) {
                Box(Modifier.size(24.dp).background(FrameFill, CircleShape))
            }
        }
        PlayerStyle.VIDEO -> Box(Modifier.fillMaxSize().background(ArtFill)) {
            Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 22.dp)) {
                Bar(54.dp, 6.dp, BoneDim)
                Spacer(Modifier.height(5.dp))
                Bar(92.dp, 9.dp)
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 8.dp)) { Bar(40.dp, 3.dp, BoneDim) }
        }
        PlayerStyle.BEDSIDE -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            modifier = Modifier.fillMaxSize().background(Color.Black),
        ) {
            Bar(46.dp, 5.dp, BoneDim)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Bar(40.dp, 26.dp, Bone)
                Bar(5.dp, 5.dp, Bone)
                Bar(40.dp, 26.dp, Bone)
            }
        }
        PlayerStyle.BEDSIDE_TILES -> Column(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.fillMaxWidth().weight(1f).background(ArtFill)) {
                Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp)) {
                    Bar(64.dp, 7.dp)
                    Spacer(Modifier.height(6.dp))
                    Bar(PreviewWidth - 36.dp, 2.5.dp, Bone)
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                Bar(24.dp, 4.dp, BoneDim)
                Bar(40.dp, 22.dp, Bone)
                Bar(40.dp, 22.dp, Bone)
            }
        }
        PlayerStyle.LYRICS -> Column(
            verticalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.fillMaxSize().padding(start = 12.dp, top = 18.dp),
        ) {
            Bar(70.dp, 7.dp, BoneDim)
            Bar(100.dp, 9.dp)
            Bar(86.dp, 9.dp)
            Bar(64.dp, 7.dp, BoneDim)
            Bar(92.dp, 7.dp, BoneDim)
        }
        else -> Column(Modifier.fillMaxSize()) {
            if (style == PlayerStyle.TURNTABLE) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(96.dp)) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(80.dp).background(Bone, CircleShape)) {
                        Box(Modifier.size(26.dp).background(ArtLight, CircleShape))
                    }
                }
            } else {
                // sampul Flagship membentang dari tepi ke tepi di atas
                Box(Modifier.fillMaxWidth().height(96.dp).background(ArtFill))
            }
            Spacer(Modifier.height(10.dp))
            NowPlayingBars()
        }
    }
}

@Composable
private fun HomeStylePreview(style: HomeStyle) {
    val radius = RoundedCornerShape(5.dp)
    when (style) {
        HomeStyle.ZLYS -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(108.dp).background(ArtFill)) {
                TitleBars(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 12.dp))
            }
            Spacer(Modifier.height(10.dp))
            Shelf(radius, Modifier.padding(start = 12.dp))
        }
        HomeStyle.LISTEN_NOW -> Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 10.dp, top = 16.dp)) {
            Bar(62.dp, 6.dp)
            Spacer(Modifier.height(9.dp))
            repeat(3) {
                ListenRow(radius)
                Spacer(Modifier.height(7.dp))
            }
            Spacer(Modifier.height(4.dp))
            Bar(44.dp, 5.dp)
            Spacer(Modifier.height(6.dp))
            Shelf(radius)
        }
        HomeStyle.HOP_IN -> Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 16.dp)) {
            Bar(34.dp, 6.dp)
            Spacer(Modifier.height(9.dp))
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    repeat(2) { HopTile(radius, Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(5.dp))
            }
            Spacer(Modifier.height(6.dp))
            Bar(44.dp, 5.dp)
            Spacer(Modifier.height(6.dp))
            Shelf(radius)
        }
    }
}

@Composable
private fun NowPlayingBars() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        TitleBars()
        Spacer(Modifier.height(8.dp))
        Bar(PreviewWidth, 2.5.dp, Bone)
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(Modifier.size(9.dp).background(Bone, CircleShape))
            Box(Modifier.size(14.dp).background(Ink, CircleShape))
            Box(Modifier.size(9.dp).background(Bone, CircleShape))
        }
    }
}

@Composable
private fun TitleBars(modifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier) {
        Bar(42.dp, 4.5.dp)
        Bar(30.dp, 4.5.dp)
    }
}

@Composable
private fun TrackRow() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(16.dp).background(Bone, RoundedCornerShape(3.dp)))
        Spacer(Modifier.width(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Bar(48.dp, 4.dp)
            Bar(30.dp, 3.dp, BoneDim)
        }
    }
}

@Composable
private fun ListenRow(shape: RoundedCornerShape) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.size(22.dp).background(Bone, shape))
        Spacer(Modifier.width(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
            Bar(52.dp, 4.dp)
            Bar(24.dp, 3.dp, BoneDim)
        }
        Box(Modifier.size(7.dp).background(Bone, CircleShape))
    }
}

@Composable
private fun HopTile(shape: RoundedCornerShape, modifier: Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.height(24.dp).clip(shape).background(BoneDim),
    ) {
        Box(Modifier.size(24.dp).background(Bone))
        Spacer(Modifier.width(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Bar(18.dp, 3.5.dp)
            Bar(12.dp, 3.dp, BoneDim)
        }
    }
}

@Composable
private fun Shelf(shape: RoundedCornerShape, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        repeat(3) { Box(Modifier.size(34.dp).background(Bone, shape)) }
    }
}

@Composable
private fun Bar(width: Dp, height: Dp, color: Color = Ink) {
    Box(Modifier.size(width, height).background(color, Pill))
}
