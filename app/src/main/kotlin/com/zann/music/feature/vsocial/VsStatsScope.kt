package com.zann.music.feature.vsocial

import android.content.Context

/**
 * Pustaka, riwayat, dan statistik dengar di HP ini dipakai bersama semua akun (satu database). Supaya statistik satu
 * akun tidak ikut terkirim ke profil akun lain, statistik HP hanya dihitung untuk SATU akun, pemilik data HP ini:
 * akun pertama yang memintanya. Akun lain tidak mengirim statistik dan profilnya tidak menampilkan angka HP.
 * Pemilik bisa dipindah lewat [claim] (Edit profil).
 */
internal object VsStatsScope {
    private const val PREFS = "vibelys_stats_scope"
    private const val OWNER = "owner"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Username (huruf kecil) pemilik statistik HP ini; null = belum ada. */
    fun owner(context: Context): String? = prefs(context).getString(OWNER, null)

    /** Benarkah statistik HP ini milik [username]? Akun pertama yang bertanya menjadi pemiliknya. */
    @Synchronized
    fun owns(context: Context, username: String?): Boolean {
        if (username.isNullOrBlank()) return false
        val p = prefs(context)
        val current = p.getString(OWNER, null)
        if (current == null) {
            p.edit().putString(OWNER, username.lowercase()).apply()
            return true
        }
        return current.equals(username, ignoreCase = true)
    }

    @Synchronized
    fun claim(context: Context, username: String) {
        prefs(context).edit().putString(OWNER, username.lowercase()).apply()
    }
}
