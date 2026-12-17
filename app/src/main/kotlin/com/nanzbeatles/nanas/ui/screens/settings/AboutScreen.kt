/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
import androidx.annotation.RawRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.nanzbeatles.nanas.BuildConfig
import com.nanzbeatles.nanas.LocalPlayerAwareWindowInsets
import com.nanzbeatles.nanas.R
import com.nanzbeatles.nanas.constants.MiniPlayerHeight
import com.nanzbeatles.nanas.constants.NavigationBarHeight
import com.nanzbeatles.nanas.ui.component.BeatlesLogo
import com.nanzbeatles.nanas.ui.component.BeatlesLogoBadge
import com.nanzbeatles.nanas.ui.theme.LocalExtendedThemeColors
import com.nanzbeatles.nanas.ui.theme.onColorFor
import com.nanzbeatles.nanas.ui.utils.backToMain
import com.nanzbeatles.nanas.ui.utils.frostedGlassSurface
import com.nanzbeatles.nanas.utils.AppLocaleManager

private const val DEVELOPER_NAME = "NanasMuda"
private const val DEVELOPER_PORTFOLIO_URL = "https://adnan-ferdiansyah.my.id"
private const val DEVELOPER_PORTFOLIO_DISPLAY = "adnan-ferdiansyah.my.id"
private const val DEVELOPER_BUY_ME_A_COFFEE_URL = "https://beatles-app.my.id/dukung"
private const val DEVELOPER_BUY_ME_A_COFFEE_DISPLAY = "beatles-app.my.id/dukung"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val haptic = LocalHapticFeedback.current
    val extendedColors = LocalExtendedThemeColors.current

    var contentVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        contentVisible = true
    }

    val openLinkSafely: (String) -> Unit = { url ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        runCatching {
            uriHandler.openUri(url)
        }.onFailure {
            Toast.makeText(
                context,
                AppLocaleManager.localized("Could not open link", "Tidak dapat membuka tautan"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val copyToClipboard: (String, String) -> Unit = { label, value ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(
            context,
            AppLocaleManager.localized("Link copied: $value", "Tautan disalin: $value"),
            Toast.LENGTH_SHORT
        ).show()
    }

    val primaryGlow = MaterialTheme.colorScheme.primary
    val secondaryGlow = MaterialTheme.colorScheme.tertiary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryGlow.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.16f),
                        radius = size.width * 0.85f
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.16f),
                    radius = size.width * 0.85f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondaryGlow.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.72f),
                        radius = size.width * 0.65f
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.72f),
                    radius = size.width * 0.65f
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                    )
                )
        ) {
            TopAppBar(
                title = {
                    Text(
                        text = AppLocaleManager.localized("About Developer", "Tentang Developer"),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    com.nanzbeatles.nanas.ui.component.IconButton(
                        onClick = { navController.navigateUp() },
                        onLongClick = { navController.backToMain() },
                        modifier = Modifier.testTag("about_back_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                ),
                modifier = Modifier.statusBarsPadding()
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 580.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // 1. Looping Beatles Animated Hero Banner (1280x480 WebM)
                    AnimatedVisibility(
                        visible = contentVisible,
                        enter = fadeIn() + slideInVertically(
                            initialOffsetY = { -18 },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        )
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color.Black,
                            border = BorderStroke(
                                1.2.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                            ),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1280f / 480f)
                                .testTag("about_beatles_looping_banner")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                LoopingRawVideoBanner(
                                    rawResId = R.raw.beatles_banner,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    // 2. Beatles App Logo + Developer Identity Card (NanasMuda)
                    AnimatedVisibility(
                        visible = contentVisible,
                        enter = fadeIn() + slideInVertically(
                            initialOffsetY = { 22 },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .frostedGlassSurface(shape = RoundedCornerShape(24.dp))
                                .padding(24.dp)
                                .testTag("developer_profile_card"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            BeatlesLogoBadge(
                                size = 84.dp,
                                logoSizeFraction = 0.64f,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                logoTint = extendedColors.logoColor,
                                borderWidth = 1.5.dp,
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                contentDescription = "VIBELYS Logo",
                                modifier = Modifier.testTag("about_beatles_logo")
                            )

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = AppLocaleManager.localized("DEVELOPER", "TENTANG DEVELOPER"),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.6.sp
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )

                                Text(
                                    text = DEVELOPER_NAME,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("developer_name_text")
                                )

                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    )
                                ) {
                                    Text(
                                        text = "VIBELYS • v${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Text(
                                text = AppLocaleManager.localized(
                                    "Crafting VIBELYS for a smooth, expressive, and deeply customizable music listening experience on Android.",
                                    "Merancang VIBELYS untuk menghadirkan pengalaman mendengarkan musik yang halus, ekspresif, dan dapat dikustomisasi sepenuhnya di Android."
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                lineHeight = 20.sp
                            )
                        }
                    }

                    // 3. Portfolio & Buy Me A Coffee Support Cards
                    AnimatedVisibility(
                        visible = contentVisible,
                        enter = fadeIn() + slideInVertically(
                            initialOffsetY = { 30 },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        )
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Portfolio Link Row
                            Surface(
                                onClick = { openLinkSafely(DEVELOPER_PORTFOLIO_URL) },
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("developer_portfolio_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(46.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(R.drawable.link),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = AppLocaleManager.localized("Portfolio", "Portofolio"),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = DEVELOPER_PORTFOLIO_DISPLAY,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            copyToClipboard("Portfolio", DEVELOPER_PORTFOLIO_URL)
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("copy_portfolio_link_button")
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.content_copy),
                                            contentDescription = AppLocaleManager.localized(
                                                "Copy portfolio link",
                                                "Salin tautan portofolio"
                                            ),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Icon(
                                        painter = painterResource(R.drawable.navigate_next),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // Featured Buy Me A Coffee Support Card
                            BuyMeACoffeeSupportCard(
                                onOpenUrl = openLinkSafely,
                            )
                        }
                    }

                    // 4. Minimal Brand Footer
                    Row(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .testTag("about_footer"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BeatlesLogo(
                            tint = extendedColors.logoColor,
                            backgroundForContrast = MaterialTheme.colorScheme.background,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "© 2026 $DEVELOPER_NAME • VIBELYS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(MiniPlayerHeight + NavigationBarHeight + 24.dp))
                }
            }
        }
    }
}

/**
 * Muted, seamlessly looping video banner backed by a bundled `res/raw/` asset.
 * Uses aspect-fit scaling on a pure black canvas so wide wordmark animations never crop.
 */
@Composable
private fun LoopingRawVideoBanner(
    @RawRes rawResId: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mediaPlayerRef = remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(rawResId) {
        onDispose {
            runCatching { mediaPlayerRef.value?.stop() }
            runCatching { mediaPlayerRef.value?.release() }
            mediaPlayerRef.value = null
        }
    }

    AndroidView(
        modifier = modifier.clip(RoundedCornerShape(24.dp)),
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = true
            }
        },
        update = { textureView ->
            if (textureView.tag != rawResId) {
                textureView.tag = rawResId
                runCatching {
                    mediaPlayerRef.value?.stop()
                    mediaPlayerRef.value?.release()
                }
                mediaPlayerRef.value = null

                fun applyVideoFitTransform(videoW: Int, videoH: Int) {
                    if (videoW > 0 && videoH > 0 && textureView.width > 0 && textureView.height > 0) {
                        val vw = textureView.width.toFloat()
                        val vh = textureView.height.toFloat()
                        val scaleX = vw / videoW.toFloat()
                        val scaleY = vh / videoH.toFloat()
                        val fitScale = minOf(scaleX, scaleY)
                        val scaledW = videoW * fitScale
                        val scaledH = videoH * fitScale
                        val matrix = Matrix()
                        matrix.setScale(scaledW / vw, scaledH / vh, vw / 2f, vh / 2f)
                        textureView.setTransform(matrix)
                    }
                }

                fun startVideoOnSurface(surfaceTexture: SurfaceTexture) {
                    runCatching {
                        val mp = MediaPlayer()
                        mediaPlayerRef.value = mp
                        context.resources.openRawResourceFd(rawResId).use { afd ->
                            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        }
                        mp.setSurface(Surface(surfaceTexture))
                        mp.isLooping = true
                        mp.setVolume(0f, 0f)
                        mp.setOnVideoSizeChangedListener { _, videoW, videoH ->
                            applyVideoFitTransform(videoW, videoH)
                        }
                        mp.setOnPreparedListener { player ->
                            player.setVolume(0f, 0f)
                            player.isLooping = true
                            applyVideoFitTransform(player.videoWidth, player.videoHeight)
                            player.start()
                        }
                        mp.prepareAsync()
                    }
                }

                if (textureView.isAvailable) {
                    textureView.surfaceTexture?.let { startVideoOnSurface(it) }
                }

                textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        startVideoOnSurface(surface)
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                        mediaPlayerRef.value?.let { mp ->
                            runCatching { applyVideoFitTransform(mp.videoWidth, mp.videoHeight) }
                        }
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        runCatching {
                            mediaPlayerRef.value?.stop()
                            mediaPlayerRef.value?.release()
                        }
                        mediaPlayerRef.value = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
                }
            }
        }
    )
}

/**
 * Shared Featured Buy Me A Coffee support card displayed in both About Developer and Profile screens.
 */
@Composable
fun BuyMeACoffeeSupportCard(
    modifier: Modifier = Modifier,
    cardTestTag: String = "developer_buymeacoffee_card",
    buttonTestTag: String = "developer_buymeacoffee_button",
    onOpenUrl: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val haptic = LocalHapticFeedback.current

    val handleOpen: (String) -> Unit = onOpenUrl ?: { url ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        runCatching {
            uriHandler.openUri(url)
        }.onFailure {
            Toast.makeText(
                context,
                AppLocaleManager.localized("Could not open link", "Tidak dapat membuka tautan"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val coffeeContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
    val coffeeBadgeBg = Color(0xFFFFDD00)
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = coffeeContainerColor,
        border = BorderStroke(
            1.2.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag(cardTestTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = coffeeBadgeBg,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(R.drawable.buymeacoffee),
                            contentDescription = "Buy Me A Coffee",
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Buy Me A Coffee",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = AppLocaleManager.localized(
                            "Support VIBELYS development",
                            "Dukung pengembangan aplikasi VIBELYS"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = DEVELOPER_BUY_ME_A_COFFEE_DISPLAY,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = { handleOpen(DEVELOPER_BUY_ME_A_COFFEE_URL) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = onColorFor(MaterialTheme.colorScheme.primary)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(buttonTestTag)
            ) {
                Icon(
                    painter = painterResource(R.drawable.favorite),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = AppLocaleManager.localized(
                        "Buy Me A Coffee",
                        "Traktir Kopi / Dukung"
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}
