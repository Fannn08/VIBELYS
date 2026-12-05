package com.zann.music

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.zann.music.core.LocaleHelper
import com.zann.music.data.settings.SettingsRepository
import com.zann.music.data.settings.ThemeMode
import com.zann.music.data.update.UpdateManager
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import com.zann.music.ui.LaunchReveal
import com.zann.music.ui.LaunchRevealBox
import com.zann.music.ui.VyoraAppRoot
import com.zann.music.ui.theme.VYORATheme
import com.zann.music.ui.theme.resolveDarkTheme

class MainActivity : ComponentActivity() {
    private companion object {
        const val SPLASH_ICON_MS = 380L
        const val SPLASH_FADE_DELAY_MS = 90L
        const val SPLASH_FADE_MS = 360L
    }

    private val notificationPermission =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase, SettingsRepository.languageTag(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        // Only a cold open gets the opening transition; rotations and theme changes stay instant.
        val animateLaunch = savedInstanceState == null
        if (animateLaunch) splash.setOnExitAnimationListener(::playSplashExit) else LaunchReveal.onSplashExit()
        SettingsRepository.init(this)
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val startDark = when (SettingsRepository.current.themeMode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        setTheme(if (startDark) R.style.Theme_Vyora_Dark else R.style.Theme_Vyora_Light)
        super.onCreate(savedInstanceState)
        applySystemBars(startDark)
        setContent {
            val settings by SettingsRepository.settings.collectAsState()
            val dark = resolveDarkTheme(settings.themeMode)
            LaunchedEffect(settings.highRefreshRate, settings.keepScreenOn) {
                applyRefreshRate(settings.highRefreshRate)
                if (settings.keepScreenOn) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            LaunchedEffect(settings.appIcon) {
                com.zann.music.ui.design.AppIconManager.apply(this@MainActivity, settings.appIcon)
            }
            LaunchedEffect(dark) {
                applySystemBars(dark)
                window.setBackgroundDrawable(
                    android.graphics.drawable.ColorDrawable(if (dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                )
            }
            VYORATheme(darkTheme = dark, accent = Color(settings.accent.argb)) {
                val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
                    Configuration.ORIENTATION_LANDSCAPE
                val baseDensity = androidx.compose.ui.platform.LocalDensity.current
                val density = if (settings.landscapeScale && landscape) {
                    androidx.compose.ui.unit.Density(baseDensity.density * 0.8f, baseDensity.fontScale)
                } else baseDensity
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides density) {
                    LaunchRevealBox(animate = animateLaunch) {
                        // Belum masuk akun VIBELYS -> layar masuk/daftar; sesudahnya aplikasi seperti biasa.
                        com.zann.music.ui.screens.auth.ProfileGate { VyoraAppRoot(settings) }
                    }
                }
            }
        }
        UpdateManager.handleIntent(this, intent)
        handleVoiceSearch(intent)
        handleOpenFriends(intent)
        // Ketuk notifikasi (cold start): tujuan disimpan di DeepLink.pending sampai layar utama siap.
        com.zann.music.data.notify.DeepLink.handle(intent)
        askForNotifications()
    }

    @Suppress("DEPRECATION")
    private fun applyRefreshRate(high: Boolean) {
        runCatching {
            val display = windowManager.defaultDisplay
            val current = display.mode
            val best = display.supportedModes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .maxByOrNull { it.refreshRate } ?: return
            val attrs = window.attributes
            attrs.preferredDisplayModeId = if (high) best.modeId else 0
            window.attributes = attrs
        }
    }

    /** The waveform zooms toward the viewer and dissolves while the UI settles in underneath. */
    private fun playSplashExit(provider: SplashScreenViewProvider) {
        LaunchReveal.onSplashExit()
        runCatching {
            val icon = provider.iconView
            icon.animate()
                .scaleX(2.2f).scaleY(2.2f).alpha(0f)
                .setDuration(SPLASH_ICON_MS)
                .setInterpolator(android.view.animation.PathInterpolator(0.4f, 0f, 0.8f, 0.4f))
                .start()
            provider.view.animate()
                .alpha(0f)
                .setStartDelay(SPLASH_FADE_DELAY_MS)
                .setDuration(SPLASH_FADE_MS)
                .setInterpolator(android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f))
                .withEndAction { provider.remove() }
                .start()
        }.onFailure { provider.remove() }
    }

    private fun askForNotifications() {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            this, android.Manifest.permission.POST_NOTIFICATIONS,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) return
        val prefs = getSharedPreferences("vyora_prompts", MODE_PRIVATE)
        if (prefs.getBoolean("notifications_asked", false)) return
        prefs.edit().putBoolean("notifications_asked", true).apply()
        notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        UpdateManager.handleIntent(this, intent)
        handleVoiceSearch(intent)
        handleOpenFriends(intent)
        // Ketuk notifikasi saat app sudah berjalan (singleTop / CLEAR_TOP): langsung ke room chat / halaman terkait.
        com.zann.music.data.notify.DeepLink.handle(intent)
    }

    /** Assistant voice search ("play … on VYORA"): play the best YouTube Music match, or resume if no query. */
    private fun handleOpenFriends(intent: Intent?) {
        if (intent?.getBooleanExtra("open_friends", false) != true) return
        intent.removeExtra("open_friends")
        com.zann.music.data.profile.AccountSync.requestOpenFriends()
    }

    private fun handleVoiceSearch(intent: Intent?) {
        if (intent?.action != android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) return
        val query = intent.getStringExtra(android.app.SearchManager.QUERY).orEmpty().trim()
        intent.action = Intent.ACTION_MAIN
        lifecycleScope.launch {
            if (query.isEmpty()) {
                if (!com.zann.music.playback.PlayerManager.isPlaying.value) com.zann.music.playback.PlayerManager.togglePlayPause()
                return@launch
            }
            val songs = com.zann.music.data.youtube.YouTubeClient.search(query, com.zann.music.data.youtube.SearchFilter.SONGS)
                .getOrNull()?.items.orEmpty().filter { it.isSong }
            if (songs.isNotEmpty()) com.zann.music.playback.PlayerManager.setQueue(songs.take(20), 0)
        }
    }

    override fun onStart() {
        super.onStart()
        com.zann.music.ui.island.IslandOverlayService.setActivityVisible(true)
    }

    override fun onResume() {
        super.onResume()
        UpdateManager.onResume(this)
        com.zann.music.data.profile.AccountSync.startLive()
        com.zann.music.data.download.Downloads.resumePending(this)
    }

    override fun onStop() {
        super.onStop()
        com.zann.music.data.profile.AccountSync.stopLive()
        com.zann.music.ui.island.IslandOverlayService.setActivityVisible(false)
        SettingsRepository.flush()
        // "Play in background" off: leaving the screen pauses playback (rotation does not count).
        if (!isChangingConfigurations && !SettingsRepository.current.backgroundPlayback) {
            com.zann.music.playback.PlayerManager.pause()
        }
    }

    private fun applySystemBars(dark: Boolean) {
        val transparent = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}
