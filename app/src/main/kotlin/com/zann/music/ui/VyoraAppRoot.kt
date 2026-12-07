package com.zann.music.ui

import com.zann.music.data.update.UpdateManager
import com.zann.music.ui.components.UpdateDialogHost
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.zann.music.R
import com.zann.music.data.settings.AppSettings
import com.zann.music.data.settings.GlassLook
import com.zann.music.playback.PlayerManager
import com.zann.music.ui.components.GlassMenuHost
import com.zann.music.ui.components.GlassMenuState
import com.zann.music.ui.components.LocalBottomBarInset
import com.zann.music.ui.components.LocalGlassMenu
import com.zann.music.ui.components.LocalMenuBackdrop
import com.zann.music.ui.design.AmbientBackground
import com.zann.music.ui.design.GlassShapes
import com.zann.music.ui.design.LocalNavAnimatedScope
import com.zann.music.ui.design.LocalSharedTransitionScope
import com.zann.music.ui.design.VideoAmbience
import com.zann.music.ui.design.glass
import com.zann.music.ui.design.liquidFill
import com.zann.music.ui.design.rememberArtworkTint
import com.zann.music.ui.glass.GlassEffectConfig
import com.zann.music.ui.glass.GlassStyle
import com.zann.music.ui.glass.LocalAppBackdrop
import com.zann.music.ui.glass.LocalGlassEffectConfig
import com.zann.music.ui.glass.VyoraFloatingNavBar
import com.zann.music.ui.glass.VyoraDockedNavBar
import com.zann.music.ui.glass.GlassComponent
import com.zann.music.ui.glass.VyoraTab
import com.zann.music.ui.glass.backdrop.backdrops.layerBackdrop
import com.zann.music.ui.glass.backdrop.backdrops.rememberBackdropFreeze
import com.zann.music.ui.glass.backdrop.backdrops.rememberLayerBackdrop
import com.zann.music.ui.glass.backdrop.backdrops.rememberNavTransitionFreeze
import com.zann.music.ui.glass.floatingtabbar.rememberFloatingTabBarScrollConnection
import com.zann.music.ui.glass.isGlassAllowed
import com.zann.music.ui.player.VyoraMiniAccessory
import com.zann.music.ui.player.VyoraPlayerSheet
import com.zann.music.ui.player.rememberPlayerSheetState
import com.zann.music.ui.screens.AlbumsScreen
import com.zann.music.ui.screens.ArtistScreen
import com.zann.music.ui.screens.ArtistsScreen
import com.zann.music.ui.screens.CollectionScreen
import com.zann.music.ui.screens.HomeScreen
import com.zann.music.ui.screens.LibraryPages
import com.zann.music.ui.screens.LibraryScreen
import com.zann.music.ui.screens.PlaylistScreen
import com.zann.music.ui.screens.PlaylistsScreen
import com.zann.music.ui.screens.LocalMusicScreen
import com.zann.music.ui.screens.RecapScreen
import com.zann.music.ui.screens.SearchScreen
import com.zann.music.ui.screens.stats.StreakScreen
import com.zann.music.ui.screens.stats.TopListenerScreen
import com.zann.music.ui.screens.UserPlaylistScreen
import com.zann.music.ui.screens.settings.AboutScreen
import com.zann.music.ui.screens.settings.AccountScreen
import com.zann.music.ui.screens.settings.GlassSettingsScreen
import com.zann.music.ui.screens.settings.LanguageScreen
import com.zann.music.ui.screens.settings.SettingsScreen
import com.zann.music.ui.screens.settings.YouTubeSignInScreen
import com.zann.music.ui.theme.ControlColors
import com.zann.music.ui.theme.LocalVyoraColors
import com.zann.music.ui.theme.VyoraBackground
import com.zann.music.ui.theme.VyoraDarkScope
import com.zann.music.ui.theme.VyoraSurfaceElevated
import com.zann.music.ui.theme.VyoraText
import kotlinx.coroutines.flow.MutableSharedFlow

private object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun VyoraAppRoot(settings: AppSettings) {
    val context = LocalContext.current
    val navController = rememberNavController()
    // Ketuk notifikasi permintaan pertemanan -> langsung buka halaman Teman.
    val openFriends by com.zann.music.data.profile.AccountSync.openFriends.collectAsState()
    LaunchedEffect(openFriends) {
        if (openFriends) {
            com.zann.music.data.profile.AccountSync.consumeOpenFriends()
            runCatching { navController.navigate("settings/friends") }
        }
    }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    // Ketuk notifikasi / banner in-app pesan, permintaan teman, atau pertemanan diterima -> halaman Teman.
    // FriendsScreen yang membuka room chat / profil yang tepat dari DeepLink.pending.
    val deepLink by com.zann.music.data.notify.DeepLink.pending.collectAsState()

