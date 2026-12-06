package com.zann.music.data.profile

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Alasan daftar/masuk ditolak. null berarti berhasil. */
enum class AuthError { USERNAME_INVALID, USERNAME_TAKEN, PASSWORD_SHORT, PASSWORD_MISMATCH, WRONG_CREDENTIALS, TOO_MANY_ATTEMPTS, NOT_FOUND, SERVER_UNREACHABLE }

/** Akun VIBELYS di HP ini. Password tidak pernah disimpan, hanya hash PBKDF2 + salt acak. */
data class Profile(
    val id: String,
    val username: String,
    val salt: String,
    val hash: String,
    val createdAt: Long,
    /** Akun pertama mewarisi data lama aplikasi (nama berkas tanpa akhiran), supaya tidak ada yang hilang. */
    val legacy: Boolean,
) {
    val fileSuffix: String get() = if (legacy) "" else "_$id"
}

/**
 * Akun lokal (tanpa server): username + password yang tersimpan di HP ini.
 *
 * Setiap akun punya data sendiri (library, playlist, riwayat, statistik Streak/Top Listener) lewat akhiran nama
 * berkas ([scoped]). Tautan YouTube Music, Spotify dan Discord sengaja TIDAK dipisah: tetap tertaut untuk semua akun.
 *
 * Singleton data (database Room, statistik) dibuka sekali per proses dengan akhiran [loadedSuffix], jadi pindah
 * akun yang akhirannya berbeda memerlukan proses baru ([needsRestart] + AppRestart).
 */
object ProfileStore {
    private const val PREFS = "zann_profiles"
    private const val KEY_LIST = "profiles"
    private const val KEY_ACTIVE = "active"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val MAX_FAILURES = 5
    private const val LOCK_MS = 30_000L

    const val USERNAME_MIN = 3
    const val USERNAME_MAX = 20
    const val PASSWORD_MIN = 6
    private val USERNAME_RE = Regex("^[A-Za-z0-9_.]+$")

    private var appContext: Context? = null
    private val random = SecureRandom()

    private val _profiles = MutableStateFlow<List<Profile>>(emptyList())
    val profiles: StateFlow<List<Profile>> = _profiles.asStateFlow()

    private val _activeId = MutableStateFlow<String?>(null)
    /** null = belum masuk, layar masuk/daftar tampil. */
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    /** Akhiran berkas yang dipakai proses ini sejak mulai. Tidak berubah sampai proses diulang. */
    @Volatile var loadedSuffix: String = ""
        private set

    /** Layar masuk dibuka langsung di tab Daftar (dipakai tombol "Tambah akun"). */
    @Volatile var startInRegister: Boolean = false

    private var failures = 0
    private var lockedUntil = 0L

    /** Akun yang aktif sebelum menekan "Tambah akun", supaya bisa kembali tanpa login ulang. */
    @Volatile private var returnToId: String? = null

