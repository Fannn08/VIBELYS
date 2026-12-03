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
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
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
)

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

    fun usernameError(username: String): String? =
        if (UsernameRegex.matches(normalize(username))) null
        else "Username 3 sampai 20 karakter: huruf, angka, titik, atau garis bawah."

    suspend fun register(username: String, password: String): OnlineResult<OnlineProfile> {
        usernameError(username)?.let { return OnlineResult.Err(it) }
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
        val reg = db.collection("users").document(uid).addSnapshotListener { snap, _ ->
            trySend(snap?.toProfile(uid))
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

    private fun DocumentSnapshot.toProfile(uid: String): OnlineProfile? {
        if (!exists()) return null
        return OnlineProfile(
            uid = uid,
            username = getString("username").orEmpty(),
            verified = getBoolean("verified") ?: false,
            badgeColor = getLong("badgeColor")?.toInt(),
            badgeTag = getString("badgeTag")?.takeIf { it.isNotBlank() },
        )
    }

    private fun describe(e: Exception): String = when (e) {
        is FirebaseAuthUserCollisionException -> "Username sudah dipakai."
        is FirebaseAuthWeakPasswordException -> "Password minimal 6 karakter."
        is FirebaseAuthInvalidUserException,
        is FirebaseAuthInvalidCredentialsException -> "Username atau password salah."
        is FirebaseNetworkException -> "Tidak ada koneksi internet."
        else -> e.message ?: "Terjadi kesalahan."
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnCompleteListener { t ->
            if (t.isSuccessful) cont.resume(t.result)
            else cont.resumeWithException(t.exception ?: Exception("Operasi gagal."))
        }
    }
}
