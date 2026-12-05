package com.zann.zlys.crossmix

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Jembatan kecil antara PlaybackService dan layar pengaturan Transition: apa yang terakhir diputuskan Crossmix
 * (satu baris), apakah dua lagu sedang diputar bersama, dan tombol "coba sekarang". Layanan dan UI berjalan
 * di satu proses, sama seperti OutputStatus.
 */
object CrossmixStatus {
    private val _status = MutableStateFlow("")
    private val _mixing = MutableStateFlow(false)
    val status: StateFlow<String> get() = _status
    val mixing: StateFlow<Boolean> get() = _mixing

    /** diisi PlaybackService saat hidup; null jika layanan belum berjalan */
    @Volatile var testHandler: (() -> Unit)? = null

    fun publishStatus(line: String) { _status.value = line }
    fun publishMixing(mixing: Boolean) { _mixing.value = mixing }

    /** merencanakan peralihan lagu ini lalu melompat ke beberapa detik sebelumnya, untuk mencoba tanpa menunggu lagu habis */
    fun test(): Boolean = testHandler?.also { it() } != null
}
