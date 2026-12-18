package com.zann.vibelys

import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.*
import platform.AVFoundation.*
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSBundle
import platform.Foundation.NSURL

/**
 * The music player of the iPhone: AVPlayer, the player every iOS music app is made on. The audio session is set to "playback", so
 * the sound is not muted by the silent switch and goes on with the screen locked (the app also declares the audio background mode
 * in project.yml).
 */
@OptIn(ExperimentalForeignApi::class)
class IosSongPlayer : SongPlayer {
    private var player: AVPlayer? = null

    init {
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryPlayback, null)
        session.setActive(true, null)
    }

    override val positionMs: Long
        get() {
            val p = player ?: return 0L
            return toMs(CMTimeGetSeconds(p.currentTime()))
        }

    override val durationMs: Long
        get() {
            val item = player?.currentItem ?: return 0L
            return toMs(CMTimeGetSeconds(item.duration))
        }

    override val playing: Boolean
        get() = (player?.rate ?: 0f) > 0f

    override val failed: Boolean
        get() = player?.currentItem?.status == AVPlayerItemStatusFailed

    override fun load(source: String, userAgent: String?) {
        val url: NSURL? =
            if (source.startsWith("http")) {
                NSURL.URLWithString(source)
            } else {
                val dot = source.lastIndexOf('.')
                val name = if (dot > 0) source.substring(0, dot) else source
                val ext = if (dot > 0) source.substring(dot + 1) else null
                NSBundle.mainBundle.pathForResource(name, ext)?.let { NSURL.fileURLWithPath(it) }
            }
        if (url == null) return
        val item =
            if (userAgent != null && source.startsWith("http")) {
                val headers = mapOf<Any?, Any?>("User-Agent" to userAgent)
                AVPlayerItem(AVURLAsset(url, mapOf<Any?, Any?>("AVURLAssetHTTPHeaderFieldsKey" to headers)))
            } else {
                AVPlayerItem(url)
            }
        val current = player
        if (current == null) {
            player = AVPlayer(item)
        } else {
            current.replaceCurrentItemWithPlayerItem(item)
        }
    }

    override fun play() {
        player?.play()
    }

    override fun pause() {
        player?.pause()
    }

    override fun seekTo(ms: Long) {
        player?.seekToTime(CMTimeMakeWithSeconds(ms / 1000.0, 600))
    }

    override fun release() {
        player?.pause()
        player?.replaceCurrentItemWithPlayerItem(null)
        player = null
    }

    private fun toMs(seconds: Double): Long =
        if (seconds.isNaN() || seconds.isInfinite() || seconds < 0.0) 0L else (seconds * 1000.0).toLong()
}
