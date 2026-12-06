package com.zann.zlys.utils

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.zann.zlys.extensions.toEnum
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private val Context.audioLabFile: DataStore<Preferences> by preferencesDataStore(name = "audiolab_prefs")

val Context.audioLabStore: DataStore<Preferences> get() = applicationContext.audioLabFile

/** salinan terbaru DataStore Audio Lab di memori, supaya layar tidak berkedip ke nilai awal */
object AudioLabPrefsCache {
    private val snapshotState = mutableStateOf(emptyPreferences())
    @Volatile private var warm = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val snapshot: State<Preferences> get() = snapshotState

    fun ensureStarted(store: DataStore<Preferences>) {
        if (warm) return
        synchronized(this) {
            if (warm) return
            snapshotState.value = runBlocking(Dispatchers.IO) { store.data.first() }
            warm = true
            scope.launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
                store.data.collect { snapshotState.value = it }
            }
        }
    }

    fun <T> set(store: DataStore<Preferences>, key: Preferences.Key<T>, value: T) {
        scope.launch { store.edit { it[key] = value } }
    }
}

@Composable
fun <T> rememberPreference(key: Preferences.Key<T>, defaultValue: T): MutableState<T> {
    val store = LocalContext.current.audioLabStore
    AudioLabPrefsCache.ensureStarted(store)
    val valueState = remember(key, defaultValue) {
        derivedStateOf { AudioLabPrefsCache.snapshot.value[key] ?: defaultValue }
    }
    return remember(key, store) {
        object : MutableState<T> {
            override var value: T
                get() = valueState.value
                set(value) = AudioLabPrefsCache.set(store, key, value)
            override fun component1() = value
            override fun component2(): (T) -> Unit = { value = it }
        }
    }
}

@Composable
inline fun <reified T : Enum<T>> rememberEnumPreference(key: Preferences.Key<String>, defaultValue: T): MutableState<T> {
    val store = LocalContext.current.audioLabStore
    AudioLabPrefsCache.ensureStarted(store)
    val valueState = remember(key, defaultValue) {
        derivedStateOf { AudioLabPrefsCache.snapshot.value[key].toEnum(defaultValue) }
    }
    return remember(key, store) {
        object : MutableState<T> {
            override var value: T
                get() = valueState.value
                set(value) = AudioLabPrefsCache.set(store, key, value.name)
            override fun component1() = value
            override fun component2(): (T) -> Unit = { value = it }
        }
    }
}
