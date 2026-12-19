package com.zann.music.data.discord

import android.util.Log
import com.zann.music.data.settings.AppSettings
import com.zann.music.data.settings.SettingsRepository
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

/** What is playing, as the playback service sees it. Times are epoch milliseconds. */
data class PresenceTrack(
    val title: String,
    val artist: String,
    val startedAt: Long,
    val endsAt: Long,
    val album: String = "",
    val artworkUrl: String? = null,
    val artistArtworkUrl: String? = null,
    /** The first artist's YouTube Music id; the artist's photo is looked up from it when no [artistArtworkUrl] is given. */
    val artistId: String? = null,
    val youtubeId: String? = null,
    val paused: Boolean = false,
    /** Current synced lyric line; shown as the activity state when the lyrics option is on. */
    val lyric: String? = null,
    /** The track's SoundCloud page when it plays straight from SoundCloud; used by the "song" button. */
    val soundCloudUrl: String? = null,
)

enum class DiscordStatus { OFF, CONNECTING, CONNECTED, AUTH_FAILED, ERROR }

/**
 * Discord Rich Presence over the gateway, ported from YumaPlayer / ArchiveTune's DiscordSocialPresenceClient
 * and DiscordRPC (GPL-3.0). VYORA identifies with the OAuth2 bearer token from [DiscordAccount] (scope
 * `sdk.social_layer_presence`) and sends op 3 presence updates carrying the song title, artist, album art
 * (registered through the application's external-assets endpoint), playback timestamps and buttons.
 */
object DiscordPresence {
    private const val TAG = "VIBELYS-Discord"
    private const val APP_NAME = "VIBELYS"
    private const val GATEWAY = "wss://gateway.discord.gg/?v=9&encoding=json"
    private const val API = "https://discord.com/api/v10"
    private const val SEND_DELAY_MS = 1_200L
    /** Discord drops/closes sessions that send more than 5 presence updates per 20 s, so keep a gap between sends. */
    private const val MIN_SEND_INTERVAL_MS = 4_050L
    /** Jeda singkat untuk pergantian baris lirik, supaya terasa real-time. */
    private const val LYRIC_DELAY_MS = 120L
    /** After playback stops the session stays online (activity cleared) this long, so Discord never flaps offline between songs or on pause. */
    private const val IDLE_KEEP_MS = 10 * 60_000L
    private const val DEFAULT_STATE = "{artist}"
    private const val GET_VYORA_URL = "https://github.com/Fannn08/VIBELYS"
    private val NON_RESUMABLE = setOf(4004, 4010, 4011, 4012, 4013, 4014)

    private val CAPABILITIES = (1 shl 4) or (1 shl 5) or (1 shl 12) or (1 shl 16)
    private val INTENTS = (1 shl 12) or (1 shl 18) or (1 shl 19) or (1 shl 22) or (1 shl 23) or
        (1 shl 27) or (1 shl 28) or (1 shl 29)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val assetCache = ConcurrentHashMap<String, String>()

    // Pictures that have to be made or put on a web host first (a photo from the phone, the rotating artwork).
    // They are made in the background; when one is up, [nudge] sends the status again so it shows.
    private val uploads by lazy { UploadedPictures(DiscordAccount.context(), scope, ::nudge) }
    private val spinning by lazy {
        SpinningArtwork(scope, ::nudge) { source, size -> loadLocalPicture(DiscordAccount.context(), source, size) }
    }
    // The artist's photo for the playing song, looked up in the background (saved artists first, then YouTube Music).
    private val artistPhotos by lazy { ArtistPhotos(DiscordAccount.context(), scope, ::nudge) }

    private fun nudge() {
        synchronized(lock) {
            sentKey = null
            if (socket != null && ready && wanted != null) scheduleSendLocked()
        }
    }

    private var socket: WebSocket? = null
    private var connectJob: Job? = null
    private var heartbeatJob: Job? = null
    private var sendJob: Job? = null
    private var reconnectJob: Job? = null
    private var idleJob: Job? = null
    private var sequence: Int? = null
    private var ready = false
    private var acked = true
    private var attempts = 0
    private var token: String? = null
    private var wanted: PresenceTrack? = null
    private var lastTrack: PresenceTrack? = null
    private var sentKey: String? = null
    private var lastSendAt = 0L
    private var sendPending = false

    private val _status = MutableStateFlow(DiscordStatus.OFF)
    val status: StateFlow<DiscordStatus> = _status.asStateFlow()

