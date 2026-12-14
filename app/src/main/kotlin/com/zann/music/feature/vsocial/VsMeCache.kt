package com.zann.music.feature.vsocial

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Salinan profil sendiri di HP (seperti 2.1.19): kartu di tab Kamu dan halaman profil langsung tampil tanpa menunggu
 * server, dan tetap tampil saat offline. Diperbarui setiap profil sendiri berhasil dimuat. Tidak berisi token.
 */
internal object VsMeCache {
    private const val PREFS = "vs_me_cache"
    private const val KEY = "profile"

    private val flow = MutableStateFlow<VsProfile?>(null)

    @Volatile private var loaded = false

    fun state(context: Context): StateFlow<VsProfile?> {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val text = prefs(context).getString(KEY, null)
                    flow.value = text?.let { runCatching { VsApi.parseProfile(JSONObject(it)) }.getOrNull() }
                    loaded = true
                }
            }
        }
        return flow
    }

    fun read(context: Context): VsProfile? = state(context).value

    /** [response] = jawaban utuh /v1/friends/profile untuk akun sendiri. */
    fun put(context: Context, response: JSONObject) {
        // "sedang didengar" cepat basi, jadi tidak ikut disimpan
        val copy = JSONObject(response.toString()).apply { remove("listening") }
        val parsed = VsApi.parseProfile(copy) ?: return
        synchronized(this) {
            prefs(context).edit().putString(KEY, copy.toString()).apply()
            flow.value = parsed
            loaded = true
        }
    }

    /**
     * Terapkan hiasan [look] ke salinan profil sendiri SEKETIKA (tanpa menunggu server): semua layar yang membaca
     * [state] (kartu tab Kamu, halaman profil, Edit profil) langsung berubah. Tidak melakukan apa-apa kalau belum
     * ada salinan profil (tab Kamu lalu mengambilnya dari server dan [VsApi.profile] menimpa hiasannya dengan
     * pilihan yang belum terkirim).
     */
    fun patchLook(context: Context, look: VsLook) {
        synchronized(this) {
            val text = prefs(context).getString(KEY, null)
            val root = text?.let { runCatching { JSONObject(it) }.getOrNull() }
            val profile = root?.optJSONObject("profile")
            if (root != null && profile != null) {
                look.writeInto(profile)
                root.optJSONObject("pub")?.put("cfx", look.fx.key)
                prefs(context).edit().putString(KEY, root.toString()).apply()
                VsApi.parseProfile(root)?.let { flow.value = it; loaded = true; return }
            }
            val current = flow.value ?: return
            flow.value = current.copy(user = current.user.withLook(look), coverFx = look.fx)
        }
    }

    fun clear(context: Context) {
        synchronized(this) {
            prefs(context).edit().clear().apply()
            flow.value = null
            loaded = true
        }
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
