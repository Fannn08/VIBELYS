// ChatNotifUi.kt
//
// Notifikasi pesan chat masuk + 10 pilihan nada. Nada dibuat langsung oleh app (nada sintetis pendek), jadi
// tidak perlu berkas suara. Pemantau berjalan selama app/proses masih hidup (mis. saat musik diputar);
// notifikasi saat app benar-benar mati butuh push server (FCM).

package com.zann.zlys.ui.component

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zann.zlys.R
import com.zann.zlys.constants.ChatNotifSoundKey
import com.zann.zlys.online.OnlineAccount
import com.zann.zlys.utils.rememberPreference

object ChatNotifier {
    const val Channel = "vibelys_chat"

    /** uid lawan bicara yang chat-nya sedang terbuka; pesan darinya tidak memunculkan notifikasi. */
    @Volatile var openChatUid: String? = null

    /** Satu preset: nama + rangkaian nada (frekuensi Hz, durasi ms); frekuensi 0 = jeda. */
    class Preset(val name: String, val notes: List<Pair<Int, Int>>)

    val Presets: List<Preset> = listOf(
        Preset("Klasik", listOf(880 to 120, 1175 to 180)),
        Preset("Tetes Air", listOf(1568 to 90, 0 to 40, 1175 to 160)),
        Preset("Lonceng", listOf(1319 to 200, 1760 to 260)),
        Preset("Pop", listOf(660 to 70, 880 to 70, 1100 to 110)),
        Preset("Sakura", listOf(988 to 120, 1319 to 120, 1568 to 200)),
        Preset("Neon", listOf(1760 to 60, 0 to 30, 1760 to 60, 0 to 30, 1319 to 160)),
        Preset("Sonar", listOf(440 to 320)),
        Preset("Bubble", listOf(700 to 60, 1000 to 60, 1400 to 90)),
        Preset("Piano", listOf(523 to 140, 659 to 140, 784 to 220)),
        Preset("Kristal", listOf(2093 to 80, 2637 to 80, 3136 to 160)),
    )

    fun playTone(index: Int) {
        val preset = Presets.getOrNull(index) ?: return
        Thread {
            runCatching {
                val rate = 22050
                val total = preset.notes.sumOf { it.second * rate / 1000 }
                val pcm = ShortArray(total)
                var pos = 0
                for ((freq, ms) in preset.notes) {
                    val n = ms * rate / 1000
                    for (i in 0 until n) {
                        val env = minOf(1f, i / 200f, (n - i) / 500f).coerceAtLeast(0f)
                        val v = if (freq == 0) 0.0 else Math.sin(2.0 * Math.PI * freq * i / rate) * 0.5 * env
                        pcm[pos + i] = (v * Short.MAX_VALUE).toInt().toShort()
                    }
                    pos += n
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(total * 1000L / rate + 150L)
                track.release()
            }
        }.start()
    }

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(Channel) != null) return
        nm.createNotificationChannel(
            NotificationChannel(Channel, "Pesan chat", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // nadanya dimainkan app sendiri sesuai pilihan pengguna
                enableVibration(true)
            },
        )
    }

    fun cancel(ctx: Context, chatId: String) {
        runCatching { NotificationManagerCompat.from(ctx).cancel(chatId.hashCode()) }
    }

    fun notify(ctx: Context, title: String, body: String, chatId: String, soundIndex: Int) {
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return
        ensureChannel(ctx)
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
            ?.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
        val builder = NotificationCompat.Builder(ctx, Channel)
            .setSmallIcon(R.drawable.zlys_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (launch != null) {
            builder.setContentIntent(
                PendingIntent.getActivity(ctx, chatId.hashCode(), launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
        }
        runCatching { nm.notify(chatId.hashCode(), builder.build()) }
        playTone(soundIndex)
    }
}

/** Memantau pesan masuk akun yang sedang masuk dan memunculkan notifikasi + nada pilihan. */
@Composable
fun ChatNotificationWatcher() {
    val me = rememberMyOnlineProfile() ?: return
    val ctx = LocalContext.current.applicationContext
    val (sound) = rememberPreference(ChatNotifSoundKey, 0)
    val soundNow = rememberUpdatedState(sound)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(me.uid) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(me.uid) {
        while (true) { OnlineAccount.touchPresence(); kotlinx.coroutines.delay(60_000) }
    }
    LaunchedEffect(me.uid) {
        // hanya pesan yang tiba setelah pemantau mulai; pesan lama tidak dibunyikan ulang
        val start = System.currentTimeMillis() - 5_000L
        val seen = HashMap<String, Long>()
        OnlineAccount.observeIncoming(me.uid).collect { list ->
            for (c in list) {
                if (c.atMillis <= start || c.atMillis <= (seen[c.chatId] ?: 0L)) continue
                seen[c.chatId] = c.atMillis
                if (ChatNotifier.openChatUid == c.fromUid) continue
                val name = OnlineAccount.fetchProfile(c.fromUid)?.username ?: "Pesan baru"
                ChatNotifier.notify(ctx, name, c.preview, c.chatId, soundNow.value)
            }
        }
    }
}

/** Pilihan 10 nada notifikasi chat; mengetuk memilih sekaligus memperdengarkan contohnya. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatNotifPicker(modifier: Modifier = Modifier) {
    val (selected, setSelected) = rememberPreference(ChatNotifSoundKey, 0)
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.07f)).padding(14.dp)) {
        Text("Nada notifikasi chat", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(
            "Dibunyikan saat ada pesan masuk. Pilih salah satu dari 10.",
            color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChatNotifier.Presets.forEachIndexed { i, p ->
                val on = i == selected
                Text(
                    "${i + 1}. ${p.name}",
                    color = if (on) Color.Black else Color.White,
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(if (on) Color.White else Color.White.copy(alpha = 0.1f))
                        .clickable { setSelected(i); ChatNotifier.playTone(i) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}
