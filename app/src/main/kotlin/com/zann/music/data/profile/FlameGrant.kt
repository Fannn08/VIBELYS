package com.zann.music.data.profile

import org.json.JSONObject

/**
 * API Streak yang diberikan owner: [value] = angka yang tampil, [style] = auto (ikut angka) / orange / blue / purple /
 * gold / rainbow, [label] = tulisan lencana pendek (maks 16 huruf). Datang dari server (grants.flame / profil teman),
 * tidak pernah dikirim balik oleh app, jadi tidak bisa dipalsukan dari sisi pengguna.
 */
data class FlameGrant(
    val value: Int,
    val style: String = STYLE_AUTO,
    val label: String = "",
    val ver: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject().put("v", value).put("s", style).put("l", label).put("ver", ver)

    companion object {
        const val STYLE_AUTO = "auto"
        val STYLES = listOf("auto", "orange", "blue", "purple", "gold", "rainbow")

        /** null kalau tidak ada / nilainya 0 (api padam). */
        fun fromJson(o: JSONObject?): FlameGrant? {
            if (o == null) return null
            val v = o.optInt("v", 0)
            if (v <= 0) return null
            val s = o.optString("s", STYLE_AUTO).takeIf { it in STYLES } ?: STYLE_AUTO
            return FlameGrant(v, s, o.optString("l", "").take(16), o.optInt("ver", 0))
        }
    }
}
