package com.zann.music.data.library

import com.zann.music.data.youtube.SimpleItem
import com.zann.music.data.youtube.YouTubeClient
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Memilih lagu berikutnya untuk Autoplay, mengikuti antrean tak berujung di src-final:
 *
 *  1. lanjutkan radio yang sedang berjalan ke halaman berikutnya (bukan memulai radio baru tiap kali);
 *  2. kalau habis, mulai radio baru dari lagu di ujung antrean (seed bergeser maju, tidak berputar di mix yang sama);
 *  3. kalau radio kosong, pakai daftar "terkait" milik seed;
 *  4. cadangan terakhir: lagu-lagu artis seed.
 *
 * Lagu asing dari radio BOLEH masuk (sebelumnya hanya lagu yang sudah dikenal, sehingga rekomendasi cuma mengulang
 * lagu lama). Yang tetap dibuang: yang sudah ada di antrean, rekaman yang sama, dan lagu di daftar "jangan rekomendasikan".
 */
class AutoplayEngine(
    private val radioPage: suspend (String) -> Result<YouTubeClient.RadioPage> = YouTubeClient::radioPage,
    private val radioMore: suspend (YouTubeClient.RadioCursor) -> Result<YouTubeClient.RadioPage> = YouTubeClient::radioMore,
    private val related: suspend (String) -> Result<List<SimpleItem>> = YouTubeClient::related,
    private val artistSongs: suspend (String) -> List<SimpleItem> = YouTubeClient::artistSongs,
    private val hidden: () -> Set<String> = { NotRecommended.songs },
) {
    private var sourceSeed: String? = null
    private var sourceNext: YouTubeClient.RadioCursor? = null
    private val usedSeeds = LinkedHashSet<String>()
    private var lastPicks: Set<String> = emptySet()
    /** Sisa halaman radio YouTube Music yang belum masuk antrean, supaya tidak ada lagu yang terlompati. */
    private val buffer = ArrayList<SimpleItem>()
    private val mutex = Mutex()
    @Volatile private var startingId: String? = null
    @Volatile private var startToken = 0L

    /** Dipanggil SEBELUM antrean diganti, supaya Autoplay tidak ikut mengisi antrean yang sama. */
    @Synchronized
    fun beginStart(songId: String): Long {
        startingId = songId
        return ++startToken
    }

    @Synchronized
    fun endStart(token: Long) {
        if (token == startToken) startingId = null
    }

    fun isStarting(currentId: String?): Boolean = currentId != null && currentId == startingId

    /** Radio baru dari [seed]; halaman berikutnya nanti dilanjutkan oleh [next] dari radio yang sama. */
    suspend fun start(seed: SimpleItem, token: Long, limit: Int, songsOnly: Boolean): List<SimpleItem> = mutex.withLock {
        if (token != startToken) return@withLock emptyList()
        reset()
        val first = nextLocked(listOf(seed), listOf(seed), limit, songsOnly, setOf(seed.id))
        if (first.isEmpty() || first.size >= limit / 2) return@withLock first
        val more = nextLocked(
            listOf(seed) + first, listOf(seed), limit - first.size, songsOnly,
            first.mapTo(HashSet()) { it.id } + seed.id,
        )
        val all = first + more
        lastPicks = all.mapTo(HashSet()) { it.id }
        all
    }

    /** Lupakan radio dan seed yang sudah terpakai (antrean diganti, atau Autoplay dimatikan lalu dinyalakan lagi). */
    @Synchronized
    fun reset() {
        sourceSeed = null
        sourceNext = null
        usedSeeds.clear()
        lastPicks = emptySet()
        buffer.clear()
    }

    suspend fun next(
        existing: List<SimpleItem>,
        seeds: List<SimpleItem>,
        limit: Int,
        songsOnly: Boolean,
        exclude: Set<String>,
    ): List<SimpleItem> = mutex.withLock { nextLocked(existing, seeds, limit, songsOnly, exclude) }

    private suspend fun nextLocked(
        existing: List<SimpleItem>,
        seeds: List<SimpleItem>,
        limit: Int,
        songsOnly: Boolean,
        exclude: Set<String>,
    ): List<SimpleItem> {
        val queueIds = existing.mapTo(HashSet()) { it.id }
        // Tidak ada satu pun lagu yang kita pilih tadi masih di antrean: antreannya sudah diganti, mulai dari awal.
        if (lastPicks.isNotEmpty() && lastPicks.none { it in queueIds }) reset()

        val hiddenNow = hidden()
        val blocked = exclude + hiddenNow
        // Seed memang boleh sudah ada di antrean (ia lagu di ujungnya); hanya yang disembunyikan yang dilewati.
        val usableSeeds = seeds.filter { it.id !in hiddenNow }

        fun choose(candidates: List<SimpleItem>, seed: SimpleItem?): List<SimpleItem> {
            if (candidates.isEmpty()) return emptyList()
            val base = if (seed == null) existing else existing.filter { it.id != seed.id } + seed
            var out = Recommend.extend(base, candidates, limit, songsOnly, blocked)
            if (out.isEmpty()) out = Recommend.extend(base, candidates, limit, songsOnly, blocked, relaxed = true)
            return out
        }

        fun done(out: List<SimpleItem>): List<SimpleItem> {
            lastPicks = out.mapTo(HashSet()) { it.id }
            return out
        }

        // Radio YouTube Music: pertahankan urutannya, sisanya disimpan untuk putaran berikutnya.
        fun fromMusic(candidates: List<SimpleItem>): List<SimpleItem> {
            val kept = Recommend.keepOrder(existing, candidates, blocked)
            buffer.clear()
            buffer.addAll(kept.drop(limit))
            return kept.take(limit)
        }

        fun pick(page: YouTubeClient.RadioPage, seed: SimpleItem?) =
            if (page.curated) fromMusic(page.songs) else choose(page.songs, seed)

        // 0. sisa halaman sebelumnya
        if (buffer.isNotEmpty()) {
            val out = fromMusic(buffer.toList())
            if (out.isNotEmpty()) return done(out)
        }

        // 1. halaman radio berikutnya
        var pages = 0
        while (pages < MAX_PAGES) {
            val seed = sourceSeed
            val page = sourceNext
            if (seed == null || page == null) break
            pages++
            val res = radioMore(page).getOrNull()
            if (res == null) {
                sourceNext = null
                break
            }
            sourceNext = res.next
            val out = pick(res, usableSeeds.firstOrNull { it.id == seed })
            if (out.isNotEmpty()) return done(out)
        }

        // 2-3. radio baru dari seed berikutnya, lalu daftar terkait
        for (seed in usableSeeds.filter { it.id !in usedSeeds }.take(MAX_SEEDS)) {
            usedSeeds += seed.id
            while (usedSeeds.size > MAX_USED_SEEDS) usedSeeds.remove(usedSeeds.first())
            val first = radioPage(seed.id).getOrNull()
            if (first != null) {
                sourceSeed = seed.id
                sourceNext = first.next
                val out = pick(first, seed)
                if (out.isNotEmpty()) return done(out)
            }
            val out = choose(related(seed.id).getOrNull().orEmpty(), seed)
            if (out.isNotEmpty()) return done(out)
        }

        // 4. lagu-lagu artis seed
        usableSeeds.firstOrNull { it.artist.isNotBlank() }?.let { seed ->
            val out = choose(artistSongs(primaryArtist(seed.artist)), seed)
            if (out.isNotEmpty()) return done(out)
        }

        // Tidak ada yang baru: biarkan percobaan berikutnya memakai seed yang sama lagi (jaringan bisa pulih).
        usedSeeds.clear()
        return emptyList()
    }

    companion object {
        /** Satu radio dipakai bersama oleh PlayerManager dan PlaybackService. */
        val shared = AutoplayEngine()

        private const val MAX_PAGES = 3
        private const val MAX_SEEDS = 3
        private const val MAX_USED_SEEDS = 200
    }
}
