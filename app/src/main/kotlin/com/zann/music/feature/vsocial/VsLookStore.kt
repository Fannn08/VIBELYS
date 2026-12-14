package com.zann.music.feature.vsocial

import android.content.Context
import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.NameEffect
import com.zann.music.data.profile.ProfileCover
import com.zann.music.data.profile.ProfileFx
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Empat pilihan hiasan profil. Masing-masing LAYER SENDIRI: [fx] (aura animasi) dan [frame] (bingkai foto)
 * boleh aktif bersamaan, begitu juga [cover] (sampul eksklusif) dan [effect] (efek nama). Tidak ada aturan
 * "satu menggantikan yang lain" di sini.
 */
data class VsLook(
    val effect: NameEffect = NameEffect.NONE,
    val frame: AvatarFrame = AvatarFrame.NONE,
    val fx: ProfileFx = ProfileFx.NONE,
    val cover: ProfileCover = ProfileCover.NONE,
) {
    /** Kunci efek nama untuk server: kosong = tanpa efek (bukan teks "none"). */
    val effectKey: String get() = if (effect == NameEffect.NONE) "" else effect.key

    /** Tulis ke objek `profile` dari /v1/friends/profile (kunci yang sama dengan yang dibaca [VsApi.userOf]). */
    fun writeInto(profile: org.json.JSONObject) {
        profile.put("effect", effectKey).put("frm", frame.key).put("fx", fx.key).put("cvr", cover.key)
    }

    companion object {
        val NONE = VsLook()

        fun of(user: VsUser) = VsLook(user.effect, user.frame, user.fx, user.cover)
    }
}

/** Salinan [VsUser] dengan hiasan dari [look]; bidang lain (centang, tag, foto, ...) tidak berubah. */
internal fun VsUser.withLook(look: VsLook): VsUser = copy(effect = look.effect, frame = look.frame, fx = look.fx, cover = look.cover)

/**
 * Hiasan profil sendiri: disimpan di HP, langsung dipakai semua layar, lalu dikirim ke server.
 *
 * Urutan Simpan:
 *  1. tulis ke penyimpanan lokal (`vibelys_look`) dan tandai "belum terkirim";
 *  2. ubah salinan profil di HP ([VsMeCache.patchLook]), jadi kartu di tab Kamu, halaman profil, dan Edit profil
 *     berubah seketika, tanpa menunggu jaringan;
 *  3. kirim ke server lewat [VsApi.publishLook]; kalau berhasil, tanda "belum terkirim" dihapus.
 * Langkah 1-2 = [applyLocal], langkah 3 = [send]. Kalau langkah 3 gagal (offline), pilihan tetap tersimpan di HP dan
 * dikirim ulang oleh [flushPending].
 */
internal object VsLookStore {
    private const val PREFS = "vibelys_look"
    private const val K_EFFECT = "effect"
    private const val K_FRAME = "frame"
    private const val K_FX = "fx"
    private const val K_COVER = "cover"
    private const val K_PENDING = "pending"

    /** Satu antrean kirim: ketukan Simpan beruntun tidak saling menimpa di server. */
    private val gate = Mutex()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Pilihan yang tersimpan di HP; null kalau belum pernah ada. */
    fun read(context: Context): VsLook? {
        val sp = prefs(context)
        if (!sp.contains(K_FRAME) && !sp.contains(K_FX) && !sp.contains(K_COVER) && !sp.contains(K_EFFECT)) return null
        return VsLook(
            effect = NameEffect.fromKey(sp.getString(K_EFFECT, null)),
            frame = AvatarFrame.fromKey(sp.getString(K_FRAME, null)),
            fx = ProfileFx.fromKey(sp.getString(K_FX, null)),
            cover = ProfileCover.fromKey(sp.getString(K_COVER, null)),
        )
    }

    /** true = ada perubahan di HP yang belum sampai ke server. */
    fun hasPending(context: Context): Boolean = prefs(context).getBoolean(K_PENDING, false)

    /** Awal layar pemilih: yang tersimpan di HP (termasuk yang belum terkirim), lalu salinan profil, lalu kosong. */
    fun initial(context: Context): VsLook =
        (if (hasPending(context)) read(context) else null) ?: VsMeCache.read(context)?.user?.let(VsLook::of) ?: read(context) ?: VsLook.NONE

    /** Samakan penyimpanan lokal dengan profil dari server (dipakai saat ganti akun). Tidak menandai "belum terkirim". */
    fun adopt(context: Context, look: VsLook) {
        write(context, look, pending = false)
    }

    private fun write(context: Context, look: VsLook, pending: Boolean) {
        prefs(context).edit()
            .putString(K_EFFECT, look.effect.key).putString(K_FRAME, look.frame.key)
            .putString(K_FX, look.fx.key).putString(K_COVER, look.cover.key)
            .putBoolean(K_PENDING, pending).apply()
    }

    /** Dipakai untuk pengiriman yang harus selesai walau layar pemilih sudah ditutup. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Langkah 1-2 dari Simpan, SINKRON dan tanpa jaringan: tulis ke HP + tandai belum terkirim, lalu ubah salinan
     * profil di HP supaya semua layar langsung memakai [look].
     */
    fun applyLocal(context: Context, look: VsLook) {
        write(context, look, pending = true)
        VsMeCache.patchLook(context, look)
    }

    /**
     * Langkah 3: kirim [look] ke server di latar belakang (tetap jalan kalau layar ditutup). [onResult] dipanggil di
     * thread utama: true = server menerima; false = tetap tersimpan di HP dan akan dicoba lagi ([flushPending]).
     */
    fun send(context: Context, look: VsLook, onResult: (Boolean) -> Unit = {}) {
        val app = context.applicationContext
        appScope.launch {
            val ok = publish(app, look)
            withContext(Dispatchers.Main) { onResult(ok) }
        }
    }

    /** Kirim ulang perubahan yang tertunda (mis. tadi offline). Aman dipanggil kapan saja. */
    suspend fun flushPending(context: Context): Boolean {
        if (!hasPending(context)) return true
        val look = read(context) ?: return true
        return publish(context, look)
    }

    private suspend fun publish(context: Context, look: VsLook): Boolean = gate.withLock {
        val ok = VsApi.publishLook(context, look.effectKey, look.frame.key, look.fx.key, look.cover.key)
        // tanda dihapus hanya kalau tidak ada Simpan yang lebih baru selama pengiriman tadi
        if (ok && read(context) == look) prefs(context).edit().putBoolean(K_PENDING, false).apply()
        ok
    }
}
