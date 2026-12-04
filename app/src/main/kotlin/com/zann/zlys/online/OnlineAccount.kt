// OnlineAccount.kt
//
// Lapisan akun online VIBELYS di atas Firebase (Auth + Firestore). Belum dipasang ke layar mana pun; ini fondasi
// untuk login username, badge yang diberikan Owner, dan nanti pencarian teman, aura, chat, dan panel admin.
//
// Login berbasis username: username diubah jadi email palsu "<username>@vibelys.app" untuk Firebase Auth.
// Keunikan username dijaga oleh Firebase (satu email = satu akun). Hak Owner dijaga di firestore.rules, bukan di aplikasi.

package com.zann.zlys.online

import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OnlineProfile(
    val uid: String,
    val username: String,
    val verified: Boolean,
    /** Warna centang dalam format ARGB (Int), null = biru bawaan. */
    val badgeColor: Int?,
    /** Tag di samping nama, misalnya OWNER atau DEVELOPER; null kalau tidak ada. */
    val badgeTag: String?,
    /** Kapan akun dibuat (epoch ms, dari server); dipakai untuk "Bergabung". Null kalau belum terbaca. */
    val createdAt: Long? = null,
    /** Sampul profil di Supabase Storage (foto atau video); null kalau belum ada. */
    val coverUrl: String? = null,
    val coverKind: String? = null, // "image" | "video"
    val coverVer: Long = 0L,
    /** Foto profil di Supabase Storage. */
    val photoUrl: String? = null,
    /** Kunci aura yang sedang dipakai, dan daftar aura yang diberikan Owner. */
    val fxActive: String? = null,
    val fxGranted: List<String> = emptyList(),
    /** Isi profil publik: dibaca teman/pengunjung secara real-time dari dokumen akun. */
    val bio: String? = null,
    val listenMs: Long = 0L,
    val listenSongs: Int = 0,
    val listenStreak: Int = 0,
    val listenBest: Int = 0,
    /** Hari terakhir streak dengar aktif (yyyy-MM-dd); streak dianggap hidup kalau >= kemarin. */
    val listenDay: String? = null,
    val friendCount: Int = 0,
    val favSongs: List<FavSong> = emptyList(),
    /** Animasi ID card/pencarian (terpisah dari aura [fxActive]). */
    val animActive: String? = null,
    /** Badge estetik 2D pemberian Owner (kunci dari ProfileBadge). */
    val badges: List<String> = emptyList(),
    /** Streak chat terbaik yang masih hidup; terpisah dari streak dengar musik. */
    val chatStreak: Int = 0,
    /** terakhir terlihat aktif di app (epoch ms); 0 = belum pernah/tidak diketahui. */
    val lastSeen: Long = 0L,
) {
    /** Streak dengar yang sudah disaring: putus = 0. */
    val aliveListenStreak: Int
        get() = if (listenDay != null && listenDay >= LocalDate.now().minusDays(1).toString()) listenStreak else 0
}

/** Lagu favorit di profil (maksimal 3), disalin ke akun supaya orang lain bisa melihat dan memutarnya. */
data class FavSong(val id: String, val title: String, val artist: String, val thumb: String?)

data class OnlineFriend(val uid: String, val username: String)

data class ChatMessage(
    val id: String,
    val from: String,
    val text: String,
    val atMillis: Long,
    val voiceUrl: String? = null,
    val voiceMs: Long = 0L,
    val imageUrl: String? = null,
    /** true selama pesan masih menunggu terkirim ke server (satu centang). */
    val pending: Boolean = false,
    /** pesan yang dibalas (teks cuplikan + uid pengirimnya), kalau ini sebuah balasan. */
    val replyText: String? = null,
    val replyFrom: String? = null,
)

/** Ringkasan chat dua orang; streak sudah disaring supaya yang putus tampil 0. */
data class ChatMeta(val streak: Int, val lastCounted: String?, val otherReadAt: Long = 0L, val otherTypingAt: Long = 0L)

