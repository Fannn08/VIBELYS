package com.zann.music.data.room.watch

import java.util.Locale

/** Format waktu dan hitungan posisi seekbar nobar. Murni (tanpa Android) supaya mudah dites. */
object WatchTime {
    /**
     * `mm:ss` (mis. 03:07). Video satu jam atau lebih memakai `h:mm:ss` (mis. 1:05:09), seperti YouTube,
     * supaya tidak tampil "65:09". Nilai negatif dianggap 0.
     */
    fun format(ms: Long): String {
        val total = ms.coerceAtLeast(0L) / 1000L
        val h = total / 3600L
        val m = (total % 3600L) / 60L
        val s = total % 60L
        return if (h > 0L) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%02d:%02d", m, s)
    }

    /** Seperti YouTube: `0:06`, `5:25`, `1:05:09` (menit tanpa nol di depan). Dipakai penunjuk `0:06 / 5:25` di pemutar. */
    fun formatCompact(ms: Long): String {
        val total = ms.coerceAtLeast(0L) / 1000L
        val h = total / 3600L
        val m = (total % 3600L) / 60L
        val s = total % 60L
        return if (h > 0L) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%d:%02d", m, s)
    }

    /** Posisi 0..1 untuk seekbar. Durasi belum diketahui (<= 0) = 0. */
    fun fraction(positionMs: Long, durationMs: Long): Float =
        if (durationMs <= 0L) 0f else (positionMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)

    /** Kebalikan [fraction]: dari 0..1 ke milidetik, dijepit ke 0..[durationMs]. */
    fun positionAt(fraction: Float, durationMs: Long): Long =
        if (durationMs <= 0L) 0L else (fraction.coerceIn(0f, 1f).toDouble() * durationMs).toLong().coerceIn(0L, durationMs)
}
