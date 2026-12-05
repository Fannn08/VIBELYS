package com.zann.music.data.notify

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.zann.music.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tujuan yang dibuka setelah notifikasi (atau banner in-app) diketuk, seperti notifikasi WhatsApp:
 *  - [Type.CHAT]            -> langsung ke room chat dengan [Target.user]
 *  - [Type.FRIEND_REQUESTS] -> halaman Teman (bagian "Permintaan masuk")
 *  - [Type.PROFILE]         -> profil lengkap [Target.user]
 *
 * Alurnya: notifikasi -> Intent ke MainActivity (dengan extra) -> [handle] -> [pending] -> VyoraAppRoot membuka halaman Teman
 * -> FriendsScreen membaca [pending], membuka room/profil yang tepat, lalu memanggil [consume].
 * [pending] adalah StateFlow di object, jadi tujuan tidak hilang walau app baru dibuka dingin (cold start) dan layar masuk akun
 * masih tampil lebih dulu.
 */
object DeepLink {
    enum class Type { CHAT, FRIEND_REQUESTS, PROFILE }

    data class Target(val type: Type, val user: String = "")

    const val EXTRA_TYPE = "vibelys_dl_type"
    const val EXTRA_USER = "vibelys_dl_user"

    private val _pending = MutableStateFlow<Target?>(null)
    val pending: StateFlow<Target?> = _pending.asStateFlow()

    fun post(target: Target) { _pending.value = target }

    /** Dipanggil setelah tujuan dijalankan. Hanya menghapus kalau yang tersimpan masih [target] yang sama. */
    fun consume(target: Target) { if (_pending.value == target) _pending.value = null }

    /**
     * Intent eksplisit ke MainActivity untuk [target]. `data` dibuat unik per tujuan supaya PendingIntent milik pengirim lain
     * tidak saling menimpa extra-nya (Intent.filterEquals mengabaikan extra tetapi memperhitungkan data).
     */
    fun intent(ctx: Context, target: Target): Intent =
        Intent(ctx, MainActivity::class.java)
            .setData(Uri.parse("vibelys://open/${target.type.name.lowercase()}/" + Uri.encode(target.user.lowercase())))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_TYPE, target.type.name)
            .putExtra(EXTRA_USER, target.user)

    /** Baca extra dari [intent] (onCreate / onNewIntent). true = intent ini membawa tujuan deep link. */
    fun handle(intent: Intent?): Boolean {
        val type = intent?.getStringExtra(EXTRA_TYPE)?.let { n -> Type.entries.firstOrNull { it.name == n } } ?: return false
        val user = intent.getStringExtra(EXTRA_USER).orEmpty()
        // Hapus supaya rotasi layar / onCreate ulang tidak membuka tujuan yang sama dua kali.
        intent.removeExtra(EXTRA_TYPE)
        intent.removeExtra(EXTRA_USER)
        if (type != Type.FRIEND_REQUESTS && user.isBlank()) return false
        post(Target(type, user))
        return true
    }
}
