/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas.ui.screens

import android.app.Activity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.navArgument
import com.nanzbeatles.nanas.constants.DarkModeKey
import com.nanzbeatles.nanas.constants.PureBlackKey
import com.nanzbeatles.nanas.ui.screens.artist.ArtistAlbumsScreen
import com.nanzbeatles.nanas.ui.screens.artist.ArtistItemsScreen
import com.nanzbeatles.nanas.ui.screens.artist.ArtistScreen
import com.nanzbeatles.nanas.ui.screens.artist.ArtistSongsScreen
import com.nanzbeatles.nanas.ui.screens.equalizer.EqScreen
import com.nanzbeatles.nanas.ui.screens.library.LibraryScreen
import com.nanzbeatles.nanas.ui.screens.playlist.AutoPlaylistScreen
import com.nanzbeatles.nanas.ui.screens.playlist.CachePlaylistScreen
import com.nanzbeatles.nanas.ui.screens.playlist.LocalPlaylistScreen
import com.nanzbeatles.nanas.ui.screens.playlist.OnlinePlaylistScreen
import com.nanzbeatles.nanas.ui.screens.playlist.TopPlaylistScreen
import com.nanzbeatles.nanas.ui.screens.ExploreScreen
import com.nanzbeatles.nanas.ui.screens.search.OnlineSearchResult
import com.nanzbeatles.nanas.ui.screens.search.SearchScreen
import com.nanzbeatles.nanas.ui.screens.settings.AboutScreen
import com.nanzbeatles.nanas.ui.screens.settings.AppearanceSettings
import com.nanzbeatles.nanas.ui.screens.settings.BackupAndRestore
import com.nanzbeatles.nanas.ui.screens.settings.ContentSettings
import com.nanzbeatles.nanas.ui.screens.settings.DarkMode
import com.nanzbeatles.nanas.ui.screens.settings.PlayerSettings
import com.nanzbeatles.nanas.ui.screens.settings.AlarmSettingsScreen
import com.nanzbeatles.nanas.ui.screens.settings.PrivacySettings
import com.nanzbeatles.nanas.ui.screens.settings.RomanizationSettings
import com.nanzbeatles.nanas.ui.screens.settings.SettingsScreen
import com.nanzbeatles.nanas.ui.screens.settings.StorageSettings
import com.nanzbeatles.nanas.ui.screens.settings.ThemeScreen
import com.nanzbeatles.nanas.ui.screens.settings.UpdaterScreen
import com.nanzbeatles.nanas.ui.screens.settings.AiSettings
import com.nanzbeatles.nanas.ui.screens.settings.integrations.DiscordSettings
import com.nanzbeatles.nanas.ui.screens.settings.integrations.IntegrationScreen
import com.nanzbeatles.nanas.ui.screens.settings.integrations.LastFMSettings
import com.nanzbeatles.nanas.ui.screens.settings.integrations.ListenTogetherSettings
import com.nanzbeatles.nanas.ui.screens.recognition.RecognitionScreen
import com.nanzbeatles.nanas.ui.screens.recognition.RecognitionHistoryScreen
import com.nanzbeatles.nanas.ui.screens.story.StoryDetailScreen
import com.nanzbeatles.nanas.ui.screens.story.StoryExploreScreen
import com.nanzbeatles.nanas.ui.screens.story.StoryHomeScreen
import com.nanzbeatles.nanas.ui.screens.story.StoryLibraryScreen
import com.nanzbeatles.nanas.ui.screens.story.StorySearchScreen
import com.nanzbeatles.nanas.ui.screens.story.StoryViewerScreen
import com.nanzbeatles.nanas.ui.screens.wrapped.WrappedScreen
import com.nanzbeatles.nanas.poster.PosterScreen
import com.nanzbeatles.nanas.utils.rememberEnumPreference
import com.nanzbeatles.nanas.utils.rememberPreference
import java.net.URLDecoder