    private val enabled: Boolean
        get() = SettingsRepository.current.discordPresence && DiscordAccount.user.value != null

    @Volatile private var lyricLine: String? = null

    /** Baris lirik yang sedang dinyanyikan (null = tidak ada). Murah dipanggil tiap frame; hanya kirim saat baris berganti. */
    fun setLyric(line: String?) {
        val clean = line?.trim()?.takeIf { it.isNotEmpty() }
        if (clean == lyricLine) return
        synchronized(lock) {
            lyricLine = clean
            lastTrack = lastTrack?.copy(lyric = clean)
            val w = wanted ?: return
            wanted = w.copy(lyric = clean)
            if (enabled && socket != null && ready) scheduleSendLocked(fast = true)
        }
    }

    fun update(track: PresenceTrack?) {
        synchronized(lock) {
            if (track == null || track.title != lastTrack?.title) lyricLine = null
            @Suppress("NAME_SHADOWING")
            val track = track?.copy(lyric = lyricLine)
            lastTrack = track
            val shown = track?.takeIf { !it.paused || SettingsRepository.current.discordShowPaused }
            wanted = shown
            if (!enabled) {
                disconnectLocked()
                return
            }
            if (shown != null) {
                idleJob?.cancel()
                idleJob = null
                if (socket == null && connectJob?.isActive != true) connectLocked()
                scheduleSendLocked()
            } else {
                clearNowLocked()
            }
        }
    }

    /**
     * Playback stopped: wipe the activity right away (no debounce), then drop the gateway session so
     * Discord can never keep a stale status. If the socket is not ready there is nothing to wipe.
     */
    private fun clearNowLocked() {
        sendJob?.cancel()
        sendPending = false
        idleJob?.cancel()
        idleJob = null
        if (socket == null || !ready) {
            disconnectLocked()
            return
        }
        // Wipe the activity right away, but keep the session (status stays online) for a while.
        sendJob = scope.launch { sendPresence(force = true) }
        idleJob = scope.launch {
            delay(IDLE_KEEP_MS)
            synchronized(lock) { if (wanted == null) disconnectLocked() }
        }
    }

    /** Re-sends the last reported track, e.g. after sign-in or a Discord setting changed. */
    fun refresh() {
        synchronized(lock) { sentKey = null }
        update(lastTrack)
    }

    fun stop() {
        synchronized(lock) {
            wanted = null
            disconnectLocked()
        }
    }

    private fun connectLocked() {
        reconnectJob?.cancel()
        reconnectJob = null
        _status.value = DiscordStatus.CONNECTING
        connectJob = scope.launch {
            val access = DiscordAccount.accessToken()
            synchronized(lock) {
                connectJob = null
                if (!enabled) return@launch
                if (access == null) {
                    _status.value = DiscordStatus.AUTH_FAILED
                    return@launch
                }
                token = access
                ready = false
                sequence = null
                sentKey = null
                val request = Request.Builder().url(GATEWAY).header("User-Agent", "Discord Embedded/1.9.15780").build()
                socket = DiscordAccount.client.newWebSocket(request, Listener("Bearer $access"))
            }
        }
    }

    private fun disconnectLocked() {
        connectJob?.cancel()
        heartbeatJob?.cancel()
        sendJob?.cancel()
        sendPending = false
        reconnectJob?.cancel()
        idleJob?.cancel()
        connectJob = null
        heartbeatJob = null
        sendJob = null
        reconnectJob = null
        idleJob = null
        socket?.close(1000, null)
        socket = null
        ready = false
        sentKey = null
        attempts = 0
        if (_status.value != DiscordStatus.AUTH_FAILED || !enabled) _status.value = DiscordStatus.OFF
    }

    private fun scheduleSendLocked(fast: Boolean = false) {
        // A send already waiting will read the newest track when it fires, so never restart it (lyric lines
        // change faster than the delay and would otherwise starve the update).
        if (sendPending) return
        sendPending = true
        sendJob?.cancel()
        sendJob = scope.launch {
            val wait = synchronized(lock) {
                (lastSendAt + MIN_SEND_INTERVAL_MS - System.currentTimeMillis()).coerceAtLeast(if (fast) LYRIC_DELAY_MS else SEND_DELAY_MS)
            }
            delay(wait)
            synchronized(lock) { sendPending = false }
            sendPresence()
        }
    }

