package com.zann.music.feature.vsocial

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.data.profile.ProfileFx
import com.zann.music.ui.components.AuraWash
import com.zann.music.ui.components.FrameWash
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.nav.Route
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.launch

/** Edit profil seperti 2.1.17: foto, sampul, bio, dan hiasan (aura, bingkai, sampul, efek nama). Discord ada di Pengaturan. */
object VsProfileEdit {
    const val ID = "vibelys_profile_edit"

    @Composable
    fun Content(scope: ScreenScope) {
        val p = LocalPalette.current
        val context = LocalContext.current
        val tasks = rememberCoroutineScope()
        var profile by remember { mutableStateOf<VsProfile?>(null) }
        var bio by remember { mutableStateOf("") }
        var status by remember { mutableStateOf<String?>(null) }
        var tick by remember { mutableStateOf(0) }
        var loadedBio by remember { mutableStateOf(false) }
        LaunchedEffect(tick) {
            val me = VsApi.me(context) ?: return@LaunchedEffect
            VsApi.profile(context, me)?.let { profile = it; if (!loadedBio) { bio = it.bio; loadedBio = true } }
        }
        val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) tasks.launch {
                val b64 = jpeg(context, uri, 256, 256, 65_000)
                status = if (b64 == null) "bad_image" else if (VsApi.setAvatar(context, b64) != null) "saved" else "offline"
                tick++
            }
        }
        val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) tasks.launch {
                val b64 = jpeg(context, uri, 720, 405, 115_000)
                status = if (b64 == null) "bad_image" else if (VsApi.setBanner(context, b64) != null) "saved" else "offline"
                tick++
            }
        }

        Column(Modifier.fillMaxSize().background(p.background).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(top = 36.dp, start = 8.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { scope.back() }, contentAlignment = Alignment.Center) { Icon(AuIcons.Back, null, tint = p.text) }
                Text(stringResource(R.string.vs_edit_profile), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            val pr = profile
            if (pr != null) {
                val u = pr.user
                val banner = VsApi.bannerUrl(u.username, pr.bannerVer)
                // pratinjau langsung: sampul + aura + foto berbingkai
                Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().height(160.dp).align(Alignment.TopCenter).background(p.surfaceHigher)) {
                        if (banner != null) AsyncImage(banner, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        FrameWash(u.frame, u.cover, Modifier.fillMaxSize())
                        if (u.fx != ProfileFx.NONE) AuraWash(u.fx, Modifier.fillMaxSize())
                    }
                    VsAvatar(u, 96.dp)
                }
            }
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(stringResource(R.string.vs_photo_change)) { pickPhoto.launch("image/*") }
                    Pill(stringResource(R.string.vs_photo_remove), strong = false) { tasks.launch { VsApi.setAvatar(context, null); status = "saved"; tick++ } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(stringResource(R.string.vs_cover_change)) { pickCover.launch("image/*") }
                    Pill(stringResource(R.string.vs_cover_remove), strong = false) { tasks.launch { VsApi.setBanner(context, null); status = "saved"; tick++ } }
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.vs_bio), color = p.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                BasicTextField(
                    value = bio, onValueChange = { bio = it.take(160) }, maxLines = 4,
                    textStyle = TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = SolidColor(p.accent), modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surfaceHigh).padding(14.dp)) { inner() } },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(stringResource(R.string.vs_save)) {
                        val text = bio.trim()
                        tasks.launch { status = if (VsApi.patchProfile(context) { put("bio", text) }) "saved" else "offline"; tick++ }
                    }
                    if (status != null) Text(
                        stringResource(when (status) { "saved" -> R.string.vs_saved; "bad_image" -> R.string.vs_bad_image; else -> R.string.vs_offline }),
                        color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surfaceHigh).clickable { scope.open(Route.Feature(VsProfileScreen.ID)) }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.vs_look_title), color = p.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("›", color = p.faint, fontSize = 20.sp)
                }
            }
        }
    }
}
