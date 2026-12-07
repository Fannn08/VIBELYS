package com.zann.music.data.update

import com.zann.music.BuildConfig
import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class ReleaseInfo(
    val version: AppVersion,
    val tag: String,
    val name: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
    /** SHA-256 (hex kecil) dari APK, diberikan server. Unduhan ditolak kalau tidak cocok. */
    val sha256: String? = null,
)

/**
 * Pemeriksaan versi baru langsung ke server VIBELYS sendiri (Cloudflare Worker, [BuildConfig.ANALYTICS_URL]).
 * Tidak ada permintaan ke GitHub sama sekali: info rilis dari /v1/update/latest, APK dari /v1/update/apk/<versi>.
 */
object ReleaseApi {
    private val HEX64 = Regex("[0-9a-f]{64}")

    val client: OkHttpClient = com.zann.music.core.Http.with(10, 30)

    private val base: String get() = BuildConfig.ANALYTICS_URL.trimEnd('/')

    /** Permintaan ke server update dengan kunci aplikasi. Alamat harus di server kita sendiri; kunci tidak dikirim ke host lain. */
    fun request(url: String): Request.Builder = Request.Builder().url(url)
        .header("x-zann-key", BuildConfig.ANALYTICS_KEY)
        .header("User-Agent", "VIBELYS-Android")

    /** Rilis terbaru di server; null kalau belum ada rilis. */
    @Throws(IOException::class)
    fun latest(): ReleaseInfo? {
        if (base.isBlank()) throw IOException("ANALYTICS_URL kosong")
        val req = request("$base/v1/update/latest?vc=${BuildConfig.VERSION_CODE}").get().build()
        client.newCall(req).execute().use { response ->
            if (response.code == 404) return null
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            return parse(response.body?.string().orEmpty(), base)
        }
    }

    fun parse(json: String, baseUrl: String = base): ReleaseInfo? {
        val release = JSONObject(json).optJSONObject("release") ?: return null
        val versionName = release.optString("version")
        val version = AppVersion.parse(versionName) ?: return null
        // Alamat unduh selalu relatif terhadap server kita, supaya kunci aplikasi tidak pernah ikut ke host lain.
        val path = release.optString("url")
        if (!path.startsWith("/") || !baseUrl.startsWith("https://")) return null
        val sha = release.optString("sha256").lowercase().takeIf { HEX64.matches(it) }
        return ReleaseInfo(
            version = version,
            tag = "v$versionName",
            name = "VIBELYS $versionName",
            notes = cleanNotes(release.optString("notes")),
            apkUrl = baseUrl.trimEnd('/') + path,
            apkName = "VIBELYS-$versionName.apk",
            apkSize = release.optLong("size"),
            sha256 = sha,
        )
    }

    internal fun cleanNotes(body: String): String = body
        .replace("\r\n", "\n")
        .lines()
        .filterNot { it.trimStart().startsWith(">") }
        .joinToString("\n") { line ->
            line.trimEnd()
                .replace(Regex("^#{1,6}\\s*"), "")
                .replace(Regex("^\\s*[-*]\\s+"), "• ")
                .replace("**", "")
                .replace("`", "")
        }
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}