    private suspend fun sendPresence(force: Boolean = false) {
        val (track, access) = synchronized(lock) {
            if (socket == null || !ready) return
            wanted to token
        }
        val settings = SettingsRepository.current
        val key = track?.let { "$it|${discordKey(settings)}" } ?: "none"
        if (!force && key == synchronized(lock) { sentKey }) return
        val activities = JSONArray()
        if (track != null) {
            // the artist's photo is looked up in the background; until it is found the fallbacks in [pictureFor] show,
            // and [nudge] sends the status again once it is there
            val withArtist =
                if ((settings.discordLargeImage.usesArtist || settings.discordSmallImage.usesArtist) && track.artistArtworkUrl.isNullOrBlank()) {
                    track.copy(artistArtworkUrl = artistPhotos.urlFor(track.artistId))
                } else {
                    track
                }
            val large = access?.let { pictureFor(settings.discordLargeImage, withArtist, settings, large = true, access = it) }
            val small = access?.let { pictureFor(settings.discordSmallImage, withArtist, settings, large = false, access = it) }
            activities.put(activity(withArtist, settings, DiscordAccount.applicationId, large, small))
        }
        val payload = JSONObject().put("op", 3).put(
            "d",
            JSONObject()
                .put("since", JSONObject.NULL)
                .put("activities", activities)
                .put("status", settings.discordStatus.wire)
                .put("afk", false),
        )
        synchronized(lock) {
            val ws = socket ?: return
            if (!ready) return
            if (ws.send(payload.toString())) {
                sentKey = key
                lastSendAt = System.currentTimeMillis()
            }
        }
    }

    /** Everything in the settings that changes what the status looks like, so a change sends it again. */
    private fun discordKey(s: AppSettings): String = listOf(
        s.discordButtons, s.discordStatus, s.discordActivity, s.discordLyrics,
        s.discordDetails, s.discordState, s.discordLargeText, s.discordSmallText,
        s.discordLargeImage, s.discordSmallImage, s.discordLargeCustom, s.discordSmallCustom,
        s.discordButton1Text, s.discordButton1Target, s.discordButton2Text, s.discordButton2Target,
        s.discordSpinSeconds, s.discordSpinFps,
    ).joinToString("|")

    /**
     * The Discord picture for one slot, as the gateway accepts it. What the person chose in the settings decides:
     * the song's artwork, the artist's, the app logo, their own photo, or the artwork turning round. A picture that
     * is not on the web yet is made in the background and the logo stands in until it is up.
     */
    private fun pictureFor(
        source: PresenceImage,
        track: PresenceTrack,
        settings: AppSettings,
        large: Boolean,
        access: String,
    ): String? {
        if (source == PresenceImage.OFF) return null
        val artwork = track.artworkUrl?.takeIf { it.isNotBlank() }?.let { PresenceImages.sized(it) }
        val artist = track.artistArtworkUrl?.takeIf { it.isNotBlank() }?.let { PresenceImages.sized(it) }
        val custom = (if (large) settings.discordLargeCustom else settings.discordSmallCustom).takeIf { it.isNotBlank() }
        val spin = SpinStyle(settings.discordSpinSeconds, settings.discordSpinFps)
        // a web picture as it is, anything on the phone as one to put on a host first
        fun still(url: String?): String? = when {
            url == null -> null
            PresenceImages.isWebImage(url) -> url
            else -> uploads.urlFor(url)
        }
        val chosen = when (source) {
            PresenceImage.OFF -> null
            PresenceImage.ARTWORK -> still(artwork)
            // the artist's own photo only: a missing photo must not pass the song's cover off as the artist
            PresenceImage.ARTIST -> still(artist)
            PresenceImage.APP_LOGO -> PresenceImages.LogoUrl
            PresenceImage.CUSTOM -> still(custom)
            PresenceImage.SPINNING_ARTWORK -> artwork?.let { spinning.urlFor(it, spin) ?: still(it) }
            PresenceImage.SPINNING_ARTIST -> artist?.let { spinning.urlFor(it, spin) ?: still(it) }
        }
        // What stands in while the chosen picture is not up (or Discord refused it): the big picture falls back to the
        // song's cover and then the logo, so it never goes blank; the small one falls back to the logo.
        val candidates = buildList<String?> {
            add(chosen)
            if (large) add(still(artwork))
            add(PresenceImages.LogoUrl)
        }.filterNotNull().distinct()
        for (candidate in candidates) resolveImage(access, candidate)?.let { return it }
        return null
    }