/** Pesan terakhir dari orang lain di sebuah chat; dasar notifikasi pesan masuk. */
data class IncomingChat(val chatId: String, val fromUid: String, val preview: String, val atMillis: Long)

sealed interface OnlineResult<out T> {
    data class Ok<T>(val value: T) : OnlineResult<T>
    data class Err(val message: String) : OnlineResult<Nothing>
}

object OnlineAccount {
    private const val EmailDomain = "vibelys.app"
    private val UsernameRegex = Regex("^[a-z0-9_.]{3,20}$")

    /** False kalau google-services.json tidak ikut build (Firebase tidak aktif). */
    val isAvailable: Boolean
        get() = runCatching { FirebaseAuth.getInstance(); true }.getOrDefault(false)

    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()

    val currentUid: String? get() = if (isAvailable) auth.currentUser?.uid else null

    fun normalize(username: String): String = username.trim().lowercase()

    private fun emailOf(username: String) = "${normalize(username)}@$EmailDomain"

    fun usernameError(username: String): String? = when {
        username.isBlank() -> "Isi username dulu."
        UsernameRegex.matches(normalize(username)) -> null
        else -> "Username 3 sampai 20 karakter: huruf, angka, titik, atau garis bawah."
    }

    /** Hanya untuk menampilkan panel Owner; yang menentukan tetap firestore.rules. */
    fun isOwner(profile: OnlineProfile?): Boolean = profile?.username?.trim()?.lowercase() == "zann"

