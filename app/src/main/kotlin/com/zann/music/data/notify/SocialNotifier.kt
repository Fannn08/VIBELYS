package com.zann.music.data.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zann.music.R
import com.zann.music.ui.island.IslandOverlayService

/**
 * Satu pintu untuk tiga notifikasi sosial: pesan chat baru, permintaan pertemanan baru, dan permintaan pertemanan diterima.
 *
 *  - Aplikasi di latar belakang  -> notifikasi sistem (bersuara) yang saat diketuk membuka tujuan lewat [DeepLink].
 *  - Aplikasi sedang terbuka     -> banner in-app + suara (tanpa notifikasi sistem ganda), juga dengan [DeepLink].
 *  - Pesan dari teman yang room chat-nya sedang kamu buka tidak dibunyikan.
 *
 * Suara: pesan chat memakai `chat_pop` (channel [CHAT_CHANNEL]), pertemanan memakai `zann_notif` (channel [SOCIAL_CHANNEL]).
 * Suara channel tidak bisa diubah setelah channel dibuat, itu sebabnya channel baru diberi id baru.
 */
object SocialNotifier {
    enum class Kind { MESSAGE, FRIEND_REQUEST, FRIEND_ACCEPTED, OTHER }

    const val CHAT_CHANNEL = "vibelys_chat_v1"
    const val SOCIAL_CHANNEL = "vibelys_social_v1"

    private fun soundUri(ctx: Context, raw: Int): Uri = Uri.parse("android.resource://${ctx.packageName}/$raw")

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        if (nm.getNotificationChannel(CHAT_CHANNEL) == null) {
            NotificationChannel(CHAT_CHANNEL, ctx.getString(R.string.chat_channel), NotificationManager.IMPORTANCE_HIGH).also {
                it.setSound(soundUri(ctx, R.raw.chat_pop), attrs)
                it.enableVibration(true)
                nm.createNotificationChannel(it)
            }
        }
        if (nm.getNotificationChannel(SOCIAL_CHANNEL) == null) {
            NotificationChannel(SOCIAL_CHANNEL, ctx.getString(R.string.social_channel), NotificationManager.IMPORTANCE_HIGH).also {
                it.setSound(soundUri(ctx, R.raw.zann_notif), attrs)
                nm.createNotificationChannel(it)
            }
        }
    }

    private fun canPost(ctx: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /**
     * Tampilkan satu notifikasi. [notifId] sama = menimpa notifikasi sebelumnya (satu per pengirim).
     * [largeIcon] = foto profil bulat (boleh null). Aman dipanggil dari thread mana pun.
     */
    @SuppressLint("MissingPermission")
    fun notify(
        ctx: Context, kind: Kind, notifId: Int, title: String, body: String,
        target: DeepLink.Target, avatarUser: String = "", largeIcon: Bitmap? = null,
    ) {
        val app = ctx.applicationContext
        val foreground = IslandOverlayService.activityVisible.value

        if (foreground) {
            // Room chat dengan pengirim ini sedang terbuka: pesannya sudah terlihat di layar.
            if (kind == Kind.MESSAGE && ChatPresence.isOpen(target.user)) return
            InAppAlerts.show(title, body, target, avatarUser)
            NotifySound.play(app, chat = kind == Kind.MESSAGE)
            return
        }

        if (!canPost(app)) return
        ensureChannels(app)
        val pending = PendingIntent.getActivity(
            app, notifId, DeepLink.intent(app, target),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val chat = kind == Kind.MESSAGE
        val n = NotificationCompat.Builder(app, if (chat) CHAT_CHANNEL else SOCIAL_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            // Android < 8 membaca suara dari sini; Android 8+ dari channel di atas.
            .setSound(soundUri(app, if (chat) R.raw.chat_pop else R.raw.zann_notif))
            .setCategory(if (chat) NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .apply { if (largeIcon != null) setLargeIcon(largeIcon) }
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(notifId, n) }
    }
}
