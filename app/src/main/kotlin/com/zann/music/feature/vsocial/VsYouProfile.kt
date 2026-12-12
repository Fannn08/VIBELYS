package com.zann.music.feature.vsocial

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.data.profile.ProfileFx
import com.zann.music.feature.social.SocialIdentity
import com.zann.music.ui.components.AuraWash
import com.zann.music.ui.components.EffectName
import com.zann.music.ui.components.FrameWash
import com.zann.music.ui.nav.Route
import com.zann.music.ui.theme.LocalPalette

/** Profil sendiri untuk tab Kamu: dimuat sekali per tampilan. null = belum masuk atau belum termuat. */
@Composable
fun rememberVsMe(): State<VsProfile?> {
    val context = LocalContext.current
    val state = remember { mutableStateOf<VsProfile?>(null) }
    val identity by SocialIdentity.state.collectAsState()
    LaunchedEffect(identity?.username) {
        state.value = null
        val me = VsApi.me(context) ?: return@LaunchedEffect
        VsApi.profile(context, me)?.let { state.value = it }
    }
    return state
}

/** Aura profil memenuhi seluruh halaman Kamu, seperti 2.1.17. Taruh di belakang daftar. */
@Composable
fun VsPageAura(me: VsProfile?) {
    val fx = me?.user?.fx ?: return
    if (fx != ProfileFx.NONE) AuraWash(fx, Modifier.fillMaxSize(), strength = 0.7f)
}

/** Kartu profil di atas kartu streak: foto berbingkai beraura, nama berefek, centang, tag (DEVELOPER, OWNER), "Lihat dan atur profil". */
@Composable
fun VsYouProfileCard(scope: ScreenScope, me: VsProfile?) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(32.dp)
    val user = me?.user
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp)
            .clip(shape).background(p.surfaceHigh).border(1.dp, p.faint.copy(alpha = 0.3f), shape)
            .clickable {
                if (user != null) scope.open(Route.Feature(VsProfileHome.ID)) else scope.open(Route.Settings("vsocial"))
            },
    ) {
        if (user != null) {
            FrameWash(user.frame, user.cover, Modifier.matchParentSize(), strength = 0.8f)
            if (user.fx != ProfileFx.NONE) AuraWash(user.fx, Modifier.matchParentSize(), strength = 0.9f)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            if (user != null) {
                VsAvatar(user, 72.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EffectName("@" + user.username, user.effect, 20.sp, fontWeight = FontWeight.Bold)
                        repeat(user.checks.coerceIn(0, 5).let { if (it == 0 && (user.verified || user.official)) 1 else it }) {
                            Text(" ✔", color = runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(user.checkColor)) }.getOrDefault(p.accent), fontSize = 14.sp)
                        }
                    }
                    VsTagChips(user.tags)
                    Text(stringResource(R.string.vs_view_profile), color = p.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                Box(Modifier.size(72.dp).clip(CircleShape).background(p.surfaceHigher), contentAlignment = Alignment.Center) { Text("VIBELYS".take(1), color = p.accent, fontSize = 28.sp, fontWeight = FontWeight.Black) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.vs_auth_both), color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.vs_auth_tagline), color = p.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(p.text.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { Text("›", color = p.text, fontSize = 24.sp) }
        }
    }
}