    suspend fun register(username: String, password: String): OnlineResult<OnlineProfile> {
        usernameError(username)?.let { return OnlineResult.Err(it) }
        if (password.isEmpty()) return OnlineResult.Err("Isi password dulu.")
        if (password.length < 6) return OnlineResult.Err("Password minimal 6 karakter.")
        val name = normalize(username)
        return try {
            val user = auth.createUserWithEmailAndPassword(emailOf(name), password).await().user
                ?: return OnlineResult.Err("Gagal membuat akun.")
            try {
                val batch = db.batch()
                batch.set(db.collection("usernames").document(name), mapOf("uid" to user.uid))
                batch.set(
                    db.collection("users").document(user.uid),
                    mapOf(
                        "username" to username.trim(),
                        "usernameLower" to name,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.commit().await()
            } catch (e: Exception) {
                runCatching { user.delete().await() } // batalkan akun setengah jadi
                return OnlineResult.Err(describe(e))
            }
            OnlineResult.Ok(OnlineProfile(user.uid, username.trim(), false, null, null))
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    suspend fun login(username: String, password: String): OnlineResult<OnlineProfile> {
        usernameError(username)?.let { return OnlineResult.Err(it) }
        if (password.isEmpty()) return OnlineResult.Err("Isi password dulu.")
        return try {
            val user = auth.signInWithEmailAndPassword(emailOf(username), password).await().user
                ?: return OnlineResult.Err("Gagal masuk.")
            // akun yang dibuat lewat konsol Firebase belum punya dokumen profil, jadi dibuatkan di sini
            val profile = db.collection("users").document(user.uid).get().await().toProfile(user.uid)
                ?: createProfile(user.uid, username)
            OnlineResult.Ok(profile)
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    /**
     * Untuk ID card: username belum ada -> akun dibuat dengan password ini; sudah ada -> masuk kalau password cocok.
     * Nama yang sudah dipakai orang lain dengan password berbeda ditolak.
     */
    suspend fun loginOrRegister(username: String, password: String): OnlineResult<OnlineProfile> {
        val first = login(username, password)
        if (first is OnlineResult.Ok) return first
        val reg = register(username, password)
        if (reg is OnlineResult.Err && reg.message == "Username sudah dipakai.") {
            return OnlineResult.Err("Username sudah dipakai. Kalau itu akunmu, password-nya salah.")
        }
        return reg
    }

    private suspend fun createProfile(uid: String, username: String): OnlineProfile {
        val name = normalize(username)
        val nameRef = db.collection("usernames").document(name)
        val batch = db.batch()
        if (!nameRef.get().await().exists()) batch.set(nameRef, mapOf("uid" to uid))
        batch.set(
            db.collection("users").document(uid),
            mapOf(
                "username" to username.trim(),
                "usernameLower" to name,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        )
        batch.commit().await()
        return OnlineProfile(uid, username.trim(), false, null, null)
    }

    /** True kalau username ini sudah dipakai akun online LAIN (akun yang sedang masuk tidak dihitung). */
    suspend fun isNameTakenByOther(username: String): Boolean {
        if (!isAvailable) return false
        val name = normalize(username)
        return runCatching {
            val uid = db.collection("usernames").document(name).get().await().getString("uid")
            uid != null && uid != currentUid
        }.getOrDefault(false)
    }

    /** Unggah sampul ke akun yang sedang masuk supaya terlihat di HP lain dan oleh pengguna lain. Maks 25 MB. */
    suspend fun uploadCover(file: java.io.File, video: Boolean): OnlineResult<Unit> {
        val uid = currentUid ?: return OnlineResult.Err("Belum masuk akun.")
        if (!file.isFile || file.length() <= 0L) return OnlineResult.Err("Berkas sampul kosong.")
        if (file.length() > 25L * 1024 * 1024) return OnlineResult.Err("Sampul terlalu besar (maks 25 MB).")
        return try {
            val url = SupabaseStorage.upload(
                "covers/$uid/cover.${if (video) "mp4" else "jpg"}", file, if (video) "video/mp4" else "image/jpeg",
            )
            db.collection("users").document(uid).set(
                mapOf("coverUrl" to url, "coverKind" to (if (video) "video" else "image"), "coverVer" to System.currentTimeMillis()),
                SetOptions.merge(),
            ).await()
            OnlineResult.Ok(Unit)
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    /** Hapus sampul dari profil publik (berkas lama di storage tidak lagi dirujuk). */
    suspend fun removeCover(): OnlineResult<Unit> {
        val uid = currentUid ?: return OnlineResult.Err("Belum masuk akun.")
        return try {
            db.collection("users").document(uid).set(
                mapOf("coverUrl" to FieldValue.delete(), "coverKind" to FieldValue.delete(), "coverVer" to System.currentTimeMillis()),
                SetOptions.merge(),
            ).await()
            OnlineResult.Ok(Unit)
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    suspend fun setBio(text: String): OnlineResult<Unit> = mergeOwn(mapOf("bio" to text.trim().take(160)))

    /** Maksimal 3 lagu favorit yang tampil di profil publik. */
    suspend fun setFavSongs(songs: List<FavSong>): OnlineResult<Unit> = mergeOwn(
        mapOf("favSongs" to songs.take(3).map { mapOf("id" to it.id, "title" to it.title, "artist" to it.artist, "thumb" to it.thumb.orEmpty()) }),
    )

    /** Statistik yang terlihat di profil publik; dipanggil otomatis oleh OnlineStatsSync. */
    suspend fun publishStats(ms: Long, songs: Int, streak: Int, best: Int, day: String?, friends: Int): OnlineResult<Unit> = mergeOwn(
        buildMap {
            put("listenMs", ms); put("listenSongs", songs); put("listenStreak", streak); put("listenBest", best)
            put("friendCount", friends)
            if (day != null) put("listenDay", day)
        },
    )

    private suspend fun mergeOwn(fields: Map<String, Any>): OnlineResult<Unit> {
        val uid = currentUid ?: return OnlineResult.Err("Belum masuk akun.")
        return try {
            db.collection("users").document(uid).set(fields, SetOptions.merge()).await()
            OnlineResult.Ok(Unit)
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    fun logout() {
        if (isAvailable) auth.signOut()
    }

    suspend fun fetchProfile(uid: String): OnlineProfile? =
        runCatching { db.collection("users").document(uid).get().await().toProfile(uid) }.getOrNull()

    suspend fun findByUsername(username: String): OnlineProfile? = runCatching {
        val uid = db.collection("usernames").document(normalize(username)).get().await().getString("uid")
            ?: return@runCatching null
        fetchProfile(uid)
    }.getOrNull()

    /** Profil yang diperbarui otomatis; dipakai nanti untuk badge/aura yang tampil di chat dan pencarian. */
    fun observeProfile(uid: String): Flow<OnlineProfile?> = callbackFlow {
        val reg = db.collection("users").document(uid).addSnapshotListener { snap, err ->
            trySend(if (err != null) null else snap?.toProfile(uid))
        }
        awaitClose { reg.remove() }
    }

    /** Hanya berhasil kalau yang masuk adalah Owner; aturan di firestore.rules yang menolak selain itu. */
    suspend fun ownerSetBadge(
        targetUid: String,
        verified: Boolean,
        badgeColor: Int?,
        badgeTag: String?,
    ): OnlineResult<Unit> = try {
        db.collection("users").document(targetUid).set(
            mapOf(
                "verified" to verified,
                "badgeColor" to (badgeColor?.toLong() ?: FieldValue.delete()),
                "badgeTag" to badgeTag.orEmpty(),
            ),
            SetOptions.merge(),
        ).await()
        OnlineResult.Ok(Unit)
    } catch (e: Exception) {
        OnlineResult.Err(describe(e))
    }

    /** Profil akun yang sedang masuk; ikut berubah saat masuk, keluar, atau Owner mengubah centang/tag. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMyProfile(): Flow<OnlineProfile?> = callbackFlow<String?> {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }
        .distinctUntilChanged()
        .flatMapLatest { uid -> if (uid == null) flowOf(null) else observeProfile(uid) }
        .catch { emit(null) }

    // ---- teman ------------------------------------------------------------------------------------------------

    /** Cari username berawalan [prefix] (huruf kecil), maksimal 20 hasil. */
    suspend fun searchUsers(prefix: String): OnlineResult<List<OnlineProfile>> {
        val q = normalize(prefix)
        if (q.isEmpty()) return OnlineResult.Ok(emptyList())
        return try {
            val snap = db.collection("users")
                .orderBy("usernameLower")
                .startAt(q)
                .endAt(q + "\uf8ff")
                .limit(20)
                .get()
                .await()
            OnlineResult.Ok(snap.documents.mapNotNull { it.toProfile(it.id) })
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    /** Langsung berteman dua arah (tanpa persetujuan), sekaligus menyiapkan dokumen chat. */
    suspend fun addFriend(me: OnlineProfile, other: OnlineProfile): OnlineResult<Unit> {
        if (me.uid == other.uid) return OnlineResult.Err("Tidak bisa menambah diri sendiri.")
        return try {
            val batch = db.batch()
            batch.set(
                db.collection("users").document(me.uid).collection("friends").document(other.uid),
                mapOf("username" to other.username, "at" to FieldValue.serverTimestamp()),
            )
            batch.set(
                db.collection("users").document(other.uid).collection("friends").document(me.uid),
                mapOf("username" to me.username, "at" to FieldValue.serverTimestamp()),
            )
            batch.set(chatRef(me.uid, other.uid), mapOf("members" to sortedPair(me.uid, other.uid)), SetOptions.merge())
            batch.commit().await()
            OnlineResult.Ok(Unit)
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    fun observeFriends(uid: String): Flow<List<OnlineFriend>> = callbackFlow {
        val reg = db.collection("users").document(uid).collection("friends").addSnapshotListener { snap, err ->
            if (err != null || snap == null) {
                trySend(emptyList())
            } else {
                trySend(
                    snap.documents
                        .map { OnlineFriend(it.id, it.getString("username").orEmpty()) }
                        .sortedBy { it.username.lowercase() },
                )
            }
        }
        awaitClose { reg.remove() }
    }

    // ---- chat + streak ----------------------------------------------------------------------------------------

    private fun sortedPair(a: String, b: String): List<String> = listOf(a, b).sorted()

    private fun chatRef(a: String, b: String) =
        db.collection("chats").document(sortedPair(a, b).joinToString("_"))

    /** Dipanggil saat chat dibuka, supaya dokumen chat pasti ada sebelum pesan dibaca. */
    suspend fun ensureChat(me: String, other: String) {
        runCatching { chatRef(me, other).set(mapOf("members" to sortedPair(me, other)), SetOptions.merge()).await() }
    }

    fun observeChatMeta(me: String, other: String): Flow<ChatMeta> = callbackFlow {
        val reg = chatRef(me, other).addSnapshotListener { snap, err ->
            if (err != null || snap == null || !snap.exists()) {
                trySend(ChatMeta(0, null))
            } else {
                val counted = snap.getString("lastCounted")
                val yesterday = LocalDate.now().minusDays(1).toString()
                val alive = counted != null && counted >= yesterday
                val readAt = ((snap.get("lastRead") as? Map<*, *>)?.get(other) as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L
                val typingAt = ((snap.get("typing") as? Map<*, *>)?.get(other) as? Number)?.toLong() ?: 0L
                trySend(ChatMeta(if (alive) (snap.getLong("streak")?.toInt() ?: 0) else 0, counted, readAt, typingAt))
            }
        }
        awaitClose { reg.remove() }
    }

    /** Indikator "sedang mengetik": waktu (ms) terakhir aku mengetik di chat ini, 0 = berhenti. */
    suspend fun setTyping(me: String, other: String, typing: Boolean) {
        runCatching {
            chatRef(me, other).set(
                mapOf("members" to sortedPair(me, other), "typing" to mapOf(me to (if (typing) System.currentTimeMillis() else 0L))),
                SetOptions.merge(),
            ).await()
        }
    }

    /** Hapus pesan milikku untuk semua orang (aturan server hanya mengizinkan pengirimnya). */
    suspend fun deleteMessage(me: String, other: String, id: String): OnlineResult<Unit> = try {
        chatRef(me, other).collection("messages").document(id).delete().await()
        OnlineResult.Ok(Unit)
    } catch (e: Exception) {
        OnlineResult.Err(describe(e))
    }

    /** Tandai aku sedang aktif; dipakai orang lain untuk status online / terakhir dilihat. */
    suspend fun touchPresence() {
        val uid = currentUid ?: return
        runCatching { db.collection("users").document(uid).set(mapOf("lastSeen" to System.currentTimeMillis()), SetOptions.merge()).await() }
    }

    /** Tandai chat sudah dibaca olehku (dipakai lawan bicara untuk centang biru). */
    suspend fun markRead(me: String, other: String) {
        runCatching {
            chatRef(me, other).set(
                mapOf("members" to sortedPair(me, other), "lastRead" to mapOf(me to FieldValue.serverTimestamp())),
                SetOptions.merge(),
            ).await()
        }
    }

    /** Semua chat milikku; pesan terakhir dari orang lain dipakai untuk notifikasi masuk. */
    fun observeIncoming(me: String): Flow<List<IncomingChat>> = callbackFlow {
        val reg = db.collection("chats").whereArrayContains("members", me).addSnapshotListener { snap, err ->
            if (err != null || snap == null) return@addSnapshotListener
            trySend(
                snap.documents.mapNotNull { d ->
                    val from = d.getString("lastFrom") ?: return@mapNotNull null
                    if (from == me) return@mapNotNull null
                    val at = d.getTimestamp("lastAt")?.toDate()?.time ?: return@mapNotNull null
                    IncomingChat(d.id, from, d.getString("lastMessage").orEmpty(), at)
                },
            )
        }
        awaitClose { reg.remove() }
    }

    /** Kirim foto (dikecilkan maks 1280 px) lewat Supabase Storage. */
    suspend fun sendImage(me: String, other: String, localPath: String): OnlineResult<Unit> = try {
        val bytes = withContext(kotlinx.coroutines.Dispatchers.IO) {
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(localPath, opts)
            var sample = 1
            while (maxOf(opts.outWidth, opts.outHeight) / sample > 2048) sample *= 2
            val bmp = android.graphics.BitmapFactory.decodeFile(localPath, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return@withContext null
            val f = 1280f / maxOf(bmp.width, bmp.height)
            val scaled = if (f < 1f) android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt(), (bmp.height * f).toInt(), true) else bmp
            java.io.ByteArrayOutputStream().also { scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        }
        if (bytes == null) {
            OnlineResult.Err("Foto tidak terbaca.")
        } else {
            val chatId = sortedPair(me, other).joinToString("_")
            val url = SupabaseStorage.upload("chatimg/$chatId/${System.currentTimeMillis()}_$me.jpg", bytes, "image/jpeg")
            post(me, other, "\uD83D\uDCF7 Foto", mapOf("text" to "", "imageUrl" to url))
        }
    } catch (e: Exception) {
        OnlineResult.Err(describe(e))
    }

    fun observeMessages(me: String, other: String): Flow<List<ChatMessage>> = callbackFlow {
        val reg = chatRef(me, other).collection("messages")
            .orderBy("at")
            .limitToLast(150)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) {
                    trySend(emptyList())
                } else {
                    trySend(
                        snap.documents.map {
                            ChatMessage(
                                id = it.id,
                                from = it.getString("from").orEmpty(),
                                text = it.getString("text").orEmpty(),
                                atMillis = it.getDate("at", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.time ?: 0L,
                                voiceUrl = it.getString("voiceUrl")?.takeIf { u -> u.isNotBlank() },
                                voiceMs = it.getLong("voiceMs") ?: 0L,
                                imageUrl = it.getString("imageUrl")?.takeIf { u -> u.isNotBlank() },
                                pending = it.metadata.hasPendingWrites(),
                                replyText = it.getString("replyText")?.takeIf { r -> r.isNotBlank() },
                                replyFrom = it.getString("replyFrom"),
                            )
                        },
                    )
                }
            }
        awaitClose { reg.remove() }
    }

    /**
     * Kirim pesan dan hitung streak dalam satu transaksi. Streak naik satu kali per hari, hanya kalau kedua orang
     * sudah kirim pesan di hari itu; lewat satu hari tanpa itu, streak mulai dari 1 lagi.
     */
    suspend fun sendMessage(me: String, other: String, text: String, replyTo: ChatMessage? = null): OnlineResult<Unit> {
        val body = text.trim()
        if (body.isEmpty()) return OnlineResult.Err("Pesan kosong.")
        if (body.length > 1000) return OnlineResult.Err("Pesan maksimal 1000 karakter.")
        val extra = if (replyTo != null) {
            mapOf("replyText" to (replyTo.text.ifBlank { if (replyTo.imageUrl != null) "Foto" else "Pesan suara" }).take(120), "replyFrom" to replyTo.from)
        } else emptyMap()
        return post(me, other, body.take(80), mapOf<String, Any>("text" to body) + extra)
    }

    /** Voice note: audio diunggah ke Supabase Storage (voice/{chatId}/...), pesan berisi alamat dan durasinya. */
    suspend fun sendVoice(me: String, other: String, file: java.io.File, durationMs: Long): OnlineResult<Unit> {
        if (!file.isFile || file.length() <= 0L) return OnlineResult.Err("Rekaman kosong.")
        if (file.length() > 15L * 1024 * 1024) return OnlineResult.Err("Voice note terlalu besar.")
        return try {
            val chatId = sortedPair(me, other).joinToString("_")
            val url = SupabaseStorage.upload("voice/$chatId/${System.currentTimeMillis()}_$me.m4a", file, "audio/mp4")
            post(me, other, "Voice note", mapOf("text" to "", "voiceUrl" to url, "voiceMs" to durationMs))
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    private suspend fun post(me: String, other: String, preview: String, fields: Map<String, Any>): OnlineResult<Unit> {
        val today = LocalDate.now().toString()
        val yesterday = LocalDate.now().minusDays(1).toString()
        val chat = chatRef(me, other)
        val msg = chat.collection("messages").document()
        return try {
            db.runTransaction(
                Transaction.Function<Any?> { tr ->
                    val snap = tr.get(chat)
                    val lastSent = snap.get("lastSent") as? Map<*, *>
                    val otherDay = lastSent?.get(other) as? String
                    var counted = snap.getString("lastCounted")
                    var streak = snap.getLong("streak")?.toInt() ?: 0
                    if (counted != null && counted < yesterday) streak = 0
                    if (otherDay == today && counted != today) {
                        streak = if (counted == yesterday) streak + 1 else 1
                        counted = today
                    }
                    val data = HashMap<String, Any>()
                    data["members"] = sortedPair(me, other)
                    data["lastSent"] = mapOf(me to today)
                    data["lastMessage"] = preview
                    data["lastFrom"] = me
                    data["lastAt"] = FieldValue.serverTimestamp()
                    data["streak"] = streak
                    if (counted != null) data["lastCounted"] = counted
                    tr.set(chat, data, SetOptions.merge())
                    tr.set(msg, fields + mapOf("from" to me, "at" to FieldValue.serverTimestamp()))
                    null
                },
            ).await()
            OnlineResult.Ok(Unit)
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    /** Unggah foto profil (dikecilkan ke 512 px) supaya terlihat di chat, pencarian, dan profil. */
    suspend fun uploadAvatar(localPath: String): OnlineResult<Unit> {
        val uid = currentUid ?: return OnlineResult.Err("Belum masuk akun.")
        return try {
            val bytes = withContext(kotlinx.coroutines.Dispatchers.IO) {
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(localPath, opts)
                var sample = 1
                while (maxOf(opts.outWidth, opts.outHeight) / sample > 1024) sample *= 2
                val bmp = android.graphics.BitmapFactory.decodeFile(localPath, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: return@withContext null
                val f = 512f / maxOf(bmp.width, bmp.height)
                val scaled = if (f < 1f) android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt(), (bmp.height * f).toInt(), true) else bmp
                java.io.ByteArrayOutputStream().also { scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
            } ?: return OnlineResult.Err("Foto tidak terbaca.")
            val url = SupabaseStorage.upload("avatars/$uid/avatar.jpg", bytes, "image/jpeg")
            db.collection("users").document(uid).set(mapOf("photoUrl" to url, "photoVer" to System.currentTimeMillis()), SetOptions.merge()).await()
            OnlineResult.Ok(Unit)
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    /** Aura yang sedang dipakai; aturan server hanya menerima aura yang diberikan Owner. */
    suspend fun setActiveFx(key: String): OnlineResult<Unit> {
        val uid = currentUid ?: return OnlineResult.Err("Belum masuk akun.")
        return try {
            db.collection("users").document(uid).set(mapOf("fxActive" to key), SetOptions.merge()).await()
            OnlineResult.Ok(Unit)
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    /** Animasi ID card/pencarian yang dipakai; aturan server hanya menerima yang diberikan Owner. */
    suspend fun setActiveAnim(key: String): OnlineResult<Unit> {
        val uid = currentUid ?: return OnlineResult.Err("Belum masuk akun.")
        return try {
            db.collection("users").document(uid).set(mapOf("animActive" to key), SetOptions.merge()).await()
            OnlineResult.Ok(Unit)
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    /** Hanya Owner: badge estetik yang boleh tampil di profil [targetUid]. */
    suspend fun ownerSetBadges(targetUid: String, keys: List<String>): OnlineResult<Unit> = try {
        db.collection("users").document(targetUid).set(mapOf("badges" to keys), SetOptions.merge()).await()
        OnlineResult.Ok(Unit)
    } catch (e: Exception) {
        OnlineResult.Err(describe(e))
    }

    /** Streak chat terbaik (yang masih hidup) di antara semua chat milik [uid], diperbarui langsung. */
    fun observeMyChatStreak(uid: String): Flow<Int> = callbackFlow {
        val yesterday = LocalDate.now().minusDays(1).toString()
        val reg = db.collection("chats").whereArrayContains("members", uid).addSnapshotListener { snap, err ->
            if (err != null || snap == null) {
                trySend(0)
            } else {
                trySend(
                    snap.documents.maxOfOrNull { d ->
                        val c = d.getString("lastCounted")
                        if (c != null && c >= yesterday) (d.getLong("streak")?.toInt() ?: 0) else 0
                    } ?: 0,
                )
            }
        }
        awaitClose { reg.remove() }
    }

    suspend fun publishChatStreak(days: Int): OnlineResult<Unit> {
        val uid = currentUid ?: return OnlineResult.Err("Belum masuk akun.")
        return try {
            db.collection("users").document(uid).set(mapOf("chatStreak" to days), SetOptions.merge()).await()
            OnlineResult.Ok(Unit)
        } catch (e: Exception) {
            OnlineResult.Err(describe(e))
        }
    }

    /** Hanya Owner: tentukan aura apa saja yang boleh dipakai [targetUid]. */
    suspend fun ownerSetFx(targetUid: String, granted: List<String>): OnlineResult<Unit> = try {
        db.collection("users").document(targetUid).set(mapOf("fxGranted" to granted), SetOptions.merge()).await()
        OnlineResult.Ok(Unit)
    } catch (e: Exception) {
        OnlineResult.Err(describe(e))
    }

    internal fun DocumentSnapshot.toProfile(uid: String): OnlineProfile? {
        if (!exists()) return null
        return OnlineProfile(
            uid = uid,
            username = getString("username").orEmpty(),
            verified = getBoolean("verified") ?: false,
            badgeColor = getLong("badgeColor")?.toInt(),
            badgeTag = getString("badgeTag")?.takeIf { it.isNotBlank() },
            createdAt = getTimestamp("createdAt")?.toDate()?.time,
            coverUrl = getString("coverUrl")?.takeIf { it.isNotBlank() },
            coverKind = getString("coverKind"),
            coverVer = getLong("coverVer") ?: 0L,
            photoUrl = getString("photoUrl")?.takeIf { it.isNotBlank() },
            fxActive = getString("fxActive")?.takeIf { it.isNotBlank() },
            fxGranted = (get("fxGranted") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            animActive = getString("animActive")?.takeIf { it.isNotBlank() },
            badges = (get("badges") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            chatStreak = getLong("chatStreak")?.toInt() ?: 0,
            lastSeen = getLong("lastSeen") ?: 0L,
            bio = getString("bio")?.takeIf { it.isNotBlank() },
            listenMs = getLong("listenMs") ?: 0L,
            listenSongs = getLong("listenSongs")?.toInt() ?: 0,
            listenStreak = getLong("listenStreak")?.toInt() ?: 0,
            listenBest = getLong("listenBest")?.toInt() ?: 0,
            listenDay = getString("listenDay"),
            friendCount = getLong("friendCount")?.toInt() ?: 0,
            favSongs = (get("favSongs") as? List<*>).orEmpty().mapNotNull { raw ->
                val m = raw as? Map<*, *> ?: return@mapNotNull null
                val id = m["id"] as? String ?: return@mapNotNull null
                FavSong(id, m["title"] as? String ?: "", m["artist"] as? String ?: "", (m["thumb"] as? String)?.takeIf { it.isNotBlank() })
            },
        )
    }

    private fun describe(e: Exception): String = when (e) {
        is FirebaseAuthUserCollisionException -> "Username sudah dipakai."
        is FirebaseAuthWeakPasswordException -> "Password minimal 6 karakter."
        is FirebaseAuthInvalidUserException,
        is FirebaseAuthInvalidCredentialsException -> "Username atau password salah."
        is FirebaseNetworkException -> "Tidak ada koneksi internet."
        is FirebaseFirestoreException ->
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "Ditolak server. Salin isi firestore.rules ke Firebase Console > Firestore > Rules, lalu Publish."
            } else {
                "Firestore: ${e.code}"
            }
        is FirebaseAuthException -> when (e.errorCode) {
            "ERROR_OPERATION_NOT_ALLOWED", "CONFIGURATION_NOT_FOUND" ->
                "Login Email/Password belum diaktifkan di Firebase Authentication."
            else -> "${e.errorCode}: ${e.message}"
        }
        else -> e.message ?: "Terjadi kesalahan."
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnCompleteListener { t ->
            if (t.isSuccessful) cont.resume(t.result)
            else cont.resumeWithException(t.exception ?: Exception("Operasi gagal."))
        }
    }
}
