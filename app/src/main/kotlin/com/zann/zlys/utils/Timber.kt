package com.zann.zlys.utils

import android.util.Log

/** pengganti kecil untuk Timber (2.1.13 tidak memakainya): hanya yang dipakai kode Audio Lab */
object Timber {
    class Tagged internal constructor(private val tag: String) {
        fun w(t: Throwable?, msg: String) { Log.w(tag, msg, t) }
        fun e(t: Throwable?, msg: String) { Log.e(tag, msg, t) }
        fun d(msg: String) { Log.d(tag, msg) }
    }
    fun tag(tag: String) = Tagged(tag)
    fun w(t: Throwable?, msg: String) { Log.w("AudioLab", msg, t) }
    fun e(t: Throwable?, msg: String) { Log.e("AudioLab", msg, t) }
}
