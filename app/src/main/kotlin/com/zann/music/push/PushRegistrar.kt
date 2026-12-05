package com.zann.music.push

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.zann.music.BuildConfig
import com.zann.music.data.friends.FriendsApi
import com.zann.music.data.profile.ProfileStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Push instan lewat Firebase Cloud Messaging (FCM), tanpa plugin google-services: Firebase dimulai manual dari
 * BuildConfig (FIREBASE_*). Kalau salah satu kosong, semuanya mati diam-diam dan app tetap memakai sinkron biasa.
 *
 * Alur: token FCM -> [ensureRegistered] mengirimnya ke server (POST /v1/push/register) -> saat ada pesan / permintaan teman,
 * server mengirim push KOSONG -> [VibelysMessagingService] membangunkan app -> AccountSync.sync -> notifikasi tampil
 * lewat SocialNotifier (nama kontak lokal + deep link, tanpa notifikasi ganda).
 */
object PushRegistrar {
    private const val PREFS = "vibelys_push"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var prefs: SharedPreferences? = null
    @Volatile private var started = false

    val enabled: Boolean
        get() = BuildConfig.FIREBASE_PROJECT_ID.isNotBlank() && BuildConfig.FIREBASE_APP_ID.isNotBlank() &&
            BuildConfig.FIREBASE_API_KEY.isNotBlank() && BuildConfig.FIREBASE_SENDER_ID.isNotBlank() &&
            BuildConfig.ANALYTICS_URL.isNotBlank()

    /** Dipanggil dari Application.onCreate (juga saat proses dibangunkan FCM dalam keadaan app mati). */
    @Synchronized
    fun init(context: Context) {
        if (started || !enabled) return
        val app = context.applicationContext
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ok = runCatching {
            if (FirebaseApp.getApps(app).isEmpty()) {
                FirebaseApp.initializeApp(
                    app,
                    FirebaseOptions.Builder()
                        .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                        .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                        .setApiKey(BuildConfig.FIREBASE_API_KEY)
                        .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                        .build(),
                )
            }
            true
        }.getOrDefault(false)
        if (!ok) return
        started = true
        // Token saat ini (HP tanpa Google Play Services -> gagal, push tidak aktif, sinkron biasa tetap jalan).
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> onNewToken(token) }
        }
    }

    /** Token baru dari FCM (pertama kali, atau diganti Google). */
    fun onNewToken(token: String) {
        val p = prefs ?: return
        if (token.isBlank()) return
        if (p.getString("token", null) != token) p.edit().putString("token", token).apply()
        scope.launch { runCatching { ensureRegistered() } }
    }

    /**
     * Kirim token ke server untuk akun yang sedang masuk, sekali per (akun, token). Dipanggil juga dari AccountSync
     * setelah sinkron berhasil, jadi akun baru / ganti akun otomatis terdaftar. Gagal = dicoba lagi pada sinkron berikutnya.
     */
    suspend fun ensureRegistered() {
        val p = prefs ?: return
        if (!started) return
        val token = p.getString("token", null)?.takeIf { it.isNotBlank() } ?: return
        val account = ProfileStore.activeId.value ?: return
        val marker = "sent_$account"
        if (p.getString(marker, null) == token) return
        val ok = FriendsApi.call("push/register") { put("token", token) }?.optBoolean("ok") == true
        if (ok) p.edit().putString(marker, token).apply()
    }
}
