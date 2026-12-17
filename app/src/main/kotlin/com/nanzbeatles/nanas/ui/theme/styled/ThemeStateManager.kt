/**
 * NanzBeatles Project (C) 2026
 *
 * State management, DataStore migration (fresh Star Rail vs existing Klasik preservation),
 * and SessionBackup serialization helpers for Beatles Styled Themes.
 */

package com.nanzbeatles.nanas.ui.theme.styled

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.nanzbeatles.nanas.constants.ActiveLauncherIconAliasKey
import com.nanzbeatles.nanas.constants.AppVisualStyle
import com.nanzbeatles.nanas.constants.AppVisualStyleKey
import com.nanzbeatles.nanas.constants.CustomAppIconUriKey
import com.nanzbeatles.nanas.constants.CustomLogoColorKey
import com.nanzbeatles.nanas.constants.DarkModeKey
import com.nanzbeatles.nanas.constants.DynamicThemeKey
import com.nanzbeatles.nanas.constants.LogoColorMode
import com.nanzbeatles.nanas.constants.LogoColorModeKey
import com.nanzbeatles.nanas.constants.PureBlackKey
import com.nanzbeatles.nanas.constants.SelectedThemeColorKey
import com.nanzbeatles.nanas.constants.SoftLightModeKey
import com.nanzbeatles.nanas.constants.StyledThemeAnnouncementShownKey
import com.nanzbeatles.nanas.constants.StyledThemeEffectBeatReactKey
import com.nanzbeatles.nanas.constants.StyledThemeEffectEnabledKey
import com.nanzbeatles.nanas.constants.StyledThemeEffectIntensityKey
import com.nanzbeatles.nanas.constants.StyledThemeEffectLowBatteryThresholdKey
import com.nanzbeatles.nanas.constants.StyledThemeEffectMusicOnlyKey
import com.nanzbeatles.nanas.constants.StyledThemeEffectPauseBatteryKey
import com.nanzbeatles.nanas.constants.StyledThemeEffectSpeedKey
import com.nanzbeatles.nanas.constants.StyledThemeIdKey
import com.nanzbeatles.nanas.constants.StyledThemeMigrationDoneKey
import com.nanzbeatles.nanas.constants.ThemePaletteStyleKey
import com.nanzbeatles.nanas.constants.UseMaterialYouKey
import com.nanzbeatles.nanas.utils.IconUtils
import com.nanzbeatles.nanas.utils.LauncherIconAlias
import com.nanzbeatles.nanas.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

object ThemeStateManager {
    /**
     * Resolves initial styled theme safely once at startup:
     * - New installation (no legacy custom theme/mode preferences stored): defaults to `star_rail`, effect OFF.
     * - Existing user upgrading with previously stored theme preferences: preserves their setup under `klasik`,
     *   never forces a theme override, and flags a one-time "Tema baru tersedia" announcement.
     */
    suspend fun ensureMigrated(context: Context): Boolean = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        if (prefs[StyledThemeMigrationDoneKey] == true) {
            // Ensure unknown ID falls back safely to Star Rail
            val savedId = prefs[StyledThemeIdKey]
            if (savedId != null && !ThemeCatalog.isKnownThemeId(savedId)) {
                context.dataStore.edit { p ->
                    p[StyledThemeIdKey] = ThemeCatalog.DEFAULT_THEME_ID
                }
            }
            return@withContext prefs[StyledThemeAnnouncementShownKey] == false
        }

        val hasLegacyThemePrefs = hasAnyLegacyThemePreference(prefs)
        context.dataStore.edit { p ->
            if (p[StyledThemeMigrationDoneKey] == true) return@edit
            if (hasLegacyThemePrefs) {
                p[StyledThemeIdKey] = ThemeCatalog.LEGACY_THEME_ID
                p[StyledThemeEffectEnabledKey] = false
                p[StyledThemeAnnouncementShownKey] = false // triggers one-time "Tema baru tersedia"
            } else {
                p[StyledThemeIdKey] = ThemeCatalog.DEFAULT_THEME_ID
                p[StyledThemeEffectEnabledKey] = false
                p[StyledThemeAnnouncementShownKey] = true // fresh install already starts on Star Rail
            }
            p[StyledThemeMigrationDoneKey] = true
        }

        hasLegacyThemePrefs
    }

    internal fun hasAnyLegacyThemePreference(prefs: Preferences): Boolean {
        return prefs.contains(SelectedThemeColorKey) ||
            prefs.contains(DarkModeKey) ||
            prefs.contains(UseMaterialYouKey) ||
            prefs.contains(DynamicThemeKey) ||
            prefs.contains(ThemePaletteStyleKey)
    }

    suspend fun markAnnouncementShown(context: Context) = withContext(Dispatchers.IO) {
        context.dataStore.edit { prefs ->
            prefs[StyledThemeAnnouncementShownKey] = true
        }
    }

    suspend fun selectTheme(context: Context, themeId: String) = withContext(Dispatchers.IO) {
        val resolved = ThemeCatalog.findById(themeId)
        context.dataStore.edit { prefs ->
            prefs[StyledThemeIdKey] = resolved.id
            prefs[StyledThemeMigrationDoneKey] = true
        }
    }

    suspend fun resetThemeAndEffectsToDefault(context: Context) = withContext(Dispatchers.IO) {
        IconUtils.clearCustomAppIcon(context)
        context.dataStore.edit { prefs ->
            prefs[StyledThemeIdKey] = ThemeCatalog.DEFAULT_THEME_ID
            prefs[StyledThemeEffectEnabledKey] = false
            prefs[StyledThemeEffectIntensityKey] = EffectIntensity.MEDIUM.name
            prefs[StyledThemeEffectSpeedKey] = EffectSpeed.NORMAL.name
            prefs[StyledThemeEffectMusicOnlyKey] = false
            prefs[StyledThemeEffectPauseBatteryKey] = true
            prefs[StyledThemeEffectBeatReactKey] = false
            prefs[StyledThemeEffectLowBatteryThresholdKey] = 20
            prefs[StyledThemeMigrationDoneKey] = true
            prefs[StyledThemeAnnouncementShownKey] = true
            prefs[AppVisualStyleKey] = AppVisualStyle.LIQUID_GLASS.name
            prefs[PureBlackKey] = false
            prefs[SoftLightModeKey] = true
            prefs[LogoColorModeKey] = LogoColorMode.FOLLOW_THEME.name
            prefs[CustomAppIconUriKey] = ""
            prefs[CustomLogoColorKey] = 0xFFFFFFFF.toInt()
            prefs[ActiveLauncherIconAliasKey] = LauncherIconAlias.DEFAULT.name
        }
        IconUtils.scheduleLauncherIconAlias(context, LauncherIconAlias.DEFAULT)
    }
}
