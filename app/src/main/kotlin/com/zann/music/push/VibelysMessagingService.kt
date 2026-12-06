package com.zann.music.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.zann.music.data.profile.AccountSync
import kotlinx.coroutines.runBlocking

/**
 * Menerima push dari server VIBELYS. Isi push sengaja kosong: ini hanya "bangun dan sinkron".
 * Notifikasinya sendiri dibuat AccountSync -> SocialNotifier (suara, nama kontak lokal, deep link ke room chat).
 */
class VibelysMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        PushRegistrar.onNewToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        // onMessageReceived berjalan di thread latar belakang dan punya waktu ~20 detik; sinkron dibatasi 15 detik oleh klien HTTP.
        runBlocking { runCatching { AccountSync.sync(force = true) } }
    }
}
