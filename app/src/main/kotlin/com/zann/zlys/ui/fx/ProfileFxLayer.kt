package com.zann.zlys.ui.fx

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.zlys.constants.ProfileFxKey
import com.zann.zlys.utils.rememberPreference

/** the animation picked in Customise, [ProfileFx.NONE] when there's none */
@Composable
fun rememberActiveProfileFx(): ProfileFx {
    val (key) = rememberPreference(ProfileFxKey, "")
    return ProfileFx.fromKey(key)
}

/**
 * The picked animation over the whole app, every screen: drawn on top, never takes a touch.
 * Home and the profile get the stronger layer from [FxField] themselves, this is the soft one.
 */
@Composable
fun GlobalProfileFx(modifier: Modifier = Modifier) {
    val fx = rememberActiveProfileFx()
    if (fx == ProfileFx.NONE) return
    FxField(fx, modifier.fillMaxSize(), strength = 0.65f, intro = false)
}

/** a profile photo with the picked animation spreading out of it (nothing extra when there's none) */
@Composable
fun ProfilePhotoFx(
    avatar: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val fx = rememberActiveProfileFx()
    if (fx == ProfileFx.NONE) {
        Box(modifier) { content() }
    } else {
        AvatarFx(fx, avatar, modifier, content)
    }
}

/** seperti [ProfilePhotoFx], tapi hanya kalau [enabled]; kalau tidak, foto apa adanya */
@Composable
fun ProfilePhotoFxIf(
    enabled: Boolean,
    avatar: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (enabled) ProfilePhotoFx(avatar, modifier, content) else content()
}

/** Customise section: pick the profile animation */
@Composable
fun ProfileFxSection() {
    val (key, setKey) = rememberPreference(ProfileFxKey, "")
    val picked = ProfileFx.fromKey(key)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xFF161618))
            .padding(vertical = 18.dp),
    ) {
        Text(
            text = "Animasi profil",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 18.dp),
        )
        Text(
            text = "Muncul di foto profil dan menyebar ke seluruh layar.",
            fontSize = 13.sp,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            ProfileFx.entries.forEach { fx ->
                val on = fx == picked
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (on) Color.White else Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = if (on) 0f else 0.14f), RoundedCornerShape(50))
                        .clickable { setKey(fx.key) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = fx.label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (on) Color.Black else Color.White.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}