@OptIn(ExperimentalMaterial3Api::class)
fun NavGraphBuilder.navigationBuilder(
    navController: NavHostController,
    scrollBehavior: TopAppBarScrollBehavior,
    latestVersionName: String,
    activity: Activity,
    snackbarHostState: SnackbarHostState
) {
    composable(Screens.Home.route) {
        HomeScreen(navController = navController, snackbarHostState = snackbarHostState)
    }

    composable("search_input") {
        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = true)
        val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.ON)
        val isSystemInDarkTheme = isSystemInDarkTheme()
        val activeStyled = com.nanzbeatles.nanas.ui.theme.LocalActiveStyledTheme.current
        val userDark = if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
        val useDarkTheme = remember(activeStyled, isSystemInDarkTheme, userDark) {
            activeStyled.resolveUseDark(isSystemInDarkTheme, userDark)
        }
        val pureBlack = remember(pureBlackEnabled, useDarkTheme) {
            pureBlackEnabled && useDarkTheme
        }
        SearchScreen(
            navController = navController,
            pureBlack = pureBlack
        )
    }

    composable(Screens.Library.route) {
        LibraryScreen(navController)
    }

    composable(Screens.Profile.route) {
        ProfileScreen(navController)
    }

    composable("listen_together") {
        ListenTogetherScreen(navController)
    }

    composable("history") {
        HistoryScreen(navController)
    }

    composable("new_releases") {
        NewReleasesScreen(navController, snackbarHostState)
    }

    composable("stats") {
        StatsScreen(navController)
    }

    composable("poster") {
        PosterScreen(navController)
    }

    composable("mood_and_genres") {
        MoodAndGenresScreen(navController, scrollBehavior)
    }

    composable("podcasts") {
        PodcastsScreen(navController, scrollBehavior)
    }

    composable("mixes") {
        MixesScreen(navController, scrollBehavior)
    }

    composable("top_charts") {
        TopChartsScreen(navController, scrollBehavior)
    }

    composable("account") {
        AccountScreen(navController, scrollBehavior)
    }

    composable("new_release") {
        NewReleaseScreen(navController, scrollBehavior)
    }

    composable("charts_screen") {
        ChartsScreen(navController)
    }

    composable("explore") {
        ExploreScreen(navController)
    }

    composable(
        route = "browse/{browseId}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
            }
        )
    ) {
        BrowseScreen(
            navController,
            scrollBehavior,
            it.arguments?.getString("browseId")
        )
    }

    composable(
        route = "search/{query}",
        arguments = listOf(
            navArgument("query") {
                type = NavType.StringType
            },
        ),
        enterTransition = {
            fadeIn(tween(150))
        },
        exitTransition = {
            if (targetState.destination.route?.startsWith("search/") == true) {
                fadeOut(tween(60))
            } else {
                fadeOut(tween(180)) + slideOutHorizontally { -it / 2 }
            }
        },
        popEnterTransition = {
            if (initialState.destination.route?.startsWith("search/") == true) {
                fadeIn(tween(150))
            } else {
                fadeIn(tween(220)) + slideInHorizontally { -it / 2 }
            }
        },
        popExitTransition = {
            fadeOut(tween(150))
        },
    ) {
        OnlineSearchResult(navController)
    }

    composable(
        route = "album/{albumId}",
        arguments = listOf(
            navArgument("albumId") {
                type = NavType.StringType
            },
        ),
    ) {
        AlbumScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        ArtistScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/songs",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        ArtistSongsScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/albums",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            }
        )
    ) {
        ArtistAlbumsScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/items?browseId={browseId}?params={params}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        ArtistItemsScreen(navController, scrollBehavior)
    }

    composable(
        route = "online_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        OnlinePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "online_podcast/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        OnlinePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "local_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        LocalPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "auto_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        AutoPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "cache_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        CachePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "top_playlist/{top}",
        arguments = listOf(
            navArgument("top") {
                type = NavType.StringType
            },
        ),
    ) {
        TopPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "youtube_browse/{browseId}?params={params}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        YouTubeBrowseScreen(navController)
    }

    composable("settings") {
        SettingsScreen(navController, scrollBehavior, latestVersionName)
    }

    composable("settings/appearance") {
        AppearanceSettings(navController, scrollBehavior, activity, snackbarHostState)
    }

    composable("settings/appearance/theme") {
        ThemeScreen(navController)
    }

    composable("settings/appearance/fonts/store") {
        com.nanzbeatles.nanas.ui.screens.settings.fonts.FontStoreScreen(navController)
    }

    composable("settings/appearance/fonts/downloaded") {
        com.nanzbeatles.nanas.ui.screens.settings.fonts.DownloadedFontsScreen(navController)
    }

    composable("settings/appearance/fonts/licenses") {
        com.nanzbeatles.nanas.ui.screens.settings.fonts.FontLicensesScreen(navController)
    }

    composable("settings/content") {
        ContentSettings(navController, scrollBehavior)
    }

    composable("settings/content/romanization") {
        RomanizationSettings(navController, scrollBehavior)
    }

    composable("settings/ai") {
        AiSettings(navController, scrollBehavior)
    }
    
    composable("settings/player") {
        PlayerSettings(navController, scrollBehavior)
    }

    composable("settings/alarm") {
        AlarmSettingsScreen(navController, scrollBehavior)
    }

    composable("settings/storage") {
        StorageSettings(navController, scrollBehavior)
    }

    composable("settings/privacy") {
        PrivacySettings(navController, scrollBehavior)
    }

    composable("settings/backup_restore") {
        BackupAndRestore(navController, scrollBehavior)
    }

    composable("settings/integrations") {
        IntegrationScreen(navController, scrollBehavior)
    }

    composable("settings/integrations/discord") {
        DiscordSettings(navController, scrollBehavior)
    }

    composable("settings/integrations/lastfm") {
        LastFMSettings(navController, scrollBehavior)
    }

    composable(route = "settings/integrations/listen_together") {
        ListenTogetherSettings(navController, scrollBehavior)
    }


    composable("settings/updater") {
        UpdaterScreen(navController, scrollBehavior)
    }

    composable("settings/about") {
        AboutScreen(navController, scrollBehavior)
    }

    composable("login") {
        LoginScreen(navController)
    }

    composable(
        route = "wrapped",
        enterTransition = { fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(140)) },
        popEnterTransition = { fadeIn(tween(160)) },
        popExitTransition = { fadeOut(tween(140)) },
    ) {
        WrappedScreen(navController)
    }

    dialog(
        route = "equalizer",
        dialogProperties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        EqScreen()
    }

    composable("recognition") {
        RecognitionScreen(navController)
    }

    composable("recognition_history") {
        RecognitionHistoryScreen(navController)
    }

    // Baca Cerita / Webtoon Indonesia Mode Routes
    composable(Screens.StoryHome.route) {
        StoryHomeScreen(navController)
    }

    composable(Screens.StorySchedule.route) {
        StoryExploreScreen(navController = navController, initialTab = null)
    }

    composable(
        route = "story_schedule?tab={tab}",
        arguments = listOf(
            navArgument("tab") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }
        )
    ) { backStackEntry ->
        StoryExploreScreen(
            navController = navController,
            initialTab = backStackEntry.arguments?.getString("tab"),
        )
    }

    composable(Screens.StorySearch.route) {
        StorySearchScreen(navController)
    }

    composable(Screens.StoryLibrary.route) {
        StoryLibraryScreen(navController)
    }

    composable(
        route = "story_detail/{titleNo}?type={type}&server={server}&url={url}",
        arguments = listOf(
            navArgument("titleNo") { type = NavType.LongType },
            navArgument("type") {
                type = NavType.StringType
                defaultValue = "WEBTOON"
            },
            navArgument("server") {
                type = NavType.StringType
                defaultValue = "SERVER_1"
            },
            navArgument("url") {
                type = NavType.StringType
                defaultValue = ""
            },
        )
    ) { backStackEntry ->
        val tNo = backStackEntry.arguments?.getLong("titleNo") ?: 0L
        val typeRaw = backStackEntry.arguments?.getString("type") ?: "WEBTOON"
        val serverRaw = backStackEntry.arguments?.getString("server") ?: "SERVER_1"
        val encUrl = backStackEntry.arguments?.getString("url").orEmpty()
        val decUrl = runCatching { URLDecoder.decode(encUrl, "UTF-8") }.getOrDefault(encUrl)
        StoryDetailScreen(
            titleNo = tNo,
            typeRaw = typeRaw,
            serverRaw = serverRaw,
            urlHint = decUrl,
            navController = navController,
        )
    }

    composable(
        route = "story_viewer/{titleNo}/{episodeNo}?type={type}&server={server}&viewerUrl={viewerUrl}&posterUrl={posterUrl}",
        enterTransition = { fadeIn(tween(170)) },
        exitTransition = { fadeOut(tween(140)) },
        popEnterTransition = { fadeIn(tween(150)) },
        popExitTransition = { fadeOut(tween(140)) },
        arguments = listOf(
            navArgument("titleNo") { type = NavType.LongType },
            navArgument("episodeNo") { type = NavType.IntType },
            navArgument("type") {
                type = NavType.StringType
                defaultValue = "WEBTOON"
            },
            navArgument("server") {
                type = NavType.StringType
                defaultValue = "SERVER_1"
            },
            navArgument("viewerUrl") {
                type = NavType.StringType
                defaultValue = ""
            },
            navArgument("posterUrl") {
                type = NavType.StringType
                defaultValue = ""
            },
        )
    ) { backStackEntry ->
        val tNo = backStackEntry.arguments?.getLong("titleNo") ?: 0L
        val epNo = backStackEntry.arguments?.getInt("episodeNo") ?: 1
        val typeRaw = backStackEntry.arguments?.getString("type") ?: "WEBTOON"
        val serverRaw = backStackEntry.arguments?.getString("server") ?: "SERVER_1"
        val encViewer = backStackEntry.arguments?.getString("viewerUrl").orEmpty()
        val encPoster = backStackEntry.arguments?.getString("posterUrl").orEmpty()
        val decViewer = runCatching { URLDecoder.decode(encViewer, "UTF-8") }.getOrDefault(encViewer)
        val decPoster = runCatching { URLDecoder.decode(encPoster, "UTF-8") }.getOrDefault(encPoster)
        StoryViewerScreen(
            titleNo = tNo,
            episodeNo = epNo,
            typeRaw = typeRaw,
            serverRaw = serverRaw,
            viewerUrl = decViewer,
            posterUrl = decPoster,
            navController = navController,
        )
    }
}
