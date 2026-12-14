package com.zann.music.feature.vsocial

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zann.music.feature.vsocial.voice.LiveKitVoiceEngine
import com.zann.music.graph
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers

/** Sesi Live Room yang hidup di luar layar (seperti RoomSession 2.1.19): suara tetap tersambung saat pindah halaman. */
internal object VsRoomSession {
    var room: VsRoomState? by mutableStateOf(null)
        private set
    /** Bingkai, aura, dan efek nama peserta (diambil sekali per sesi). */
    val looks = mutableStateMapOf<String, VsUser>()

    suspend fun loadLooks(context: Context, names: List<String>) {
        for (name in names) if (name.lowercase() !in looks) {
            VsApi.profile(context, name)?.let { looks[name.lowercase()] = it.user }
        }
    }
    private var engine: LiveKitVoiceEngine? = null
    private var keepAlive: Job? = null
    private val gains = mutableMapOf<String, Float>()

    fun attach(context: Context, target: VsRoomState): LiveKitVoiceEngine {
        keepAlive?.cancel()
        if (room?.id != target.id) end()
        room = target
        return engine ?: LiveKitVoiceEngine(context.applicationContext).also { engine = it }
    }

    fun update(state: VsRoomState) {
        if (room?.id == state.id) room = state
    }

    /** Layar ditutup: tetap melapor ke server (batasnya 60 detik) supaya tidak dianggap pergi. */
    fun detach(context: Context, id: String) {
        if (room?.id != id) return
        val app = context.applicationContext
        val owner = room?.members
        keepAlive?.cancel()
        keepAlive = app.graph.scope.launch(Dispatchers.Main) {
            val me = VsApi.me(app)
            while (me != null && owner != null) {
                delay(20_000)
                if (VsApi.me(app) != me) break // keluar atau ganti akun
                val r = VsRoomApi.poll(app, id, room?.rev ?: 0L)
                if (r.error == "kicked" || r.error == "not_found" || r.error == "forbidden") break
                r.value?.room?.let(::update)
            }
            keepAlive = null
            end()
        }
    }

    fun end() {
        keepAlive?.cancel()
        keepAlive = null
        engine?.disconnect()
        engine = null
        room = null
        looks.clear()
        gains.clear()
    }

    fun gain(user: String): Float = gains[user.lowercase()] ?: 1f
    fun muted(): Map<String, Boolean> = gains.mapValues { it.value == 0f }
    fun setGain(user: String, value: Float) {
        gains[user.lowercase()] = value
        engine?.setPeerGain(user, value)
    }
}