    /** Builds the activity: title / artist (or the person's own lines), a picture, timestamps and buttons. */
    internal fun activity(
        track: PresenceTrack,
        settings: AppSettings = AppSettings(),
        applicationId: String = DiscordAccount.applicationId,
        largeImage: String? = null,
        smallImage: String? = null,
    ): JSONObject {
        val artist = track.artist.ifBlank { APP_NAME }
        val lyric = track.lyric?.trim()?.takeIf { settings.discordLyrics && it.isNotEmpty() && !track.paused }
        val details = PresenceText.line(settings.discordDetails, track.title, track.artist, track.album)
        val customState = settings.discordState != DEFAULT_STATE
        val stateLine = PresenceText.line(settings.discordState, track.title, artist, track.album)
        // The activity name is the app, shown once ("Listening to VIBELYS"). With the default lines the song title
        // lives only in `details`, so nothing else in the card repeats it.
        val state: String? = when {
            lyric != null -> lyric
            customState -> stateLine
            else -> artist
        }?.takeIf { customState || !it.equals(track.title.trim(), ignoreCase = true) } ?: if (customState) null else artist
        val json = JSONObject()
            .put("name", APP_NAME)
            .put("type", settings.discordActivity.wire)
            .put("application_id", applicationId)
            .put("platform", "android")
        details?.let { json.put("details", it) }
        state?.let { json.put("state", fit(it)) }
        val timestamps = JSONObject()
        if (!track.paused) {
            timestamps.put("start", track.startedAt)
            if (track.endsAt > track.startedAt) timestamps.put("end", track.endsAt)
        }
        if (timestamps.length() > 0) json.put("timestamps", timestamps)

        val assets = JSONObject()
        largeImage?.let { assets.put("large_image", it) }
        val albumText = track.album.trim().takeIf { it.isNotEmpty() && !it.equals(track.title.trim(), ignoreCase = true) }
        val largeText = PresenceText.line(settings.discordLargeText, track.title, track.artist, track.album) ?: albumText?.let { fit(it) }
        largeText?.let { assets.put("large_text", it) }
        val smallText = PresenceText.line(settings.discordSmallText, track.title, track.artist, track.album)
        if (track.paused) {
            assets.put("small_text", "Paused")
            (smallImage ?: largeImage)?.let { assets.put("small_image", it) }
        } else if (smallImage != null) {
            assets.put("small_image", smallImage)
            assets.put("small_text", smallText ?: fit(artist))
        }
        json.put("assets", assets)

        if (settings.discordButtons) {
            val labels = JSONArray()
            val urls = JSONArray()
            listOf(
                settings.discordButton1Text to settings.discordButton1Target,
                settings.discordButton2Text to settings.discordButton2Target,
            ).forEach { (text, target) ->
                val url = buttonUrl(target, track) ?: return@forEach
                val label = PresenceText.fill(text, track.title, track.artist, track.album).trim()
                    .ifEmpty { defaultButtonText(target) }.take(32)
                labels.put(label)
                urls.put(url)
            }
            if (labels.length() > 0) {
                json.put("buttons", labels)
                json.put("metadata", JSONObject().put("button_urls", urls))
            }
        }
        return json
    }

    /** Where a button goes: this song on YouTube Music or SoundCloud, or the app's own page. */
    private fun buttonUrl(target: PresenceButtonTarget, track: PresenceTrack): String? = when (target) {
        PresenceButtonTarget.NONE -> null
        PresenceButtonTarget.VIBELYS -> GET_VYORA_URL
        PresenceButtonTarget.SONG -> track.soundCloudUrl
            ?: track.youtubeId?.let { "https://music.youtube.com/watch?v=$it" }
    }

    private fun defaultButtonText(target: PresenceButtonTarget) = when (target) {
        PresenceButtonTarget.SONG -> "Listen to this song"
        else -> "Get VIBELYS"
    }

    private fun fit(text: String): String = text.trim().take(128).padEnd(2, ' ')

