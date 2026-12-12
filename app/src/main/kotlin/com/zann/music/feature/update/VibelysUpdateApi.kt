package com.zann.music.feature.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Request
import java.io.IOException

/**
 * Pemeriksaan update ke server VIBELYS sendiri (`admin-server/src/update.js`, Cloudflare Worker), BUKAN ke server VIBELYS.
 *
 *  - `GET <ANALYTICS_URL>/v1/update/latest?vc=<versionCode>` dengan header `x-zann-key` -> `{ok, release|null}`
 *  - `release` = `{version, version_code, notes, size, sha256, url, created}`; `url` = `/v1/update/apk/<versi>`
 *
 * Hasilnya dibungkus jadi [UpdateManifest] yang sama dengan yang dipakai UpdateController, UpdateDownloader dan
 * UpdateVerifier, jadi unduhan, cek sha256, cek paket/versi/tanda tangan dan penginstal tidak berubah.
 */
class VibelysUpdateApi(
    private val client: Call.Factory,
    private val base: String,
    private val key: String,
    private val agent: String = AGENT,
) {
    fun latestUrl(installedCode: Long): String? =
        if (base.startsWith("https://")) "${base.trimEnd('/')}/v1/update/latest?vc=$installedCode" else null

    /** Server ini tidak memakai ETag: setiap cek menjawab penuh (kecil, beberapa ratus byte). */
    fun check(installedCode: Long): CheckResult {
        val url = latestUrl(installedCode) ?: return CheckResult.Unavailable
        if (key.isBlank()) return CheckResult.Unavailable
        val request =
            Request.Builder().url(url).get()
                .header("Accept", "application/json")
                .header("User-Agent", agent)
                .header(KEY_HEADER, key)
                .build()
        return try {
            client.newCall(request).execute().use { r ->
                when (r.code) {
                    204, 404 -> CheckResult.None
                    200 -> {
                        val src = r.body?.source() ?: return@use CheckResult.Failed
                        src.request(UpdateApi.MAX_BODY + 1)
                        if (src.buffer.size > UpdateApi.MAX_BODY) return@use CheckResult.Failed
                        when (val p = parseOrNone(src.buffer.readUtf8(), base)) {
                            is Parsed.Ok -> CheckResult.Available(p.manifest, null)
                            Parsed.NoRelease -> CheckResult.None
                            Parsed.Bad -> CheckResult.Failed
                        }
                    }
                    else -> CheckResult.Failed
                }
            }
        } catch (e: IOException) {
            CheckResult.Failed
        } catch (e: RuntimeException) {
            CheckResult.Failed
        }
    }

    companion object {
        const val KEY_HEADER = "x-zann-key"
        const val AGENT = "VIBELYS-Android"

        private val VERSION = Regex("^[0-9]{1,3}(\\.[0-9]{1,3}){1,3}(-[A-Za-z0-9.]{1,16})?$")
        private val SHA256 = Regex("^[0-9a-fA-F]{64}$")
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * Hasil [parse] untuk badan jawaban server: [Parsed.NoRelease] (belum ada rilis), [Parsed.Bad] (isi tidak terbaca
         * atau di luar batas) atau [Parsed.Ok].
         */
        sealed interface Parsed {
            data object NoRelease : Parsed

            data object Bad : Parsed

            class Ok(val manifest: UpdateManifest) : Parsed
        }

        fun parseOrNone(body: String, base: String): Parsed {
            val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return Parsed.Bad
            val rel = root["release"]
            if (rel == null || rel !is JsonObject) return if (rel == null || rel.toString() == "null") Parsed.NoRelease else Parsed.Bad
            val version = rel.text("version")?.takeIf { VERSION.matches(it) } ?: return Parsed.Bad
            val code = rel.long("version_code") ?: return Parsed.Bad
            if (code !in 1..UpdateManifestParser.MAX_CODE) return Parsed.Bad
            val size = rel.long("size") ?: return Parsed.Bad
            if (size !in 1..UpdateManifestParser.MAX_SIZE) return Parsed.Bad
            val sha = rel.text("sha256")?.takeIf { SHA256.matches(it) }?.lowercase() ?: return Parsed.Bad
            if (!base.startsWith("https://")) return Parsed.Bad
            // alamat unduh selalu milik server kita sendiri dan hanya bentuk yang didokumentasikan: kunci aplikasi tidak ikut ke host lain
            val url = "${base.trimEnd('/')}/v1/update/apk/$version"
            val given = rel.text("url")
            if (given != null && given != "/v1/update/apk/$version") return Parsed.Bad
            val notes = UpdateManifestParser.notes(rel.text("notes").orEmpty())
            return Parsed.Ok(UpdateManifest(code = code, name = version, size = size, sha256 = sha, notes = notes, min = 0L, at = 0L, url = url))
        }

        fun parse(body: String, base: String): UpdateManifest? = (parseOrNone(body, base) as? Parsed.Ok)?.manifest

        private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull

        private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    }
}
