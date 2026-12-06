package com.zann.music.data.room.watch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import java.net.URI
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.coroutines.resume

/**
 * Universal Web Stream Sniffer.
 *
 * Host cukup menempel tautan HALAMAN web `https://...` (situs streaming film/anime, pemutar pihak ketiga, dst.).
 * [sniff] membuka halaman itu di `WebView` tersembunyi (tidak ditempel ke layar, ukuran 1280x720 di luar layar) dengan
 * JavaScript aktif, lalu mencegat semua permintaan jaringannya lewat `shouldInterceptRequest` untuk menangkap
 * alamat video aslinya: `.m3u8`, `.mp4`, `.webm`, `.mkv`, atau respons dengan `Content-Type: video/(semua)` /
 * `application/vnd.apple.mpegurl`. Yang dikembalikan adalah URL stream BESERTA header yang dipakai browser
 * (`Referer`, `User-Agent`, dan `Origin` / `Cookie` kalau ada) supaya [ExoWatchPlayer] bisa memutarnya tanpa 403.
 *
 * Pemblokir iklan/popup dasar: daftar host iklan ([isAdHost]) dijawab kosong, jendela baru ditolak, dialog JS
 * (alert/confirm/prompt) dibatalkan, skema selain http(s) diblokir, dan setelah halaman termuat navigasi ke situs
 * lain (redirect iklan) diblokir. Video di halaman disenyapkan lewat JS selama pencarian, dan WebView dihancurkan
 * begitu stream ditemukan, jadi tidak ada suara ganda dengan pemutar nobar.
 *
 * Fungsi murni ([hintOf], [isAdHost], [isVideoContentType], [sameSite]) tidak memakai Android supaya mudah dites.
 */
object WebStreamSniffer {
    /** Alamat stream asli beserta header yang harus dikirim pemutar. */
    data class Result(
        val url: String,
        val isHls: Boolean,
        /** `Referer` (+ `Origin` / `Cookie` bila ada). `User-Agent` dipisah di [userAgent]. */
        val headers: Map<String, String>,
        val userAgent: String,
    )

    /** Dugaan jenis sebuah permintaan jaringan. */
    enum class Hint { HLS, FILE, AMBIGUOUS, NONE }

    const val DEFAULT_TIMEOUT_MS = 30_000L

    private const val PAGE_W = 1280
    private const val PAGE_H = 720
    private const val PREFER_HLS_WAIT_MS = 1_200L
    private const val AUTOPLAY_EVERY_MS = 1_800L
    private const val AUTOPLAY_MAX = 14
    private const val MAX_VERIFY = 8

    private val STREAM_RE = Regex("""\.(m3u8|mp4|webm|mkv)(?=$|[?&#/])""", RegexOption.IGNORE_CASE)
    private val HLS_RE = Regex("""\.m3u8(?=$|[?&#/])""", RegexOption.IGNORE_CASE)

    /** Ekstensi yang pasti bukan stream video (aset halaman, potongan segmen, gambar, teks, font). */
    private val NOT_VIDEO_EXT = setOf(
        "js", "mjs", "css", "json", "xml", "html", "htm", "txt", "vtt", "srt", "ass",
        "jpg", "jpeg", "png", "gif", "webp", "svg", "bmp", "ico", "avif",
        "woff", "woff2", "ttf", "otf", "eot", "map", "wasm",
        "ts", "m4s", "aac", "mp3", "m4a", "key",
    )

