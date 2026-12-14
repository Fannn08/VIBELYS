package com.zann.music.feature.vsocial

import android.util.Log
import com.zann.music.AppGraph
import com.zann.music.feature.profile.ProfilePrefs
import com.zann.music.feature.social.SocialIdentity
import com.zann.music.feature.you.Streak
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Mengirim statistik dengar (waktu total, lagu, streak, rekor, waktu 30 hari) ke profil VIBELYS lewat /v1/sync, supaya
 * ubin statistik di profil terisi dan terlihat teman. Dari data aplikasi sendiri, paling sering tiap 6 jam, dan
 * data yang sama tidak dikirim lagi. Hanya saat sudah masuk. Mati kalau "Tampilkan statistik di profil" dimatikan.
 * Hanya akun pemilik data HP ini ([VsStatsScope]) yang mengirim angka; akun lain mengirim "tidak ada statistik".
 */
internal object VsStatsSync {
    private const val TAG = "VibelysStats"
    private const val EVERY_MS = 6 * 60 * 60_000L
    private const val MONTH_MS = 30 * 24 * 60 * 60_000L

    @Volatile private var started = false
    @Volatile private var lastHash = 0
    @Volatile private var lastAt = 0L

    fun start(graph: AppGraph) {
        if (started) return
        started = true
        graph.scope.launch(Dispatchers.IO) {
            delay(25_000)
            while (true) {
                try { run(graph) } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w(TAG, "stats not sent: ${e.javaClass.simpleName}") }
                delay(30 * 60_000L)
            }
        }
    }

    private suspend fun run(graph: AppGraph) {
        val username = SocialIdentity.current(graph.app)?.username ?: return
        val now = System.currentTimeMillis()
        val share = graph.prefs.now(ProfilePrefs.ShareStats)
        // statistik HP hanya untuk akun pemiliknya; akun lain mengirim null (juga membersihkan angka yang dulu salah terkirim)
        val mine = VsStatsScope.owns(graph.app, username)
        val stats: JSONObject? = if (!share || !mine) null else withContext(Dispatchers.IO) {
            val dao = graph.db.ytYou()
            val streak = withTimeoutOrNull(10_000) { Streak.state.filterNotNull().first() }
            JSONObject()
                .put("time_ms", dao.playedMsSince(0L))
                .put("month_ms", dao.playedMsSince(now - MONTH_MS))
                .put("songs", dao.playCount().first())
                .put("streak", streak?.count ?: 0)
                .put("best", streak?.longest ?: 0)
        }
        val hash = (username.lowercase() + "|" + (stats?.toString() ?: "hidden")).hashCode()
        if (hash == lastHash && now - lastAt < EVERY_MS) return
        val ok = VsApi.patchProfile(graph.app) { put("stats", stats ?: JSONObject.NULL) }
        if (ok) { lastHash = hash; lastAt = now }
    }
}
