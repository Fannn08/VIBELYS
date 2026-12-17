/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas.ui.screens.story

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.nanzbeatles.nanas.LocalPlayerConnection
import com.nanzbeatles.nanas.ui.theme.onColorFor
import com.nanzbeatles.nanas.ui.utils.liquidGlassPill
import com.nanzbeatles.nanas.utils.AppLocaleManager
import com.nanzbeatles.nanas.webtoon.AppExperienceMode
import com.nanzbeatles.nanas.webtoon.StoryServer
import com.nanzbeatles.nanas.webtoon.WebtoonParser
import com.nanzbeatles.nanas.webtoon.WebtoonSummary
import com.nanzbeatles.nanas.webtoon.WebtoonType
import java.net.URLEncoder

val LocalAppExperienceMode = staticCompositionLocalOf { AppExperienceMode.MUSIC }
val LocalOpenModeMenu = staticCompositionLocalOf<() -> Unit> { {} }
val LocalExpandMusicPlayer = staticCompositionLocalOf<() -> Unit> { {} }

fun buildStoryDetailRoute(
    titleNo: Long,
    type: WebtoonType,
    url: String = "",
    server: StoryServer = StoryServer.SERVER_1,
): String {
    val encUrl = URLEncoder.encode(url, "UTF-8")
    return "story_detail/$titleNo?type=${type.apiValue}&server=${server.id}&url=$encUrl"
}

fun buildStoryViewerRoute(
    titleNo: Long,
    episodeNo: Int,
    type: WebtoonType,
    viewerUrl: String,
    posterUrl: String = "",
    server: StoryServer = StoryServer.SERVER_1,
): String {
    val encViewer = URLEncoder.encode(viewerUrl, "UTF-8")
    val encPoster = URLEncoder.encode(posterUrl, "UTF-8")
    return "story_viewer/$titleNo/$episodeNo?type=${type.apiValue}&server=${server.id}&viewerUrl=$encViewer&posterUrl=$encPoster"
}

@Composable
fun HamburgerModeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 36,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .liquidGlassPill(isSelected = false, shape = CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Menu,
            contentDescription = AppLocaleManager.localized("Switch App Mode", "Ganti Mode Aplikasi"),
            tint = tint,
            modifier = Modifier.size((sizeDp * 0.54f).dp),
        )
    }
}

/**
 * Clean 2-button Mode Switcher pop-up: Mode Musik vs Mode Baca.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun AppModeSwitcherDialog(
    currentMode: AppExperienceMode,
    navController: NavController,
    onSelectMode: (AppExperienceMode) -> Unit,
    onOpenFullPlayer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val surfaceBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val surfaceFg = onColorFor(surfaceBg, minContrast = 4.5f)
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = onColorFor(primaryBg, minContrast = 4.5f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = surfaceBg,
            contentColor = surfaceFg,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = AppLocaleManager.localized("Select Mode", "Pilih Mode"),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = surfaceFg,
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = AppLocaleManager.localized("Close", "Tutup"),
                            tint = surfaceFg,
                        )
                    }
                }

                ModeChoiceCard(
                    title = AppLocaleManager.localized("Music Mode", "Mode Musik"),
                    subtitle = AppLocaleManager.localized(
                        "Songs, playlists & synced lyrics",
                        "Streaming lagu, playlist & lirik",
                    ),
                    icon = Icons.Rounded.Headphones,
                    selected = currentMode == AppExperienceMode.MUSIC,
                    primaryBg = primaryBg,
                    primaryFg = primaryFg,
                    surfaceFg = surfaceFg,
                    onClick = {
                        onDismiss()
                        onSelectMode(AppExperienceMode.MUSIC)
                    },
                )

                ModeChoiceCard(
                    title = AppLocaleManager.localized("Story Mode", "Mode Baca"),
                    subtitle = AppLocaleManager.localized(
                        "Read comics while music stays playing",
                        "Baca komik & cerita sambil dengar musik",
                    ),
                    icon = Icons.Rounded.AutoStories,
                    selected = currentMode == AppExperienceMode.STORY,
                    primaryBg = primaryBg,
                    primaryFg = primaryFg,
                    surfaceFg = surfaceFg,
                    onClick = {
                        onDismiss()
                        onSelectMode(AppExperienceMode.STORY)
                    },
                )
            }
        }
    }
}

@Composable
private fun ModeChoiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    primaryBg: Color,
    primaryFg: Color,
    surfaceFg: Color,
    onClick: () -> Unit,
) {
    val cardBg = if (selected) primaryBg.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer
    val borderCol = if (selected) primaryBg else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderCol),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (selected) primaryBg else MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) primaryFg else surfaceFg,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = surfaceFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = surfaceFg.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = primaryBg,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/**
 * Compact docked music player bar specifically for Full-Screen Comic Viewer HUD
 * so readers can keep listening and controlling playback without leaving the episode.
 */
