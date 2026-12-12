package com.zann.music

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.zann.music.core.db.VibelysDatabase
import com.zann.music.core.feature.Features
import com.zann.music.core.seal.ApiKeyInterceptor
import com.zann.music.core.seal.Sealed
import com.zann.music.core.settings.Prefs
import com.zann.music.playback.StreamUrlCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.zann.engine.YouTubeMusic
import com.zann.engine.net.BrowserAgents
import com.zann.engine.net.InnerTube
import com.zann.engine.net.VisitorStore
import com.zann.engine.net.YtLocale
import okhttp3.OkHttpClient

class VibelysApp : Application(), SingletonImageLoader.Factory {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        // the sealed strings (docs/spec/SEAL.md) open from the signing certificate: first, in every process (the crash
        // screen's too); the engine reads its browser user agents from them
        Sealed.init(this)
        com.zann.music.ui.components.VibelysLogo.init(this)
        BrowserAgents.source = Sealed::get
        // debug builds report disk and network work on the main thread in logcat (tag StrictMode); never in release
        if (BuildConfig.DEBUG) {
            android.os.StrictMode.setThreadPolicy(
                android.os.StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build(),
            )
        }
        val t0 = android.os.SystemClock.uptimeMillis()
        // pindahkan database bernama lama sebelum ada yang membukanya (proses utama saja)
        if (isMainProcess()) com.zann.music.core.LegacyNames.migrateDatabase(this, com.zann.music.core.db.VibelysDatabase.FILE_NAME)
        graph = AppGraph(this)
        // the crash screen runs in its own process (":crash"); starting every feature there could crash it again
        if (!isMainProcess()) return
        for (feature in Features.all) {
            val t = android.os.SystemClock.uptimeMillis()
            runCatching { feature.onAppStart(this, graph) }
                .onFailure { android.util.Log.e("VIBELYS", "feature ${feature.id} failed to start", it) }
            val ms = android.os.SystemClock.uptimeMillis() - t
            if (ms >= 15) android.util.Log.i("VibelysPerf", "start of ${feature.id}: $ms ms")
        }
        android.util.Log.i("VibelysPerf", "app start: ${android.os.SystemClock.uptimeMillis() - t0} ms")
    }

    private fun isMainProcess(): Boolean {
        val name =
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                getProcessName()
            } else {
                runCatching { java.io.File("/proc/self/cmdline").readText().trim('\u0000', ' ', '\n') }.getOrNull()
            }
        return name == null || name == packageName
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { graph.http }))
                com.zann.music.feature.library.LibraryImages.components(context, this)
                // "Kualitas gambar" of the performance mode
                add(com.zann.music.feature.performance.PerfImages)
            }
            .crossfade(true)
            .let { com.zann.music.feature.library.LibraryImages.configure(context, it) }
            .build()
}

/** Objects that live as long as the process. */
class AppGraph(context: Context) {
    val app: Context = context.applicationContext

    /** For work that should outlive a screen (syncs, downloads, imports). */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Every call of the app; requests for its own server carry the streaming API's key ([ApiKeyInterceptor]). */
    val http: OkHttpClient = InnerTube.defaultHttpClient().newBuilder().addNetworkInterceptor(ApiKeyInterceptor).build()

    val db: VibelysDatabase by lazy { VibelysDatabase.open(app) }

    val prefs = Prefs(app)

    val youtube =
        YouTubeMusic(
            InnerTube(
                http = http,
                locale = YtLocale("id", "ID"),
                visitors = PrefsVisitorStore(context.getSharedPreferences("engine", Context.MODE_PRIVATE)),
            ),
        )

    val streams = StreamUrlCache(youtube, http, prefs) { db }
}

private class PrefsVisitorStore(private val prefs: SharedPreferences) : VisitorStore {
    override fun load(): String? = prefs.getString("visitor", null)

    override fun save(visitorData: String) {
        prefs.edit().putString("visitor", visitorData).apply()
    }
}

val Context.graph: AppGraph get() = (applicationContext as VibelysApp).graph