    val currentTitle by PlayerManager.currentTitle.collectAsState()
    val currentThumbnail by PlayerManager.currentThumbnail.collectAsState()
    val coverTint by rememberArtworkTint(currentThumbnail)
    val videoTint by VideoAmbience.tint.collectAsState()
    val artworkTint = videoTint ?: coverTint
    val playbackError by PlayerManager.playbackError.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val colors = LocalVyoraColors.current
    val glassConfig = remember(settings.glass, colors) {
        val g = settings.glass
        GlassEffectConfig(
            globalEnabled = g.enabled,
            style = when (g.style) {
                GlassLook.LIQUID -> GlassStyle.LIQUID
                GlassLook.FROSTED -> GlassStyle.BLUR
                GlassLook.TINTED -> GlassStyle.TRANSPARENT
            },
            surfaceTintColor = colors.chromeTint,
            surfaceOpacity = g.tint,
            blurRadius = g.blur,
            vibrancy = g.vibrancy,
            lensHeight = g.lensHeight,
            lensAmount = g.refraction,
            highlightOpacity = g.highlight,
            chromaticAberration = g.chromaticAberration,
            depthEffect = g.depth,
            textColor = colors.text,
            navBarEnabled = g.navBar,
            miniPlayerEnabled = g.miniPlayer,
            contentEnabled = g.content,
            puckColor = if (colors.isDark) Color.Unspecified else ControlColors.NavPuckLight,
        )
    }
    val glassActive = glassConfig.anyComponentEnabled && isGlassAllowed()
    val glassNavBar = glassConfig.isEnabledFor(GlassComponent.NAV_BAR) && isGlassAllowed()
    val pageBackground = colors.background
    val backdropDraw = remember<ContentDrawScope.() -> Unit>(pageBackground) {
        {
            drawRect(pageBackground)
            drawContent()
        }
    }
    val appBackdrop = rememberLayerBackdrop(onDraw = backdropDraw)
    val contentBackdrop = rememberLayerBackdrop()
    val glassMenu = remember { GlassMenuState() }
    val backdropFreeze = rememberBackdropFreeze()
    val navTransitionFreeze = rememberNavTransitionFreeze(currentRoute)
    val navScrollConnection = rememberFloatingTabBarScrollConnection()

    val playerSheet = rememberPlayerSheetState()
    LaunchedEffect(deepLink) {
        if (deepLink == null) return@LaunchedEffect
        if (playerSheet.isExpanded) playerSheet.collapse()
        if (navController.currentDestination?.route != "settings/friends") {
            runCatching { navController.navigate("settings/friends") { launchSingleTop = true } }
        }
    }
    val artworkFlight = remember { com.zann.music.ui.player.ArtworkFlight() }
    val screenHeightPx = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.coerceAtLeast(1)
    val sheetFlingPx = with(LocalDensity.current) { 700.dp.toPx() }
    val recedeCornerPx = with(LocalDensity.current) { 28.dp.toPx() }
    val chromeDropPx = with(LocalDensity.current) { 28.dp.toPx() }

    LaunchedEffect(currentRoute) { navScrollConnection.expand() }

    val backdropFrozen = remember(backdropFreeze, navTransitionFreeze, playerSheet) {
        { backdropFreeze.frozen() || navTransitionFreeze.frozen() || playerSheet.isVisible }
    }

