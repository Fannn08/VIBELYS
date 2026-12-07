package com.zann.music.ui.screens.room

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.data.youtube.LiveChatLine
import com.zann.music.data.youtube.YtLiveChat
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val MAX_LINES = 200
private const val MAX_FAILURES = 3

/** Live chat YouTube (hanya baca) untuk video yang sedang siaran langsung. Berhenti meminta data saat tabnya ditutup. */
@Composable
fun YouTubeLiveChatPanel(videoId: String, modifier: Modifier = Modifier) {
    var lines by remember(videoId) { mutableStateOf<List<LiveChatLine>>(emptyList()) }
    var note by remember(videoId) { mutableStateOf<String?>(null) }
    var attempt by remember(videoId) { mutableIntStateOf(0) }

    LaunchedEffect(videoId, attempt) {
        note = null
        var failures = 0
        var token: String? = null
        var opened = false
        while (true) {
            try {
                if (!opened) {
                    token = withContext(Dispatchers.IO) { YtLiveChat.open(videoId) }
                    opened = true
                    if (token == null) {
                        note = "Live chat tidak tersedia untuk siaran ini"
                        break
                    }
                }
                val current = token ?: break
                val page = withContext(Dispatchers.IO) { YtLiveChat.next(current) }
                failures = 0
                if (page.lines.isNotEmpty()) lines = (lines + page.lines).distinctBy { it.id }.takeLast(MAX_LINES)
                token = page.continuation
                if (token == null) {
                    note = "Live chat sudah berakhir"
                    break
                }
                delay(page.waitMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures++
                if (failures >= MAX_FAILURES) {
                    note = "Live chat gagal dimuat"
                    break
                }
                delay(3_000L)
            }
        }
    }

    if (lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            val message = note
            if (message == null) {
                CircularProgressIndicator(Modifier.size(28.dp), color = VyoraAccent)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(message, color = VyoraTextMuted, fontSize = 14.sp)
                    TextButton(onClick = { attempt++ }) { Text("Coba lagi", color = VyoraAccent) }
                }
            }
        }
        return
    }

    // reverseLayout: pesan terbaru menempel di bawah; kalau sedang membaca pesan lama, daftar tidak melompat.
    LazyColumn(
        modifier.fillMaxSize(),
        reverseLayout = true,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(lines.asReversed(), key = { it.id }) { line ->
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = VyoraTextMuted, fontWeight = FontWeight.Bold)) { append(line.author) }
                    append("  ")
                    if (line.amount != null) {
                        withStyle(SpanStyle(color = VyoraAccent, fontWeight = FontWeight.Bold)) { append("[${line.amount}] ") }
                    }
                    append(line.text)
                },
                color = VyoraText, fontSize = 13.sp, lineHeight = 18.sp,
            )
        }
    }
}