    /** Turns an artwork URL into something the gateway accepts (`mp:` asset path), with a cache. */
    private fun resolveImage(access: String, url: String?): String? {
        if (url.isNullOrBlank()) return null
        directImage(url)?.let { return it }
        if (!url.startsWith("http")) return null
        assetCache[url]?.let { return "mp:$it" }
        return runCatching {
            val body = JSONObject().put("urls", JSONArray().put(url)).toString()
                .toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url("$API/applications/${DiscordAccount.applicationId}/external-assets")
                .header("Authorization", "Bearer $access")
                .post(body)
                .build()
            DiscordAccount.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val arr = JSONArray(response.body?.string().orEmpty())
                arr.optJSONObject(0)?.optString("external_asset_path")?.takeIf { it.isNotBlank() }
            }
        }.onFailure { Log.w(TAG, "external-assets failed", it) }
            .getOrNull()
            ?.also { assetCache[url] = it }
            ?.let { "mp:$it" }
    }

    /** Images that need no registration: snowflakes, mp: paths and Discord's own CDN. */
    internal fun directImage(image: String): String? {
        if (image.matches(Regex("[0-9]{17,20}"))) return image
        if (listOf("mp:", "youtube:", "spotify:").any { image.startsWith(it) }) return image
        if (image.startsWith("external/")) return "mp:$image"
        val host = runCatching { URI(image).host }.getOrNull() ?: return null
        if (host == "cdn.discordapp.com" || host == "media.discordapp.net") {
            return "mp:" + image.substringAfter("$host/")
        }
        return null
    }

    private fun scheduleReconnectLocked() {
        socket = null
        ready = false
        heartbeatJob?.cancel()
        heartbeatJob = null
        if (!enabled || wanted == null) {
            _status.value = DiscordStatus.OFF
            return
        }
        if (reconnectJob?.isActive == true) return
        _status.value = DiscordStatus.ERROR
        val wait = (2_000L shl attempts.coerceAtMost(5)).coerceAtMost(30_000L)
        attempts++
        reconnectJob = scope.launch {
            delay(wait)
            synchronized(lock) {
                reconnectJob = null
                if (socket == null && enabled && wanted != null) connectLocked()
            }
        }
    }

    private class Listener(private val bearer: String) : WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, text: String) {
            val json = runCatching { JSONObject(text) }.getOrNull() ?: return
            var sendNow = false
            synchronized(lock) {
                if (webSocket !== socket) return
                if (!json.isNull("s")) sequence = json.optInt("s")
                when (json.optInt("op", -1)) {
                    10 -> {
                        val interval = json.optJSONObject("d")?.optLong("heartbeat_interval") ?: 41_250L
                        startHeartbeatLocked(webSocket, interval)
                        webSocket.send(identify(bearer).toString())
                    }
                    11 -> acked = true
                    1 -> webSocket.send(heartbeat().toString())
                    0 -> if (json.optString("t") == "READY") {
                        ready = true
                        attempts = 0
                        sentKey = null
                        _status.value = DiscordStatus.CONNECTED
                        sendNow = true
                    }
                    7, 9 -> {
                        webSocket.close(4000, null)
                        scheduleReconnectLocked()
                    }
                }
            }
            if (sendNow) scope.launch { sendPresence() }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, null)
            closed(webSocket, code)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = closed(webSocket, code)

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Log.w(TAG, "Gateway failure", t)
            closed(webSocket, -1)
        }

        private fun closed(webSocket: WebSocket, code: Int) {
            synchronized(lock) {
                if (webSocket !== socket) return
                if (code in NON_RESUMABLE) {
                    socket = null
                    ready = false
                    heartbeatJob?.cancel()
                    if (code == 4004) DiscordAccount.invalidate()
                    _status.value = DiscordStatus.AUTH_FAILED
                    return
                }
                scheduleReconnectLocked()
            }
        }
    }

    private fun startHeartbeatLocked(webSocket: WebSocket, interval: Long) {
        heartbeatJob?.cancel()
        acked = true
        heartbeatJob = scope.launch {
            delay((interval * Math.random()).toLong())
            while (isActive) {
                synchronized(lock) {
                    if (webSocket !== socket) return@launch
                    if (!acked) {
                        webSocket.cancel()
                        scheduleReconnectLocked()
                        return@launch
                    }
                    acked = false
                    webSocket.send(heartbeat().toString())
                }
                delay(interval)
            }
        }
    }

    private fun heartbeat(): JSONObject = JSONObject().put("op", 1).put("d", sequence ?: JSONObject.NULL)

    internal fun identify(bearer: String): JSONObject = JSONObject()
        .put("op", 2)
        .put(
            "d",
            JSONObject()
                .put("token", bearer)
                .put("capabilities", CAPABILITIES)
                .put("intents", INTENTS)
                .put(
                    "properties",
                    JSONObject()
                        .put("os", "Android")
                        .put("browser", "VIBELYS")
                        .put("device", "Android")
                        .put("browser_user_agent", "VIBELYS")
                        .put("browser_version", "1.0")
                        .put("client_version", "1.0")
                        .put("client_build_number", 1)
                        .put("native_build_number", 1)
                        .put("release_channel", "unknown"),
                ),
        )
}
