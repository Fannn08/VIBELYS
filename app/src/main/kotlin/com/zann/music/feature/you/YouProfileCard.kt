package com.zann.music.feature.you

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.feature.account.auvalys.AuvalysAccountFeature
import com.zann.music.feature.vsocial.VsAvatar
import com.zann.music.feature.vsocial.VsProfileHome
import com.zann.music.feature.vsocial.rememberMyLook
import com.zann.music.ui.components.AuraGlow
import com.zann.music.ui.components.EffectName
import com.zann.music.ui.components.GroupCard
import com.zann.music.ui.nav.Route
import com.zann.music.ui.theme.Au

/**
 * The first card of "Kamu", like VIBELYS 2.1.17: the account's photo with its frame and aura (the aura glows around it),
 * the name with its effect, and "Lihat dan atur profil". Signed out it asks to sign in instead.
 */
@Composable
internal fun YouProfileCard(scope: ScreenScope) {
    val c = Au.colors
    val look = rememberMyLook()
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
        GroupCard {
            Row(
                Modifier.fillMaxWidth()
                    .clickable {
                        if (look != null) scope.open(Route.Feature(VsProfileHome.ID))
                        else scope.open(Route.Settings(AuvalysAccountFeature.PAGE))
                    }
                    .padding(horizontal = 18.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (look != null) {
                    Box(contentAlignment = Alignment.Center) {
                        AuraGlow(look.fx, Modifier.requiredSize(56.dp * 2.4f), strength = 0.9f)
                        VsAvatar(look, 56.dp)
                    }
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        EffectName(look.username, look.effect, 20.sp)
                        Text(stringResource(R.string.you_profile_sub), color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                } else {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.you_profile_signin), color = c.text, fontSize = 16.sp)
                        Text(stringResource(R.string.you_profile_signin_sub), color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
}
