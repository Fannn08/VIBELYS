package com.zann.zlys.scrobble

import androidx.datastore.preferences.core.Preferences
import com.zann.zlys.BuildConfig
import com.zann.zlys.constants.EnableLastFMScrobblingKey
import com.zann.zlys.constants.EnableLibreFmScrobblingKey
import com.zann.zlys.constants.EnableListenBrainzScrobblingKey
import com.zann.zlys.constants.LastFMSessionKey
import com.zann.zlys.constants.LastFMUsernameKey
import com.zann.zlys.constants.LibreFmSessionKey
import com.zann.zlys.constants.LibreFmUsernameKey
import com.zann.zlys.constants.ListenBrainzTokenKey
import com.zann.zlys.constants.ListenBrainzUsernameKey
import com.music.lastfm.Audioscrobbler

// the services zlys scrobbles to, each carrying its settings keys, profile links and api client
enum class ScrobbleSite(
    val label: String,
    val sessionKey: Preferences.Key<String>,
    val usernameKey: Preferences.Key<String>,
    val enabledKey: Preferences.Key<Boolean>,
    val authMode: ScrobbleAuthMode,
    private val profilePage: String,
    val signUpUrl: String,
    val tokenUrl: String?,
    val backend: ScrobbleBackend,
) {
    LASTFM(
        label = "Last.fm",
        sessionKey = LastFMSessionKey,
        usernameKey = LastFMUsernameKey,
        enabledKey = EnableLastFMScrobblingKey,
        authMode = ScrobbleAuthMode.PASSWORD,
        profilePage = "https://www.last.fm/user/",
        signUpUrl = "https://www.last.fm/join",
        tokenUrl = null,
        backend = AudioscrobblerBackend(
            Audioscrobbler(
                apiRoot = "https://ws.audioscrobbler.com/2.0/",
                apiKey = BuildConfig.LASTFM_API_KEY,
                secret = BuildConfig.LASTFM_SECRET,
            ),
        ),
    ),
    LIBREFM(
        label = "Libre.fm",
        sessionKey = LibreFmSessionKey,
        usernameKey = LibreFmUsernameKey,
        enabledKey = EnableLibreFmScrobblingKey,
        authMode = ScrobbleAuthMode.PASSWORD,
        profilePage = "https://libre.fm/user/",
        signUpUrl = "https://libre.fm/register.php",
        tokenUrl = null,
        backend = AudioscrobblerBackend(
            Audioscrobbler(
                apiRoot = "https://libre.fm/2.0/",
                apiKey = BuildConfig.LIBREFM_API_KEY,
                secret = BuildConfig.LIBREFM_SECRET,
                signsInWithToken = true,
            ),
        ),
    ),
    LISTENBRAINZ(
        label = "ListenBrainz",
        sessionKey = ListenBrainzTokenKey,
        usernameKey = ListenBrainzUsernameKey,
        enabledKey = EnableListenBrainzScrobblingKey,
        authMode = ScrobbleAuthMode.TOKEN,
        profilePage = "https://listenbrainz.org/user/",
        signUpUrl = "https://listenbrainz.org/login/",
        tokenUrl = "https://listenbrainz.org/settings/",
        backend = ListenBrainzClient(),
    );

    fun profileUrl(username: String) = profilePage + username
}
