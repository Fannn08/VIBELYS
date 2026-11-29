package com.zann.music.playback

import android.content.Context
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.zann.music.data.settings.SettingsRepository

/** "Jeda saat media dibisukan" dan "Lanjutkan saat Bluetooth tersambung". */
object MediaTriggers {
    private var registered = false
    private var startedAt = 0L

    @Synchronized
    fun register(context: Context) {
        if (registered) return
        registered = true
        startedAt = System.currentTimeMillis()
        val app = context.applicationContext
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val handler = Handler(Looper.getMainLooper())

        app.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI, true,
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    if (!SettingsRepository.current.pauseOnMute) return
                    if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) PlayerManager.pause()
                }
            },
        )

        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    if (!SettingsRepository.current.resumeOnBluetooth) return
                    // Saat didaftarkan, callback melaporkan perangkat yang sudah tersambung; abaikan itu.
                    if (System.currentTimeMillis() - startedAt < 2500L) return
                    val bluetooth = addedDevices.any {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                    }
                    if (bluetooth && !PlayerManager.isPlaying.value) PlayerManager.togglePlayPause()
                }
            },
            handler,
        )
    }
}
