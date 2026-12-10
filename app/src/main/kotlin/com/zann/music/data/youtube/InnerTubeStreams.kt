package com.zann.music.data.youtube

import android.net.Uri
import android.util.Log
import com.music.innertube.YouTube
import com.music.innertube.models.YouTubeClient.Companion.ANDROID_CREATOR
import com.music.innertube.models.YouTubeClient.Companion.MOBILE
import com.music.innertube.models.YouTubeClient.Companion.TVHTML5
import com.music.innertube.models.YouTubeClient.Companion.TVHTML5_SIMPLY_EMBEDDED_PLAYER
import com.music.innertube.models.YouTubeClient.Companion.VISIONOS
import com.music.innertube.models.response.PlayerResponse
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager

/**
 * Cara ambil alamat stream lagu ala VIBELYS src-final: lewat mesin InnerTube (modul `providers:innertube`),
 * memanggil klien-klien YouTube dengan urutan yang sama seperti `YTPlayerUtils` di src-final.
 *
 * Versi ringan: tanpa PoToken lewat WebView dan tanpa SABR. Klien yang dipakai hanya yang memberi tautan
 * utuh tanpa PoToken (VISIONOS lebih dulu). IPADOS dan ANDROID_VR sengaja dilewati: tautan tanpa PoToken mereka
 * berhenti sekitar 786 KB, jadi lagu terputus di detik ke-30. Kalau semua klien gagal, hasilnya null dan
 * [StreamResolver] memakai cara NewPipe yang lama, jadi lagu tetap bisa diputar.
 */
object InnerTubeStreams {
    private const val TAG = "VYORA-InnerTube"
    private const val TIMEOUT_MS = 25_000L
    private const val MAX_ENTRIES = 64
    private const val EXPIRY_MARGIN_MS = 10L * 60 * 1000

    /** Matikan kalau mau kembali ke NewPipe saja. */
    @Volatile
    var enabled: Boolean = true

    class Hit(
        val audio: List<AudioCandidate>,
        val headers: Map<String, String>,
        val loudnessDb: Double?,
        val expiresAt: Long,
        val client: String,
    )

    private val clients = arrayOf(
        VISIONOS,
        TVHTML5_SIMPLY_EMBEDDED_PLAYER,
        TVHTML5,
        ANDROID_CREATOR,
        MOBILE,
    )