    // Predictive back on the open player: the swipe pulls it down with the finger, letting go closes it, and
    // cancelling springs it back up, the same feel as dragging the grabber.
    androidx.activity.compose.PredictiveBackHandler(enabled = playerSheet.isExpanded) { events ->
        try {
            events.collect { e -> playerSheet.dragTo(1f - 0.18f * e.progress) }
            playerSheet.collapse()
        } catch (c: kotlin.coroutines.cancellation.CancellationException) {
            playerSheet.expand()
            throw c
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        // Dengar bersama: undangan dan sinkronisasi lagu jalan selama aplikasi terbuka.
        com.zann.music.data.listen.ListenTogether.start()
        PlayerManager.initialize(context)
        UpdateManager.checkOnLaunch(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Nobar: begitu video dimuat, musik aplikasi dijeda. PlayerManager.pause() hanya bertindak kalau musik memang
    // sedang diputar (aman dipanggil berulang / saat belum siap). Dilepas saat root keluar dari komposisi.
    DisposableEffect(Unit) {
        com.zann.music.ui.screens.room.RoomSession.pauseMusic = { PlayerManager.pause() }
        onDispose { com.zann.music.ui.screens.room.RoomSession.pauseMusic = {} }
    }

    val resources = LocalResources.current
    LaunchedEffect(playbackError) {
        val res = playbackError
        if (res != null) {
            snackbarHostState.showSnackbar(resources.getString(res))
            if (PlayerManager.playbackError.value == res) PlayerManager.clearPlaybackError()
        }
    }

    val hasSong = currentTitle != null

    val chromeRoute = currentRoute?.startsWith("settings") != true
    val imeVisible = WindowInsets.isImeVisible
    val showChrome = chromeRoute && !imeVisible

    val density = LocalDensity.current
    var bottomBarHeightPx by remember(hasSong) { mutableIntStateOf(0) }
    val systemNavInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomInset = if (chromeRoute) with(density) { bottomBarHeightPx.toDp() } else systemNavInset

    val navTabs = listOf(
        VyoraTab("home", stringResource(R.string.home), Icons.Rounded.Home),
        VyoraTab("library", stringResource(R.string.library), Icons.Rounded.LibraryMusic)
    )
    val searchTab = VyoraTab("search", stringResource(R.string.search), Icons.Rounded.Search)
    val tabReselect = remember { MutableSharedFlow<String>(extraBufferCapacity = 1) }
    val navigateToTab: (VyoraTab) -> Unit = navigate@{ tab ->
        val route = navController.currentDestination?.route
        if (route == tab.route) {
            navScrollConnection.expand()
            tabReselect.tryEmit(tab.route)
            return@navigate
        }
        navTransitionFreeze.markTransitionStarted()
        // The tab that owns the page on screen is the closest tab root under it in the back stack (an artist
        // opened from Search belongs to Search). Tapping that tab again goes back to its root, like iOS.
        if (owningTab(navController) == tab.route) {
            navController.popBackStack(tab.route, inclusive = false)
            return@navigate
        }
        if (tab.route == "home") {
            // Home is the start destination and is always at the bottom of the stack: just drop back to it
            // (keeping the tab we leave so it comes back as it was). Navigating "to" it with restoreState would
            // revive whatever stack was last saved under home's id, which is how Search used to get stuck.
            navController.popBackStack("home", inclusive = false, saveState = true)
            return@navigate
        }
        navController.navigate(tab.route) {
            launchSingleTop = true
            popUpTo("home") { saveState = true }
            restoreState = true
        }
    }

    val openCollectionPage: (com.zann.music.data.youtube.SimpleItem) -> Unit = { item ->
        navController.navigate(
            "playlist/${Uri.encode(item.id)}" +
                "?art=${Uri.encode(item.thumbnail.orEmpty())}" +
                "&title=${Uri.encode(item.title)}" +
                "&owner=${Uri.encode(item.artist)}"
        )
    }
    val openArtistPage: (String, String?, String?) -> Unit = { name, art, id ->
        if (playerSheet.isExpanded) playerSheet.collapse()
        navController.navigate(
            "artist/${Uri.encode(name)}?art=${Uri.encode(art.orEmpty())}&id=${Uri.encode(id.orEmpty())}"
        ) { launchSingleTop = true }
    }
    val playlistPicker = remember { com.zann.music.ui.components.PlaylistPickerState() }
    val appActions = remember(navController, playlistPicker) {
        com.zann.music.ui.components.AppActions(
            openArtist = { name, art, id -> openArtistPage(name, art, id) },
            addToPlaylist = { item -> playlistPicker.open(item) },
        )
    }

    CompositionLocalProvider(
        LocalGlassEffectConfig provides glassConfig,
        com.zann.music.ui.components.LocalAppActions provides appActions,
        LocalAppBackdrop provides appBackdrop,
        LocalMenuBackdrop provides appBackdrop,
        LocalGlassMenu provides glassMenu,
        com.zann.music.ui.player.LocalArtworkFlight provides artworkFlight,
        com.zann.music.ui.player.LocalPlayerSheet provides playerSheet,
        com.zann.music.ui.design.LocalTabReselect provides tabReselect,
        LocalHapticFeedback provides if (settings.haptics) LocalHapticFeedback.current else NoHaptics,
    ) {
    Box(modifier = Modifier.fillMaxSize().background(VyoraBackground)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = playerSheet.progress.value.coerceIn(0f, 1f)
                    if (p > 0f) {
                        val scale = 1f - 0.06f * p
                        scaleX = scale
                        scaleY = scale
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(recedeCornerPx * p)
                        clip = true
                    }
                }
                .then(
                    if (glassActive) {
                        Modifier
                            .graphicsLayer()
                            .layerBackdrop(appBackdrop, frozen = backdropFrozen)
                            .graphicsLayer()
                    } else {
                        Modifier
                    }
                )
                .nestedScroll(backdropFreeze.connection)
                .then(if (settings.collapseNavOnScroll) Modifier.nestedScroll(navScrollConnection) else Modifier)
        ) {
        val wallpaper = remember(settings.customBackground, settings.customBackgroundDim) {
            if (settings.customBackground) com.zann.music.ui.design.HomeWallpaper.image(context) else null
        }
        val wallpaperVideo = remember(settings.customBackground, settings.customBackgroundDim) {
            if (settings.customBackground) com.zann.music.ui.design.HomeWallpaper.video(context) else null
        }
        AmbientBackground(
            artworkTint = if (hasSong && settings.ambientBackground) artworkTint else null,
            modifier = Modifier.layerBackdrop(contentBackdrop),
            wallpaper = wallpaper,
            wallpaperVideo = wallpaperVideo,
            wallpaperDim = settings.customBackgroundDim,
        )
        CompositionLocalProvider(LocalBottomBarInset provides bottomInset, LocalAppBackdrop provides contentBackdrop) {
        SharedTransitionLayout(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
        NavHost(
            navController = navController,
            startDestination = settings.startTab.takeIf { it in setOf("home", "search", "library") } ?: "home",
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                if (!settings.iosAnimations) fadeIn(tween(220)) else
                when (navKind(targetState.destination.route)) {
                    NavKind.PUSH -> slideInHorizontally(PushSpec) { it } + fadeIn(tween(160))
                    NavKind.ALBUM -> fadeIn(tween(240, delayMillis = 40))
                    NavKind.TAB -> TabEnter
                }
            },
            exitTransition = {
                if (!settings.iosAnimations) fadeOut(tween(160)) else
                when (navKind(targetState.destination.route)) {
                    NavKind.PUSH -> slideOutHorizontally(PushSpec) { -it / 4 } + fadeOut(tween(300), targetAlpha = 0.6f)
                    NavKind.ALBUM -> fadeOut(tween(200))
                    NavKind.TAB -> TabExit
                }
            },
            popEnterTransition = {
                if (!settings.iosAnimations) fadeIn(tween(220)) else
                when (navKind(initialState.destination.route)) {
                    NavKind.PUSH -> slideInHorizontally(PushSpec) { -it / 4 } + fadeIn(tween(300), initialAlpha = 0.6f)
                    NavKind.ALBUM -> fadeIn(tween(240, delayMillis = 40))
                    NavKind.TAB -> TabEnter
                }
            },
            popExitTransition = {
                if (!settings.iosAnimations) fadeOut(tween(160)) else
                when (navKind(initialState.destination.route)) {
                    NavKind.PUSH -> slideOutHorizontally(PushSpec) { it } + fadeOut(tween(200, delayMillis = 140))
                    NavKind.ALBUM -> fadeOut(tween(200))
                    NavKind.TAB -> TabExit
                }
            },
        ) {
            screen("home") {
                HomeScreen(
                    onPlayList = { list, index ->
                        PlayerManager.setQueue(list, index)
                    },
                    onPlaySong = { song -> PlayerManager.playWithRecommendations(song) },
                    onOpenSearch = { navigateToTab(searchTab) },
                    onOpenCollection = { kind -> navController.navigate("collection/$kind") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenArtist = { name -> openArtistPage(name, null, null) },
                    onOpenAlbum = openCollectionPage,
                    onStartRadio = { seed -> PlayerManager.startRadio(seed) },
                    onOpenRecap = { navController.navigate(LibraryPages.RECAP) },
                    onOpenSpotify = { uri -> navController.navigate("spotify/list/" + android.net.Uri.encode(uri)) },
                    onOpenStreak = { navController.navigate("settings/streak") },
                )
            }
            screen("search") {
                SearchScreen(
                    onPlay = { songs, index ->
                        // Tapped hit plays alone; what follows is recommended, not the rest of the search list.
                        val picked = songs.getOrNull(index)
                        if (picked != null) PlayerManager.playWithRecommendations(picked)
                        else PlayerManager.setQueue(songs, index)
                    },
                    onOpenPlaylist = openCollectionPage,
                    onOpenArtist = { item -> openArtistPage(item.title, item.thumbnail, item.id.takeIf { it.startsWith("UC") }) },
                )
            }
            screen(
                route = "playlist/{id}?art={art}&title={title}&owner={owner}",
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                    navArgument("art") { type = NavType.StringType; defaultValue = "" },
                    navArgument("title") { type = NavType.StringType; defaultValue = "" },
                    navArgument("owner") { type = NavType.StringType; defaultValue = "" },
                )
            ) { entry ->
                val args = entry.arguments
                PlaylistScreen(
                    playlistId = args?.getString("id").orEmpty(),
                    seedArt = args?.getString("art")?.takeIf { it.isNotBlank() },
                    seedTitle = args?.getString("title")?.takeIf { it.isNotBlank() },
                    seedOwner = args?.getString("owner")?.takeIf { it.isNotBlank() },
                    onBack = { navController.popBackStack() },
                    onPlay = { songs, index, shuffle ->
                        PlayerManager.setQueue(songs, index, shuffle)
                    }
                )
            }
            screen("library") {
                LibraryScreen(
                    onPlay = { list, index ->
                        PlayerManager.setQueue(list, index)
                    },
                    onPlayShuffled = { list ->
                        if (list.isNotEmpty()) PlayerManager.setQueue(list, list.indices.random(), true)
                    },
                    onOpenCollection = { kind -> navController.navigate("collection/$kind") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenPage = { route -> navController.navigate(route) },
                    onOpenSaved = openCollectionPage,
                )
            }
            screen(
                route = "artist/{name}?art={art}&id={id}",
                arguments = listOf(
                    navArgument("name") { type = NavType.StringType },
                    navArgument("art") { type = NavType.StringType; defaultValue = "" },
                    navArgument("id") { type = NavType.StringType; defaultValue = "" },
                )
            ) { entry ->
                ArtistScreen(
                    name = entry.arguments?.getString("name").orEmpty(),
                    seedArt = entry.arguments?.getString("art")?.takeIf { it.isNotBlank() },
                    artistId = entry.arguments?.getString("id")?.takeIf { it.isNotBlank() },
                    onBack = { navController.popBackStack() },
                    onPlay = { songs, index, shuffle -> PlayerManager.setQueue(songs, index, shuffle) },
                    onOpenCollection = openCollectionPage,
                )
            }
            screen(LibraryPages.PLAYLISTS) {
                PlaylistsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPlaylist = { id -> navController.navigate(LibraryPages.playlist(id)) },
                )
            }
            screen(LibraryPages.ALBUMS) {
                AlbumsScreen(onBack = { navController.popBackStack() }, onOpen = openCollectionPage)
            }
            screen(LibraryPages.ARTISTS) {
                ArtistsScreen(onBack = { navController.popBackStack() }, onOpenArtist = openArtistPage)
            }
            screen(LibraryPages.LOCAL) {
                LocalMusicScreen(
                    onBack = { navController.popBackStack() },
                    onPlay = { songs, index, shuffle -> PlayerManager.setQueue(songs, index, shuffle) },
                )
            }
            screen(LibraryPages.SERVER) {
                com.zann.music.ui.screens.sources.ServerScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAlbum = { album -> navController.navigate(LibraryPages.serverAlbum(album)) },
                    onPlay = { songs, index, shuffle -> PlayerManager.setQueue(songs, index, shuffle) },
                )
            }
            screen(
                route = "server/album/{id}?title={title}&artist={artist}&art={art}",
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                    navArgument("title") { type = NavType.StringType; defaultValue = "" },
                    navArgument("artist") { type = NavType.StringType; defaultValue = "" },
                    navArgument("art") { type = NavType.StringType; defaultValue = "" },
                )
            ) { entry ->
                val args = entry.arguments
                val album = remember(args) {
                    com.zann.music.data.youtube.SimpleItem(
                        id = args?.getString("id").orEmpty(),
                        title = args?.getString("title").orEmpty(),
                        artist = args?.getString("artist").orEmpty(),
                        thumbnail = args?.getString("art")?.takeIf { it.isNotBlank() },
                        url = "",
                        type = com.zann.music.data.youtube.ItemType.ALBUM,
                    )
                }
                com.zann.music.ui.screens.sources.ServerAlbumScreen(
                    album = album,
                    onBack = { navController.popBackStack() },
                    onPlay = { songs, index, shuffle -> PlayerManager.setQueue(songs, index, shuffle) },
                )
            }
            screen(LibraryPages.IMPORT) {
                com.zann.music.ui.screens.settings.SpotifyImportScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPlaylist = { id ->
                        navController.popBackStack()
                        navController.navigate(LibraryPages.playlist(id))
                    },
                )
            }
            screen(LibraryPages.IMPORT_SC) {
                com.zann.music.ui.screens.settings.SoundCloudImportScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPlaylist = { id ->
                        navController.popBackStack()
                        navController.navigate(LibraryPages.playlist(id))
                    },
                )
            }
            screen(LibraryPages.RECAP) {
                RecapScreen(
                    onBack = { navController.popBackStack() },
                    onPlay = { songs, index -> PlayerManager.setQueue(songs, index) },
                    onOpenArtist = { name, art -> openArtistPage(name, art, null) },
                )
            }
            screen(
                route = "userplaylist/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { entry ->
                UserPlaylistScreen(
                    id = entry.arguments?.getString("id").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onPlay = { songs, index, shuffle -> PlayerManager.setQueue(songs, index, shuffle) },
                    onOpenSearch = { navigateToTab(searchTab) },
                )
            }
            // "Kamu": halaman akun dengan urutan menu tetap. Semua menu lain ada di Pengaturan ("settings/main").
            screen("settings") {
                com.zann.music.ui.screens.settings.YouScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { page -> navController.navigate("settings/$page") },
                    onOpenProfile = { navController.navigate("profile") },
                )
            }
            screen("settings/main") {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { page -> navController.navigate("settings/$page") },
                    onOpenProfile = { navController.navigate("profile") },
                )
            }
            screen(
                route = "settings/section/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { page -> navController.navigate("settings/$page") },
                    onOpenProfile = { navController.navigate("profile") },
                    section = entry.arguments?.getString("id"),
                )
            }
            screen("settings/listen_together") {
                com.zann.music.ui.screens.settings.ListenTogetherScreen(onBack = { navController.popBackStack() })
            }
            screen("settings/voice_search") {
                com.zann.music.ui.screens.settings.VoiceSearchScreen(onBack = { navController.popBackStack() })
            }
            screen("settings/riwayat") {
                com.zann.music.ui.screens.settings.RiwayatScreen(onBack = { navController.popBackStack() })
            }
            screen("settings/profiles") {
                com.zann.music.ui.screens.settings.ProfilesScreen(
                    onBack = { navController.popBackStack() },
                    onOpenProfile = { navController.navigate("profile") },
                )
            }
            screen("profile") {
                com.zann.music.ui.screens.profile.ProfileScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate("profile/edit") },
                    onOpenStreak = { navController.navigate("settings/streak") },
                    onOpenFriends = { navController.navigate("settings/friends") },
                    onOpenRecap = { navController.navigate(LibraryPages.RECAP) },
                )
            }
            screen("profile/edit") {
                com.zann.music.ui.screens.profile.EditProfileScreen(onBack = { navController.popBackStack() })
            }
            screen("settings/account") {
                AccountScreen(
                    onBack = { navController.popBackStack() },
                    onSignIn = { navController.navigate("settings/account/login") },
                )
            }
            screen("settings/account/login") {
                YouTubeSignInScreen(
                    onBack = { navController.popBackStack() },
                    onDone = { navController.popBackStack() },
                )
            }
            screen("settings/streak") { StreakScreen(onBack = { navController.popBackStack() }) }
            screen("settings/island") { com.zann.music.ui.screens.settings.IslandSettingsScreen(onBack = { navController.popBackStack() }) }
            // Statistik + Recap + Top Listener digabung jadi satu hub bertab.
            screen("settings/stats") {
                com.zann.music.ui.screens.stats.StatsHubScreen(
                    onBack = { navController.popBackStack() },
                    onPlayRecap = { songs -> PlayerManager.setQueue(songs.map { it.toSimpleItem() }, 0) },
                )
            }
            screen("settings/top_listener") {
                com.zann.music.ui.screens.stats.StatsHubScreen(
                    onBack = { navController.popBackStack() },
                    onPlayRecap = { songs -> PlayerManager.setQueue(songs.map { it.toSimpleItem() }, 0) },
                    initialTab = com.zann.music.ui.screens.stats.StatsTab.TOP,
                )
            }
            screen("settings/recap") {
                com.zann.music.ui.screens.stats.StatsHubScreen(
                    onBack = { navController.popBackStack() },
                    onPlayRecap = { songs -> PlayerManager.setQueue(songs.map { it.toSimpleItem() }, 0) },
                    initialTab = com.zann.music.ui.screens.stats.StatsTab.RECAP,
                )
            }
            screen("settings/friends") { com.zann.music.ui.screens.friends.FriendsScreen(onBack = { navController.popBackStack() }) }
            screen("settings/customise") { com.zann.music.ui.screens.settings.StyleCustomizeScreen(onBack = { navController.popBackStack() }) }
            screen("settings/appearance") { com.zann.music.ui.screens.settings.AppearanceSettingsScreen(onBack = { navController.popBackStack() }, onOpenCustomise = { navController.navigate("settings/customise") }) }
            screen("settings/lyrics") { com.zann.music.ui.screens.settings.LyricsSettingsScreen(onBack = { navController.popBackStack() }) }
            screen("settings/audio_quality") {
                com.zann.music.ui.screens.settings.AudioQualityScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { page -> navController.navigate("settings/$page") },
                )
            }
            screen("settings/quality/wifi") { com.zann.music.ui.screens.settings.QualityPickerScreen("wifi", onBack = { navController.popBackStack() }) }
            screen("settings/quality/mobile") { com.zann.music.ui.screens.settings.QualityPickerScreen("mobile", onBack = { navController.popBackStack() }) }
            screen("settings/quality/download") { com.zann.music.ui.screens.settings.QualityPickerScreen("download", onBack = { navController.popBackStack() }) }
            screen("settings/output") { com.zann.music.ui.screens.settings.AudioOutputScreen(onBack = { navController.popBackStack() }) }
            screen("settings/transitions") { com.zann.music.ui.screens.settings.TransitionsScreen(onBack = { navController.popBackStack() }) }
            screen("settings/downloads") {
                com.zann.music.ui.screens.settings.DownloadsSettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { page -> navController.navigate("settings/$page") },
                )
            }
            screen("settings/storage") { com.zann.music.ui.screens.settings.StorageSettingsScreen(onBack = { navController.popBackStack() }) }
            screen("settings/backup") { com.zann.music.ui.screens.settings.BackupSettingsScreen(onBack = { navController.popBackStack() }) }
            screen("settings/glass") { GlassSettingsScreen(onBack = { navController.popBackStack() }) }
            // Audio Lab (dari src-final). Menu "Equalizer" lama sekarang membuka halaman ini.
            audioLabScreen("settings/equalizer") { com.zann.zlys.ui.screens.audiolab.AudioLabScreen(navController) }
            audioLabScreen("equalizer") { com.zann.zlys.ui.screens.equalizer.EqualizerScreen(navController = navController) }
            audioLabScreen("audio_quality") { com.zann.zlys.ui.screens.audiolab.AudioQualityPage(navController) }
            audioLabScreen("audio_transition") { com.zann.zlys.ui.screens.audiolab.AudioTransitionPage(navController) }
            audioLabScreen("audio_pass") { com.zann.zlys.ui.screens.audiolab.AudioPassPage(navController) }
            audioLabScreen("audio_fx") { com.zann.zlys.ui.screens.audiolab.AudioFxScreen(navController = navController) }
            audioLabScreen("audio_stage") { com.zann.zlys.ui.screens.audiolab.stage.StageScreen(navController = navController) }
            audioLabScreen("audio_mixer") { com.zann.zlys.ui.screens.audiolab.mixer.MixerScreen(navController = navController) }
            audioLabScreen(
                "audio_mixer_bus/{id}",
                arguments = listOf(navArgument("id") { type = NavType.IntType }),
            ) { entry ->
                com.zann.zlys.ui.screens.audiolab.mixer.BusScreen(navController = navController, busId = entry.arguments?.getInt("id") ?: 0)
            }
            audioLabScreen(
                "audio_liveprog/{uid}",
                arguments = listOf(navArgument("uid") { type = NavType.LongType }),
            ) { entry ->
                com.zann.zlys.ui.screens.audiolab.mixer.LiveprogEditorScreen(navController = navController, uid = entry.arguments?.getLong("uid") ?: 0L)
            }
            screen("settings/language") { LanguageScreen(onBack = { navController.popBackStack() }) }
            screen("settings/about") {
                AboutScreen(
                    onBack = { navController.popBackStack() },
                    onOpenLicenses = { navController.navigate("settings/licenses") },
                )
            }
            screen("settings/licenses") {
                com.zann.music.ui.screens.settings.LicensesScreen(
                    onBack = { navController.popBackStack() },
                    onOpenText = { name -> navController.navigate("settings/license/$name") },
                )
            }
            screen(
                route = "settings/license/{name}",
                arguments = listOf(navArgument("name") { type = NavType.StringType }),
            ) { entry ->
                com.zann.music.ui.screens.settings.LicenseTextScreen(
                    name = entry.arguments?.getString("name").orEmpty(),
                    onBack = { navController.popBackStack() },
                )
            }
            screen("settings/scrobble") {
                com.zann.music.ui.screens.settings.ScrobbleScreen(onBack = { navController.popBackStack() })
            }
            screen("settings/server") {
                com.zann.music.ui.screens.sources.ServerScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAlbum = { album -> navController.navigate(LibraryPages.serverAlbum(album)) },
                    onPlay = { songs, index, shuffle -> PlayerManager.setQueue(songs, index, shuffle) },
                )
            }
            screen("settings/import") {
                com.zann.music.ui.screens.settings.SpotifyImportScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPlaylist = { id -> navController.navigate(LibraryPages.playlist(id)) },
                )
            }
            screen("settings/zanntube") {
                com.zann.music.ui.screens.zanntube.ZannTubeScreen(onBack = { navController.popBackStack() })
            }
            screen("settings/discord") {
                com.zann.music.ui.screens.settings.DiscordScreen(onBack = { navController.popBackStack() })
            }
            screen("settings/spotify") {
                com.zann.music.ui.screens.settings.SpotifyAccountScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPlaylist = { uri -> navController.navigate("spotify/list/" + android.net.Uri.encode(uri)) },
                )
            }
            screen(
                route = "spotify/list/{uri}",
                arguments = listOf(navArgument("uri") { type = NavType.StringType })
            ) { entry ->
                com.zann.music.ui.screens.settings.SpotifyListScreen(
                    uri = entry.arguments?.getString("uri").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onOpenPlaylist = { id -> navController.navigate(LibraryPages.playlist(id)) },
                )
            }
            screen(
                route = "collection/{kind}",
                arguments = listOf(navArgument("kind") { type = NavType.StringType })
            ) { entry ->
                CollectionScreen(
                    kind = entry.arguments?.getString("kind").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onPlay = { songs, index, shuffle -> PlayerManager.setQueue(songs, index, shuffle) }
                )
            }
        }
        }
        }
        }
        }

            // Animasi profil tembus ke semua halaman (Beranda dan Profil memakai lapisannya sendiri).
            if (currentRoute != "home" && currentRoute?.contains("profile", ignoreCase = true) != true) {
                com.zann.music.ui.components.GlobalAnimationAura()
            }

            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to VyoraBackground.copy(alpha = 0.85f),
                            0.55f to VyoraBackground.copy(alpha = 0.45f),
                            1f to Color.Transparent,
                        )
                    )
                    .statusBarsPadding()
                    .height(30.dp)
            )

            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val p = playerSheet.progress.value.coerceIn(0f, 1f)
                        if (p > 0f) drawRect(Color.Black.copy(alpha = 0.42f * p))
                    }
            )

            AnimatedVisibility(
                visible = showChrome,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(160)),
            ) {
                val chromeLayer = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { bottomBarHeightPx = maxOf(bottomBarHeightPx, it.height) }
                    .graphicsLayer {
                        val p = playerSheet.progress.value.coerceIn(0f, 1f)
                        alpha = (1f - p * 1.6f).coerceIn(0f, 1f)
                        translationY = chromeDropPx * p
                    }
                if (!glassNavBar) {
                    VyoraDockedNavBar(
                        tabs = navTabs + searchTab,
                        currentRoute = currentRoute,
                        onNavigate = navigateToTab,
                        modifier = chromeLayer,
                        miniPlayer = if (hasSong) {
                            { contentColor, miniModifier ->
                                VyoraMiniAccessory(
                                    isInline = false,
                                    contentColor = contentColor,
                                    onClick = { playerSheet.expand() },
                                    onOpenDrag = { dy -> playerSheet.dragBy(-dy / screenHeightPx) },
                                    onOpenRelease = { vy ->
                                        playerSheet.settle(vy, screenHeightPx, sheetFlingPx, fromCollapsed = true)
                                    },
                                    docked = true,
                                    modifier = miniModifier,
                                )
                            }
                        } else null,
                    )
                } else Column(
                    modifier = chromeLayer
                        .navigationBarsPadding()
                        .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 10.dp)
                ) {
                    VyoraFloatingNavBar(
                        tabs = navTabs,
                        standalone = searchTab,
                        currentRoute = currentRoute,
                        onNavigate = navigateToTab,
                        scrollConnection = navScrollConnection,
                        modifier = Modifier.fillMaxWidth(),
                        accessory = if (hasSong) {
                            { isInline, contentColor, accessoryModifier ->
                                VyoraMiniAccessory(
                                    isInline = isInline,
                                    contentColor = contentColor,
                                    onClick = { playerSheet.expand() },
                                    onOpenDrag = { dy -> playerSheet.dragBy(-dy / screenHeightPx) },
                                    onOpenRelease = { vy ->
                                        playerSheet.settle(vy, screenHeightPx, sheetFlingPx, fromCollapsed = true)
                                    },
                                    modifier = accessoryModifier
                                )
                            }
                        } else null
                    )
                }
            }

        VyoraDarkScope { VyoraPlayerSheet(sheet = playerSheet) }

        com.zann.music.ui.player.ArtworkFlightOverlay(playerSheet, artworkFlight)

        GlassMenuHost(glassMenu)
        com.zann.music.ui.components.PlaylistPickerHost(playlistPicker)

        UpdateDialogHost()

        // Live Room: sesi (suara + polling) hidup di RoomSession, jadi tetap tersambung saat pindah menu.
        // Layar penuh menutupi semuanya; saat diperkecil tinggal mini-bar di atas bottom navigation.
        val roomVm by com.zann.music.ui.screens.room.RoomSession.active.collectAsState()
        val roomExpanded by com.zann.music.ui.screens.room.RoomSession.expanded.collectAsState()
        roomVm?.let { vm ->
            if (roomExpanded) {
                // Penyerap sentuhan: layar penuh ini menutupi navigasi di bawahnya, tap di area kosong tidak boleh tembus.
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                    com.zann.music.ui.screens.room.LiveRoomScreen(vm = vm, onCollapse = com.zann.music.ui.screens.room.RoomSession::collapse)
                }
            } else {
                com.zann.music.ui.screens.room.RoomMiniBar(
                    vm = vm,
                    onOpen = com.zann.music.ui.screens.room.RoomSession::expand,
                    onLeave = com.zann.music.ui.screens.room.RoomSession::leave,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (showChrome) bottomInset else systemNavInset),
                )
            }
        }

        // Banner notifikasi di dalam aplikasi (pesan baru / permintaan teman / pertemanan diterima).
        com.zann.music.ui.components.InAppAlertHost(Modifier.align(Alignment.TopCenter))

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (showChrome) bottomInset else systemNavInset)
        ) { data ->
            Text(
                data.visuals.message,
                color = VyoraText,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .liquidFill(shape = GlassShapes.Large, fill = VyoraSurfaceElevated.copy(alpha = 0.6f), overlay = true)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            )
        }

    }
    }
}

