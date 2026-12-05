package com.zann.music.data.contacts

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.zann.music.data.profile.ProfileStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Nama kontak buatan sendiri (seperti "ubah nama kontak" di WhatsApp).
 *
 * 100% LOKAL: tersimpan di HP ini saja (SharedPreferences), per akun VIBELYS yang sedang masuk, dan TIDAK PERNAH dikirim
 * ke server. Username / nama asli akun orang lain tidak berubah dan tetap terlihat oleh semua orang seperti biasa.
 * Ganti akun di HP yang sama = daftar nama kontaknya ikut berganti.
 */
object ContactNames {
    private const val PREFS = "vibelys_contact_names"
    const val MAX_LEN = 30

    private var prefs: SharedPreferences? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _names = MutableStateFlow<Map<String, String>>(emptyMap())

    /** username (huruf kecil) -> nama kontak, untuk akun aktif. Dipakai Compose supaya layar ikut berubah seketika. */
    val names: StateFlow<Map<String, String>> = _names.asStateFlow()

    private fun prefix(accountId: String) = "n_${accountId}_"

    /** Dipanggil dari Application.onCreate setelah ProfileStore.init. */
    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        scope.launch { ProfileStore.activeId.collect { reload(it) } }
    }

    private fun reload(accountId: String?) {
        val p = prefs
        if (p == null || accountId == null) { _names.value = emptyMap(); return }
        val pre = prefix(accountId)
        _names.value = p.all.entries
            .filter { it.key.startsWith(pre) && it.value is String }
            .associate { it.key.removePrefix(pre) to (it.value as String) }
    }

    /** Nama kontak untuk [username], atau null kalau belum pernah diganti. */
    fun nickname(username: String): String? = _names.value[username.lowercase()]

    /** Nama yang ditampilkan: nama kontak kalau ada, kalau tidak username aslinya. Aman dipanggil dari mana saja (mis. notifikasi). */
    fun display(username: String): String = nickname(username) ?: username

    /**
     * Simpan nama kontak untuk [username]. [name] kosong / null = kembalikan ke nama asli.
     * Mengembalikan false kalau tidak ada akun aktif.
     */
    @Synchronized
    fun set(username: String, name: String?): Boolean {
        val p = prefs ?: return false
        val id = ProfileStore.activeId.value ?: return false
        val key = prefix(id) + username.lowercase()
        val clean = name?.trim()?.replace(Regex("\\s+"), " ")?.take(MAX_LEN).orEmpty()
        if (clean.isEmpty() || clean.equals(username, ignoreCase = false)) {
            p.edit().remove(key).apply()
            _names.value = _names.value - username.lowercase()
        } else {
            p.edit().putString(key, clean).apply()
            _names.value = _names.value + (username.lowercase() to clean)
        }
        return true
    }
}

/** Nama kontak (atau username asli) untuk dipakai di Compose; otomatis ikut berubah saat nama kontak diganti. */
@Composable
fun rememberContactName(username: String): String {
    val map by ContactNames.names.collectAsState()
    return map[username.lowercase()] ?: username
}
