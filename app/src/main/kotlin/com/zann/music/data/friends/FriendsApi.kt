package com.zann.music.data.friends

import com.zann.music.data.profile.AccountSync
import com.zann.music.data.profile.ProfileTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Satu pengguna VIBELYS di hasil pencarian / daftar teman. [relation]: none, sent, incoming, friends. */
data class FriendUser(
    val username: String,
    val verified: Boolean,
    val official: Boolean,
    val badges: List<String>,
    val effects: List<String> = emptyList(),
    val relation: String = "none",
    val tags: List<ProfileTag> = emptyList(),
    val checks: Int = 0,
    /** Warna centang (#RRGGBB) pilihan owner; kosong = biru bawaan. */
    val checkColor: String = "",
    /** Versi foto profil di server (0 = belum punya foto). */
    val av: Long = 0L,
    /** Animasi (aura) yang dipakai pengguna ini; kosong = tidak ada / profil privat. */
    val fx: String = "",
    /** API Streak pemberian owner; null = tidak punya. */
    val flame: com.zann.music.data.profile.FlameGrant? = null,
)

/** Profil publik pengguna + daftar temannya. Terbuka untuk semua pengguna yang sudah login. */
data class FriendFav(val id: String, val title: String, val artist: String, val thumbnail: String)
/** Statistik dengar yang dibagikan pemilik profil. */
data class FriendStats(val timeMs: Long = 0L, val songs: Int = 0, val streak: Int = 0, val best: Int = 0, val monthMs: Long = 0L)

data class FriendProfile(
    val user: FriendUser, val friends: List<FriendUser>,
    val stats: FriendStats? = null, val listenerNo: Int? = null, val rank: Int? = null, val created: String = "",
    val bio: String = "", val banner: Int = 0, val effect: String = "", val fx: String = "", val cfx: String = "", val frm: String = "", val cvr: String = "",
    val pinned: List<String> = emptyList(), val favorites: List<FriendFav> = emptyList(),
    val listening: FriendListening? = null,
    val bannerVer: Long = 0L,
    /** Versi video sampul di server (0 = sampul bukan video). */
    val bannerVideoVer: Long = 0L,
    /** Profil dibuat privat oleh pemiliknya. */
    val hidden: Boolean = false,
)

/** Lagu yang sedang diputar teman (ditampilkan di profilnya seperti Rich Presence). */
data class FriendListening(val title: String, val artist: String, val artwork: String?, val playing: Boolean)

data class FriendLists(val friends: List<FriendUser>, val incoming: List<FriendUser>, val sent: List<FriendUser>)

/** Cari username dan berteman lewat server panel admin (admin-server). Butuh ANALYTICS_URL terisi saat build. */
object FriendsApi {
    /** Alamat sampul kustom publik. null = pengguna belum memakai sampul foto (tampil preset). */
    fun bannerUrl(username: String, ver: Long): String? {
        val base = com.zann.music.BuildConfig.ANALYTICS_URL
        if (ver <= 0L || base.isBlank()) return null
        return base.trimEnd('/') + "/v1/banner/" + username.lowercase() + "?v=" + ver
    }

    /** Alamat video sampul publik. null = pengguna tidak memakai video sampul. */
    fun bannerVideoUrl(username: String, ver: Long): String? {
        val base = com.zann.music.BuildConfig.ANALYTICS_URL
        if (ver <= 0L || base.isBlank()) return null
        return base.trimEnd('/') + "/v1/banner/video/" + username.lowercase() + "?v=" + ver
    }

    /** Alamat foto profil publik. null = pengguna belum mengunggah foto. */
    fun avatarUrl(username: String, av: Long): String? {
        val base = com.zann.music.BuildConfig.ANALYTICS_URL
        if (av <= 0L || base.isBlank()) return null
        return base.trimEnd('/') + "/v1/avatar/" + username.lowercase() + "?v=" + av
    }

    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client by lazy { OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build() }

