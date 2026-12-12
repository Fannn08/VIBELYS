package com.zann.music.feature.vsocial

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.BuildConfig
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.window.Dialog
import com.zann.music.data.profile.NameEffect
import com.zann.music.ui.components.EffectName
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.ProfileCover
import com.zann.music.data.profile.ProfileFx
import com.zann.music.feature.social.SocialIdentity
import com.zann.music.ui.components.AuraWash
import com.zann.music.ui.components.AvatarRing
import com.zann.music.ui.components.ExclusiveCover
import com.zann.music.ui.components.FrameWash
import com.zann.music.ui.components.FramedAvatar
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/** Kartu profil teman: sampul, aura, bingkai, dan efek nama pilihannya. */
@Composable
internal fun VsProfileCard(user: VsUser, onOpen: () -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    Dialog(onDismissRequest = onClose) {
        Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(24.dp)).background(p.surfaceHigh), contentAlignment = Alignment.Center) {
            if (user.cover != ProfileCover.NONE) ExclusiveCover(user.cover, Modifier.fillMaxSize())
            FrameWash(user.frame, ProfileCover.NONE, Modifier.fillMaxSize())
            if (user.fx != ProfileFx.NONE) AuraWash(user.fx, Modifier.fillMaxSize())
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
                VsAvatar(user, 96.dp)
                EffectName(user.username, user.effect, 22.sp)
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)) { Pill(stringResource(R.string.vs_profile), onClick = onOpen) }
        }
    }
}

/** Hiasan profil (bingkai, aura, sampul). Pilihan yang tampil hanya yang diberikan admin ke akun ini. */
object VsProfileScreen {
    const val ID = "vibelys_profile_look"
    private val client by lazy { OkHttpClient() }

    /** `effects` dari `GET /v1/users/me`; null = gagal (belum masuk, offline, atau server lama). */
    private suspend fun grants(context: Context): Set<String>? = withContext(Dispatchers.IO) {
        val token = SocialIdentity.current(context.applicationContext)?.token ?: return@withContext null
        runCatching {
            val req = Request.Builder()
                .url(BuildConfig.ANALYTICS_URL.trimEnd('/') + "/v1/users/me")
                .header("Authorization", "Bearer $token")
                .build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@use null
                val a = JSONObject(r.body?.string().orEmpty()).optJSONArray("effects") ?: return@use null
                (0 until a.length()).map { a.optString(it) }.toSet()
            }
        }.getOrNull()
    }

    @Composable
    fun Content(scope: ScreenScope) {
        val p = LocalPalette.current
        val context = LocalContext.current
        val prefs = remember { context.getSharedPreferences("vibelys_look", Context.MODE_PRIVATE) }
        val tasks = rememberCoroutineScope()
        var me by remember { mutableStateOf<String?>(null) }
        var failedSend by remember { mutableStateOf(false) }
        var effect by remember { mutableStateOf(NameEffect.fromKey(prefs.getString("effect", null))) }
        var loaded by remember { mutableStateOf(false) }
        var owned by remember { mutableStateOf<Set<String>?>(null) }
        var frame by remember { mutableStateOf(AvatarFrame.fromKey(prefs.getString("frame", null))) }
        var fx by remember { mutableStateOf(ProfileFx.fromKey(prefs.getString("fx", null))) }
        var cover by remember { mutableStateOf(ProfileCover.fromKey(prefs.getString("cover", null))) }
        LaunchedEffect(Unit) { me = VsApi.me(context); owned = grants(context); loaded = true }

        val have = owned.orEmpty()
        val shownFrame = if (frame.grantKey in have) frame else AvatarFrame.NONE
        val shownFx = if (fx.grantKey in have) fx else ProfileFx.NONE
        val shownCover = if (cover.grantKey in have) cover else ProfileCover.NONE

        val shownEffect = if (effect.key in have) effect else NameEffect.NONE
        // satu antrean kirim supaya ketukan cepat tidak saling menimpa
        val gate = remember { Mutex() }
        fun save() {
            prefs.edit().putString("effect", effect.key).putString("frame", frame.key).putString("fx", fx.key).putString("cover", cover.key).apply()
            tasks.launch {
                gate.withLock {
                    val owns = owned.orEmpty()
                    failedSend = !VsApi.publishLook(
                        context,
                        if (effect.key in owns) effect.key else "",
                        if (frame.grantKey in owns) frame.key else "",
                        if (fx.grantKey in owns) fx.key else "",
                        if (cover.grantKey in owns) cover.key else "",
                    )
                }
            }
        }

        Column(Modifier.fillMaxSize().background(p.background).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(top = 36.dp, start = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { scope.back() }, contentAlignment = Alignment.Center) {
                    Icon(AuIcons.Back, null, tint = p.text)
                }
                Text(stringResource(R.string.vs_look_title), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.fillMaxWidth().padding(16.dp).height(200.dp).clip(RoundedCornerShape(20.dp)).background(p.surfaceHigher), contentAlignment = Alignment.Center) {
                if (shownCover != ProfileCover.NONE) ExclusiveCover(shownCover, Modifier.fillMaxSize())
                FrameWash(shownFrame, ProfileCover.NONE, Modifier.fillMaxSize())
                if (shownFx != ProfileFx.NONE) AuraWash(shownFx, Modifier.fillMaxSize())
                Box(contentAlignment = Alignment.Center) {
                    if (shownFx != ProfileFx.NONE) AvatarRing(shownFx, 96.dp, Modifier.size(150.dp))
                    FramedAvatar(shownFrame, 96.dp) {
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(p.background), contentAlignment = Alignment.Center) {
                            Icon(AuIcons.User, null, tint = p.faint)
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { EffectName(me.orEmpty(), shownEffect, 22.sp) }
            if (failedSend) Note(stringResource(R.string.vs_look_unsent))
            if (!loaded) return@Column
            if (owned == null) {
                Note(stringResource(R.string.vs_look_failed))
                return@Column
            }
            val frames = AvatarFrame.entries.filter { it != AvatarFrame.NONE && it.grantKey in have }
            val effects = ProfileFx.entries.filter { it != ProfileFx.NONE && it.grantKey in have }
            val covers = ProfileCover.entries.filter { it != ProfileCover.NONE && it.grantKey in have }
            val names = NameEffect.entries.filter { it != NameEffect.NONE && it.key in have }
            if (frames.isEmpty() && effects.isEmpty() && covers.isEmpty() && names.isEmpty()) Note(stringResource(R.string.vs_look_empty))
            // ketuk lagi pilihan yang aktif untuk melepasnya
            names.forEach { n -> Choice(n.label ?: n.key.replaceFirstChar { it.uppercase() }, n == shownEffect) { effect = if (n == effect) NameEffect.NONE else n; save() } }
            frames.forEach { v -> Choice(v.label, v == shownFrame) { frame = if (v == frame) AvatarFrame.NONE else v; save() } }
            effects.forEach { e -> Choice(e.label, e == shownFx) { fx = if (e == fx) ProfileFx.NONE else e; save() } }
            covers.forEach { c -> Choice(c.label, c == shownCover) { cover = if (c == cover) ProfileCover.NONE else c; save() } }
        }
    }

    @Composable
    private fun Note(text: String) {
        Text(text, color = LocalPalette.current.faint, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
    }

    @Composable
    private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
        val p = LocalPalette.current
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = if (selected) p.accent else p.text, fontSize = 16.sp)
            if (selected) Text("✓", color = p.accent, fontSize = 16.sp)
        }
    }
}
