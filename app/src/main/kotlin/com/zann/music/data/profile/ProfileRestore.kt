package com.zann.music.data.profile

import android.content.Context
import android.content.SharedPreferences
import com.zann.music.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File

/**
 * Memulihkan profil dari server setelah masuk di HP baru / instal ulang: bio, sampul pilihan, lagu favorit,
 * pin badge, efek yang dipilih, privasi, foto profil, dan sampul. Dipanggil dari [AccountSync.sync] (thread IO).
 * Selama pemulihan belum selesai, sinkron TIDAK mengirim profil lokal (yang masih kosong) supaya data di server tidak tertimpa.
 */
internal object ProfileRestore {
    private val JSON = "application/json; charset=utf-8".toMediaType()

    /** true = selesai (termasuk "server tidak punya data"); false = gagal tersambung, coba lagi nanti. */
    fun run(ctx: Context, p: SharedPreferences, id: String, username: String, secret: String, client: OkHttpClient): Boolean {
        val base = BuildConfig.ANALYTICS_URL.trimEnd('/')
        val body = JSONObject().put("u", username).put("s", secret)
        val text = runCatching {
            val req = Request.Builder().url("$base/v1/profile/mine").header("x-zann-key", BuildConfig.ANALYTICS_KEY)
                .post(body.toString().toRequestBody(JSON)).build()
            client.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
        }.getOrNull() ?: return false
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return false

        json.optJSONObject("own")?.let { ProfileExtras.applyRestored(it) }

        val lc = username.lowercase()
        var gotAvatar = false
        var gotBanner = false
        var gotVideo = false
        if (json.optLong("avatar_ver") > 0L) gotAvatar = download(client, "$base/v1/avatar/$lc", ProfileExtras.avatarFile(ctx))
        if (json.optLong("banner_video_ver") > 0L) gotVideo = download(client, "$base/v1/banner/video/$lc", ProfileExtras.bannerVideoFile(ctx))
        if (json.optLong("banner_ver") > 0L && !gotVideo) gotBanner = download(client, "$base/v1/banner/$lc", ProfileExtras.bannerFile(ctx))
        if (gotVideo) gotBanner = true

        if (gotAvatar || gotBanner) {
            ProfileExtras.applyRestoredMedia(gotAvatar, gotBanner, gotVideo)
            // Tandai sudah ada di server supaya tidak langsung diunggah ulang.
            val v = ProfileExtras.data.value.imageVersion
            val e = p.edit()
            if (gotAvatar) e.putString("avatar_sent_$id", "v$v")
            if (gotBanner) e.putString("banner_sent_$id", "v$v${if (gotVideo) "v" else ""}")
            e.apply()
        }
        return true
    }

    private fun download(client: OkHttpClient, url: String, target: File): Boolean = runCatching {
        val req = Request.Builder().url(url).header("x-zann-key", BuildConfig.ANALYTICS_KEY).get().build()
        client.newCall(req).execute().use { r ->
            val src = r.body
            if (!r.isSuccessful || src == null) return@use false
            val tmp = File(target.path + ".tmp")
            src.byteStream().use { input -> tmp.outputStream().use { out -> input.copyTo(out) } }
            if (tmp.length() <= 0L) { tmp.delete(); return@use false }
            target.delete()
            tmp.renameTo(target)
        }
    }.getOrDefault(false)
}
