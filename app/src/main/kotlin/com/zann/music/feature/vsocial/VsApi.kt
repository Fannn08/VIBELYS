package com.zann.music.feature.vsocial

import android.content.Context
import com.zann.music.BuildConfig
import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.FlameGrant
import com.zann.music.data.profile.NameEffect
import com.zann.music.data.profile.ProfileCover
import com.zann.music.data.profile.ProfileFx
import com.zann.music.feature.social.SocialIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Satu pengguna di daftar teman / hasil cari. [relation]: none, sent, incoming, friends. */
data class VsUser(
    val username: String,
    val verified: Boolean = false,
    val official: Boolean = false,
    val relation: String = "none",
    val av: Long = 0L,
    val effect: NameEffect = NameEffect.NONE,
    val frame: AvatarFrame = AvatarFrame.NONE,
    val fx: ProfileFx = ProfileFx.NONE,
    val cover: ProfileCover = ProfileCover.NONE,
    /** Tag di samping nama (DEVELOPER, OWNER, ...) dari admin: nama + warna #RRGGBB. */
    val tags: List<Pair<String, String>> = emptyList(),
    /** Jumlah centang biru (0..5) dan warnanya. */
    val checks: Int = 0,
    val checkColor: String = "",
    /** API Streak pemberian owner (null = tidak ada). Datang dari server, tidak pernah dikirim balik oleh aplikasi. */
    val flame: FlameGrant? = null,
)

data class VsLists(val friends: List<VsUser>, val incoming: List<VsUser>, val sent: List<VsUser>)

data class VsMessage(
    val id: Long,
    val mine: Boolean,
    val text: String,
    val ts: Long,
    val delivered: Boolean = false,
    val read: Boolean = false,
    val kind: String = "text",
    val deleted: Boolean = false,
    /** Hanya untuk pesan lokal yang belum sampai ke server. */
    val localId: Long = 0L,
    val pending: Boolean = false,
    val failed: Boolean = false,
    val media: Long = 0L,
    val dur: Int = 0,
)

data class VsStreak(val count: Int = 0, val atRisk: Boolean = false)

data class VsRoom(val user: VsUser, val last: VsMessage, val unread: Int, val streak: VsStreak)

data class VsThread(
    val peer: VsUser,
    val messages: List<VsMessage>,
    val receipts: Map<Long, Pair<Boolean, Boolean>>,
    val streak: VsStreak,
    val gone: Set<Long>,
    val hidden: Set<Long>,
)

/**
 * Teman dan chat lewat server VIBELYS (admin-server: friends.js, chat.js). Masuknya lewat akun Google yang sudah
 * dipasang di Tahap 2: `u` = username, `s` = token perangkat ini ([SocialIdentity]). Tidak ada yang dicatat ke log.
 */
object VsApi {
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client by lazy { OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build() }

    fun avatarUrl(username: String, av: Long): String? {
        val base = BuildConfig.ANALYTICS_URL
        if (av <= 0L || base.isBlank()) return null
        return base.trimEnd('/') + "/v1/avatar/" + username.lowercase() + "?v=" + av
    }

    /** Nama pengguna kita sendiri, null = belum masuk / belum memilih username. */
    suspend fun me(context: Context): String? = SocialIdentity.current(context.applicationContext)?.username

    internal suspend fun call(context: Context, path: String, extra: JSONObject.() -> Unit = {}): JSONObject? =
        withContext(Dispatchers.IO) {
            val base = BuildConfig.ANALYTICS_URL
            if (base.isBlank()) return@withContext null
            val user = SocialIdentity.current(context.applicationContext) ?: return@withContext null
            val name = user.username ?: return@withContext null
            val body = JSONObject().put("u", name).put("s", user.token).apply(extra)
            runCatching {
                val req = Request.Builder()
                    .url(base.trimEnd('/') + "/v1/" + path)
                    .header("x-zann-key", BuildConfig.ANALYTICS_KEY)
                    .post(body.toString().toRequestBody(JSON))
                    .build()
                client.newCall(req).execute().use { r ->
                    val text = r.body?.string().orEmpty()
                    if (!r.isSuccessful) null else JSONObject(text)
                }
            }.getOrNull()
        }

    private fun users(a: JSONArray?, relation: String? = null): List<VsUser> =
        (0 until (a?.length() ?: 0)).mapNotNull { i ->
            val o = a?.optJSONObject(i) ?: return@mapNotNull null
            userOf(o, relation)
        }