@Composable
fun DockedStoryMusicMiniBar(
    onExpandFullPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val meta by playerConnection.mediaMetadata.collectAsState()
    val currentMeta = meta ?: return
    val isPlaying by playerConnection.isPlaying.collectAsState()

    val barBg = Color(0xFF14151A).copy(alpha = 0.94f)
    val accentBg = MaterialTheme.colorScheme.primary
    val accentFg = onColorFor(accentBg, minContrast = 4.5f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = barBg,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onExpandFullPlayer)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AsyncImage(
                model = currentMeta.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentMeta.title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(),
                )
                val artistLine = currentMeta.artists.joinToString(", ") { it.name }
                if (artistLine.isNotBlank()) {
                    Text(
                        text = artistLine,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = { playerConnection.seekToPrevious() }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accentBg)
                    .clickable { playerConnection.togglePlayPause() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = accentFg,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = { playerConnection.seekToNext() }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onExpandFullPlayer, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.OpenInFull, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
fun StoryPosterCard(
    item: WebtoonSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rankBadge: Int? = item.rankInfo?.currentRank,
    showServerBadge: Boolean = false,
) {
    val context = LocalContext.current
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val fgColor = MaterialTheme.colorScheme.onBackground

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clip(RoundedCornerShape(14.dp))
                .background(surfaceColor),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(item.thumbnailUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .padding(6.dp)
                    .align(Alignment.TopStart),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (rankBadge != null && rankBadge > 0) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = Color.Black.copy(alpha = 0.78f),
                    ) {
                        Text(
                            text = "#$rankBadge",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (item.isNew) {
                    BadgePill(text = "BARU", containerColor = Color(0xFF00C853))
                } else if (item.isUp) {
                    BadgePill(text = "UP", containerColor = Color(0xFFFF3D57))
                }
                val typeTag = when {
                    item.comicTypeLabel.isNotBlank() -> item.comicTypeLabel.uppercase()
                    item.server == StoryServer.SERVER_1 && item.type == WebtoonType.CANVAS -> "INDIE"
                    else -> ""
                }
                if (typeTag.isNotBlank()) {
                    BadgePill(text = typeTag, containerColor = Color(0xFF2563EB))
                }
                if (showServerBadge) {
                    BadgePill(text = item.server.label, containerColor = Color(0xFF1F2937))
                }
            }

            if (item.latestChapterLabel.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = item.latestChapterLabel,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            } else if (item.likeCount > 0L || item.readCount > 0L) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val isLikes = item.likeCount > 0L
                    Icon(
                        imageVector = if (isLikes) Icons.Rounded.Favorite else Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = WebtoonParser.formatCompactCount(if (isLikes) item.likeCount else item.readCount),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val sub = listOfNotNull(
            item.genre.takeIf { it.isNotBlank() },
            item.authorName?.takeIf { it.isNotBlank() },
        ).joinToString(" • ")
        if (sub.isNotBlank()) {
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = fgColor.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun BadgePill(
    text: String,
    containerColor: Color,
    modifier: Modifier = Modifier,
) {
    val fg = onColorFor(containerColor, minContrast = 4.5f)
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
        modifier = modifier,
    ) {
        Text(
            text = text,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}
