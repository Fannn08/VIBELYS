package com.zann.music.core

import android.content.Context

/**
 * Nama penyimpanan sebelum diganti menjadi VIBELYS. HANYA dibaca untuk memindahkan data lama, tidak pernah ditulis.
 * Berkas ini satu-satunya tempat nama lama ada di kode. Boleh dihapus bila tidak ada lagi HP yang memasang build lama.
 */
internal object LegacyNames {
    const val DB = "auvalys.db"
    const val YT_KEY_ALIAS = "auvalys_yt_session"
    const val SPOTIFY_KEY_ALIAS = "auvalys_spotify_session"
    const val DOWNLOAD_CHANNEL = "auvalys_downloads"
    const val UPDATE_CHANNEL = "auvalys_updates"
    const val BACKUP_FORMAT = "auvalys-backup"
    const val CLOUD_FORMAT = "auvalys-cloud"
    const val SONG_SCHEME = "auvalys"
    const val ALARM_SCHEME = "auvalys-alarm"

    /**
     * Mengganti nama database lama menjadi [newName]; dipanggil sebelum Room membukanya. Berkas samping (-wal, -shm,
     * -journal) dipindah lebih dulu dan berkas utama terakhir, sehingga bila proses mati di tengah, pembukaan berikutnya
     * melanjutkan. Database baru yang sudah ada tidak pernah ditimpa.
     */
    fun migrateDatabase(context: Context, newName: String) {
        val old = context.getDatabasePath(DB)
        val new = context.getDatabasePath(newName)
        if (!old.exists() || new.exists()) return
        for (side in listOf("-wal", "-shm", "-journal", "")) {
            val from = java.io.File(old.path + side)
            if (!from.exists()) continue
            if (!from.renameTo(java.io.File(new.path + side))) {
                // gagal: berhenti di sini, data lama utuh dan dicoba lagi saat aplikasi dibuka berikutnya
                throw java.io.IOException("database lama tidak bisa dipindahkan ($side)")
            }
        }
    }
}
