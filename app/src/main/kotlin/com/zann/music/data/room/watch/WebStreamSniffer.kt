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
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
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
 * alamat video aslinya: `.m3u8`, `.mp4`, `.webm`, `.mkv`, atau respons dengan `Content-Type: video/xxx` /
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

    /** Situs dengan iklan pra-tayang 30 dtk + hitung mundur butuh waktu lebih lama sebelum film aslinya diminta. */
    const val DEFAULT_TIMEOUT_MS = 60_000L

    /** Ringkasan pencarian terakhir (kandidat + penilaiannya), ditampilkan di layar saat video gagal dimuat. */
    @Volatile var lastReport: String = ""

    private const val DOM_DUMP_JS =
        "(function(){try{var o=[];document.querySelectorAll('video').forEach(function(v){o.push('V['+(v.currentSrc||v.src||'-').slice(-40)+' d='+v.duration+' t='+Math.round(v.currentTime)+' p='+v.paused+' rs='+v.readyState+']')});" +
            "document.querySelectorAll('iframe').forEach(function(f){o.push('F['+(f.src||'-').slice(0,60)+']')});" +
            "var b=[];document.querySelectorAll('button,a,div,span').forEach(function(e){var t=(e.innerText||'').trim();if(t.length>0&&t.length<25&&/lewati|skip|play|tonton|nonton|putar|iklan/i.test(t))b.push(t)});" +
            "return o.slice(0,5).join(' ')+' B['+b.slice(0,6).join(',')+']'}catch(e){return 'js:'+e}})()"

    /** Seberapa awal sebelum batas waktu sesi memilih kandidat "belum jelas" daripada gagal. */
    private const val DEADLINE_MARGIN_MS = 2_500L

    /** Kandidat "belum jelas" dipakai bila tidak ada film yang terkonfirmasi setelah selama ini sejak ia muncul. */
    private const val UNKNOWN_GRACE_MS = 12_000L

    /** HLS VOD lebih pendek dari ini dianggap iklan / klip promosi, bukan film. */
    const val MAX_AD_SECONDS = 120.0

    /** Berkas video lebih kecil dari ini dianggap iklan. */
    const val MAX_AD_BYTES = 20L * 1024 * 1024

    private const val PAGE_W = 1280
    private const val PAGE_H = 720
    private const val PREFER_HLS_WAIT_MS = 1_200L
    private const val AUTOPLAY_EVERY_MS = 1_800L
    private const val AUTOPLAY_MAX = 30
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

    /** `video/xxx` atau tipe daftar putar HLS. */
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

    // ---- deteksi iklan (fungsi murni)

    private val AD_URL_RE = Regex(
        """(^|[^a-z0-9])(ads?|adserver|adserving|adv|advert\w*|vast|vpaid|preroll|pre-roll|midroll|postroll|promo|sponsor\w*|banner|iklan|commercial|imasdk)([^a-z0-9]|$)""",
        RegexOption.IGNORE_CASE,
    )

    /** URL yang dari namanya jelas iklan (`/ads/`, `preroll.mp4`, `vast.xml`, `iklan_30s.m3u8`, ...). */
    fun isAdLikeUrl(url: String): Boolean {
        val rest = url.substringAfter("://", url)
        return AD_URL_RE.containsMatchIn(rest)
    }

    /** Daftar putar master HLS (berisi varian, bukan segmen). */
    fun isHlsMaster(playlist: String): Boolean = playlist.contains("#EXT-X-STREAM-INF")

    /** Alamat varian pertama pada master playlist, sudah dibuat absolut terhadap [baseUrl]; null bila tidak ada. */
    fun firstVariantUrl(master: String, baseUrl: String): String? {
        val lines = master.lineSequence().map { it.trim() }.toList()
        val i = lines.indexOfFirst { it.startsWith("#EXT-X-STREAM-INF") }
        if (i < 0) return null
        val uri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return null
        return try { URI(baseUrl).resolve(uri).toString() } catch (_: Exception) { null }
    }

    /**
     * Total durasi (detik) media playlist HLS dari jumlah `#EXTINF`, atau null bila bukan VOD
     * (tidak ada `#EXT-X-ENDLIST` = siaran langsung, atau tidak ada segmen).
     */
    fun hlsVodSeconds(playlist: String): Double? {
        if (!playlist.contains("#EXT-X-ENDLIST")) return null
        var total = 0.0
        var any = false
        playlist.lineSequence().forEach { line ->
            if (line.startsWith("#EXTINF:")) {
                val d = line.removePrefix("#EXTINF:").substringBefore(',').trim().toDoubleOrNull()
                if (d != null) { total += d; any = true }
            }
        }
        return if (any) total else null
    }

    /** Penilaian sebuah kandidat stream. */
    enum class Verdict { MAIN, UNKNOWN, AD }

    /** Berkas video: kecil = iklan, besar = film, ukuran tidak diketahui = belum jelas. */
    fun verdictForSize(totalBytes: Long?): Verdict = when {
        totalBytes == null || totalBytes <= 0 -> Verdict.UNKNOWN
        totalBytes < MAX_AD_BYTES -> Verdict.AD
        else -> Verdict.MAIN
    }

    /** HLS: VOD pendek = iklan, VOD panjang / siaran langsung = film, tidak terbaca = belum jelas. */
    fun verdictForHls(playlist: String?, vodSeconds: Double?): Verdict = when {
        playlist == null -> Verdict.UNKNOWN
        vodSeconds != null -> if (vodSeconds < MAX_AD_SECONDS) Verdict.AD else Verdict.MAIN
        playlist.contains("#EXTINF") -> Verdict.MAIN // tanpa ENDLIST = live
        else -> Verdict.UNKNOWN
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
                    val session = Session(context.applicationContext, pageUrl, { r -> if (cont.isActive) cont.resume(r) }, timeoutMs)
                    cont.invokeOnCancellation { session.destroyFromAnyThread() }
                    session.start()
                }
            }
        }

    // ---------------------------------------------------------------- sesi WebView

    private class Hit(val url: String, val hls: Boolean, val headers: Map<String, String>, val verdict: Verdict, val at: Long)

    private class Session(
        private val app: Context,
        private val pageUrl: String,
        private val onDone: (Result?) -> Unit,
        private val deadlineMs: Long,
    ) {
        private val main = Handler(Looper.getMainLooper())
        private val done = AtomicBoolean(false)
        private val hits = CopyOnWriteArrayList<Hit>()
        private val verified = AtomicInteger(0)
        private val finishScheduled = AtomicBoolean(false)
        private val startHost: String? = try { URI(pageUrl).host } catch (_: Exception) { null }
        private val seen = CopyOnWriteArrayList<String>()
        private val log = CopyOnWriteArrayList<String>()
        private val blockedNav = AtomicInteger(0)
        private val adBlocked = AtomicInteger(0)
        @Volatile private var pageError: String? = null
        @Volatile private var domDump: String? = null
        private val others = CopyOnWriteArrayList<String>()
        private val pool: ExecutorService = Executors.newFixedThreadPool(3)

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
                    if (isAdHost(u.host)) { adBlocked.incrementAndGet(); return true }
                    // Setelah halaman termuat, lompatan HALAMAN UTAMA ke situs lain = redirect/popup iklan.
                    // Bingkai (iframe) pemutar di domain lain harus tetap boleh dimuat.
                    if (request?.isForMainFrame == true && pageLoaded && !sameSite(u.host, startHost)) { blockedNav.incrementAndGet(); return true }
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
                    if (request?.isForMainFrame == true && hits.isEmpty()) {
                        pageError = "${error?.errorCode} ${error?.description}"
                        complete(null)
                    }
                }
            }

            w.loadUrl(pageUrl)
            main.postDelayed({ finishAtDeadline() }, deadlineMs - DEADLINE_MARGIN_MS)
        }

        // ---- pencegat jaringan (thread WebView, bukan thread utama)

        private fun intercept(request: WebResourceRequest): WebResourceResponse? {
            if (done.get()) return emptyResponse()
            val url = request.url.toString()
            if (isAdHost(request.url.host)) { adBlocked.incrementAndGet(); return emptyResponse() }

            val reqHeaders = request.requestHeaders.orEmpty()
            when (hintOf(url, reqHeaders)) {
                Hint.HLS -> record(url, true, reqHeaders)
                Hint.FILE -> record(url, false, reqHeaders)
                Hint.AMBIGUOUS -> if (verified.incrementAndGet() <= MAX_VERIFY) {
                    val ct = fetchContentType(url, reqHeaders)
                    if (isVideoContentType(ct)) record(url, isHlsContentType(ct) || HLS_RE.containsMatchIn(url), reqHeaders)
                }
                Hint.NONE -> noteOther(url)
            }
            return null // biarkan permintaan lanjut (halaman butuh memuat pemutarnya)
        }

        /** Catat permintaan yang mungkin bagian dari pemutar (manifest/segmen/API) untuk laporan diagnosa. */
        private fun noteOther(url: String) {
            val ext = pathExtension(url)
            if (ext in setOf("js", "mjs", "css", "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "woff", "woff2", "ttf", "otf", "map", "avif", "html", "htm")) return
            if (others.size >= 60) return
            val interesting = ext in setOf("ts", "m4s", "mpd", "txt", "bin", "dat", "key", "json", "php") ||
                Regex("(playlist|manifest|master|stream|video|embed|player|source|hls|m3u8|mpd|movie|film)", RegexOption.IGNORE_CASE).containsMatchIn(url)
            if (interesting) others.add(shortUrl(url))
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

        /** Tangkap kandidat; penilaian (iklan / film) dikerjakan di thread latar supaya halaman tidak tertahan. */
        private fun record(url: String, hls: Boolean, reqHeaders: Map<String, String>) {
            if (done.get() || seen.contains(url)) return
            seen.add(url)
            if (isAdLikeUrl(url)) { log.add("IKLAN(nama) " + shortUrl(url)); return } // namanya sudah jelas iklan
            val h = linkedMapOf<String, String>()
            h["Referer"] = headerOf(reqHeaders, "Referer") ?: pageUrl
            headerOf(reqHeaders, "Origin")?.let { h["Origin"] = it }
            CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }?.let { h["Cookie"] = it }
            try {
                pool.execute {
                    val verdict = if (hls) judgeHls(url, h) else judgeFile(url, h)
                    main.post { onJudged(Hit(url, hls, h, verdict, System.currentTimeMillis())) }
                }
            } catch (_: Exception) {
            }
        }

        private fun onJudged(hit: Hit) {
            if (done.get()) return
            log.add(hit.verdict.name + (if (hit.hls) " hls " else " file ") + shortUrl(hit.url))
            if (hit.verdict == Verdict.AD) return
            hits.add(hit)
            if (hit.verdict == Verdict.MAIN) {
                // Beri HLS kesempatan tiba sebentar lagi (lebih andal: kualitas adaptif, tanpa batas ukuran).
                if (hit.hls) finishBest()
                else if (finishScheduled.compareAndSet(false, true)) main.postDelayed({ finishBest() }, PREFER_HLS_WAIT_MS)
            } else {
                // Belum jelas: tunggu film terkonfirmasi; kalau tak kunjung datang, pakai yang ini.
                main.postDelayed({ finishUnknownIfStale() }, UNKNOWN_GRACE_MS)
            }
        }

        private fun get(url: String, h: Map<String, String>, range: String?): okhttp3.Response? = try {
            val b = Request.Builder().url(url).header("User-Agent", ua)
            h["Referer"]?.let { b.header("Referer", it) }
            h["Origin"]?.let { b.header("Origin", it) }
            h["Cookie"]?.let { b.header("Cookie", it) }
            range?.let { b.header("Range", it) }
            client.newCall(b.build()).execute()
        } catch (_: Exception) {
            null
        }

        private fun fetchText(url: String, h: Map<String, String>): String? =
            get(url, h, null)?.use { r -> if (r.isSuccessful) r.peekBody(2L * 1024 * 1024).string() else null }

        /** Ukuran total berkas lewat `Content-Range` (GET Range 0-0), atau `Content-Length`. */
        private fun fetchSize(url: String, h: Map<String, String>): Long? =
            get(url, h, "bytes=0-0")?.use { r ->
                if (!r.isSuccessful) return@use null
                r.header("Content-Range")?.substringAfterLast('/')?.trim()?.toLongOrNull()
                    ?: if (r.code == 200) r.header("Content-Length")?.toLongOrNull() else null
            }

        private fun judgeFile(url: String, h: Map<String, String>): Verdict = verdictForSize(fetchSize(url, h))

        private fun judgeHls(url: String, h: Map<String, String>): Verdict {
            var text = fetchText(url, h) ?: return Verdict.UNKNOWN
            if (isHlsMaster(text)) {
                val variant = firstVariantUrl(text, url) ?: return Verdict.UNKNOWN
                // Master dari situs iklan / promo biasanya berisi varian ber-nama iklan; pakai varian untuk durasinya.
                if (isAdLikeUrl(variant)) return Verdict.AD
                text = fetchText(variant, h) ?: return Verdict.MAIN // master tanpa varian terbaca: percayai master
            }
            return verdictForHls(text, hlsVodSeconds(text))
        }

        private fun finishBest() {
            val best = hits.firstOrNull { it.hls && it.verdict == Verdict.MAIN }
                ?: hits.firstOrNull { it.verdict == Verdict.MAIN }
                ?: return
            complete(Result(best.url, best.hls, best.headers, ua))
        }

        private fun finishUnknownIfStale() {
            if (done.get() || hits.any { it.verdict == Verdict.MAIN }) return
            val now = System.currentTimeMillis()
            val u = hits.firstOrNull { it.verdict == Verdict.UNKNOWN && now - it.at >= UNKNOWN_GRACE_MS - 200 } ?: return
            complete(Result(u.url, u.hls, u.headers, ua))
        }

        /** Mendekati batas waktu: lebih baik memutar kandidat "belum jelas" daripada gagal; iklan terkonfirmasi tidak pernah dipilih. */
        private fun finishAtDeadline() {
            if (done.get()) return
            val best = hits.firstOrNull { it.verdict == Verdict.MAIN } ?: hits.firstOrNull { it.verdict == Verdict.UNKNOWN }
            if (best != null) { complete(Result(best.url, best.hls, best.headers, ua)); return }
            // Gagal: ambil kondisi halaman (video, iframe, tombol) untuk laporan, lalu selesai.
            val w = web
            if (w == null) { complete(null); return }
            val fin = AtomicBoolean(false)
            val go = { if (fin.compareAndSet(false, true)) complete(null) }
            main.postDelayed({ go() }, 1_500L)
            try {
                w.evaluateJavascript(DOM_DUMP_JS) { v -> if (v != null) domDump = v.take(500); go() }
            } catch (_: Exception) {
                go()
            }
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
                        "var b=document.querySelector(s);if(b&&b.click)b.click();" +
                        "document.querySelectorAll('iframe').forEach(function(f){try{var d=f.contentDocument;if(!d)return;" +
                        "d.querySelectorAll('video').forEach(function(v){v.muted=true;var p=v.play&&v.play();if(p&&p.catch)p.catch(function(){})});" +
                        "var c=d.querySelector(s);if(c&&c.click)c.click()}catch(e){}})}catch(e){}})()",
                    null,
                )
                skipAds()
                scheduleAutoplay()
            }, AUTOPLAY_EVERY_MS)
        }

        /**
         * Lewati iklan pra-tayang: lompat ke akhir video pendek (<= 2 menit, biasanya iklan) supaya pemutar halaman
         * lanjut meminta film aslinya, dan klik tombol "Lewati / Skip" yang sudah aktif.
         */
        private fun skipAds() {
            web?.evaluateJavascript(
                "(function(){try{document.querySelectorAll('video').forEach(function(v){var d=v.duration;" +
                    "if(isFinite(d)&&d>0&&d<=120&&v.readyState>=2&&v.currentTime<d-0.5){try{v.currentTime=d-0.1}catch(e){}}});" +
                    "var re=/^(lewati|skip)( ad| ads| iklan)?\\s*[>\u203a\u00bb]*$/i;" +
                    "document.querySelectorAll('button,a,div,span').forEach(function(e){var t=(e.innerText||'').trim();" +
                    "if(t.length>0&&t.length<20&&re.test(t)&&e.click)e.click()})}catch(e){}})()",
                null,
            )
        }

        // ---- selesai / bersih-bersih

        private fun shortUrl(u: String): String {
            val x = u.substringAfter("://")
            return if (x.length > 70) x.take(70) + "…" else x
        }

        private fun buildReport(result: Result?): String = buildString {
            append(if (result != null) "OK " else "GAGAL ")
            append("halaman=").append(if (pageLoaded) "termuat" else "belum termuat")
            pageError?.let { append(" galat=").append(it) }
            append(" kandidat=").append(log.size)
            append(" iklanDiblok=").append(adBlocked.get())
            append(" navDiblok=").append(blockedNav.get())
            append(" autoplay=").append(autoplayCount)
            domDump?.let { append('\n').append("DOM ").append(it) }
            log.takeLast(4).forEach { append('\n').append(it) }
            others.distinct().takeLast(5).forEach { append('\n').append("req ").append(it) }
        }

        private fun complete(result: Result?) {
            if (!done.compareAndSet(false, true)) return
            lastReport = buildReport(result)
            destroy()
            onDone(result)
        }

        fun destroyFromAnyThread() {
            done.set(true)
            if (Looper.myLooper() == Looper.getMainLooper()) destroy() else main.post { destroy() }
        }

        private fun destroy() {
            main.removeCallbacksAndMessages(null)
            try { pool.shutdownNow() } catch (_: Exception) {}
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
