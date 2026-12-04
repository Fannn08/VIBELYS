// SupabaseStorage.kt
//
// Penyimpanan file (sampul, foto profil, voice note) lewat Supabase Storage, gratis tanpa kartu.
// Login, chat, dan data tetap di Firebase. Kunci di bawah adalah kunci PUBLISHABLE (aman ada di aplikasi).
// Jangan pernah menaruh kunci "secret" / "service_role" di sini.

package com.zann.zlys.online

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object SupabaseStorage {
    private const val BASE = "https://copjbkshhtudnedarwee.supabase.co"
    private const val KEY = "sb_publishable_Lr4zwTU3SXmmkNHw1FrLLg_XJvFonDS"
    private const val BUCKET = "vibelys"

    /** Alamat publik sebuah berkas; [ver] dipakai supaya berkas yang ditimpa tidak tertahan cache. */
    fun publicUrl(path: String, ver: Long = System.currentTimeMillis()): String =
        "$BASE/storage/v1/object/public/$BUCKET/$path?v=$ver"

    /** Unggah berkas (timpa kalau sudah ada). Mengembalikan alamat publiknya, atau melempar error. */
    suspend fun upload(path: String, file: File, contentType: String): String = withContext(Dispatchers.IO) {
        file.inputStream().use { send(path, contentType, file.length(), it) }
    }

    suspend fun upload(path: String, bytes: ByteArray, contentType: String): String = withContext(Dispatchers.IO) {
        bytes.inputStream().use { send(path, contentType, bytes.size.toLong(), it) }
    }

    private fun send(path: String, contentType: String, length: Long, input: java.io.InputStream): String {
        val conn = (URL("$BASE/storage/v1/object/$BUCKET/$path").openConnection() as HttpURLConnection)
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 20_000
            conn.readTimeout = 120_000
            conn.setRequestProperty("apikey", KEY)
            conn.setRequestProperty("Content-Type", contentType)
            conn.setRequestProperty("x-upsert", "true")
            conn.setRequestProperty("Cache-Control", "max-age=3600")
            conn.setFixedLengthStreamingMode(length)
            conn.outputStream.use { out -> input.copyTo(out) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val msg = runCatching { (conn.errorStream ?: conn.inputStream).bufferedReader().readText() }.getOrDefault("")
                throw java.io.IOException("Unggah gagal ($code). ${msg.take(160)}")
            }
            return publicUrl(path)
        } finally {
            conn.disconnect()
        }
    }
}