    private val hits = object : LinkedHashMap<String, Hit>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Hit>) = size > MAX_ENTRIES
    }

    /** Daftar audio lagu ini lewat InnerTube, atau null kalau gagal (pemanggil lalu memakai NewPipe). */
    fun hit(videoId: String): Hit? {
        if (!enabled) return null
        synchronized(hits) {
            hits[videoId]?.takeIf { it.expiresAt > System.currentTimeMillis() }?.let { return it }
        }
        val fresh = runCatching {
            runBlocking { withTimeoutOrNull(TIMEOUT_MS) { resolve(videoId) } }
        }.onFailure { Log.w(TAG, "InnerTube gagal untuk $videoId: ${it.message}") }.getOrNull()
        if (fresh != null) synchronized(hits) { hits[videoId] = fresh }
        return fresh
    }

    fun invalidate(videoId: String) {
        synchronized(hits) { hits.remove(videoId) }
    }

    fun clear() {
        synchronized(hits) { hits.clear() }
    }

    private suspend fun resolve(videoId: String): Hit? {
        if (YouTube.visitorData.isNullOrEmpty()) {
            YouTube.refreshVisitorData().onFailure { Log.w(TAG, "visitorData gagal: ${it.message}") }
        }
        var signature: Int? = null
        var signatureTried = false
        fun signatureTimestamp(): Int? {
            if (!signatureTried) {
                signatureTried = true
                signature = runCatching { YoutubeJavaScriptPlayerManager.getSignatureTimestamp(videoId) }.getOrNull()
            }
            return signature
        }

        for (client in clients) {
            var response = YouTube.player(
                videoId, null, client,
                if (client.useSignatureTimestamp) signatureTimestamp() else null, null,
            ).getOrNull() ?: continue
            if (response.isBotCheck()) {
                // seperti src-final: satu id pengunjung baru, lalu tanya sekali lagi
                YouTube.refreshVisitorData(client)
                response = YouTube.player(
                    videoId, null, client,
                    if (client.useSignatureTimestamp) signatureTimestamp() else null, null,
                ).getOrNull() ?: continue
                if (response.isBotCheck()) continue
            }
            if (response.playabilityStatus.status != "OK") {
                Log.d(TAG, "${client.clientName}: ${response.playabilityStatus.status}")
                continue
            }
            val formats = response.streamingData?.adaptiveFormats.orEmpty().filter { it.isAudio && it.bitrate > 0 }
            val candidates = formats.mapNotNull { format ->
                val url = urlOf(format, videoId, solveN = client.useWebPoTokens) ?: return@mapNotNull null
                format.toCandidate(url)
            }
            if (candidates.isEmpty()) {
                Log.d(TAG, "${client.clientName}: tidak ada audio yang bisa dipakai")
                continue
            }
            val ttl = (response.streamingData?.expiresInSeconds ?: 0).takeIf { it > 0 }?.times(1000L)
            val now = System.currentTimeMillis()
            val expiresAt = ((ttl ?: (5L * 60 * 60 * 1000)) - EXPIRY_MARGIN_MS).coerceAtLeast(EXPIRY_MARGIN_MS) + now
            Log.d(TAG, "$videoId lewat ${client.clientName}: ${candidates.size} audio")
            return Hit(
                audio = candidates,
                headers = headersFor(client),
                loudnessDb = formats.firstNotNullOfOrNull { it.loudnessDb },
                expiresAt = expiresAt,
                client = client.clientName,
            )
        }
        return null
    }

    private fun PlayerResponse.isBotCheck(): Boolean =
        playabilityStatus.status == "LOGIN_REQUIRED" &&
            playabilityStatus.reason?.contains("bot", ignoreCase = true) == true

    /**
     * Alamat stream sebuah format. Tautan polos dipakai apa adanya (VISIONOS dan kawan-kawan); klien web
     * dan format bertanda tangan (`signatureCipher`) lewat pemecah JavaScript pemutar milik NewPipe.
     */
    private fun urlOf(format: PlayerResponse.StreamingData.Format, videoId: String, solveN: Boolean): String? {
        val plain = format.url
        if (!plain.isNullOrEmpty()) {
            if (!solveN) return plain
            return runCatching {
                YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, plain)
            }.getOrNull()
        }
        val cipher = format.signatureCipher ?: format.cipher ?: return null
        return runCatching {
            val params = Uri.parse("https://x/?$cipher")
            val signed = params.getQueryParameter("s") ?: return@runCatching null
            val signatureParam = params.getQueryParameter("sp") ?: return@runCatching null
            val base = params.getQueryParameter("url") ?: return@runCatching null
            val deobfuscated = YoutubeJavaScriptPlayerManager.deobfuscateSignature(videoId, signed)
            val withSignature = Uri.parse(base).buildUpon().appendQueryParameter(signatureParam, deobfuscated).build().toString()
            YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, withSignature)
        }.getOrNull()
    }

    private fun PlayerResponse.StreamingData.Format.toCandidate(url: String) = AudioCandidate(
        itag = itag,
        url = url,
        bitrate = bitrate,
        codec = Regex("""codecs="([^"]+)"""").find(mimeType)?.groupValues?.getOrNull(1)?.substringBefore(',')?.trim().orEmpty(),
        mimeType = mimeType.substringBefore(';').trim(),
        isDrc = runCatching { Uri.parse(url).getQueryParameter("xtags")?.contains("drc=1") == true }.getOrDefault(false),
        trackKind = if (isOriginal) TrackKind.ORIGINAL else TrackKind.SECONDARY,
        progressive = true,
        contentLength = contentLength ?: -1L,
        initStart = initRange?.start?.toLongOrNull() ?: -1L,
        initEnd = initRange?.end?.toLongOrNull() ?: -1L,
        indexStart = indexRange?.start?.toLongOrNull() ?: -1L,
        indexEnd = indexRange?.end?.toLongOrNull() ?: -1L,
        sampleRate = audioSampleRate ?: 0,
        channels = audioChannels ?: 0,
    )

    // googlevideo mencocokkan header dengan klien yang tertulis di tautan (parameter c=), sama seperti di src-final
    private fun headersFor(client: com.music.innertube.models.YouTubeClient): Map<String, String> = buildMap {
        put("User-Agent", client.userAgent)
        put("Accept", "*/*")
        put("Accept-Language", "en-US,en;q=0.9")
        when (client.clientName) {
            "WEB_REMIX" -> {
                put("Referer", "https://music.youtube.com/")
                put("Origin", "https://music.youtube.com")
            }
            "WEB_CREATOR" -> {
                put("Referer", "https://studio.youtube.com/")
                put("Origin", "https://studio.youtube.com")
            }
            else -> {
                put("Referer", "https://www.youtube.com/")
                put("Origin", "https://www.youtube.com")
            }
        }
    }
}
