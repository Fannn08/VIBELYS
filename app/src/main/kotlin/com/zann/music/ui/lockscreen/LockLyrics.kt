package com.zann.music.ui.lockscreen

import android.Manifest
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.zann.music.R
import com.zann.music.data.settings.SettingsRepository
import com.zann.music.playback.PlayerManager

/** Memicu layar lirik saat layar menyala di layar kunci. Dipanggil dari PlaybackService. */
object LockLyrics {
    private const val CHANNEL = "lock_lyrics"
    private const val NOTIFICATION_ID = 4220

    fun onScreenOn(context: Context) {
        if (!SettingsRepository.current.lockScreenLyrics) return
        if (!PlayerManager.isPlaying.value) return
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!km.isKeyguardLocked) return
        val intent = Intent(context, LockLyricsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        // Dengan izin "tampil di atas aplikasi lain" Android mengizinkan membuka layar dari latar belakang.
        if (Settings.canDrawOverlays(context)) {
            runCatching { context.startActivity(intent) }
            return
        }
        fullScreenFallback(context, intent)
    }

    private fun fullScreenFallback(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Lirik di layar kunci", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        val pending = PendingIntent.getActivity(context, NOTIFICATION_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setContentTitle("Lirik")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pending, true)
            .setTimeoutAfter(4000)
            .setAutoCancel(true)
            .setSilent(true)
            .build()
        runCatching { nm.notify(NOTIFICATION_ID, notification) }
    }
}
