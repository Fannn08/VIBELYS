package com.zann.music.ui.screens.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zann.music.data.voice.VoiceCommand
import com.zann.music.data.youtube.SearchFilter
import com.zann.music.data.youtube.YouTubeClient
import com.zann.music.playback.PlayerManager
import com.zann.music.ui.theme.SystemColors
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Kenali lagu: tekan mikrofon, sebut lagunya (mis. "halo putarkan saya lagu dance monkey"),
 * lalu lagu langsung diputar. Memakai pengenal suara bawaan Android (Google).
 */
@Composable
fun VoiceSearchScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var listening by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("Tekan mikrofon, lalu sebut lagunya") }

    // Dipanggil dari pengenal suara: cari lagu lalu langsung diputar.
    fun playFromSpeech(text: String) {
        heard = text
        val query = VoiceCommand.songQuery(text)
        message = "Mencari \"$query\"…"
        scope.launch {
            val item = withContext(Dispatchers.IO) {
                YouTubeClient.search(query, SearchFilter.SONGS).getOrNull()?.items?.firstOrNull { it.isSong }
            }
            if (item == null) {
                message = "Lagu \"$query\" tidak ditemukan. Coba sebut judul atau nama artisnya."
            } else {
                PlayerManager.setQueue(listOf(item), 0)
                message = "Memutar ${item.title}"
            }
        }
    }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { message = "Silakan bicara…" }
            override fun onBeginningOfSpeech() { message = "Mendengarkan…" }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false; message = "Memproses…" }
            override fun onError(error: Int) {
                listening = false
                message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Tidak terdengar. Coba lagi."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Izin mikrofon dibutuhkan."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Pengenal suara butuh koneksi internet."
                    else -> "Gagal mengenali suara. Coba lagi."
                }
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (text.isNullOrBlank()) message = "Tidak terdengar. Coba lagi." else playFromSpeech(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose { recognizer?.destroy() }
    }

    fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        listening = true
        message = "Mendengarkan…"
        recognizer?.startListening(intent)
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else message = "Izin mikrofon dibutuhkan untuk mendengarkan."
    }

    SettingsPage(title = "Kenali lagu", onBack = onBack) {
        item(key = "voice") {
            Column(
                Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 24.dp, start = 24.dp, end = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                if (recognizer == null) {
                    Text(
                        "Pengenal suara tidak tersedia di perangkat ini.",
                        color = VyoraTextMuted, textAlign = TextAlign.Center,
                    )
                } else {
                    Box(
                        Modifier
                            .size(120.dp)
                            .clip(CircleShape)
                            .background(if (listening) SystemColors.Red else VyoraAccent)
                            .clickable {
                                if (listening) {
                                    recognizer.stopListening()
                                    listening = false
                                    message = "Berhenti mendengarkan"
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                        PackageManager.PERMISSION_GRANTED
                                    if (granted) startListening() else permission.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Mic, null, tint = Color.White, modifier = Modifier.size(56.dp))
                    }
                    Text(
                        message,
                        color = VyoraText, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    heard?.let {
                        Text("Kamu bilang: \"$it\"", color = VyoraTextMuted, textAlign = TextAlign.Center, fontSize = 14.sp)
                    }
                    Text(
                        "Coba: \"halo putarkan saya lagu dance monkey\"",
                        color = VyoraTextMuted, textAlign = TextAlign.Center, fontSize = 13.sp,
                    )
                }
            }
        }
    }
}
