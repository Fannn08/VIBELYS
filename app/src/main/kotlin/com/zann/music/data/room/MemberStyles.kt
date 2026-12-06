package com.zann.music.data.room

import com.zann.music.data.friends.FriendProfile
import com.zann.music.data.friends.FriendsApi
import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.ProfileFx
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Tampilan profil seorang pengirim chat: versi foto, aura (efek profil) dan bingkai yang SEDANG AKTIF.
 * "Aktif" = dipilih pemiliknya DAN sudah diberikan admin (kunci `pfx_*` / `frm_*` di daftar efek), sama seperti
 * di halaman profil. Profil yang dibuat privat tidak menampilkan aura, bingkai, maupun foto.
 */
data class MemberStyle(
    val av: Long = 0L,
    val fx: ProfileFx = ProfileFx.NONE,
    val frame: AvatarFrame = AvatarFrame.NONE,
) {
    companion object {
        val NONE = MemberStyle()
    }
}

/**
 * Cache gaya profil untuk pengirim chat Live Room. Server room hanya mengirim versi foto tiap anggota, jadi aura dan
 * bingkai diambil lewat profil publik (`FriendsApi.profile`), SATU kali per pengguna lalu disimpan [TTL_MS]:
 * - paling banyak [MAX_PARALLEL] permintaan sekaligus, pengguna yang sama tidak diminta dua kali bersamaan;
 * - gagal (jaringan / belum login) dicoba lagi paling cepat tiap [RETRY_MS]; gaya lama tetap dipakai selama itu;
 * - paling banyak [MAX_ENTRIES] pengguna disimpan.
 * Kunci selalu username huruf kecil (username VIBELYS tidak peka huruf besar/kecil).
 */
object MemberStyles {
    const val TTL_MS = 10 * 60_000L
    const val RETRY_MS = 60_000L
    const val MAX_ENTRIES = 200
    private const val MAX_PARALLEL = 3

    private data class Entry(val style: MemberStyle, val at: Long, val ok: Boolean)

    private val lock = Any()
    private val entries = LinkedHashMap<String, Entry>()
    private val inflight = HashSet<String>()
    private val gate = Semaphore(MAX_PARALLEL)
    private val _styles = MutableStateFlow<Map<String, MemberStyle>>(emptyMap())

    /** Gaya yang sudah diketahui, kunci = username huruf kecil. Pengguna yang belum ada = pakai [MemberStyle.NONE]. */
    val styles: StateFlow<Map<String, MemberStyle>> = _styles.asStateFlow()

    /** Pengambil profil; diganti di tes. */
    @Volatile var fetcher: suspend (String) -> FriendProfile? = { FriendsApi.profile(it) }

    /** Jam; diganti di tes. */
    @Volatile var clock: () -> Long = { System.currentTimeMillis() }

    /** Aura dan bingkai yang boleh tampil dari profil [p]. Murni, mudah dites. */
    fun resolve(p: FriendProfile): MemberStyle {
        if (p.hidden) return MemberStyle.NONE
        val granted = p.user.effects
        val fx = ProfileFx.entries.firstOrNull { it != ProfileFx.NONE && it.key == p.fx && it.grantKey in granted } ?: ProfileFx.NONE
        val frame = AvatarFrame.entries.firstOrNull { it != AvatarFrame.NONE && it.key == p.frm && it.grantKey in granted } ?: AvatarFrame.NONE
        return MemberStyle(av = p.user.av, fx = fx, frame = frame)
    }

    /** Ambil (atau perbarui kalau sudah lewat [TTL_MS]) gaya semua [usernames] yang belum ada. Aman dipanggil berulang. */
    suspend fun ensure(usernames: Collection<String>) {
        val todo: List<String> = synchronized(lock) {
            val now = clock()
            usernames.asSequence().map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
                .filter { it !in inflight && isStale(entries[it], now) }
                .toList()
                .also { inflight.addAll(it) }
        }
        if (todo.isEmpty()) return
        coroutineScope {
            todo.map { user ->
                async {
                    try {
                        val p = gate.withPermit {
                            try {
                                fetcher(user)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                        }
                        record(user, p)
                    } finally {
                        synchronized(lock) { inflight.remove(user) }
                    }
                }
            }.awaitAll()
        }
    }

    private fun isStale(e: Entry?, now: Long): Boolean = when {
        e == null -> true
        e.ok -> now - e.at >= TTL_MS
        else -> now - e.at >= RETRY_MS
    }

    private fun record(user: String, p: FriendProfile?) {
        synchronized(lock) {
            val previous = entries.remove(user)?.style
            entries[user] = Entry(style = p?.let(::resolve) ?: previous ?: MemberStyle.NONE, at = clock(), ok = p != null)
            while (entries.size > MAX_ENTRIES) entries.remove(entries.keys.first())
            _styles.value = entries.mapValues { it.value.style }
        }
    }

    /** Kosongkan cache (tes). */
    fun reset() {
        synchronized(lock) {
            entries.clear()
            inflight.clear()
            _styles.value = emptyMap()
        }
    }
}
