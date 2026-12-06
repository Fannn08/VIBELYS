package com.zann.music.data.notify

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import com.zann.music.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Satu banner notifikasi yang tampil di dalam aplikasi (saat aplikasi sedang terbuka). */
data class InAppAlert(
    val id: Long,
    val title: String,
    val body: String,
    val target: DeepLink.Target,
    /** Username untuk foto profil di banner; kosong = tanpa foto. */
    val avatarUser: String = "",
)

/** Banner in-app; ditampilkan oleh InAppAlertHost di VyoraAppRoot. */
object InAppAlerts {
    private val _current = MutableStateFlow<InAppAlert?>(null)
    val current: StateFlow<InAppAlert?> = _current.asStateFlow()
    private var seq = 0L

    @Synchronized
    fun show(title: String, body: String, target: DeepLink.Target, avatarUser: String = "") {
        _current.value = InAppAlert(++seq, title, body, target, avatarUser)
    }

    fun dismiss(id: Long) { if (_current.value?.id == id) _current.value = null }
}

/** Menandai room chat yang sedang terbuka di layar; pesan dari teman itu tidak dibunyikan / dibannerkan. */
object ChatPresence {
    @Volatile var openRoom: String? = null

    fun isOpen(username: String) = openRoom?.equals(username, ignoreCase = true) == true
}

/** Suara notifikasi di dalam aplikasi (aplikasi terbuka, jadi tidak lewat channel notifikasi sistem). */
object NotifySound {
    @Volatile private var player: MediaPlayer? = null

    /** [chat] = true: "pop" khas chat. false: suara VIBELYS untuk pertemanan. Mengikuti mode senyap / getar HP. */
    @Synchronized
    fun play(ctx: Context, chat: Boolean) {
        val app = ctx.applicationContext
        val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        runCatching {
            player?.release()
            val mp = MediaPlayer()
            val afd = app.resources.openRawResourceFd(if (chat) R.raw.chat_pop else R.raw.zann_notif)
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            mp.setOnCompletionListener { it.release(); if (player === it) player = null }
            mp.setOnErrorListener { m, _, _ -> m.release(); if (player === m) player = null; true }
            mp.prepare()
            mp.start()
            player = mp
        }
    }
}
