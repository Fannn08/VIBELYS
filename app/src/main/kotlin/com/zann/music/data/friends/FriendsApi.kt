package com.zann.music.data.friends

import com.zann.music.data.profile.AccountSync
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
    val relation: String = "none",
)

data class FriendLists(val friends: List<FriendUser>, val incoming: List<FriendUser>, val sent: List<FriendUser>)

/** Cari username dan berteman lewat server panel admin (admin-server). Butuh ANALYTICS_URL terisi saat build. */
object FriendsApi {
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client by lazy { OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build() }

    private suspend fun call(path: String, extra: JSONObject.() -> Unit = {}): JSONObject? = withContext(Dispatchers.IO) {
        val cred = AccountSync.credentials() ?: return@withContext null
        val body = JSONObject().put("u", cred.username).put("s", cred.secret).apply(extra)
        runCatching {
            val req = Request.Builder()
                .url(cred.baseUrl.trimEnd('/') + "/v1/friends/" + path)
                .header("x-zann-key", cred.key)
                .post(body.toString().toRequestBody(JSON))
                .build()
            client.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) null else JSONObject(text)
            }
        }.getOrNull()
    }

    private fun parse(a: JSONArray?, relation: String? = null): List<FriendUser> =
        (0 until (a?.length() ?: 0)).mapNotNull { i ->
            val o = a?.optJSONObject(i) ?: return@mapNotNull null
            val b = o.optJSONArray("badges")
            FriendUser(
                username = o.optString("username"),
                verified = o.optBoolean("verified"),
                official = o.optBoolean("official"),
                badges = (0 until (b?.length() ?: 0)).map { b!!.optString(it) },
                relation = relation ?: o.optString("relation", "none"),
            )
        }

    /** null = gagal tersambung / belum login ke panel. */
    suspend fun search(q: String): List<FriendUser>? = call("search") { put("q", q) }?.let { parse(it.optJSONArray("results")) }

    suspend fun add(username: String): String? = call("add") { put("to", username) }?.optString("relation")

    suspend fun respond(username: String, accept: Boolean): Boolean = call("respond") { put("from", username); put("accept", accept) } != null

    suspend fun remove(username: String): Boolean = call("remove") { put("to", username) } != null

    suspend fun list(): FriendLists? = call("list")?.let {
        FriendLists(parse(it.optJSONArray("friends"), "friends"), parse(it.optJSONArray("incoming"), "incoming"), parse(it.optJSONArray("sent"), "sent"))
    }
}