    internal fun userOf(o: JSONObject, relation: String? = null): VsUser? {
        val name = o.optString("username")
        if (name.isBlank()) return null
        // seperti 2.1.17: hiasan yang dipilih siapa pun tampil ke semua orang, tanpa menunggu diberi admin
        val effect = NameEffect.fromKey(o.optString("effect"))
        val frame = AvatarFrame.fromKey(o.optString("frm"))
        val fx = ProfileFx.fromKey(o.optString("fx"))
        val cover = ProfileCover.fromKey(o.optString("cvr"))
        return VsUser(
            name, o.optBoolean("verified"), o.optBoolean("official"), relation ?: o.optString("relation", "none"), o.optLong("av", 0L),
            effect = effect,
            frame = frame,
            fx = fx,
            cover = cover,
            tags = o.optJSONArray("tags")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { t -> t.optString("n").takeIf { n -> n.isNotBlank() }?.let { n -> n to t.optString("c") } } } }.orEmpty(),
            checks = o.optInt("checks", 0),
            checkColor = o.optString("check_color"),
            flame = FlameGrant.fromJson(o.optJSONObject("flame")),
        )
    }

    private fun strings(a: JSONArray?): List<String> =
        (0 until (a?.length() ?: 0)).map { a?.optString(it).orEmpty() }.filter { it.isNotBlank() }

    private fun msg(o: JSONObject) = VsMessage(
        id = o.optLong("id"), mine = o.optBoolean("mine"), text = o.optString("text"), ts = o.optLong("ts"),
        delivered = o.optBoolean("delivered"), read = o.optBoolean("read"),
        kind = o.optString("kind", "text").ifBlank { "text" }, deleted = o.optBoolean("deleted"),
        media = o.optLong("media"), dur = o.optInt("dur"),
    )

    private fun streak(o: JSONObject?) = if (o == null) VsStreak() else VsStreak(o.optInt("count"), o.optBoolean("at_risk"))

    private fun ids(a: JSONArray?): Set<Long> =
        if (a == null) emptySet() else (0 until a.length()).map { a.optLong(it) }.filter { it > 0 }.toSet()

    // ---- hiasan profil ----

    /**
     * Kirim pilihan hiasan lewat `/v1/sync` (penyimpanan yang sama dengan VIBELYS 2.1.17). Server mengganti seluruh
     * profil, jadi bio, favorit, statistik, dll. dibaca dulu lalu dikirim ulang. false = tidak terkirim.
     */
    suspend fun publishLook(context: Context, effect: String, frame: String, fx: String, cover: String): Boolean {
        val name = me(context) ?: return false
        val own = call(context, "profile/mine") ?: return false
        val shared = call(context, "friends/profile") { put("to", name) } ?: return false
        val p = shared.optJSONObject("pub") ?: JSONObject()
        own.optJSONObject("own")?.let { o -> o.keys().forEach { k -> p.put(k, o.get(k)) } }
        // profil privat tetap privat: server hanya memperbarui salinan milik sendiri
        // cfx = efek tepi sampul; satu aura dipakai di seluruh app, jadi ikut fx (sebelumnya tidak ikut terkirim)
        p.put("effect", effect).put("frm", frame).put("fx", fx).put("cvr", cover).put("cfx", fx)
        val res = call(context, "sync") {
            put("p", p); put("v", BuildConfig.VERSION_NAME); put("device", android.os.Build.MODEL)
        }
        return res?.optString("status") == "ok"
    }

    // ---- profil lengkap: foto, sampul, bio ----

    /** Sampul kustom: `<base>/v1/banner/<user>?v=<versi>`; null kalau belum ada. */
    fun bannerUrl(username: String, ver: Long): String? {
        val base = BuildConfig.ANALYTICS_URL
        if (ver <= 0L || base.isBlank()) return null
        return base.trimEnd('/') + "/v1/banner/" + username.lowercase() + "?v=" + ver
    }

    /** Video sampul: `<base>/v1/banner/video/<user>?v=<versi>`; null kalau pengguna tidak memakai video sampul. */
    fun bannerVideoUrl(username: String, ver: Long): String? {
        val base = BuildConfig.ANALYTICS_URL
        if (ver <= 0L || base.isBlank()) return null
        return base.trimEnd('/') + "/v1/banner/video/" + username.lowercase() + "?v=" + ver
    }

    /** Profil publik [to] (kartu dengan hiasan + bio, sampul, daftar teman); null = gagal. */
    suspend fun profile(context: Context, to: String): VsProfile? {
        val r = call(context, "friends/profile") { put("to", to) } ?: return null
        val parsed = parseProfile(r) ?: return null
        if (!parsed.user.username.equals(me(context), ignoreCase = true)) return parsed
        // Simpan di HP belum sampai ke server: pilihan di HP yang berlaku, supaya hiasan tidak "mundur" ke versi lama
        if (VsLookStore.hasPending(context)) {
            VsLookStore.read(context)?.let { look ->
                look.writeInto(r.optJSONObject("profile") ?: return@let)
                r.optJSONObject("pub")?.put("cfx", look.fx.key)
            }
            val patched = parseProfile(r) ?: parsed
            VsMeCache.put(context, r)
            return patched
        }
        VsMeCache.put(context, r)
        return parsed
    }

    internal fun parseProfile(r: JSONObject): VsProfile? {
        val c = r.optJSONObject("profile") ?: return null
        val user = userOf(c, c.optString("relation", "none")) ?: return null
        val pub = r.optJSONObject("pub") ?: JSONObject()
        val l = r.optJSONObject("listening")
        return VsProfile(
            user = user, bio = pub.optString("bio"), hidden = pub.optBoolean("hidden"),
            bannerVer = r.optLong("banner_ver"), bannerVideoVer = r.optLong("banner_video_ver"), listenerNo = if (c.has("listener_no") && !c.isNull("listener_no")) c.optInt("listener_no") else null,
            listening = l?.let { Triple(it.optString("title"), it.optString("artist"), it.optBoolean("playing")) },
            friends = users(r.optJSONArray("friends")),
            stats = pub.optJSONObject("stats")?.let { VsStats(it.optLong("time_ms"), it.optInt("songs"), it.optInt("streak"), it.optInt("best"), it.optLong("month_ms")) },
            created = c.optString("created"),
            badges = strings(c.optJSONArray("badges")),
            pinned = pub.optJSONArray("pinned")?.let { strings(it) },
            coverFx = pub.optString("cfx").takeIf { it.isNotBlank() }?.let { ProfileFx.fromKey(it) } ?: user.fx,
            bannerPreset = pub.optInt("banner", 0),
            favorites = pub.optJSONArray("favorites")?.let { a ->
                (0 until a.length()).mapNotNull { i ->
                    a.optJSONObject(i)?.takeIf { it.optString("id").isNotBlank() }?.let { f ->
                        VsFav(f.optString("id"), f.optString("title"), f.optString("artist"), f.optString("thumbnail"))
                    }
                }
            }.orEmpty(),
        )
    }

    /** Ubah bidang profil lewat /v1/sync tanpa menghapus bidang lain (server mengganti seluruh profil). */
    suspend fun patchProfile(context: Context, edit: JSONObject.() -> Unit): Boolean {
        val name = me(context) ?: return false
        val own = call(context, "profile/mine") ?: return false
        val shared = call(context, "friends/profile") { put("to", name) } ?: return false
        val p = shared.optJSONObject("pub") ?: JSONObject()
        own.optJSONObject("own")?.let { o -> o.keys().forEach { k -> p.put(k, o.get(k)) } }
        p.edit()
        val res = call(context, "sync") { put("p", p); put("v", BuildConfig.VERSION_NAME); put("device", android.os.Build.MODEL) }
        return res?.optString("status") == "ok"
    }

    /** Foto profil: JPEG base64 (<= ~65 KB), atau null untuk menghapus. Mengembalikan versi baru. */
    suspend fun setAvatar(context: Context, jpegBase64: String?): Long? =
        call(context, "avatar/set") { if (jpegBase64 == null) put("clear", true) else put("img", jpegBase64) }?.takeIf { it.optBoolean("ok") }?.optLong("ver")

    /**
     * Sampul profil: JPEG base64 (<= ~120 KB), atau null untuk menghapus (foto dan video sekaligus). Foto biasa menghapus
     * video sampul lama di server; [keepVideo] = true dipakai saat JPEG ini hanyalah poster dari video yang menyusul.
     */
    suspend fun setBanner(context: Context, jpegBase64: String?, keepVideo: Boolean = false): Long? =
        call(context, "banner/set") {
            if (jpegBase64 == null) put("clear", true) else { put("img", jpegBase64); if (!keepVideo) put("novideo", true) }
        }?.takeIf { it.optBoolean("ok") }?.optLong("ver")

    // ---- khusus owner ----

    /** Apakah akun ini owner. `/v1/sync` tanpa bidang profil `p` tidak mengubah profil apa pun, hanya mengembalikan `owner`. */
    suspend fun isOwner(context: Context): Boolean =
        call(context, "sync") { put("v", BuildConfig.VERSION_NAME); put("device", android.os.Build.MODEL) }?.optBoolean("owner") == true

    /**
     * Khusus owner: atur API Streak akun [to] (nilai mutlak [value], atau [clear]). Server menolak (403) kalau pemanggil
     * bukan owner. Hasil: api baru (value 0 = dicabut), null = gagal / ditolak.
     */
    suspend fun ownerSetFlame(context: Context, to: String, value: Int?, style: String, label: String, clear: Boolean): FlameGrant? {
        val r = call(context, "owner/flame") {
            put("to", to)
            if (clear) put("clear", true) else { value?.let { put("value", it) }; put("style", style); put("label", label) }
        } ?: return null
        if (!r.optBoolean("ok")) return null
        return FlameGrant.fromJson(r.optJSONObject("flame")) ?: FlameGrant(0)
    }

    // ---- teman ----

    suspend fun search(context: Context, q: String): List<VsUser>? =
        call(context, "friends/search") { put("q", q) }?.let { users(it.optJSONArray("users") ?: it.optJSONArray("results")) }

    suspend fun lists(context: Context): VsLists? = call(context, "friends/list")?.let {
        VsLists(users(it.optJSONArray("friends"), "friends"), users(it.optJSONArray("incoming"), "incoming"), users(it.optJSONArray("sent"), "sent"))
    }

    suspend fun add(context: Context, to: String): Boolean = call(context, "friends/add") { put("to", to) }?.optBoolean("ok") == true

    suspend fun respond(context: Context, from: String, accept: Boolean): Boolean =
        call(context, "friends/respond") { put("from", from); put("accept", accept) }?.optBoolean("ok") == true

    suspend fun remove(context: Context, to: String): Boolean = call(context, "friends/remove") { put("to", to) }?.optBoolean("ok") == true

    // ---- chat ----

    suspend fun rooms(context: Context): List<VsRoom>? = call(context, "chat/rooms")?.let { r ->
        val a = r.optJSONArray("rooms") ?: JSONArray()
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val u = userOf(o.optJSONObject("user") ?: return@mapNotNull null, "friends") ?: return@mapNotNull null
            VsRoom(u, msg(o.optJSONObject("last") ?: return@mapNotNull null), o.optInt("unread"), streak(o.optJSONObject("streak")))
        }
    }

    suspend fun messages(context: Context, with: String, after: Long, markRead: Boolean): VsThread? =
        call(context, "chat/messages") { put("with", with); put("after", after); put("read", markRead) }?.let { r ->
            val ma = r.optJSONArray("messages") ?: JSONArray()
            val ra = r.optJSONArray("receipts") ?: JSONArray()
            val peer = userOf(r.optJSONObject("peer") ?: return@let null, "friends") ?: return@let null
            VsThread(
                peer = peer,
                messages = (0 until ma.length()).mapNotNull { ma.optJSONObject(it)?.let(::msg) },
                receipts = (0 until ra.length()).mapNotNull { ra.optJSONObject(it) }
                    .associate { it.optLong("id") to (it.optBoolean("delivered") to it.optBoolean("read")) },
                streak = streak(r.optJSONObject("streak")),
                gone = ids(r.optJSONArray("gone")),
                hidden = ids(r.optJSONArray("hidden")),
            )
        }

    suspend fun send(context: Context, to: String, text: String): VsMessage? =
        call(context, "chat/send") { put("to", to); put("text", text) }?.optJSONObject("message")?.let(::msg)

    suspend fun delete(context: Context, with: String, id: Long, forEveryone: Boolean): Boolean =
        call(context, "chat/delete") { put("with", with); put("id", id); put("scope", if (forEveryone) "all" else "me") }
            ?.optBoolean("ok") == true
}

data class VsProfile(
    val user: VsUser,
    val bio: String,
    val hidden: Boolean,
    val bannerVer: Long,
    val listenerNo: Int?,
    val listening: Triple<String, String, Boolean>?,
    val friends: List<VsUser>,
    /** Statistik publik dari server (time_ms, songs, streak, best); null = disembunyikan / belum ada. */
    val stats: VsStats? = null,
    /** Waktu akun dibuat (ISO dari server). */
    val created: String = "",
    /** Badge pemberian admin. */
    val badges: List<String> = emptyList(),
    /** Badge yang disematkan; null = belum pernah diatur. */
    val pinned: List<String>? = null,
    val coverFx: ProfileFx = ProfileFx.NONE,
    val bannerPreset: Int = 0,
    val favorites: List<VsFav> = emptyList(),
    /** Versi video sampul di server (0 = sampul bukan video). */
    val bannerVideoVer: Long = 0L,
)

data class VsStats(val timeMs: Long, val songs: Int, val streak: Int, val best: Int, val monthMs: Long = 0L)

data class VsFav(val id: String, val title: String, val artist: String, val thumbnail: String)