    internal suspend fun call(path: String, extra: JSONObject.() -> Unit = {}): JSONObject? = withContext(Dispatchers.IO) {
        val cred = AccountSync.credentials() ?: return@withContext null
        val body = JSONObject().put("u", cred.username).put("s", cred.secret).apply(extra)
        runCatching {
            val req = Request.Builder()
                .url(cred.baseUrl.trimEnd('/') + (if (path.startsWith("chat/") || path.startsWith("push/") || path.startsWith("owner/")) "/v1/" else "/v1/friends/") + path)
                .header("x-zann-key", cred.key)
                .post(body.toString().toRequestBody(JSON))
                .build()
            client.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) null else JSONObject(text)
            }
        }.getOrNull()
    }

    internal fun parse(a: JSONArray?, relation: String? = null): List<FriendUser> =
        (0 until (a?.length() ?: 0)).mapNotNull { i ->
            val o = a?.optJSONObject(i) ?: return@mapNotNull null
            val b = o.optJSONArray("badges")
            val e = o.optJSONArray("effects")
            FriendUser(
                username = o.optString("username"),
                verified = o.optBoolean("verified"),
                official = o.optBoolean("official"),
                badges = (0 until (b?.length() ?: 0)).map { b!!.optString(it) },
                effects = (0 until (e?.length() ?: 0)).map { e!!.optString(it) },
                relation = relation ?: o.optString("relation", "none"),
                tags = o.optJSONArray("tags")?.let { ta -> (0 until ta.length()).mapNotNull { j -> ta.optJSONObject(j)?.let { t -> ProfileTag(t.optString("n"), t.optString("c", "#8E8E93")).takeIf { it.name.isNotBlank() } } } } ?: emptyList(),
                checks = o.optInt("checks", 0),
                checkColor = o.optString("check_color", ""),
                av = o.optLong("av", 0L),
                fx = o.optString("fx", ""),
                flame = com.zann.music.data.profile.FlameGrant.fromJson(o.optJSONObject("flame")),
            )
        }

    /** null = gagal tersambung / belum login ke panel. */
    suspend fun search(q: String): List<FriendUser>? = call("search") { put("q", q) }?.let { parse(it.optJSONArray("results")) }

    suspend fun add(username: String): String? = call("add") { put("to", username) }?.optString("relation")

    suspend fun respond(username: String, accept: Boolean): Boolean = call("respond") { put("from", username); put("accept", accept) } != null

    suspend fun remove(username: String): Boolean = call("remove") { put("to", username) } != null

    /** Lapor lagu yang sedang diputar (now != null), atau hapus status (now == null). */
    suspend fun setListening(now: com.zann.music.data.profile.ListeningPresence.Now?): Boolean = call("presence") {
        if (now == null) {
            put("clear", true)
        } else {
            put("title", now.title)
            put("artist", now.artist)
            put("artwork", now.artwork ?: "")
            put("playing", now.playing)
        }
    } != null

    /**
     * Khusus owner: atur API Streak akun [to]. Pilih salah satu: [value] (nilai mutlak), [delta] (tambah/kurang) atau [clear].
     * Server menolak (403) kalau akun ini bukan owner. Hasil null = gagal / ditolak.
     */
    suspend fun ownerSetFlame(
        to: String, value: Int? = null, delta: Int? = null, style: String? = null, label: String? = null, clear: Boolean = false,
    ): com.zann.music.data.profile.FlameGrant? = withContext(Dispatchers.IO) {
        val r = call("owner/flame") {
            put("to", to)
            if (clear) put("clear", true) else {
                value?.let { put("value", it) }
                delta?.let { put("delta", it) }
                style?.let { put("style", it) }
                label?.let { put("label", it) }
            }
        } ?: return@withContext null
        if (!r.optBoolean("ok")) return@withContext null
        com.zann.music.data.profile.FlameGrant.fromJson(r.optJSONObject("flame")) ?: com.zann.music.data.profile.FlameGrant(0)
    }

    suspend fun list(): FriendLists? = call("list")?.let {
        FriendLists(parse(it.optJSONArray("friends"), "friends"), parse(it.optJSONArray("incoming"), "incoming"), parse(it.optJSONArray("sent"), "sent"))
    }

    /** null = gagal tersambung / belum login / username tidak ditemukan. */
    suspend fun profile(username: String): FriendProfile? = call("profile") { put("to", username) }?.let {
        val p = parse(JSONArray().put(it.optJSONObject("profile")), "friends").firstOrNull() ?: return@let null
        val pub = it.optJSONObject("pub") ?: JSONObject()
        val pins = pub.optJSONArray("pinned"); val favs = pub.optJSONArray("favorites")
        val st = pub.optJSONObject("stats")
        val prof = it.optJSONObject("profile")
        FriendProfile(
            p, parse(it.optJSONArray("friends")),
            stats = st?.let { x -> FriendStats(x.optLong("time_ms"), x.optInt("songs"), x.optInt("streak"), x.optInt("best"), x.optLong("month_ms")) },
            listenerNo = prof?.takeIf { x -> !x.isNull("listener_no") }?.optInt("listener_no", -1)?.takeIf { n -> n > 0 },
            rank = prof?.takeIf { x -> !x.isNull("rank") }?.optInt("rank", -1)?.takeIf { n -> n > 0 },
            created = prof?.optString("created").orEmpty(),
            hidden = pub.optBoolean("hidden", false),
            bio = pub.optString("bio"), banner = pub.optInt("banner"), effect = pub.optString("effect"), fx = pub.optString("fx"), cfx = pub.optString("cfx"), frm = pub.optString("frm"), cvr = pub.optString("cvr"),
            pinned = (0 until (pins?.length() ?: 0)).map { i -> pins!!.optString(i) },
            favorites = (0 until (favs?.length() ?: 0)).mapNotNull { i -> favs!!.optJSONObject(i)?.let { f -> FriendFav(f.optString("id"), f.optString("title"), f.optString("artist"), f.optString("thumbnail")) } },
            listening = it.optJSONObject("listening")?.let { l ->
                FriendListening(
                    l.optString("title"), l.optString("artist"),
                    l.optString("artwork").takeIf { s -> s.isNotBlank() && s != "null" },
                    l.optBoolean("playing"),
                )
            },
            bannerVer = it.optLong("banner_ver"),
            bannerVideoVer = it.optLong("banner_video_ver"),
        )
    }
}
