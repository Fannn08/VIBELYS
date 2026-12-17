/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.coroutineScope
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.nanzbeatles.innertube.YouTube
import com.nanzbeatles.innertube.models.SongItem
import com.nanzbeatles.innertube.models.WatchEndpoint
import com.nanzbeatles.nanas.constants.AppBarHeight
import com.nanzbeatles.nanas.constants.AppExperienceModeKey
import com.nanzbeatles.nanas.constants.AppLanguageKey
import com.nanzbeatles.nanas.constants.CheckForUpdatesKey
import com.nanzbeatles.nanas.constants.DarkModeKey
import com.nanzbeatles.nanas.constants.DefaultOpenTabKey
import com.nanzbeatles.nanas.constants.DisableScreenshotKey
import com.nanzbeatles.nanas.constants.DynamicThemeKey
import com.nanzbeatles.nanas.constants.EnableHighRefreshRateKey
import com.nanzbeatles.nanas.constants.ListenTogetherUsernameKey
import com.nanzbeatles.nanas.constants.MiniPlayerBottomSpacing
import com.nanzbeatles.nanas.constants.MiniPlayerHeight
import com.nanzbeatles.nanas.constants.NavigationBarAnimationSpec
import com.nanzbeatles.nanas.constants.NavigationBarHeight
import com.nanzbeatles.nanas.constants.PauseSearchHistoryKey
import com.nanzbeatles.nanas.constants.PureBlackKey
import com.nanzbeatles.nanas.constants.SYSTEM_DEFAULT
import com.nanzbeatles.nanas.constants.SelectedThemeColorKey
import com.nanzbeatles.nanas.constants.SlimNavBarHeight
import com.nanzbeatles.nanas.constants.SlimNavBarKey
import com.nanzbeatles.nanas.constants.StopMusicOnTaskClearKey
import com.nanzbeatles.nanas.constants.UseNewMiniPlayerDesignKey
import com.nanzbeatles.nanas.constants.SelectedFontKey
import com.nanzbeatles.nanas.constants.FontScaleKey
import com.nanzbeatles.nanas.constants.FontBoldnessKey
import com.nanzbeatles.nanas.db.MusicDatabase
import com.nanzbeatles.nanas.db.entities.SearchHistory
import com.nanzbeatles.nanas.extensions.toEnum
import com.nanzbeatles.nanas.extensions.toMediaItem
import com.nanzbeatles.nanas.models.toMediaMetadata
import com.nanzbeatles.nanas.playback.DownloadUtil
import com.nanzbeatles.nanas.playback.MusicService
import com.nanzbeatles.nanas.playback.MusicService.MusicBinder
import com.nanzbeatles.nanas.playback.PlayerConnection
import com.nanzbeatles.nanas.playback.queues.YouTubeQueue
import com.nanzbeatles.nanas.ui.component.AccountSettingsDialog
import com.nanzbeatles.nanas.ui.component.AppNavigationBar
import com.nanzbeatles.nanas.ui.component.AppNavigationRail
import com.nanzbeatles.nanas.ui.component.BottomSheetMenu
import com.nanzbeatles.nanas.ui.component.BottomSheetPage
import com.nanzbeatles.nanas.ui.component.LocalBottomSheetPageState
import com.nanzbeatles.nanas.ui.component.LocalMenuState
import com.nanzbeatles.nanas.ui.component.UpdateAvailableDialog
import com.nanzbeatles.nanas.ui.component.rememberBottomSheetState
import com.nanzbeatles.nanas.ui.component.shimmer.ShimmerTheme
import com.nanzbeatles.nanas.ui.menu.YouTubeSongMenu
import com.nanzbeatles.nanas.ui.player.BottomSheetPlayer
import com.nanzbeatles.nanas.ui.screens.Screens
import com.nanzbeatles.nanas.ui.screens.navigationBuilder
import com.nanzbeatles.nanas.ui.screens.settings.DarkMode
import com.nanzbeatles.nanas.ui.screens.settings.NavigationTab
import com.nanzbeatles.nanas.ui.theme.ColorSaver
import com.nanzbeatles.nanas.ui.theme.DefaultThemeColor
import com.nanzbeatles.nanas.ui.theme.AuraMusicTheme
import com.nanzbeatles.nanas.ui.theme.extractThemeColor
import com.nanzbeatles.nanas.ui.utils.appBarScrollBehavior
import com.nanzbeatles.nanas.ui.utils.frostedGlassSurface
import com.nanzbeatles.nanas.ui.utils.liquidGlassPill
import com.nanzbeatles.nanas.ui.utils.resetHeightOffset
import com.nanzbeatles.nanas.utils.SyncUtils
import com.nanzbeatles.nanas.utils.UpdateInfo
import com.nanzbeatles.nanas.utils.Updater
import com.nanzbeatles.nanas.utils.dataStore
import com.nanzbeatles.nanas.utils.get
import com.nanzbeatles.nanas.utils.rememberEnumPreference
import com.nanzbeatles.nanas.utils.rememberPreference
import com.nanzbeatles.nanas.utils.reportException
import com.nanzbeatles.nanas.utils.setAppLocale
import com.nanzbeatles.nanas.viewmodels.HomeViewModel
import com.nanzbeatles.nanas.voice.LocalVoiceCommandController
import com.nanzbeatles.nanas.voice.VoiceCommandController
import com.nanzbeatles.nanas.voice.VoiceCommandOverlay
import com.nanzbeatles.nanas.voice.VoiceCommandViewModel
import com.nanzbeatles.nanas.streak.StreakManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import com.valentinilk.shimmer.LocalShimmerTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject

