// AccountSwitch.kt
//
// Ganti akun di satu HP, seperti WhatsApp: setiap akun punya "ruang" sendiri berisi database (playlist, lagu disukai,
// riwayat), pengaturan app, serta foto profil dan sampul. Saat keluar atau berganti akun, ruang akun lama disimpan
// di noBackupFiles/accounts/<uid>, ruang akun baru dipulihkan (atau mulai kosong kalau belum pernah ada),
// lalu aplikasi dimulai ulang supaya semuanya dimuat bersih.
//
// Catatan: data hanya ada di HP ini. Login di HP lain mulai kosong; sinkron lewat server belum ada.

package com.zann.zlys.online

import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.remove
import com.zann.zlys.constants.LastOnlineUidKey
import com.zann.zlys.db.MusicDatabase
import com.zann.zlys.importer.transfer.TransferRestore
import com.zann.zlys.playback.MusicService
import com.zann.zlys.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

object AccountSwitch {

    private fun root(app: Context) = File(app.noBackupFilesDir, "accounts").also { it.mkdirs() }
    private fun slot(app: Context, uid: String) = File(root(app), uid)
    private fun activeMarker(app: Context) = File(root(app), "active_uid")

    /** uid akun yang datanya sedang aktif di HP ini ("" kalau belum ada). Tidak ikut tertukar karena ada di luar pengaturan. */
    suspend fun activeUid(app: Context): String {
        val f = activeMarker(app)
        if (f.exists()) return f.readText().trim()
        // pemasangan lama: uid-nya masih di pengaturan
        val legacy = runCatching { app.dataStore.data.first()[LastOnlineUidKey].orEmpty() }.getOrDefault("")
        if (legacy.isNotEmpty()) f.writeText(legacy)
        return legacy
    }

    suspend fun recordUid(context: Context, uid: String) = withContext(Dispatchers.IO) {
        activeMarker(context.applicationContext).writeText(uid)
    }

    /** Berkas milik akun yang aktif: (berkas asli, nama di dalam ruang akun). */
    private fun activeFiles(app: Context): List<Pair<File, String>> {
        val db = app.getDatabasePath("zlys.db")
        val list = ArrayList<Pair<File, String>>()
        for (suffix in listOf("", "-wal", "-shm", "-journal")) list += File(db.path + suffix) to "db/zlys.db$suffix"
        list += File(app.filesDir, "datastore/settings.preferences_pb") to "datastore/settings.preferences_pb"
        app.filesDir.listFiles().orEmpty()
            .filter { it.name.startsWith("profile_cover") || it.name.startsWith("profile_pic_") }
            .forEach { list += it to "files/${it.name}" }
        return list
    }

    private fun target(app: Context, rel: String): File = when {
        rel.startsWith("db/") -> File(app.getDatabasePath("zlys.db").parentFile, rel.removePrefix("db/"))
        rel.startsWith("datastore/") -> File(app.filesDir, rel)
        else -> File(app.filesDir, rel.removePrefix("files/"))
    }

    /** Pindahkan ruang akun aktif ke simpanan [uid] dan kosongkan tempat aslinya. */
    private fun stash(app: Context, uid: String) {
        val dest = slot(app, uid)
        dest.deleteRecursively()
        for ((file, rel) in activeFiles(app)) {
            if (!file.exists()) continue
            runCatching {
                val out = File(dest, rel).also { it.parentFile?.mkdirs() }
                file.copyTo(out, overwrite = true)
                file.delete()
            }
        }
    }

    /** Pulihkan simpanan [uid] ke tempat aktif (tempat aktif sudah dikosongkan). */
    private fun restore(app: Context, uid: String): Boolean {
        val src = slot(app, uid)
        if (!src.exists()) return false
        src.walkTopDown().filter { it.isFile }.forEach { f ->
            runCatching {
                val rel = f.relativeTo(src).path.replace(File.separatorChar, '/')
                val out = target(app, rel).also { it.parentFile?.mkdirs() }
                f.copyTo(out, overwrite = true)
            }
        }
        src.deleteRecursively()
        return true
    }

    private fun clearCaches(app: Context) {
        runCatching { File(app.cacheDir, "cover_video").deleteRecursively() }
        runCatching {
            app.cacheDir.listFiles().orEmpty()
                .filter { it.name.startsWith("image_cache") || it.name.startsWith("coil") }
                .forEach { it.deleteRecursively() }
        }
    }

    /** Hentikan musik dan tutup database sebelum berkasnya dipindah. */
    private suspend fun quiesce(app: Context, database: MusicDatabase?) {
        runCatching { app.dataStore.edit { it.remove(LastOnlineUidKey) } }
        runCatching { app.stopService(Intent(app, MusicService::class.java)) }
        runCatching { database?.close() }
        delay(400)
    }

    /**
     * Dipanggil setelah masuk/daftar berhasil. True kalau data HP ini berganti ke akun lain (app dimulai ulang).
     */
    suspend fun onLogin(context: Context, database: MusicDatabase?, uid: String): Boolean = withContext(NonCancellable) {
        val app = context.applicationContext
        val last = activeUid(app)
        if (last == uid) return@withContext false
        val hasSlot = slot(app, uid).exists()
        if (last.isEmpty() && !hasSlot) {
            // akun pertama di HP ini: data lokal yang ada menjadi miliknya
            recordUid(app, uid)
            return@withContext false
        }
        withContext(Dispatchers.IO) {
            quiesce(app, database)
            // pemilik data aktif sekarang: akun sebelumnya, atau data tanpa akun
            stash(app, if (last.isEmpty()) "_tanpa_akun" else last)
            clearCaches(app)
            restore(app, uid)
            recordUid(app, uid)
        }
        restart(app)
        true
    }

    /** Dipanggil setelah keluar akun: simpan ruang akun ini lalu mulai ulang dengan HP yang bersih. */
    suspend fun onLogout(context: Context, database: MusicDatabase?) = withContext(NonCancellable) {
        val app = context.applicationContext
        val last = activeUid(app)
        withContext(Dispatchers.IO) {
            quiesce(app, database)
            stash(app, if (last.isEmpty()) "_tanpa_akun" else last)
            clearCaches(app)
            activeMarker(app).delete()
        }
        restart(app)
    }

    private suspend fun restart(app: Context) {
        delay(300)
        withContext(Dispatchers.Main) { TransferRestore.restartToFinish(app) }
    }
}
