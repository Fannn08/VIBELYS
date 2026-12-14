package com.zann.music.data.settings

import android.content.Context
import android.content.SharedPreferences

enum class DiscordOnlineStatus(val wire: String) { ONLINE("online"), IDLE("idle"), DND("dnd") }
enum class DiscordActivityKind(val wire: Int) { LISTENING(2), PLAYING(0) }

/** Setelan Discord (nama kelas sama seperti VIBELYS 2.1.17 supaya mesin presence bisa dipakai apa adanya). */
data class AppSettings(
    val discordPresence: Boolean = false,
    val discordButtons: Boolean = true,
    val discordShowPaused: Boolean = true,
    val discordLyrics: Boolean = true,
    val discordStatus: DiscordOnlineStatus = DiscordOnlineStatus.ONLINE,
    val discordActivity: DiscordActivityKind = DiscordActivityKind.LISTENING,
    val discordDetails: String = "{name}",
    val discordState: String = "{artist}",
    val discordLargeText: String = "",
    val discordSmallText: String = "",
    val discordLargeImage: com.zann.music.data.discord.PresenceImage = com.zann.music.data.discord.PresenceImage.ARTWORK,
    val discordSmallImage: com.zann.music.data.discord.PresenceImage = com.zann.music.data.discord.PresenceImage.OFF,
    val discordLargeCustom: String = "",
    val discordSmallCustom: String = "",
    val discordButton1Text: String = "",
    val discordButton1Target: com.zann.music.data.discord.PresenceButtonTarget = com.zann.music.data.discord.PresenceButtonTarget.NONE,
    val discordButton2Text: String = "Get VIBELYS",
    val discordButton2Target: com.zann.music.data.discord.PresenceButtonTarget = com.zann.music.data.discord.PresenceButtonTarget.VIBELYS,
    val discordSpinSeconds: Int = 8,
    val discordSpinFps: Int = 25,
)

object SettingsRepository {
    @Volatile var current = AppSettings()
        private set
    private var prefs: SharedPreferences? = null

    private inline fun <reified E : Enum<E>> SharedPreferences.enumOf(key: String, default: E): E =
        enumValues<E>().firstOrNull { it.name == getString(key, null) } ?: default

    fun init(context: Context) {
        val p = context.getSharedPreferences("vibelys_discord_settings", Context.MODE_PRIVATE)
        prefs = p
        val d = AppSettings()
        current = d.copy(
            discordPresence = p.getBoolean("presence", d.discordPresence),
            discordButtons = p.getBoolean("buttons", d.discordButtons),
            discordShowPaused = p.getBoolean("paused", d.discordShowPaused),
            discordLyrics = p.getBoolean("lyrics", d.discordLyrics),
            discordStatus = p.enumOf("status", d.discordStatus),
            discordActivity = p.enumOf("activity", d.discordActivity),
            discordDetails = p.getString("details", d.discordDetails) ?: d.discordDetails,
            discordState = p.getString("state", d.discordState) ?: d.discordState,
            discordLargeText = p.getString("large_text", d.discordLargeText) ?: d.discordLargeText,
            discordSmallText = p.getString("small_text", d.discordSmallText) ?: d.discordSmallText,
            discordLargeImage = p.enumOf("large_image", d.discordLargeImage),
            discordSmallImage = p.enumOf("small_image", d.discordSmallImage),
            discordLargeCustom = p.getString("large_custom", d.discordLargeCustom) ?: d.discordLargeCustom,
            discordSmallCustom = p.getString("small_custom", d.discordSmallCustom) ?: d.discordSmallCustom,
            discordButton1Text = p.getString("b1_text", d.discordButton1Text) ?: d.discordButton1Text,
            discordButton1Target = p.enumOf("b1_target", d.discordButton1Target),
            discordButton2Text = p.getString("b2_text", d.discordButton2Text) ?: d.discordButton2Text,
            discordButton2Target = p.enumOf("b2_target", d.discordButton2Target),
            discordSpinSeconds = p.getInt("spin_seconds", d.discordSpinSeconds).coerceIn(2, 20),
            discordSpinFps = p.getInt("spin_fps", d.discordSpinFps).coerceIn(5, 60),
        )
    }

    fun save(s: AppSettings) {
        current = s
        prefs?.edit()
            ?.putBoolean("presence", s.discordPresence)?.putBoolean("buttons", s.discordButtons)?.putBoolean("paused", s.discordShowPaused)
            ?.putBoolean("lyrics", s.discordLyrics)
            ?.putString("status", s.discordStatus.name)?.putString("activity", s.discordActivity.name)
            ?.putString("details", s.discordDetails)?.putString("state", s.discordState)
            ?.putString("large_text", s.discordLargeText)?.putString("small_text", s.discordSmallText)
            ?.putString("large_image", s.discordLargeImage.name)?.putString("small_image", s.discordSmallImage.name)
            ?.putString("large_custom", s.discordLargeCustom)?.putString("small_custom", s.discordSmallCustom)
            ?.putString("b1_text", s.discordButton1Text)?.putString("b1_target", s.discordButton1Target.name)
            ?.putString("b2_text", s.discordButton2Text)?.putString("b2_target", s.discordButton2Target.name)
            ?.putInt("spin_seconds", s.discordSpinSeconds)?.putInt("spin_fps", s.discordSpinFps)
            ?.apply()
    }
}
