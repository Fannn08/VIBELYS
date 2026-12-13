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

    /** Langsung pasang hiasan baru ke salinan di HP, tanpa menunggu server. */
    fun applyLook(context: Context, effect: String, frame: String, fx: String, cover: String) {
        synchronized(this) {
            val text = prefs(context).getString(KEY, null) ?: return
            val o = runCatching { JSONObject(text) }.getOrNull() ?: return
            o.optJSONObject("profile")?.put("effect", effect)?.put("frm", frame)?.put("fx", fx)?.put("cvr", cover) ?: return
            put(context, o)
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
