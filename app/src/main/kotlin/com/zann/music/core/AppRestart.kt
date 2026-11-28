package com.zann.music.core

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process

/**
 * Memulai ulang proses aplikasi (dipakai saat pindah akun, karena database dan statistik dibuka sekali per proses).
 *
 * Caranya seperti ProcessPhoenix: aktivitas kecil di proses terpisah ([RestartActivity]) mematikan proses utama lalu
 * membuka lagi layar utama. Membuka aktivitas dari proses lain begini diizinkan karena dimulai dari app yang sedang terlihat.
 */
object AppRestart {
    fun restart(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val trampoline = Intent(context, RestartActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(RestartActivity.EXTRA_INTENT, launch)
            .putExtra(RestartActivity.EXTRA_PID, Process.myPid())
        context.startActivity(trampoline)
        (context as? Activity)?.finish()
        Runtime.getRuntime().exit(0)
    }

    /** Proses ":restart" hanya menjalankan trampolin; Application tidak perlu memuat apa pun di dalamnya. */
    fun isRestartProcess(processName: String?): Boolean = processName?.endsWith(":restart") == true
}

/** Berjalan di proses ":restart" (lihat AndroidManifest). */
class RestartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pid = intent.getIntExtra(EXTRA_PID, -1)
        @Suppress("DEPRECATION")
        val next = intent.getParcelableExtra<Intent>(EXTRA_INTENT)
        if (pid > 0) Process.killProcess(pid)
        if (next != null) startActivity(next)
        finish()
        Runtime.getRuntime().exit(0)
    }

    companion object {
        const val EXTRA_INTENT = "restart_intent"
        const val EXTRA_PID = "restart_pid"
    }
}