@Suppress("DEPRECATION", "ASSIGNED_BUT_NEVER_ACCESSED_VARIABLE")
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.nanzbeatles.nanas.utils.AppLocaleManager.wrapContext(newBase))
    }

    companion object {
        private const val ACTION_SEARCH = "com.nanzbeatles.nanas.action.SEARCH"
        private const val ACTION_LIBRARY = "com.nanzbeatles.nanas.action.LIBRARY"
    }

    private fun isRunningOnTv(): Boolean {
        val uiModeManager = getSystemService(UI_MODE_SERVICE) as android.app.UiModeManager
        return uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
               packageManager.hasSystemFeature("android.software.leanback")
    }



    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var downloadUtil: DownloadUtil

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var providerRegistry: com.nanzbeatles.nanas.spotify.ProviderRegistry

    @Inject
    lateinit var spotifyAuthManager: com.nanzbeatles.nanas.spotify.SpotifyAuthManager
    
    @Inject
    lateinit var listenTogetherManager: com.nanzbeatles.nanas.listentogether.ListenTogetherManager

    @Inject
    lateinit var hardwareIntegrationManager: com.nanzbeatles.nanas.hardware.HardwareIntegrationManager

    private lateinit var navController: NavHostController
    private var pendingIntent: Intent? = null
    private var latestVersionName by mutableStateOf(BuildConfig.VERSION_NAME)
    private var pendingUpdateInfo by mutableStateOf<UpdateInfo?>(null)
    private var hasCheckedUpdateOnLaunch = false
    private var sharedImportUrl by mutableStateOf<String?>(null)

    private var playerConnection by mutableStateOf<PlayerConnection?>(null)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is MusicBinder) {
                try {
                    playerConnection = PlayerConnection(this@MainActivity, service, database, lifecycleScope)
                    Timber.tag("MainActivity").d("PlayerConnection created successfully")
                    // Connect Listen Together manager to player
                    listenTogetherManager.setPlayerConnection(playerConnection)
                } catch (e: Exception) {
                    Timber.tag("MainActivity").e(e, "Failed to create PlayerConnection")
                    // Retry after a delay of 500ms
                    lifecycleScope.launch {
                        delay(500)
                        try {
                            playerConnection = PlayerConnection(this@MainActivity, service, database, lifecycleScope)
                            listenTogetherManager.setPlayerConnection(playerConnection)
                        } catch (e2: Exception) {
                            Timber.tag("MainActivity").e(e2, "Failed to create PlayerConnection on retry")
                        }
                    }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            // Disconnect Listen Together manager
            listenTogetherManager.setPlayerConnection(null)
            playerConnection?.dispose()
            playerConnection = null
        }
    }

    override fun onStart() {
        super.onStart()
        com.nanzbeatles.nanas.ui.component.DynamicIslandOverlayState.setAppInForeground(true)
        // Request notification permission on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1000)
            }
        }

        // On Android 12+, we can't start foreground services from background
        // Use BIND_AUTO_CREATE which will create the service if needed
        // The service will call startForeground() in onCreate() when bound
        bindService(
            Intent(this, MusicService::class.java),
            serviceConnection,
            BIND_AUTO_CREATE
        )
    }

    override fun onResume() {
        super.onResume()
        com.nanzbeatles.nanas.utils.IconUtils.suppressNextBackgroundFlush = false
        // Automatically pull playlist/favorite changes made on YouTube Music or Spotify web
        syncUtils.tryRealtimeSync(minIntervalMs = 25_000L)
    }

    override fun onStop() {
        com.nanzbeatles.nanas.ui.component.DynamicIslandOverlayState.setAppInForeground(false)
        val isCurrentlyPlaying = playerConnection?.isPlaying?.value == true
        if (isFinishing || !isCurrentlyPlaying) {
            com.nanzbeatles.nanas.ui.component.DynamicIslandOverlayState.resetOnAppExit(this)
        }
        unbindService(serviceConnection)
        if (!isChangingConfigurations && (isFinishing || !isCurrentlyPlaying)) {
            com.nanzbeatles.nanas.utils.IconUtils.flushPendingLauncherIcon(applicationContext)
        }
        super.onStop()
    }

    override fun onDestroy() {
        com.nanzbeatles.nanas.ui.component.DynamicIslandOverlayState.resetOnAppExit(this)
        super.onDestroy()
        if (dataStore.get(StopMusicOnTaskClearKey, false) && 
            playerConnection?.isPlaying?.value == true && 
            isFinishing
        ) {
            stopService(Intent(this, MusicService::class.java))
            unbindService(serviceConnection)
            playerConnection = null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (::navController.isInitialized) {
            handleDeepLinkIntent(intent, navController)
        } else {
            pendingIntent = intent
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.nanzbeatles.nanas.utils.SecurityGuard.verifyRuntimeIntegrity(this)

        // For TV builds, use TV activity directly
        if (BuildConfig.FLAVOR.contains("tv")) {
            try {
                val tvActivityClass = Class.forName("com.nanzbeatles.nanas.TvMainActivity")
                val intent = Intent(this, tvActivityClass.asSubclass(Activity::class.java))
                startActivity(intent)
                finish()
                return
            } catch (e: ClassNotFoundException) {
                // TV activity not found, continue with normal UI
            }
        }

        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        WindowCompat.setDecorFitsSystemWindows(window, false)
        
        // Initialize Listen Together manager
        listenTogetherManager.initialize()

        // Start hardware integration discovery
        hardwareIntegrationManager.start()

        com.nanzbeatles.nanas.utils.AppLocaleManager.applySavedLocale(this)

        lifecycleScope.launch {
            com.nanzbeatles.nanas.ui.component.DynamicIslandOverlayState.initializeOnAppProcessStart(this@MainActivity)
        }

        lifecycleScope.launch {
            dataStore.data
                .map { it[DisableScreenshotKey] ?: false }
                .distinctUntilChanged()
                .collectLatest {
                    if (it) {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE,
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
        }

        setContent {
            AuraMusicApp(
                latestVersionName = latestVersionName,
                onLatestVersionNameChange = { latestVersionName = it },
                playerConnection = playerConnection,
                database = database,
                downloadUtil = downloadUtil,
                syncUtils = syncUtils,
            )
            com.nanzbeatles.nanas.vibelys.VibelysSplash()
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun AuraMusicApp(
        latestVersionName: String,
        onLatestVersionNameChange: (String) -> Unit,
        playerConnection: PlayerConnection?,
        database: MusicDatabase,
        downloadUtil: DownloadUtil,
        syncUtils: SyncUtils,
    ) {
        // Automatic update check deferred off cold-launch critical path so Home renders immediately
        LaunchedEffect(Unit) {
            if (hasCheckedUpdateOnLaunch) return@LaunchedEffect
            hasCheckedUpdateOnLaunch = true
            delay(2_500L)

            val updatesEnabled = withContext(Dispatchers.IO) {
                runCatching { dataStore.get(CheckForUpdatesKey, true) }.getOrDefault(true)
            }
            if (!updatesEnabled) {
                onLatestVersionNameChange(BuildConfig.VERSION_NAME)
                return@LaunchedEffect
            }

            val result = Updater.checkForUpdateOnLaunch(this@MainActivity)
            if (result != null && result.hasUpdate) {
                onLatestVersionNameChange(result.updateInfo.versionName)
                if (result.shouldShowDialog && !isFinishing && !isDestroyed) {
                    pendingUpdateInfo = result.updateInfo
                }
            } else {
                onLatestVersionNameChange(BuildConfig.VERSION_NAME)
            }
        }

        val enableDynamicTheme by rememberPreference(DynamicThemeKey, defaultValue = false)
        val enableHighRefreshRate by rememberPreference(EnableHighRefreshRateKey, defaultValue = true)

        LaunchedEffect(enableHighRefreshRate) {
            val window = this@MainActivity.window
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val layoutParams = window.attributes
                if (enableHighRefreshRate) {
                    layoutParams.preferredDisplayModeId = 0
                } else {
                    val modes = window.windowManager.defaultDisplay.supportedModes
                    val mode60 = modes.firstOrNull { kotlin.math.abs(it.refreshRate - 60f) < 1f }
                        ?: modes.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }

                    if (mode60 != null) {
                        layoutParams.preferredDisplayModeId = mode60.modeId
                    }
                }
                window.attributes = layoutParams
            } else {
                val params = window.attributes
                if (enableHighRefreshRate) {
                    params.preferredRefreshRate = 0f
                } else {
                    params.preferredRefreshRate = 60f
                }
                window.attributes = params
            }
        }

        val (styledThemeId, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.StyledThemeIdKey,
            defaultValue = com.nanzbeatles.nanas.ui.theme.styled.ThemeCatalog.DEFAULT_THEME_ID
        )
        val (styledThemeEffectEnabled, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.StyledThemeEffectEnabledKey,
            defaultValue = false
        )
        val (styledEffectIntensityStr, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.StyledThemeEffectIntensityKey,
            defaultValue = com.nanzbeatles.nanas.ui.theme.styled.EffectIntensity.MEDIUM.name
        )
        val (styledEffectSpeedStr, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.StyledThemeEffectSpeedKey,
            defaultValue = com.nanzbeatles.nanas.ui.theme.styled.EffectSpeed.NORMAL.name
        )
        val (styledEffectMusicOnly, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.StyledThemeEffectMusicOnlyKey,
            defaultValue = false
        )
        val (styledEffectPauseBattery, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.StyledThemeEffectPauseBatteryKey,
            defaultValue = true
        )
        val (styledEffectBeatReact, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.StyledThemeEffectBeatReactKey,
            defaultValue = false
        )
        val (activeLauncherIconPref, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.ActiveLauncherIconAliasKey,
            defaultValue = com.nanzbeatles.nanas.utils.LauncherIconAlias.DEFAULT.name
        )

        val activeStyledTheme = remember(styledThemeId) {
            com.nanzbeatles.nanas.ui.theme.styled.ThemeCatalog.findById(styledThemeId)
        }
        val activeLauncherAlias = remember(activeLauncherIconPref) {
            com.nanzbeatles.nanas.utils.LauncherIconAlias.fromPrefValue(activeLauncherIconPref)
        }

        val (darkTheme, onDarkThemeChange) = rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.ON)
        val isSystemInDarkTheme = isSystemInDarkTheme()
        val userPrefDark = remember(darkTheme, isSystemInDarkTheme) {
            if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
        }
        val useDarkTheme = remember(activeStyledTheme, isSystemInDarkTheme, userPrefDark) {
            activeStyledTheme.resolveUseDark(systemIsDark = isSystemInDarkTheme, userPrefDark = userPrefDark)
        }

        LaunchedEffect(useDarkTheme) {
            setSystemBarAppearance(useDarkTheme)
        }

        val (pureBlackPref, _) = rememberPreference(com.nanzbeatles.nanas.constants.PureBlackKey, defaultValue = true)
        val pureBlack = useDarkTheme && pureBlackPref

        val selectedFont by rememberPreference(SelectedFontKey, defaultValue = "DEFAULT")
        val fontScale by rememberPreference(FontScaleKey, defaultValue = 1f)
        val fontBoldness by rememberPreference(FontBoldnessKey, defaultValue = 0f)

        val (selectedThemeColorInt, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.SelectedThemeColorKey,
            defaultValue = DefaultThemeColor.toArgb()
        )
        val (useMaterialYou, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.UseMaterialYouKey,
            defaultValue = false
        )
        val (paletteStyle, _) = rememberEnumPreference(
            com.nanzbeatles.nanas.constants.ThemePaletteStyleKey,
            defaultValue = com.nanzbeatles.nanas.constants.ThemePaletteStyle.VIBRANT
        )
        val (logoColorMode, _) = rememberEnumPreference(
            com.nanzbeatles.nanas.constants.LogoColorModeKey,
            defaultValue = com.nanzbeatles.nanas.constants.LogoColorMode.FOLLOW_THEME
        )
        val (customLogoColorInt, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.CustomLogoColorKey,
            defaultValue = DefaultThemeColor.toArgb()
        )
        val (customAppIconUri, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.CustomAppIconUriKey,
            defaultValue = ""
        )

        val userSeedColor = remember(selectedThemeColorInt) { Color(selectedThemeColorInt) }
        val customLogoColor = remember(customLogoColorInt) { Color(customLogoColorInt) }

        var extractedCoverColor by rememberSaveable(stateSaver = ColorSaver) {
            mutableStateOf(DefaultThemeColor)
        }
        var hasExtractedCoverColor by rememberSaveable {
            mutableStateOf(false)
        }

        LaunchedEffect(playerConnection, enableDynamicTheme) {
            val currentPlayerConnection = playerConnection
            if (!enableDynamicTheme || currentPlayerConnection == null) {
                hasExtractedCoverColor = false
                return@LaunchedEffect
            }

            currentPlayerConnection.service.currentMediaMetadata.collectLatest { song ->
                if (song?.thumbnailUrl != null) {
                    withContext(Dispatchers.IO) {
                        try {
                            val result = imageLoader.execute(
                                ImageRequest.Builder(this@MainActivity)
                                    .data(song.thumbnailUrl)
                                    .allowHardware(false)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .networkCachePolicy(CachePolicy.ENABLED)
                                    .crossfade(false)
                                    .build()
                            )
                            val extracted = result.image?.toBitmap()?.extractThemeColor()
                            if (extracted != null) {
                                extractedCoverColor = extracted
                                hasExtractedCoverColor = true
                            } else {
                                hasExtractedCoverColor = false
                            }
                        } catch (e: Exception) {
                            hasExtractedCoverColor = false
                        }
                    }
                } else {
                    hasExtractedCoverColor = false
                }
            }
        }

        val effectiveThemeColor = if (enableDynamicTheme && hasExtractedCoverColor) {
            extractedCoverColor
        } else {
            userSeedColor
        }

        val (appVisualStyle, _) = rememberEnumPreference(
            com.nanzbeatles.nanas.constants.AppVisualStyleKey,
            defaultValue = com.nanzbeatles.nanas.constants.AppVisualStyle.LIQUID_GLASS
        )
        val (softLightMode, _) = rememberPreference(
            com.nanzbeatles.nanas.constants.SoftLightModeKey,
            defaultValue = true
        )

        AuraMusicTheme(
            darkTheme = userPrefDark,
            pureBlack = pureBlack,
            softLight = softLightMode,
            themeColor = effectiveThemeColor,
            useDynamicColor = useMaterialYou && !(enableDynamicTheme && hasExtractedCoverColor),
            paletteStyle = paletteStyle,
            logoColorMode = logoColorMode,
            customLogoColor = customLogoColor,
            customIconUri = customAppIconUri,
            iconStyleDrawableRes = activeLauncherAlias.inAppDrawableRes,
            styledThemeId = activeStyledTheme.id,
            styledThemeEffectEnabled = styledThemeEffectEnabled,
            selectedFont = selectedFont,
            fontScale = fontScale,
            fontBoldness = fontBoldness,
            visualStyle = appVisualStyle.name,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                com.nanzbeatles.nanas.ui.utils.GlassmorphicAmbientBackdrop(
                    isDark = useDarkTheme
                )
                val focusManager = LocalFocusManager.current
                val density = LocalDensity.current
                val configuration = LocalWindowInfo.current
                val cutoutInsets = WindowInsets.displayCutout
                val windowsInsets = WindowInsets.systemBars
                val bottomInset = with(density) { windowsInsets.getBottom(density).toDp() }
                val bottomInsetDp = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

                val navController = rememberNavController()
                DisposableEffect(navController) {
                    this@MainActivity.navController = navController
                    com.nanzbeatles.nanas.poster.PosterSession.navigateCallback = {
                        navController.navigate("poster")
                    }
                    onDispose {
                        com.nanzbeatles.nanas.poster.PosterSession.navigateCallback = null
                    }
                }
                val homeViewModel: HomeViewModel = hiltViewModel()
                val accountImageUrl by homeViewModel.accountImageUrl.collectAsState()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val (previousTab, setPreviousTab) = rememberSaveable { mutableStateOf("home") }

                // Voice command system
                val voiceCommandViewModel: VoiceCommandViewModel = hiltViewModel()
                val voiceUiState by voiceCommandViewModel.uiState.collectAsState()

                var hasMicPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    )
                }

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    hasMicPermission = granted
                    voiceCommandViewModel.onMicPermissionChanged(granted)
                    if (granted) {
                        voiceCommandViewModel.startManualSession()
                    }
                }

                LaunchedEffect(Unit) {
                    voiceCommandViewModel.onMicPermissionChanged(hasMicPermission)
                    voiceCommandViewModel.onAppForeground()
                }

                LaunchedEffect(Unit) {
                    com.nanzbeatles.nanas.font.CustomFontManager.warningEventsFlow.collect { warning ->
                        android.widget.Toast.makeText(this@MainActivity, warning, android.widget.Toast.LENGTH_LONG).show()
                    }
                }

                DisposableEffect(Unit) {
                    onDispose {
                        voiceCommandViewModel.onAppBackground()
                    }
                }

                LaunchedEffect(playerConnection) {
                    voiceCommandViewModel.bindHandlers(
                        playerConnectionProvider = { playerConnection },
                        onSearch = { query ->
                            navController.navigate("search/$query")
                        },
                        onNavigate = { route ->
                            navController.navigate(route)
                        }
                    )
                }

                val voiceCommandController = remember(voiceCommandViewModel, hasMicPermission) {
                    object : VoiceCommandController {
                        override fun requestManualActivation() {
                            if (hasMicPermission) {
                                voiceCommandViewModel.startManualSession()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                }

                val (slimNav) = rememberPreference(SlimNavBarKey, defaultValue = false)

                LaunchedEffect(Unit) {
                    StreakManager.ensureInitialized(this@MainActivity)
                    com.nanzbeatles.nanas.streak.MusicJourneyManager.ensureInitialized(this@MainActivity)
                }

                val (appExperienceModePref, onAppExperienceModePrefChange) = rememberPreference(
                    AppExperienceModeKey,
                    defaultValue = com.nanzbeatles.nanas.webtoon.AppExperienceMode.MUSIC.name
                )
                val activeExperienceMode = remember(appExperienceModePref) {
                    com.nanzbeatles.nanas.webtoon.AppExperienceMode.fromPref(appExperienceModePref)
                }
                var showModeSwitcherPopup by rememberSaveable { mutableStateOf(false) }

                // Navigation items switch cleanly between Music tabs and Baca Cerita (Webtoon ID) tabs
                val navigationItems = remember(activeExperienceMode) {
                    if (activeExperienceMode == com.nanzbeatles.nanas.webtoon.AppExperienceMode.STORY) {
                        Screens.StoryScreens
                    } else {
                        Screens.MainScreens
                    }
                }
                
                val (useNewMiniPlayerDesign) = rememberPreference(UseNewMiniPlayerDesignKey, defaultValue = true)
                val defaultOpenTab = remember {
                    dataStore[DefaultOpenTabKey].toEnum(defaultValue = NavigationTab.HOME)
                }
                val tabOpenedFromShortcut = remember {
                    when (intent?.action) {
                        ACTION_SEARCH -> NavigationTab.SEARCH
                        ACTION_LIBRARY -> NavigationTab.LIBRARY
                        else -> null
                    }
                }

                val topLevelScreens = remember {
                    listOf(
                        Screens.Home.route,
                        Screens.Search.route,
                        Screens.Library.route,
                        Screens.Profile.route,
                        "listen_together",
                        "settings",
                    )
                }

                val (query, onQueryChange) = rememberSaveable(stateSaver = TextFieldValue.Saver) {
                    mutableStateOf(TextFieldValue())
                }

                val onSearch: (String) -> Unit = remember {
                    { searchQuery ->
                        if (searchQuery.isNotEmpty()) {
                            navController.navigate("search/${URLEncoder.encode(searchQuery, "UTF-8")}")

                            if (dataStore[PauseSearchHistoryKey] != true) {
                                lifecycleScope.launch(Dispatchers.IO) {
                                    database.query {
                                        insert(SearchHistory(query = searchQuery))
                                    }
                                }
                            }
                        }
                    }
                }

                // Use derivedStateOf to avoid unnecessary recompositions
                val currentRoute by remember {
                    derivedStateOf { navBackStackEntry?.destination?.route }
                }

                val inSearchScreen by remember {
                    derivedStateOf { currentRoute?.startsWith("search/") == true }
                }
                val navigationItemRoutes = remember(navigationItems) {
                    navigationItems.map { it.route }.toSet()
                }

                val shouldShowNavigationBar = remember(currentRoute, navigationItemRoutes) {
                    currentRoute == null ||
                        navigationItemRoutes.contains(currentRoute) ||
                        currentRoute!!.startsWith("search/") ||
                        currentRoute!!.startsWith("story_schedule")
                }
                val isStoryViewerRoute = currentRoute?.startsWith("story_viewer") == true

                val windowSize = configuration.containerDpSize
                val isLandscape = windowSize.width > windowSize.height
                val isTabletWidth = windowSize.width >= 600.dp && windowSize.height >= 480.dp

                val showRail = (isLandscape || isTabletWidth) && !inSearchScreen
                val navDragTransitionState = com.nanzbeatles.nanas.ui.component.rememberNavDragTransitionState()

                val navPadding = if (shouldShowNavigationBar && !showRail) {
                    if (slimNav) SlimNavBarHeight else NavigationBarHeight
                } else {
                    0.dp
                }

                val navigationBarHeight by animateDpAsState(
                    targetValue = if (shouldShowNavigationBar && !showRail) NavigationBarHeight else 0.dp,
                    animationSpec = NavigationBarAnimationSpec,
                    label = "navBarHeight",
                )

                val playerBottomSheetState = rememberBottomSheetState(
                    dismissedBound = 0.dp,
                    collapsedBound = if (isStoryViewerRoute) {
                        0.dp
                    } else {
                        bottomInset +
                            (if (!showRail && shouldShowNavigationBar) navPadding else 0.dp) +
                            (if (useNewMiniPlayerDesign) MiniPlayerBottomSpacing else 0.dp) +
                            MiniPlayerHeight
                    },
                    expandedBound = maxHeight,
                )

                val playerAwareWindowInsets = remember(
                    bottomInset,
                    shouldShowNavigationBar,
                    playerBottomSheetState.isDismissed,
                    showRail,
                    currentRoute,
                    isStoryViewerRoute,
                ) {
                    var bottom = bottomInset
                    if (shouldShowNavigationBar && !showRail) {
                        bottom += NavigationBarHeight
                    }
                    if (!playerBottomSheetState.isDismissed && !isStoryViewerRoute) bottom += MiniPlayerHeight
                    val topOffset = if (
                        currentRoute == Screens.Search.route ||
                        currentRoute == Screens.Profile.route ||
                        currentRoute?.startsWith("story_") == true
                    ) {
                        0.dp
                    } else {
                        AppBarHeight
                    }
                    windowsInsets
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                        .add(WindowInsets(top = topOffset, bottom = bottom))
                }
                val topAppBarScrollBehavior = appBarScrollBehavior(
                    canScroll = {
                        !inSearchScreen &&
                            (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                    },
                )

                // Navigation tracking
                LaunchedEffect(navBackStackEntry) {
                    if (inSearchScreen) {
                        val searchQuery = withContext(Dispatchers.IO) {
                            if (navBackStackEntry?.arguments?.getString("query")!!.contains("%")) {
                                navBackStackEntry?.arguments?.getString("query")!!
                            } else {
                                URLDecoder.decode(
                                    navBackStackEntry?.arguments?.getString("query")!!,
                                    "UTF-8"
                                )
                            }
                        }
                        onQueryChange(
                            TextFieldValue(
                                searchQuery,
                                TextRange(searchQuery.length)
                            )
                        )
                    } else if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                        onQueryChange(TextFieldValue())
                    }

                    // Reset scroll behavior for main navigation items
                    if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                        if (navigationItems.fastAny { it.route == previousTab }) {
                            topAppBarScrollBehavior.state.resetHeightOffset()
                        }
                    }

                    topAppBarScrollBehavior.state.resetHeightOffset()

                    // Track previous tab for animations
                    navController.currentBackStackEntry?.destination?.route?.let {
                        setPreviousTab(it)
                    }
                }

                LaunchedEffect(playerConnection) {
                    val player = playerConnection?.player ?: return@LaunchedEffect
                    if (player.currentMediaItem == null) {
                        if (!playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.dismiss()
                        }
                    } else {
                        if (playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.collapseSoft()
                        }
                    }
                }

                DisposableEffect(playerConnection, playerBottomSheetState) {
                    val player = playerConnection?.player ?: return@DisposableEffect onDispose { }
                    val listener = object : Player.Listener {
                        override fun onMediaItemTransition(
                            mediaItem: MediaItem?,
                            reason: Int,
                        ) {
                            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                                mediaItem != null &&
                                playerBottomSheetState.isDismissed
                            ) {
                                playerBottomSheetState.collapseSoft()
                            }
                        }
                    }
                    player.addListener(listener)
                    onDispose {
                        player.removeListener(listener)
                    }
                }

                var shouldShowTopBar by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(navBackStackEntry) {
                    val route = navBackStackEntry?.destination?.route
                    shouldShowTopBar = route in topLevelScreens &&
                        route != "settings" &&
                        route != Screens.Search.route &&
                        route != Screens.Profile.route
                }

                val coroutineScope = rememberCoroutineScope()
                var sharedSong: SongItem? by remember {
                    mutableStateOf(null)
                }
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    if (pendingIntent != null) {
                        handleDeepLinkIntent(pendingIntent!!, navController)
                        pendingIntent = null
                    } else {
                        handleDeepLinkIntent(intent, navController)
                    }
                }

                DisposableEffect(Unit) {
                    val listener = Consumer<Intent> { intent ->
                        handleDeepLinkIntent(intent, navController)
                    }

                    addOnNewIntentListener(listener)
                    onDispose { removeOnNewIntentListener(listener) }
                }

                val currentTitleRes = remember(navBackStackEntry) {
                    when (navBackStackEntry?.destination?.route) {
                        Screens.Home.route -> R.string.home
                        Screens.Search.route -> R.string.search
                        Screens.Library.route -> R.string.filter_library
                        "listen_together" -> R.string.together
                        else -> null
                    }
                }

                var showAccountDialog by remember { mutableStateOf(false) }
                var showDynamicIslandDialog by rememberSaveable { mutableStateOf(false) }
                val switchExperienceMode: (com.nanzbeatles.nanas.webtoon.AppExperienceMode) -> Unit = { targetMode ->
                    if (targetMode != activeExperienceMode) {
                        onAppExperienceModePrefChange(targetMode.name)
                    }
                    if (playerBottomSheetState.isExpanded) {
                        playerBottomSheetState.collapseSoft()
                    }
                    val destRoute = if (targetMode == com.nanzbeatles.nanas.webtoon.AppExperienceMode.STORY) {
                        Screens.StoryHome.route
                    } else {
                        Screens.Home.route
                    }
                    navController.navigate(destRoute) {
                        popUpTo(navController.graph.startDestinationId) {
                            saveState = false
                        }
                        launchSingleTop = true
                    }
                }
                val (dynamicIslandAutoMode, _) = rememberPreference(
                    com.nanzbeatles.nanas.constants.DynamicIslandAutoEnableOnStartKey,
                    defaultValue = false
                )
                val (dynamicIslandEnabled, _) = rememberPreference(
                    com.nanzbeatles.nanas.constants.DynamicIslandEnabledKey,
                    defaultValue = false
                )
                val (dynamicIslandDismissed, onDynamicIslandDismissedChange) = rememberPreference(
                    com.nanzbeatles.nanas.constants.DynamicIslandDismissedKey,
                    defaultValue = false
                )

                val baseBg = if (activeStyledTheme.id == com.nanzbeatles.nanas.ui.theme.styled.ThemeCatalog.LEGACY_THEME_ID && !styledThemeEffectEnabled) {
                    if (useDarkTheme) Color.Black else Color.White
                } else {
                    Color.Transparent
                }
                val providerVisualState by providerRegistry.visualState.collectAsState()
                val menuState = LocalMenuState.current
                val bottomSheetPageState = LocalBottomSheetPageState.current
                val isPlaybackPlaying by (playerConnection?.isPlaying ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()

                // One-time safe theme migration: new installs start on Star Rail (effect OFF),
                // legacy users retain Klasik + get a single non-intrusive notice.
                LaunchedEffect(Unit) {
                    val shouldAnnounce = com.nanzbeatles.nanas.ui.theme.styled.ThemeStateManager.ensureMigrated(this@MainActivity)
                    if (shouldAnnounce) {
                        snackbarHostState.showSnackbar(
                            com.nanzbeatles.nanas.utils.AppLocaleManager.localized(
                                "New styled themes are available in Appearance!",
                                "Tema baru tersedia di menu Tampilan!"
                            )
                        )
                        com.nanzbeatles.nanas.ui.theme.styled.ThemeStateManager.markAnnouncementShown(this@MainActivity)
                    }
                }

                // Daily Mission rewards snackbar notification
                LaunchedEffect(Unit) {
                    com.nanzbeatles.nanas.streak.DailyMissionManager.missionCompletedEvent.collect { ev ->
                        val prefix = if (ev.isAllClearBonus) "🏆" else "🎯"
                        snackbarHostState.showSnackbar(
                            message = "$prefix ${ev.localizedTitle} (+${ev.xpGained} XP)"
                        )
                    }
                }

                // Track navigation-based Daily Missions (search, playlist visits, artist visits)
                LaunchedEffect(navBackStackEntry?.id) {
                    val route = navBackStackEntry?.destination?.route ?: return@LaunchedEffect
                    val args = navBackStackEntry?.arguments
                    when (route) {
                        "search/{query}" -> {
                            val q = args?.getString("query").orEmpty().ifBlank { navBackStackEntry?.id.orEmpty() }
                            com.nanzbeatles.nanas.streak.DailyMissionManager.onSearchPerformed(this@MainActivity, q)
                        }
                        "online_playlist/{playlistId}",
                        "online_podcast/{playlistId}",
                        "local_playlist/{playlistId}",
                        "auto_playlist/{playlist}",
                        "cache_playlist/{playlist}",
                        "top_playlist/{top}" -> {
                            val pid = args?.getString("playlistId")
                                ?: args?.getString("playlist")
                                ?: args?.getString("top")
                                ?: navBackStackEntry?.id.orEmpty()
                            com.nanzbeatles.nanas.streak.DailyMissionManager.onPlaylistVisited(
                                context = this@MainActivity,
                                playlistKey = "$route:$pid",
                            )
                        }
                        "artist/{artistId}" -> {
                            val aid = args?.getString("artistId").orEmpty().ifBlank { navBackStackEntry?.id.orEmpty() }
                            com.nanzbeatles.nanas.streak.DailyMissionManager.onArtistVisited(this@MainActivity, aid)
                        }
                    }
                }

                // Periodic foreground-only auto-sync (pauses automatically in background to save battery)
                LaunchedEffect(providerVisualState.isYtMusicLoggedIn, providerVisualState.isSpotifyLoggedIn) {
                    if (providerVisualState.isYtMusicLoggedIn || providerVisualState.isSpotifyLoggedIn) {
                        this@MainActivity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                            while (true) {
                                delay(90_000L)
                                syncUtils.tryRealtimeSync(minIntervalMs = 60_000L)
                            }
                        }
                    }
                }

                // Derive boolean expansion state outside root composition so sheet drags don't recompose the whole Scaffold at 120fps
                val isPlayerExpandedForEffects by remember(playerBottomSheetState) {
                    derivedStateOf { playerBottomSheetState.progress > 0.08f || playerBottomSheetState.isExpanded }
                }

                // Centralized Styled Theme Particle Engine behind Scaffold/NavHost (ZERO execution unless enabled + whitelisted!)
                com.nanzbeatles.nanas.ui.theme.styled.ThemeEffectHost(
                    theme = activeStyledTheme,
                    isDark = useDarkTheme,
                    effectEnabled = styledThemeEffectEnabled,
                    intensity = com.nanzbeatles.nanas.ui.theme.styled.EffectIntensity.fromPref(styledEffectIntensityStr),
                    speed = com.nanzbeatles.nanas.ui.theme.styled.EffectSpeed.fromPref(styledEffectSpeedStr),
                    onlyWhenMusicPlaying = styledEffectMusicOnly,
                    beatReactEnabled = styledEffectBeatReact,
                    pauseOnBatterySaver = styledEffectPauseBattery,
                    currentRoute = currentRoute,
                    isPlayerExpanded = isPlayerExpandedForEffects,
                    hasBlockingModal = menuState.isVisible ||
                        bottomSheetPageState.isVisible ||
                        showAccountDialog ||
                        showDynamicIslandDialog ||
                        showModeSwitcherPopup ||
                        sharedSong != null ||
                        sharedImportUrl != null ||
                        pendingUpdateInfo != null,
                    isMusicPlaying = isPlaybackPlaying,
                    beatPulseProvider = {
                        val posMs = playerConnection?.player?.currentPosition ?: 0L
                        val beatFrac = ((posMs % 500L).toFloat() / 500f)
                        (1f - beatFrac).coerceIn(0f, 1f) * 0.45f
                    },
                    modifier = Modifier.fillMaxSize()
                )

                CompositionLocalProvider(
                    LocalDatabase provides database,
                    LocalContentColor provides MaterialTheme.colorScheme.onBackground,
                    LocalPlayerConnection provides playerConnection,
                    LocalPlayerAwareWindowInsets provides playerAwareWindowInsets,
                    LocalDownloadUtil provides downloadUtil,
                    LocalShimmerTheme provides ShimmerTheme,
                    LocalSyncUtils provides syncUtils,
                    com.nanzbeatles.nanas.spotify.LocalProviderVisualState provides providerVisualState,
                    LocalListenTogetherManager provides listenTogetherManager,
                    LocalHardwareIntegrationManager provides hardwareIntegrationManager,
                    LocalVoiceCommandController provides voiceCommandController,
                    com.nanzbeatles.nanas.ui.screens.story.LocalAppExperienceMode provides activeExperienceMode,
                    com.nanzbeatles.nanas.ui.screens.story.LocalOpenModeMenu provides { showModeSwitcherPopup = true },
                    com.nanzbeatles.nanas.ui.screens.story.LocalExpandMusicPlayer provides { playerBottomSheetState.expandSoft() },
                ) {

                    Scaffold(
                        containerColor = Color.Transparent,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            AnimatedVisibility(
                                visible = shouldShowTopBar,
                                enter = fadeIn(animationSpec = tween(durationMillis = 300)),
                                exit = fadeOut(animationSpec = tween(durationMillis = 200))
                            ) {
                                val isEditorialTopBar = com.nanzbeatles.nanas.ui.theme.LocalAppVisualStyle.current == "EDITORIAL"
                                val topBarBrush = if (isEditorialTopBar) {
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                                        )
                                    )
                                } else {
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.82f)
                                        )
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(topBarBrush)
                                        .windowInsetsPadding(
                                            WindowInsets.systemBars.only(WindowInsetsSides.Top)
                                        )
                                        .windowInsetsPadding(
                                            if (showRail) {
                                                WindowInsets(left = NavigationBarHeight)
                                                    .add(cutoutInsets.only(WindowInsetsSides.Start))
                                            } else {
                                                cutoutInsets.only(WindowInsetsSides.Start + WindowInsetsSides.End)
                                            }
                                        )
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            com.nanzbeatles.nanas.ui.screens.story.HamburgerModeButton(
                                                onClick = { showModeSwitcherPopup = true },
                                                sizeDp = 34,
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                            com.nanzbeatles.nanas.ui.component.BeatlesLogoBadge(
                                                size = 32.dp,
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        navController.navigate("settings/appearance/theme") {
                                                            launchSingleTop = true
                                                        }
                                                    }
                                            )
                                            Text(
                                                text = currentTitleRes?.let { stringResource(it) } ?: "",
                                                style = MaterialTheme.typography.headlineSmall.copy(
                                                    fontSize = 22.sp,
                                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            val iconTint = MaterialTheme.colorScheme.onSurface
                                            val activeGlassAccent = com.nanzbeatles.nanas.ui.theme.LocalExtendedThemeColors.current.glassAccent
                                            val isLibraryRoute = currentRoute == Screens.Library.route
                                            val hasUpdateAvailable = latestVersionName != BuildConfig.VERSION_NAME || Updater.hasNewerCachedUpdate(this@MainActivity)
                                            val isIslandActive = (dynamicIslandAutoMode || dynamicIslandEnabled) && !dynamicIslandDismissed
                                            val showIslandPill = isIslandActive || dynamicIslandEnabled || isPlaybackPlaying

                                            if (!isLibraryRoute) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .liquidGlassPill(isSelected = false, shape = CircleShape)
                                                        .clickable { navController.navigate("history") },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.history),
                                                        contentDescription = stringResource(R.string.history),
                                                        tint = iconTint,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .liquidGlassPill(isSelected = false, shape = CircleShape)
                                                        .clickable { navController.navigate("stats") },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.stats),
                                                        contentDescription = stringResource(R.string.stats),
                                                        tint = iconTint,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                            }
                                            // Show Dynamic Island shortcut only when active/enabled/playing ("cukup muncul pas dibutuhin")
                                            if (showIslandPill) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .liquidGlassPill(
                                                            isSelected = isIslandActive,
                                                            shape = CircleShape,
                                                            accentColor = activeGlassAccent
                                                        )
                                                        .clickable {
                                                            if ((dynamicIslandAutoMode || dynamicIslandEnabled) && dynamicIslandDismissed) {
                                                                onDynamicIslandDismissedChange(false)
                                                            } else {
                                                                showDynamicIslandDialog = true
                                                            }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.equalizer),
                                                        contentDescription = "Dynamic Island",
                                                        tint = if (isIslandActive) {
                                                            if (isEditorialTopBar) {
                                                                if (useDarkTheme) Color.Black else Color.White
                                                            } else {
                                                                activeGlassAccent
                                                            }
                                                        } else {
                                                            iconTint
                                                        },
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                            }
                                            // Show Profile shortcut in TopBar only when bottom bar is hidden OR an update badge needs attention
                                            if (!shouldShowNavigationBar || showRail || hasUpdateAvailable) {
                                                val (localProfileAvatarUri, _) = rememberPreference(
                                                    com.nanzbeatles.nanas.constants.ProfileLocalAvatarUriV2Key,
                                                    defaultValue = ""
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .liquidGlassPill(isSelected = false, shape = CircleShape)
                                                        .clickable {
                                                            val startDestId = navController.graph.startDestinationId
                                                            navController.navigate(Screens.Profile.route) {
                                                                popUpTo(startDestId) {
                                                                    saveState = true
                                                                }
                                                                launchSingleTop = true
                                                                restoreState = true
                                                            }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    BadgedBox(badge = {
                                                        if (hasUpdateAvailable) {
                                                            Badge()
                                                        }
                                                    }) {
                                                        val avatarModel = localProfileAvatarUri.ifBlank { accountImageUrl.orEmpty() }
                                                        if (avatarModel.isNotBlank()) {
                                                            AsyncImage(
                                                                model = avatarModel,
                                                                contentDescription = stringResource(R.string.account),
                                                                modifier = Modifier
                                                                    .size(22.dp)
                                                                    .clip(CircleShape)
                                                            )
                                                        } else {
                                                            Icon(
                                                                painter = painterResource(R.drawable.account),
                                                                contentDescription = stringResource(R.string.account),
                                                                tint = iconTint,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        bottomBar = {
                            val onNavItemClick: (Screens, Boolean) -> Unit = remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
                                { screen: Screens, _: Boolean ->
                                    if (playerBottomSheetState.isExpanded) {
                                        playerBottomSheetState.collapseSoft()
                                    }

                                    val actualRoute = navController.currentBackStackEntry?.destination?.route
                                    if (actualRoute == screen.route) {
                                        navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                        coroutineScope.launch {
                                            topAppBarScrollBehavior.state.resetHeightOffset()
                                        }
                                    } else {
                                        val startDestId = navController.graph.startDestinationId
                                        navController.navigate(screen.route) {
                                            popUpTo(startDestId) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            }

                            // Pre-calculate values for graphicsLayer to avoid reading state during composition
                            val navBarTotalHeight = bottomInset + NavigationBarHeight

                            if (!showRail && currentRoute != "wrapped") {
                                Box(modifier = Modifier.graphicsLayer { clip = false }) {
                                    BottomSheetPlayer(
                                        state = playerBottomSheetState,
                                        navController = navController,
                                        pureBlack = pureBlack
                                    )

                                    AppNavigationBar(
                                        navigationItems = navigationItems,
                                        currentRoute = currentRoute,
                                        onItemClick = onNavItemClick,
                                        pureBlack = pureBlack,
                                        slimNav = slimNav,
                                        dragTransitionState = navDragTransitionState,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .height(bottomInset + navPadding)
                                            .graphicsLayer {
                                                clip = false
                                                val navBarHeightPx = navigationBarHeight.toPx()
                                                val totalHeightPx = navBarTotalHeight.toPx()

                                                translationY = if (navBarHeightPx == 0f) {
                                                    totalHeightPx
                                                } else {
                                                    val progress = playerBottomSheetState.progress.coerceIn(0f, 1f)
                                                    val slideOffset = totalHeightPx * progress
                                                    val hideOffset = totalHeightPx * (1 - navBarHeightPx / NavigationBarHeight.toPx())
                                                    slideOffset + hideOffset
                                                }
                                            }
                                    )
                                }
                            } else {
                                if (currentRoute != "wrapped") {
                                    BottomSheetPlayer(
                                        state = playerBottomSheetState,
                                        navController = navController,
                                        pureBlack = pureBlack
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .height(bottomInsetDp)
                                        // Use graphicsLayer for background color changes
                                        .graphicsLayer {
                                            val progress = playerBottomSheetState.progress
                                            alpha = if (progress > 0f || (useNewMiniPlayerDesign && !shouldShowNavigationBar)) 0f else 1f
                                        }
                                        .background(baseBg)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                    ) {
                        Row(Modifier.fillMaxSize()) {
                            val onRailItemClick: (Screens, Boolean) -> Unit = remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
                                { screen: Screens, _: Boolean ->
                                    if (playerBottomSheetState.isExpanded) {
                                        playerBottomSheetState.collapseSoft()
                                    }

                                    val actualRoute = navController.currentBackStackEntry?.destination?.route
                                    if (actualRoute == screen.route) {
                                        navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                        coroutineScope.launch {
                                            topAppBarScrollBehavior.state.resetHeightOffset()
                                        }
                                    } else {
                                        val startDestId = navController.graph.startDestinationId
                                        navController.navigate(screen.route) {
                                            popUpTo(startDestId) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            }

                            if (showRail && currentRoute != "wrapped") {
                                AppNavigationRail(
                                    navigationItems = navigationItems,
                                    currentRoute = currentRoute,
                                    onItemClick = onRailItemClick,
                                    pureBlack = pureBlack,
                                )
                            }

                            // Smoothly animate the sub-slot finger offset so the screen viewport physically
                            // glides with the user's finger inside the 3D Liquid Glass Navbar and settles with a spring
                            val rawFingerSubSlotOffset = if (navDragTransitionState.isDragging && shouldShowNavigationBar) {
                                (navDragTransitionState.activeSlotIndex.toFloat() - navDragTransitionState.fractionalIndex)
                                    .coerceIn(-1f, 1f)
                            } else {
                                0f
                            }
                            val animatedFingerSubSlotOffset by animateFloatAsState(
                                targetValue = rawFingerSubSlotOffset,
                                animationSpec = if (navDragTransitionState.isDragging) {
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessHigh
                                    )
                                } else {
                                    spring(
                                        dampingRatio = 0.78f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                },
                                label = "navFingerViewportOffset"
                            )

                            val resolveTabIndex: (String?) -> Int = remember(navigationItems) {
                                { route ->
                                    if (route == null) {
                                        -1
                                    } else {
                                        navigationItems.indexOfFirst { item ->
                                            item.route == route ||
                                                (item.route == Screens.Search.route && (route.startsWith("search/") || route == "search_input")) ||
                                                (item.route == Screens.StorySchedule.route && route.startsWith("story_schedule")) ||
                                                route.startsWith("${item.route}/")
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .graphicsLayer {
                                        val offsetFraction = animatedFingerSubSlotOffset
                                        if (kotlin.math.abs(offsetFraction) > 0.001f) {
                                            // Screen follows finger direction smoothly before and after crossing slot boundaries
                                            translationX = offsetFraction * size.width * 0.14f
                                            val depthScale = 1f - kotlin.math.abs(offsetFraction) * 0.022f
                                            scaleX = depthScale
                                            scaleY = depthScale
                                        }
                                    }
                            ) {
                                // NavHost with directional spring transitions synchronized with the 3D Liquid Glass Navbar
                                val initialStartDestination = remember {
                                    when {
                                        tabOpenedFromShortcut == NavigationTab.HOME -> Screens.Home.route
                                        tabOpenedFromShortcut == NavigationTab.LIBRARY -> Screens.Library.route
                                        tabOpenedFromShortcut == NavigationTab.PROFILE -> Screens.Profile.route
                                        activeExperienceMode == com.nanzbeatles.nanas.webtoon.AppExperienceMode.STORY -> Screens.StoryHome.route
                                        defaultOpenTab == NavigationTab.HOME -> Screens.Home.route
                                        defaultOpenTab == NavigationTab.LIBRARY -> Screens.Library.route
                                        defaultOpenTab == NavigationTab.PROFILE -> Screens.Profile.route
                                        else -> Screens.Home.route
                                    }
                                }
                                NavHost(
                                    navController = navController,
                                    startDestination = initialStartDestination,
                                    enterTransition = {
                                        val targetIdx = resolveTabIndex(targetState.destination.route)
                                        val initialIdx = resolveTabIndex(initialState.destination.route)

                                        if (targetIdx != -1 && initialIdx != -1 && targetIdx != initialIdx) {
                                            val direction = if (targetIdx > initialIdx) 1 else -1
                                            slideInHorizontally(
                                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                                initialOffsetX = { fullWidth -> (fullWidth * 0.14f * direction).toInt() }
                                            ) + fadeIn(
                                                animationSpec = tween(durationMillis = 175, easing = FastOutSlowInEasing)
                                            )
                                        } else {
                                            slideInHorizontally(
                                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                                initialOffsetX = { (it * 0.08f).toInt() }
                                            ) + fadeIn(tween(170, easing = FastOutSlowInEasing))
                                        }
                                    },
                                    exitTransition = {
                                        val initialIdx = resolveTabIndex(initialState.destination.route)
                                        val targetIdx = resolveTabIndex(targetState.destination.route)

                                        if (targetIdx != -1 && initialIdx != -1 && targetIdx != initialIdx) {
                                            val direction = if (targetIdx > initialIdx) -1 else 1
                                            slideOutHorizontally(
                                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                                targetOffsetX = { fullWidth -> (fullWidth * 0.10f * direction).toInt() }
                                            ) + fadeOut(
                                                animationSpec = tween(durationMillis = 135, easing = FastOutSlowInEasing)
                                            )
                                        } else {
                                            slideOutHorizontally(
                                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                                targetOffsetX = { -(it * 0.05f).toInt() }
                                            ) + fadeOut(tween(130, easing = FastOutSlowInEasing))
                                        }
                                    },
                                    popEnterTransition = {
                                        val targetIdx = resolveTabIndex(targetState.destination.route)
                                        val initialIdx = resolveTabIndex(initialState.destination.route)

                                        if (targetIdx != -1 && initialIdx != -1 && targetIdx != initialIdx) {
                                            val direction = if (targetIdx > initialIdx) 1 else -1
                                            slideInHorizontally(
                                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                                initialOffsetX = { fullWidth -> (fullWidth * 0.14f * direction).toInt() }
                                            ) + fadeIn(
                                                animationSpec = tween(durationMillis = 175, easing = FastOutSlowInEasing)
                                            )
                                        } else {
                                            slideInHorizontally(
                                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                                initialOffsetX = { -(it * 0.06f).toInt() }
                                            ) + fadeIn(tween(170, easing = FastOutSlowInEasing))
                                        }
                                    },
                                    popExitTransition = {
                                        val initialIdx = resolveTabIndex(initialState.destination.route)
                                        val targetIdx = resolveTabIndex(targetState.destination.route)

                                        if (targetIdx != -1 && initialIdx != -1 && targetIdx != initialIdx) {
                                            val direction = if (targetIdx > initialIdx) -1 else 1
                                            slideOutHorizontally(
                                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                                targetOffsetX = { fullWidth -> (fullWidth * 0.10f * direction).toInt() }
                                            ) + fadeOut(
                                                animationSpec = tween(durationMillis = 135, easing = FastOutSlowInEasing)
                                            )
                                        } else {
                                            slideOutHorizontally(
                                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                                targetOffsetX = { (it * 0.08f).toInt() }
                                            ) + fadeOut(tween(130, easing = FastOutSlowInEasing))
                                        }
                                    },
                                    modifier = Modifier.nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                                ) {
                                    navigationBuilder(
                                        navController = navController,
                                        scrollBehavior = topAppBarScrollBehavior,
                                        latestVersionName = latestVersionName,
                                        activity = this@MainActivity,
                                        snackbarHostState = snackbarHostState
                                    )
                                }
                            }
                        }
                    }

                    BottomSheetMenu(
                        state = LocalMenuState.current,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    BottomSheetPage(
                        state = LocalBottomSheetPageState.current,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    if (showModeSwitcherPopup) {
                        com.nanzbeatles.nanas.ui.screens.story.AppModeSwitcherDialog(
                            currentMode = activeExperienceMode,
                            navController = navController,
                            onSelectMode = switchExperienceMode,
                            onOpenFullPlayer = { playerBottomSheetState.expandSoft() },
                            onDismiss = { showModeSwitcherPopup = false }
                        )
                    }

                    if (showAccountDialog) {
                        AccountSettingsDialog(
                            navController = navController,
                            onDismiss = {
                                showAccountDialog = false
                                homeViewModel.refresh()
                            },
                            latestVersionName = latestVersionName
                        )
                    }

                    sharedSong?.let { song ->
                        playerConnection?.let {
                            Dialog(
                                onDismissRequest = { sharedSong = null },
                                properties = DialogProperties(usePlatformDefaultWidth = false),
                            ) {
                                Surface(
                                    modifier = Modifier.padding(24.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = AlertDialogDefaults.containerColor,
                                    tonalElevation = AlertDialogDefaults.TonalElevation,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        YouTubeSongMenu(
                                            song = song,
                                            navController = navController,
                                            onDismiss = { sharedSong = null },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Global voice command overlay (Siri/Gemini-like)
                    VoiceCommandOverlay(
                        state = voiceUiState,
                        onDismiss = { voiceCommandViewModel.dismissOverlay() },
                    )

                    if (showDynamicIslandDialog) {
                        com.nanzbeatles.nanas.ui.component.DynamicIslandSettingsDialog(
                            onDismiss = { showDynamicIslandDialog = false }
                        )
                    }

                    sharedImportUrl?.let { importUrl ->
                        com.nanzbeatles.nanas.ui.component.SpotifyImportDialog(
                            initialUrl = importUrl,
                            onDismiss = { sharedImportUrl = null },
                            onPlaylistImported = { newPlaylistId ->
                                sharedImportUrl = null
                                navController.navigate("local_playlist/$newPlaylistId")
                            },
                            onPlaySong = { matchedSong ->
                                sharedImportUrl = null
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = matchedSong.id),
                                        matchedSong.toMediaMetadata()
                                    )
                                )
                            },
                            onOpenArtist = { artistBrowseId ->
                                sharedImportUrl = null
                                navController.navigate("artist/$artistBrowseId")
                            }
                        )
                    }

                    pendingUpdateInfo?.let { updateInfo ->
                        if (!isFinishing && !isDestroyed) {
                            UpdateAvailableDialog(
                                updateInfo = updateInfo,
                                onUpdate = {
                                    pendingUpdateInfo = null
                                    Updater.openUpdateUrl(this@MainActivity, updateInfo.url)
                                },
                                onLater = {
                                    pendingUpdateInfo = null
                                    lifecycleScope.launch {
                                        Updater.dismissUpdateVersion(this@MainActivity, updateInfo.versionCode)
                                    }
                                },
                                onDismiss = {
                                    pendingUpdateInfo = null
                                },
                            )
                        }
                    }

                    // Global Spotify Dynamic Island overlay (opt-in, disabled by default)
                    com.nanzbeatles.nanas.ui.component.DynamicIslandOverlay(
                        isPlayerExpanded = playerBottomSheetState.isExpanded,
                        onExpandPlayer = { playerBottomSheetState.expandSoft() },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(100f)
                    )
                }
            }
        }
    }

    private fun handleDeepLinkIntent(intent: Intent?, navController: NavHostController) {
        if (intent == null) return

        // Music alarm: fire playback of the user-selected songs.
        if (intent.action == com.nanzbeatles.nanas.alarm.AlarmReceiver.ACTION_OPEN_ALARM) {
            intent.action = null
            handleAlarmFire()
            return
        }

        val isSendAction = intent.action == Intent.ACTION_SEND
        val rawSharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent.clipData?.getItemAt(0)?.text?.toString()
        val rawTarget = intent.dataString ?: rawSharedText ?: return

        intent.data = null
        intent.removeExtra(Intent.EXTRA_TEXT)
        if (isSendAction) {
            intent.action = null
        }

        // 0. Beatles App links (https://beatles-app.my.id/play|album|playlist|artist or nanzbeatles://...)
        val beatlesUri = com.nanzbeatles.nanas.utils.ShareLinks.extractBeatlesUrl(rawTarget)
            ?: runCatching { rawTarget.trim().toUri() }.getOrNull()
        val beatlesTarget = com.nanzbeatles.nanas.utils.ShareLinks.parseShareUri(beatlesUri)

        if (beatlesTarget != null) {
            val coroutineScope = lifecycle.coroutineScope
            when (beatlesTarget) {
                is com.nanzbeatles.nanas.utils.ShareLinks.ShareTarget.Play -> {
                    val videoId = beatlesTarget.videoId
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(listOf(videoId), null).onSuccess { queue ->
                            val firstItem = queue.firstOrNull()
                            withContext(Dispatchers.Main) {
                                if (firstItem != null) {
                                    playerConnection?.playQueue(
                                        YouTubeQueue(
                                            WatchEndpoint(videoId = firstItem.id, playlistId = null),
                                            firstItem.toMediaMetadata()
                                        )
                                    )
                                } else {
                                    Toast.makeText(this@MainActivity, "Lagu tidak ditemukan", Toast.LENGTH_SHORT).show()
                                    navController.navigate(Screens.Home.route)
                                }
                            }
                        }.onFailure {
                            reportException(it)
                            withContext(Dispatchers.Main) {
                                Toast.makeText(this@MainActivity, "Gagal memuat lagu", Toast.LENGTH_SHORT).show()
                                navController.navigate(Screens.Home.route)
                            }
                        }
                    }
                }
                is com.nanzbeatles.nanas.utils.ShareLinks.ShareTarget.Album -> {
                    val albumId = beatlesTarget.albumId
                    if (albumId.startsWith("OLAK5uy_")) {
                        coroutineScope.launch(Dispatchers.IO) {
                            YouTube.albumSongs(albumId).onSuccess { songs ->
                                val browseId = songs.firstOrNull()?.album?.id ?: albumId
                                withContext(Dispatchers.Main) {
                                    navController.navigate("album/$browseId")
                                }
                            }.onFailure {
                                reportException(it)
                                withContext(Dispatchers.Main) {
                                    navController.navigate("album/$albumId")
                                }
                            }
                        }
                    } else {
                        navController.navigate("album/$albumId")
                    }
                }
                is com.nanzbeatles.nanas.utils.ShareLinks.ShareTarget.Playlist -> {
                    navController.navigate("online_playlist/${beatlesTarget.playlistId}")
                }
                is com.nanzbeatles.nanas.utils.ShareLinks.ShareTarget.Artist -> {
                    navController.navigate("artist/${beatlesTarget.artistId}")
                }
            }
            return
        }

        // Extract clean URL if user shared descriptive text containing a link (e.g. from Spotify or YT Music share sheet)
        val extractedSupportedUrl = com.nanzbeatles.nanas.utils.SpotifyPlaylistImporter.extractSupportedUrl(rawTarget)
        val effectiveUrlString = extractedSupportedUrl ?: rawTarget.trim()

        // 1. If it's a Spotify link (playlist, album, track, or artist), open the Import / Action Dialog directly
        if (com.nanzbeatles.nanas.utils.SpotifyPlaylistImporter.isSpotifyUrl(effectiveUrlString)) {
            sharedImportUrl = effectiveUrlString
            return
        }

        val uri = effectiveUrlString.toUri()
        val coroutineScope = lifecycle.coroutineScope

        val listenCode = uri.getQueryParameter("code")
            ?: uri.getQueryParameter("room")
            ?: uri.pathSegments.getOrNull(1)
        val isListenLink = uri.pathSegments.firstOrNull() == "listen" || uri.host?.equals("listen", ignoreCase = true) == true
        if (!listenCode.isNullOrBlank() && isListenLink) {
            val username = dataStore.get(ListenTogetherUsernameKey, "").ifBlank { "Guest" }
            listenTogetherManager.joinRoom(listenCode, username)
            return
        }

        // 2. If user explicitly shared a YouTube Music / YouTube Playlist or Album via Share Sheet (ACTION_SEND),
        // open the Import Playlist Dialog so they can import it directly into their local library.
        val firstSegment = uri.pathSegments.firstOrNull()
        val listQueryParam = uri.getQueryParameter("list")
        val videoQueryParam = uri.getQueryParameter("v")
        val isSharedYtPlaylistOrAlbum = isSendAction && (
            firstSegment == "playlist" ||
                (firstSegment == "browse" && (uri.lastPathSegment?.startsWith("VL") == true || uri.lastPathSegment?.startsWith("MPREb_") == true)) ||
                (!listQueryParam.isNullOrBlank() && videoQueryParam.isNullOrBlank())
            )
        if (isSharedYtPlaylistOrAlbum && com.nanzbeatles.nanas.utils.SpotifyPlaylistImporter.isSupportedImportUrl(effectiveUrlString)) {
            sharedImportUrl = effectiveUrlString
            return
        }

        when (val path = firstSegment) {
            "playlist" -> uri.getQueryParameter("list")?.let { playlistId ->
                if (playlistId.startsWith("OLAK5uy_")) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.albumSongs(playlistId).onSuccess { songs ->
                            songs.firstOrNull()?.album?.id?.let { browseId ->
                                withContext(Dispatchers.Main) {
                                    navController.navigate("album/$browseId")
                                }
                            }
                        }.onFailure { reportException(it) }
                    }
                } else {
                    navController.navigate("online_playlist/$playlistId")
                }
            }

            "browse" -> uri.lastPathSegment?.let { browseId ->
                when {
                    browseId.startsWith("VL") -> {
                        navController.navigate("online_playlist/${browseId.removePrefix("VL")}")
                    }
                    browseId.startsWith("UC") -> {
                        navController.navigate("artist/$browseId")
                    }
                    else -> {
                        navController.navigate("album/$browseId")
                    }
                }
            }

            "channel", "c", "user" -> uri.lastPathSegment?.let { artistId ->
                navController.navigate("artist/$artistId")
            }

            "search" -> {
                uri.getQueryParameter("q")?.let {
                    navController.navigate("search/${URLEncoder.encode(it, "UTF-8")}")
                }
            }

            else -> {
                val videoId = when {
                    path == "watch" -> uri.getQueryParameter("v")
                    uri.host == "youtu.be" -> uri.pathSegments.firstOrNull()
                    else -> null
                }

                val playlistId = uri.getQueryParameter("list")

                if (videoId != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(listOf(videoId), playlistId).onSuccess { queue ->
                            withContext(Dispatchers.Main) {
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = queue.firstOrNull()?.id, playlistId = playlistId),
                                        queue.firstOrNull()?.toMediaMetadata()
                                    )
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                } else if (playlistId != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(null, playlistId).onSuccess { queue ->
                            val firstItem = queue.firstOrNull()
                            withContext(Dispatchers.Main) {
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = firstItem?.id, playlistId = playlistId),
                                        firstItem?.toMediaMetadata()
                                    )
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                }
            }
        }
    }

    private fun handleAlarmFire() {
        val ds = dataStore
        val csv = ds.get(com.nanzbeatles.nanas.constants.AlarmSongIdsKey, "")
        val songIds = csv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (songIds.isEmpty()) return
        val shuffle = ds.get(com.nanzbeatles.nanas.constants.AlarmShuffleKey, false)

        lifecycle.coroutineScope.launch(Dispatchers.IO) {
            val songs = database.getSongsByIds(songIds)
            val ordered = if (shuffle) songs.shuffled() else songs
            val mediaItems = ordered.map { it.toMediaItem() }
            if (mediaItems.isEmpty()) return@launch
            withContext(Dispatchers.Main) {
                // Wait briefly for the service binding to complete.
                var attempts = 0
                while (playerConnection == null && attempts < 30) {
                    delay(100)
                    attempts++
                }
                playerConnection?.playQueue(
                    com.nanzbeatles.nanas.playback.queues.ListQueue(
                        title = getString(R.string.alarm_title),
                        items = mediaItems,
                        startIndex = 0,
                        position = 0L,
                    )
                )
            }
        }
    }

    @SuppressLint("ObsoleteSdkInt")
    @Suppress("DEPRECATION")
    private fun setSystemBarAppearance(isDark: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView.rootView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.decorView.setBackgroundColor(
            if (isDark) android.graphics.Color.BLACK else android.graphics.Color.parseColor("#E3E7EE")
        )
    }
}

val LocalDatabase = staticCompositionLocalOf<MusicDatabase> { error("No database provided") }
val LocalPlayerConnection = staticCompositionLocalOf<PlayerConnection?> { error("No PlayerConnection provided") }
val LocalPlayerAwareWindowInsets = compositionLocalOf<WindowInsets> { error("No WindowInsets provided") }
val LocalDownloadUtil = staticCompositionLocalOf<DownloadUtil> { error("No DownloadUtil provided") }
val LocalSyncUtils = staticCompositionLocalOf<SyncUtils> { error("No SyncUtils provided") }
val LocalListenTogetherManager = staticCompositionLocalOf<com.nanzbeatles.nanas.listentogether.ListenTogetherManager?> { null }
val LocalHardwareIntegrationManager = staticCompositionLocalOf<com.nanzbeatles.nanas.hardware.HardwareIntegrationManager?> { null }
val LocalIsPlayerExpanded = compositionLocalOf { false }