    val active: Profile? get() = _profiles.value.firstOrNull { it.id == _activeId.value }

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        appContext = app
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val list = runCatching { decode(p.getString(KEY_LIST, null)) }.getOrDefault(emptyList())
        _profiles.value = list
        val savedActive = p.getString(KEY_ACTIVE, null)
        _activeId.value = savedActive?.takeIf { id -> list.any { it.id == id } }
        loadedSuffix = active?.fileSuffix ?: ""
    }

    /** Nama berkas/preferensi yang dipisah per akun. Akun pertama memakai nama lama (tanpa akhiran). */
    fun scoped(name: String): String = name + loadedSuffix

    fun databaseName(): String = "vyora$loadedSuffix.db"

    /** True bila akun aktif memakai berkas data lain dari yang sudah dibuka proses ini. */
    fun needsRestart(): Boolean = (active?.fileSuffix ?: "") != loadedSuffix

    fun isLoaded(profile: Profile): Boolean = profile.fileSuffix == loadedSuffix

    fun validUsername(name: String): Boolean {
        val n = name.trim()
        return n.length in USERNAME_MIN..USERNAME_MAX && USERNAME_RE.matches(n)
    }

    suspend fun register(username: String, password: String, confirm: String): AuthError? {
        val name = username.trim()
        if (!validUsername(name)) return AuthError.USERNAME_INVALID
        if (_profiles.value.any { it.username.equals(name, ignoreCase = true) }) return AuthError.USERNAME_TAKEN
        if (password.length < PASSWORD_MIN) return AuthError.PASSWORD_SHORT
        if (password != confirm) return AuthError.PASSWORD_MISMATCH
        val salt = ByteArray(16).also(random::nextBytes)
        val hash = withContext(Dispatchers.Default) { derive(password, salt) }
        val newId = UUID.randomUUID().toString().replace("-", "").take(12)
        // Rahasia sinkron disimpan SEBELUM akun aktif, supaya sinkron pertama sudah memakai rahasia yang benar.
        storeSyncSecret(newId, name, password, overwrite = true)
        markRestorePending(newId)
        synchronized(this) {
            // Dicek lagi di dalam kunci: dua pendaftaran bersamaan dengan nama sama.
            if (_profiles.value.any { it.username.equals(name, ignoreCase = true) }) return AuthError.USERNAME_TAKEN
            val profile = Profile(
                id = newId,
                username = name,
                salt = b64(salt),
                hash = b64(hash),
                createdAt = System.currentTimeMillis(),
                legacy = _profiles.value.isEmpty(),
            )
            _profiles.value = _profiles.value + profile
            _activeId.value = profile.id
            startInRegister = false
            persist()
        }
        return null
    }

    suspend fun login(username: String, password: String): AuthError? {
        lockError()?.let { return it }
        val name = username.trim()
        val profile = _profiles.value.firstOrNull { it.username.equals(name, ignoreCase = true) }
        if (profile != null && check(profile, password)) {
            failures = 0
            storeSyncSecret(profile.id, profile.username, password, overwrite = false)
            synchronized(this) {
                _activeId.value = profile.id
                startInRegister = false
                persist()
            }
            return null
        }
        // Tidak cocok di HP ini. Akun lokal hanya ada di HP tempat dulu mendaftar, jadi setelah instal ulang / hapus data /
        // HP baru akunnya "hilang" walaupun password benar. Tanyakan ke server: kalau username + password terbukti benar di
        // sana, buat ulang akun lokalnya dan masuk.
        if (validUsername(name) && password.length >= PASSWORD_MIN) {
            when (val r = ServerAuth.verify(name, password)) {
                is ServerAuth.Result.Ok -> return resetPassword(r.username, password)
                ServerAuth.Result.Locked -> return AuthError.TOO_MANY_ATTEMPTS
                ServerAuth.Result.NotFound -> return if (profile == null) AuthError.NOT_FOUND else noteFailure()
                ServerAuth.Result.Unreachable -> return if (profile == null) AuthError.SERVER_UNREACHABLE else noteFailure()
                ServerAuth.Result.Wrong -> return noteFailure()
            }
        }
        return noteFailure()
    }

    /** Pindah ke akun lain setelah password-nya benar. */
    suspend fun switchTo(id: String, password: String): AuthError? {
        lockError()?.let { return it }
        val profile = _profiles.value.firstOrNull { it.id == id } ?: return AuthError.WRONG_CREDENTIALS
        if (!check(profile, password)) return noteFailure()
        failures = 0
        synchronized(this) {
            _activeId.value = profile.id
            persist()
        }
        return null
    }

    /**
     * Hapus akun lain beserta datanya. Akun yang berkasnya sedang dibuka proses ini tidak boleh dihapus
     * (database sedang dipakai), jadi mintalah pengguna pindah akun dulu.
     */
    suspend fun delete(id: String, password: String): AuthError? {
        val profile = _profiles.value.firstOrNull { it.id == id } ?: return AuthError.WRONG_CREDENTIALS
        if (isLoaded(profile)) return AuthError.WRONG_CREDENTIALS
        lockError()?.let { return it }
        if (!check(profile, password)) return noteFailure()
        failures = 0
        val app = appContext
        if (app != null) withContext(Dispatchers.IO) {
            val suffix = profile.fileSuffix
            app.deleteDatabase("vyora$suffix.db")
            app.deleteSharedPreferences("zann_listening_stats$suffix")
            app.deleteSharedPreferences("vyora_sync$suffix")
            app.deleteSharedPreferences("zann_profile_extras$suffix")
            ProfileExtras.deleteFilesFor(app, suffix)
        }
        synchronized(this) {
            _profiles.value = _profiles.value.filterNot { it.id == id }
            if (_activeId.value == id) _activeId.value = null
            persist()
        }
        return null
    }

    fun logout(forRegister: Boolean = false) {
        synchronized(this) {
            returnToId = if (forRegister) _activeId.value else null
            _activeId.value = null
            startInRegister = forRegister
            persist()
        }
    }

    /** True kalau layar masuk dibuka dari "Tambah akun" dan akun sebelumnya masih ada (bisa dibatalkan). */
    fun canCancelAddAccount(): Boolean {
        val id = returnToId ?: return false
        return _activeId.value == null && _profiles.value.any { it.id == id }
    }

    /**
     * Batal menambah akun: kembali ke akun sebelumnya tanpa login ulang. Data akun itu tidak tersentuh,
     * jadi tidak perlu mulai ulang kalau akun itu memang yang sedang terbuka di proses ini.
     */
    fun cancelAddAccount(): Boolean = synchronized(this) {
        val id = returnToId ?: return false
        if (_activeId.value != null || _profiles.value.none { it.id == id }) return false
        _activeId.value = id
        startInRegister = false
        returnToId = null
        persist()
        true
    }

    private suspend fun check(profile: Profile, password: String): Boolean = withContext(Dispatchers.Default) {
        val expected = runCatching { Base64.decode(profile.hash, Base64.NO_WRAP) }.getOrNull() ?: return@withContext false
        val salt = runCatching { Base64.decode(profile.salt, Base64.NO_WRAP) }.getOrNull() ?: return@withContext false
        MessageDigest.isEqual(expected, derive(password, salt))
    }

    private fun lockError(): AuthError? =
        if (System.currentTimeMillis() < lockedUntil) AuthError.TOO_MANY_ATTEMPTS else null

    private fun noteFailure(): AuthError {
        failures++
        if (failures >= MAX_FAILURES) {
            failures = 0
            lockedUntil = System.currentTimeMillis() + LOCK_MS
            return AuthError.TOO_MANY_ATTEMPTS
        }
        return AuthError.WRONG_CREDENTIALS
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /**
     * Rahasia sinkron server diturunkan dari username + password, jadi setelah instal ulang cukup Daftar/Masuk dengan
     * data yang sama dan server mengenali akun yang sama (centang, tag, efek, badge kembali).
     */
    /** Rahasia sinkron akun [username] dengan [password] (hex 64). Sama persis di HP mana pun. */
    suspend fun syncSecret(username: String, password: String): String {
        val salt = ("vibelys-sync:" + username.trim().lowercase()).toByteArray()
        return withContext(Dispatchers.Default) { derive(password, salt) }.joinToString("") { "%02x".format(it) }
    }

    /** Tandai akun baru di HP ini supaya sinkron pertama memulihkan profilnya dari server ([ProfileRestore]). */
    private fun markRestorePending(profileId: String) {
        val ctx = appContext ?: return
        ctx.getSharedPreferences("zann_account_sync", Context.MODE_PRIVATE).edit().putBoolean("restore_$profileId", true).commit()
    }

    private suspend fun storeSyncSecret(profileId: String, username: String, password: String, overwrite: Boolean) {
        val ctx = appContext ?: return
        val hex = syncSecret(username, password)
        val prefs = ctx.getSharedPreferences("zann_account_sync", Context.MODE_PRIVATE)
        if (overwrite || !prefs.contains("secret_$profileId")) prefs.edit().putString("secret_$profileId", hex).commit()
    }

    /**
     * Setelah kode pemulihan terbukti benar di server: pasang password baru untuk akun ini di HP ini.
     * Kalau akunnya belum ada di HP ini (HP baru), akun lokalnya dibuat. Lalu langsung masuk.
     */
    suspend fun resetPassword(username: String, newPassword: String): AuthError? {
        val name = username.trim()
        if (!validUsername(name)) return AuthError.USERNAME_INVALID
        if (newPassword.length < PASSWORD_MIN) return AuthError.PASSWORD_SHORT
        val salt = ByteArray(16).also(random::nextBytes)
        val hash = withContext(Dispatchers.Default) { derive(newPassword, salt) }
        val existing = _profiles.value.firstOrNull { it.username.equals(name, ignoreCase = true) }
        val id = existing?.id ?: UUID.randomUUID().toString().replace("-", "").take(12)
        storeSyncSecret(id, existing?.username ?: name, newPassword, overwrite = true)
        // Akun belum ada di HP ini (HP baru / instal ulang): profilnya diambil dari server pada sinkron pertama.
        if (existing == null) markRestorePending(id)
        synchronized(this) {
            val updated = existing?.copy(salt = b64(salt), hash = b64(hash))
                ?: Profile(id = id, username = name, salt = b64(salt), hash = b64(hash), createdAt = System.currentTimeMillis(), legacy = _profiles.value.isEmpty())
            _profiles.value = if (existing != null) _profiles.value.map { if (it.id == id) updated else it } else _profiles.value + updated
            _activeId.value = id
            startInRegister = false
            failures = 0
            lockedUntil = 0L
            persist()
        }
        return null
    }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    // commit() (bukan apply()): proses bisa langsung dimatikan untuk pindah akun, jangan sampai tulisan hilang.
    private fun persist() {
        val p = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return
        p.edit().putString(KEY_LIST, encode(_profiles.value)).putString(KEY_ACTIVE, _activeId.value).commit()
    }

    private fun encode(list: List<Profile>): String {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("u", it.username).put("s", it.salt).put("h", it.hash)
                    .put("t", it.createdAt).put("l", it.legacy),
            )
        }
        return arr.toString()
    }

    private fun decode(raw: String?): List<Profile> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = JSONArray(raw)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            val name = o.optString("u")
            if (id.isBlank() || name.isBlank()) return@mapNotNull null
            Profile(id, name, o.optString("s"), o.optString("h"), o.optLong("t"), o.optBoolean("l"))
        }
    }
}