private val TabRoots = setOf("home", "search", "library")

/** The tab root nearest the top of the back stack: the tab the page on screen belongs to. */
// Home always sits at the bottom of the stack and at most one other tab is stacked on top of it,
// so the first non-home tab still on the stack is the one that owns the page on screen.
private fun owningTab(nav: androidx.navigation.NavController): String? {
    nav.currentDestination?.route?.takeIf { it in TabRoots }?.let { return it }
    return listOf("search", "library", "home").firstOrNull { route ->
        runCatching { nav.getBackStackEntry(route) }.isSuccess
    }
}

private enum class NavKind { TAB, ALBUM, PUSH }

// Tab switches: the outgoing tab gets out of the way quickly and the new one settles in from a hair
// smaller, so the two never sit on top of each other as a muddy double exposure.
private val TabEnter = fadeIn(tween(240, delayMillis = 60, easing = LinearOutSlowInEasing)) +
    scaleIn(tween(300, delayMillis = 60, easing = LinearOutSlowInEasing), initialScale = 0.985f)
private val TabExit = fadeOut(tween(110, easing = FastOutLinearInEasing))

private fun navKind(route: String?): NavKind = when {
    route == null -> NavKind.TAB
    route.startsWith("playlist/") -> NavKind.ALBUM
    route.startsWith("collection/") || route.startsWith("settings") || route.startsWith("library/") ||
        route.startsWith("userplaylist/") || route.startsWith("artist/") -> NavKind.PUSH
    else -> NavKind.TAB
}

private val PushSpec = tween<androidx.compose.ui.unit.IntOffset>(380, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.9f, 0.1f, 1f))

private fun androidx.navigation.NavGraphBuilder.audioLabScreen(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    content: @Composable (androidx.navigation.NavBackStackEntry) -> Unit,
) {
    screen(route, arguments) { entry ->
        val animatedScope = this
        com.zann.zlys.AudioLabHost(animatedScope, LocalBottomBarInset.current) { content(entry) }
    }
}

private fun androidx.navigation.NavGraphBuilder.screen(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    content: @Composable androidx.compose.animation.AnimatedContentScope.(androidx.navigation.NavBackStackEntry) -> Unit,
) {
    composable(route = route, arguments = arguments) { entry ->
        CompositionLocalProvider(LocalNavAnimatedScope provides this) { content(entry) }
    }
}
