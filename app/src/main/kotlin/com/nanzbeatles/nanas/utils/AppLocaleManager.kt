/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas.utils

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.os.LocaleListCompat
import com.nanzbeatles.innertube.YouTube
import com.nanzbeatles.innertube.models.YouTubeLocale
import com.nanzbeatles.nanas.constants.SYSTEM_DEFAULT
import java.util.Locale

/**
 * Manages application language selection and automatic system-locale detection.
 *
 * Rules:
 * - [LANG_AUTO] ([SYSTEM_DEFAULT]): Detects the device's system language.
 *   Indonesian (`id` / `in`) -> Bahasa Indonesia; any other language -> English.
 * - [LANG_ENGLISH] (`en`): Always English.
 * - [LANG_INDONESIAN] (`id`): Always Bahasa Indonesia.
 */
object AppLocaleManager {
    private const val PREFS_NAME = "app_locale_prefs"
    private const val KEY_APP_LANGUAGE = "app_language"

    const val LANG_AUTO = SYSTEM_DEFAULT
    const val LANG_ENGLISH = "en"
    const val LANG_INDONESIAN = "id"

    /**
     * Reactive language tag (`"id"` or `"en"`) backed by Compose [mutableStateOf] so any Composable
     * calling [localized], [isIndonesianActive], or reading [currentLanguageTag] immediately recomposes
     * when the user switches the language.
     */
    var currentLanguageTag: String by mutableStateOf(
        runCatching {
            val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
            if (lang == "id" || lang == "in") LANG_INDONESIAN else LANG_ENGLISH
        }.getOrDefault(LANG_ENGLISH)
    )
        private set

    fun normalizePreference(raw: String?): String {
        val value = raw?.trim()?.lowercase(Locale.ROOT) ?: return LANG_AUTO
        return when {
            value.isEmpty() || value == SYSTEM_DEFAULT.lowercase(Locale.ROOT) || value == "auto" -> LANG_AUTO
            value == "id" || value == "in" || value.startsWith("id-") || value.startsWith("in-") -> LANG_INDONESIAN
            value == "en" || value.startsWith("en-") -> LANG_ENGLISH
            else -> LANG_AUTO
        }
    }

    /**
     * Reads the device's actual system language (unaffected by in-app [Locale.setDefault]).
     * Returns `"id"` if the device is set to Indonesian, otherwise `"en"`.
     */
    fun getSystemDetectedLanguageCode(): String {
        val sysLocales = Resources.getSystem().configuration.locales
        val primaryLang = if (!sysLocales.isEmpty) {
            sysLocales[0]?.language?.lowercase(Locale.ROOT)
        } else {
            null
        }
        return if (primaryLang == "id" || primaryLang == "in") LANG_INDONESIAN else LANG_ENGLISH
    }

    fun resolveEffectiveLanguageCode(prefValue: String?): String {
        return when (normalizePreference(prefValue)) {
            LANG_INDONESIAN -> LANG_INDONESIAN
            LANG_ENGLISH -> LANG_ENGLISH
            else -> getSystemDetectedLanguageCode()
        }
    }

    fun resolveLocale(prefValue: String?): Locale {
        return if (resolveEffectiveLanguageCode(prefValue) == LANG_INDONESIAN) {
            Locale.Builder().setLanguage("id").setRegion("ID").build()
        } else {
            Locale.ENGLISH
        }
    }

    fun resolveLanguageTag(prefValue: String?): String {
        return if (resolveEffectiveLanguageCode(prefValue) == LANG_INDONESIAN) "id-ID" else "en"
    }

    fun getSavedPreference(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_APP_LANGUAGE, null)
        return normalizePreference(raw)
    }

    fun hasSavedPreference(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.contains(KEY_APP_LANGUAGE)
    }

    fun savePreferenceSync(context: Context, prefValue: String) {
        val normalized = normalizePreference(prefValue)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APP_LANGUAGE, normalized)
            .commit()
    }

    fun getEffectiveLanguageCode(context: Context): String {
        return resolveEffectiveLanguageCode(getSavedPreference(context))
    }

    fun isIndonesianActive(context: Context? = null): Boolean {
        // Read reactive state so Compose tracks language changes automatically
        val reactiveTag = currentLanguageTag
        if (context != null) {
            return getEffectiveLanguageCode(context) == LANG_INDONESIAN
        }
        val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
        return reactiveTag == LANG_INDONESIAN || lang == "id" || lang == "in"
    }

    fun localized(en: String, id: String, context: Context? = null): String {
        return if (isIndonesianActive(context)) id else en
    }

    /**
     * Wraps a base [Context] during `attachBaseContext` so Android loads the correct
     * `values/` (English) or `values-in/` / `values-id/` (Indonesian) resources.
     */
    fun wrapContext(base: Context): Context {
        val pref = getSavedPreference(base)
        val effectiveCode = resolveEffectiveLanguageCode(pref)
        val locale = resolveLocale(pref)
        Locale.setDefault(locale)
        currentLanguageTag = effectiveCode
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    fun applySavedLocale(context: Context) {
        val pref = getSavedPreference(context)
        applyLocaleInternal(context, pref)
    }

    fun setLanguageAndApply(
        context: Context,
        prefValue: String,
        recreateActivity: Boolean = true,
    ) {
        val normalized = normalizePreference(prefValue)
        savePreferenceSync(context, normalized)
        applyLocaleInternal(context, normalized)

        val effectiveCode = resolveEffectiveLanguageCode(normalized)
        YouTube.locale = YouTubeLocale(
            gl = YouTube.locale.gl,
            hl = effectiveCode,
        )

        if (recreateActivity) {
            context.findActivity()?.recreate()
        }
    }

    private fun applyLocaleInternal(context: Context, prefValue: String) {
        val effectiveCode = resolveEffectiveLanguageCode(prefValue)
        val locale = resolveLocale(prefValue)
        val tag = resolveLanguageTag(prefValue)
        Locale.setDefault(locale)
        currentLanguageTag = effectiveCode
        setAppLocale(context, locale)
        context.applicationContext?.let { appCtx ->
            if (appCtx !== context) {
                setAppLocale(appCtx, locale)
            }
        }
        try {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        } catch (_: Throwable) {
            // Safe fallback on non-AppCompat contexts
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
