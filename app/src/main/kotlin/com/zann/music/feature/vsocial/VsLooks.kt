package com.zann.music.feature.vsocial

import android.content.Context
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
 * Cache tampilan profil (efek nama, bingkai, aura, sampul, versi foto) orang lain, seperti MemberStyles di VIBELYS 2.1.17.
 * Server room dan chat hanya mengirim username, jadi hiasan diambil lewat profil publik SATU kali per pengguna lalu
 * disimpan [TTL_MS]; supaya efek nama dan bingkai ikut tampil di mana saja (anggota room, gelembung chat, dan lainnya).
 * Profil yang dibuat privat tidak menampilkan hiasan. Kunci = username huruf kecil.
 */
object VsLooks {
    const val TTL_MS = 10 * 60_000L
    const val RETRY_MS = 60_000L
    private const val MAX_ENTRIES = 200
    private const val MAX_PARALLEL = 3

    private class Entry(val user: VsUser, val at: Long, val ok: Boolean)

    private val lock = Any()
    private val entries = LinkedHashMap<String, Entry>()
    private val inflight = HashSet<String>()
    private val gate = Semaphore(MAX_PARALLEL)
    private val _looks = MutableStateFlow<Map<String, VsUser>>(emptyMap())

    /** Hiasan yang sudah diketahui, kunci = username huruf kecil. */
    val looks: StateFlow<Map<String, VsUser>> = _looks.asStateFlow()

    /** [username] dengan hiasannya bila sudah diketahui; [av] dari server room dipakai kalau lebih baru. */
    fun styled(map: Map<String, VsUser>, username: String, av: Long = 0L): VsUser {
        val k = map[username.lowercase()] ?: return VsUser(username, av = av)
        return if (av > k.av) k.copy(username = username, av = av) else k.copy(username = username)
    }

    suspend fun ensure(context: Context, usernames: Collection<String>) {
        val now = System.currentTimeMillis()
        val todo = synchronized(lock) {
            usernames.asSequence().map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
                .filter { it !in inflight && stale(entries[it], now) }
                .toList().also { inflight.addAll(it) }
        }
        if (todo.isEmpty()) return
        coroutineScope {
            todo.map { name ->
                async {
                    try {
                        val p = gate.withPermit {
                            try { VsApi.profile(context, name) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                        }
                        synchronized(lock) {
                            val previous = entries.remove(name)?.user
                            val shown = when {
                                p == null -> previous ?: VsUser(name)
                                p.hidden -> VsUser(name, av = 0L)
                                else -> p.user
                            }
                            entries[name] = Entry(shown, System.currentTimeMillis(), p != null)
                            while (entries.size > MAX_ENTRIES) entries.remove(entries.keys.first())
                            _looks.value = entries.mapValues { it.value.user }
                        }
                    } finally {
                        synchronized(lock) { inflight.remove(name) }
                    }
                }
            }.awaitAll()
        }
    }

    private fun stale(e: Entry?, now: Long) = when {
        e == null -> true
        e.ok -> now - e.at >= TTL_MS
        else -> now - e.at >= RETRY_MS
    }
}