    private val AD_HOSTS = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "popads.net", "popcash.net", "propellerads.com", "exoclick.com", "exosrv.com", "adsterra.com",
        "juicyads.com", "trafficjunky.net", "adnxs.com", "taboola.com", "outbrain.com", "mgid.com",
        "revcontent.com", "clickadu.com", "hilltopads.net", "onclickads.net", "adcash.com", "a-ads.com",
        "adsco.re", "histats.com", "popunderjs.com", "syndication.realsrv.com", "realsrv.com",
        "tsyndicate.com", "acscdn.com", "pubfuture.com", "monetag.com", "profitablecpmrate.com",
    )

    private val client by lazy {
        OkHttpClient.Builder()
            .callTimeout(5, TimeUnit.SECONDS)
            .connectTimeout(4, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    // ---------------------------------------------------------------- fungsi murni (tanpa Android)

    /** Host iklan / pelacak yang diblokir selama pencarian. */
    fun isAdHost(host: String?): Boolean {
        val h = host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (h.startsWith("ads.") || h.startsWith("adserver.") || h.startsWith("adservice.")) return true
        return AD_HOSTS.any { h == it || h.endsWith(".$it") }
    }

    /** Ekstensi (huruf kecil) segmen terakhir path, atau "" bila tidak ada. */
    fun pathExtension(url: String): String {
        val path = try { URI(url).path.orEmpty() } catch (_: Exception) { return "" }
        val last = path.substringAfterLast('/')
        return if ('.' in last) last.substringAfterLast('.').lowercase(Locale.ROOT) else ""
    }

    /**
     * Tebak apakah [url] sebuah stream video tanpa jaringan.
     * - [Hint.HLS] / [Hint.FILE]: ekstensi `.m3u8` / `.mp4 .webm .mkv` (di path atau terselip di query, mis. proxy).
     * - [Hint.AMBIGUOUS]: tidak ada ekstensi yang dikenal, tetapi elemen `<video>` memakai `Range` (ciri permintaan media);
     *   perlu diperiksa lewat `Content-Type` ([isVideoContentType]).
     * - [Hint.NONE]: bukan stream (aset halaman, segmen `.ts`/`.m4s`, gambar, ...).
     */
    fun hintOf(url: String, requestHeaders: Map<String, String>): Hint {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return Hint.NONE
        val ext = pathExtension(url)
        if (ext in NOT_VIDEO_EXT && !STREAM_RE.containsMatchIn(url.substringAfter('?', ""))) return Hint.NONE
        if (HLS_RE.containsMatchIn(url)) return Hint.HLS
        if (STREAM_RE.containsMatchIn(url)) return Hint.FILE
        val hasRange = requestHeaders.keys.any { it.equals("Range", ignoreCase = true) }
        return if (hasRange) Hint.AMBIGUOUS else Hint.NONE
    }

    /** `video/(semua)` atau tipe daftar putar HLS. */
    fun isVideoContentType(contentType: String?): Boolean {
        val t = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return t.startsWith("video/") || t == "application/vnd.apple.mpegurl" || t == "application/x-mpegurl" ||
            t == "application/mpegurl" || t == "audio/mpegurl" || t == "audio/x-mpegurl"
    }

    fun isHlsContentType(contentType: String?): Boolean {
        val t = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return t == "application/vnd.apple.mpegurl" || t == "application/x-mpegurl" || t == "application/mpegurl" ||
            t == "audio/mpegurl" || t == "audio/x-mpegurl"
    }

    /** Dua host dianggap satu situs bila dua label terakhirnya sama (cukup untuk memblokir redirect iklan). */
    fun sameSite(a: String?, b: String?): Boolean {
        fun key(h: String?): String {
            val parts = h?.lowercase(Locale.ROOT)?.trimEnd('.')?.split('.').orEmpty()
            return parts.takeLast(2).joinToString(".")
        }
        val ka = key(a)
        return ka.isNotEmpty() && ka == key(b)
    }

    private fun headerOf(headers: Map<String, String>, name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }

    // ---------------------------------------------------------------- API

    /**
     * Buka [pageUrl] di WebView tersembunyi dan kembalikan stream pertama yang ditemukan, atau null kalau
     * tidak ada sampai [timeoutMs] / halaman gagal dimuat. Aman dibatalkan (coroutine dibatalkan = WebView dihancurkan).
     */
    suspend fun sniff(context: Context, pageUrl: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): Result? =
        withContext(Dispatchers.Main.immediate) {
            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<Result?> { cont ->
                    val session = Session(context.applicationContext, pageUrl) { r -> if (cont.isActive) cont.resume(r) }
                    cont.invokeOnCancellation { session.destroyFromAnyThread() }
                    session.start()
                }
            }
        }

    // ---------------------------------------------------------------- sesi WebView

    private class Hit(val url: String, val hls: Boolean, val headers: Map<String, String>)

    private class Session(
        private val app: Context,
        private val pageUrl: String,
        private val onDone: (Result?) -> Unit,
    ) {
        private val main = Handler(Looper.getMainLooper())
        private val done = AtomicBoolean(false)
        private val hits = CopyOnWriteArrayList<Hit>()
        private val verified = AtomicInteger(0)
        private val finishScheduled = AtomicBoolean(false)
        private val startHost: String? = try { URI(pageUrl).host } catch (_: Exception) { null }

        @Volatile private var pageLoaded = false
        private var web: WebView? = null
        private var ua: String = ""
        private var autoplayCount = 0

        @SuppressLint("SetJavaScriptEnabled")
        fun start() {
            val w = try { WebView(app) } catch (_: Exception) { complete(null); return }
            web = w

            ua = w.settings.userAgentString.orEmpty()
                .replace("; wv", "")
                .replace(Regex("""Version/[\d.]+\s"""), "")
                .ifBlank { "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36" }

            w.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                allowFileAccess = false
                allowContentAccess = false
                blockNetworkImage = true
                cacheMode = WebSettings.LOAD_DEFAULT
                userAgentString = ua
            }
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(w, true)
            }
            w.setDownloadListener { _, _, _, _, _ -> /* unduhan dari iklan diabaikan */ }
            w.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            // Tidak ditempel ke layar: beri ukuran supaya pemutar JS di halaman menganggap ada viewport 16:9.
            w.measure(View.MeasureSpec.makeMeasureSpec(PAGE_W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(PAGE_H, View.MeasureSpec.EXACTLY))
            w.layout(0, 0, PAGE_W, PAGE_H)
            w.onResume()

            w.webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean = false
                override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean { result?.cancel(); return true }
                override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean { result?.cancel(); return true }
                override fun onJsBeforeUnload(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean { result?.cancel(); return true }
            }
            w.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    if (request == null) return null
                    return intercept(request)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val u = request?.url ?: return true
                    val scheme = u.scheme?.lowercase(Locale.ROOT)
                    if (scheme != "https" && scheme != "http") return true // intent://, market://, dst.
                    if (isAdHost(u.host)) return true
                    // Setelah halaman termuat, lompatan ke situs lain = redirect/popup iklan.
                    if (pageLoaded && !sameSite(u.host, startHost)) return true
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    muteMedia(view)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    pageLoaded = true
                    muteMedia(view)
                    scheduleAutoplay()
                }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true && hits.isEmpty()) complete(null)
                }
            }

            w.loadUrl(pageUrl)
        }

        // ---- pencegat jaringan (thread WebView, bukan thread utama)

        private fun intercept(request: WebResourceRequest): WebResourceResponse? {
            if (done.get()) return emptyResponse()
            val url = request.url.toString()
            if (isAdHost(request.url.host)) return emptyResponse()

            val reqHeaders = request.requestHeaders.orEmpty()
            when (hintOf(url, reqHeaders)) {
                Hint.HLS -> record(url, true, reqHeaders)
                Hint.FILE -> record(url, false, reqHeaders)
                Hint.AMBIGUOUS -> if (verified.incrementAndGet() <= MAX_VERIFY) {
                    val ct = fetchContentType(url, reqHeaders)
                    if (isVideoContentType(ct)) record(url, isHlsContentType(ct) || HLS_RE.containsMatchIn(url), reqHeaders)
                }
                Hint.NONE -> Unit
            }
            return null // biarkan permintaan lanjut (halaman butuh memuat pemutarnya)
        }

        /** Cek Content-Type sebenarnya dengan GET Range 0-0 memakai header yang sama seperti browser. */
        private fun fetchContentType(url: String, reqHeaders: Map<String, String>): String? = try {
            val b = Request.Builder().url(url).header("User-Agent", ua).header("Range", "bytes=0-0")
            headerOf(reqHeaders, "Referer")?.let { b.header("Referer", it) } ?: b.header("Referer", pageUrl)
            headerOf(reqHeaders, "Origin")?.let { b.header("Origin", it) }
            CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }?.let { b.header("Cookie", it) }
            client.newCall(b.build()).execute().use { r -> if (r.code in 200..299) r.header("Content-Type") else null }
        } catch (_: Exception) {
            null
        }

        private fun record(url: String, hls: Boolean, reqHeaders: Map<String, String>) {
            if (done.get() || hits.any { it.url == url }) return
            val h = linkedMapOf<String, String>()
            h["Referer"] = headerOf(reqHeaders, "Referer") ?: pageUrl
            headerOf(reqHeaders, "Origin")?.let { h["Origin"] = it }
            CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }?.let { h["Cookie"] = it }
            hits.add(Hit(url, hls, h))
            if (hls) {
                main.post { finishBest() }
            } else if (finishScheduled.compareAndSet(false, true)) {
                // Beri HLS kesempatan tiba sebentar lagi: master .m3u8 lebih andal (kualitas adaptif, tanpa batas ukuran).
                main.postDelayed({ finishBest() }, PREFER_HLS_WAIT_MS)
            }
        }

        private fun finishBest() {
            val best = hits.firstOrNull { it.hls } ?: hits.firstOrNull() ?: return
            complete(Result(best.url, best.hls, best.headers, ua))
        }

        // ---- JS bantu (thread utama)

        /** Senyapkan semua video + paksa `play()` selalu muted, supaya tidak ada suara dari WebView tersembunyi. */
        private fun muteMedia(view: WebView?) {
            view?.evaluateJavascript(
                "(function(){try{var P=HTMLMediaElement.prototype;if(!P.__vzMuted){P.__vzMuted=1;var o=P.play;" +
                    "P.play=function(){this.muted=true;this.volume=0;return o.apply(this,arguments)}}" +
                    "document.querySelectorAll('video,audio').forEach(function(m){m.muted=true;m.volume=0})}catch(e){}})()",
                null,
            )
        }

        /** Banyak pemutar baru meminta stream setelah tombol play ditekan: putar otomatis + klik tombol play umum. */
        private fun scheduleAutoplay() {
            if (done.get() || autoplayCount >= AUTOPLAY_MAX) return
            autoplayCount++
            main.postDelayed({
                if (done.get()) return@postDelayed
                web?.evaluateJavascript(
                    "(function(){try{document.querySelectorAll('video').forEach(function(v){v.muted=true;v.volume=0;" +
                        "var p=v.play&&v.play();if(p&&p.catch)p.catch(function(){})});" +
                        "var s='.vjs-big-play-button,.jw-icon-display,.plyr__control--overlaid,.play-button,.btn-play," +
                        "[class*=\"play-btn\"],[class*=\"play_button\"],[class*=\"big-play\"],[aria-label*=\"Play\" i]';" +
                        "var b=document.querySelector(s);if(b&&b.click)b.click()}catch(e){}})()",
                    null,
                )
                scheduleAutoplay()
            }, AUTOPLAY_EVERY_MS)
        }

        // ---- selesai / bersih-bersih

        private fun complete(result: Result?) {
            if (!done.compareAndSet(false, true)) return
            destroy()
            onDone(result)
        }

        fun destroyFromAnyThread() {
            done.set(true)
            if (Looper.myLooper() == Looper.getMainLooper()) destroy() else main.post { destroy() }
        }

        private fun destroy() {
            main.removeCallbacksAndMessages(null)
            val w = web ?: return
            web = null
            try {
                w.stopLoading()
                w.webViewClient = WebViewClient()
                w.webChromeClient = null
                w.loadUrl("about:blank")
                w.onPause()
                w.removeAllViews()
                w.destroy()
            } catch (_: Exception) {
            }
        }

        private fun emptyResponse() =
            WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
    }
}
