package com.zann.music.feature.vsocial

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.R
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.zann.music.feature.social.SocialIdentity
import kotlinx.coroutines.launch
import com.zann.music.core.feature.Feature
import com.zann.music.core.feature.FeatureScreen
import com.zann.music.core.feature.SettingsGroup
import com.zann.music.core.feature.SettingsPage
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.nav.Route
import com.zann.music.ui.theme.LocalPalette

/** Teman dan chat lewat server VIBELYS (Tahap 3a). Dibuka dari Pengaturan > Teman & Chat. */
object VsFeature : Feature {
    override val id = "vsocial"

    override fun onAppStart(context: android.content.Context, graph: com.zann.music.AppGraph) {
        // update langsung dari VIBELYS 2.1.17: salin data lama sekali
        if (VibelysImport.pending(context)) graph.scope.launch { VibelysImport.run(context, graph.db) }
        VsStatsSync.start(graph)
        // API Streak pemberian owner: segarkan salinan profil sendiri tiap 15 menit supaya pemberian baru ikut tergabung
        graph.scope.launch {
            while (true) {
                val me = SocialIdentity.current(context)?.username
                if (me != null) runCatching { VsApi.profile(context, me) }
                kotlinx.coroutines.delay(15 * 60_000L)
            }
        }
        // setiap akun yang pernah masuk dicatat supaya bisa dipilih lagi di Kelola akun
        graph.scope.launch {
            SocialIdentity.current(context)
            SocialIdentity.state.collect { user -> if (user?.username != null) VsAccounts.remember(context, user) }
        }
    }

    override fun screens(): Map<String, FeatureScreen> = mapOf(
        VsScreen.ID to FeatureScreen { VsScreen.Content(it) },
        VsProfileScreen.ID to FeatureScreen { VsProfileScreen.Content(it) },
        VsProfileHome.ID to FeatureScreen { VsProfileHome.Content(it) },
        VsProfileEdit.ID to FeatureScreen { VsProfileEdit.Content(it) },
        VsAccountsScreen.ID to FeatureScreen { VsAccountsScreen.Content(it) },
        VsRoomScreen.ID to FeatureScreen { VsRoomScreen.Content(it) },
    )

    override fun settingsPages(): List<SettingsPage> = listOf(
        SettingsPage(
            id = "vsocial",
            group = SettingsGroup.ACCOUNT,
            title = R.string.vs_title,
            icon = AuIcons.User,
            order = 20,
            rows = listOf(R.string.vs_auth_login, R.string.vs_auth_register, R.string.vs_open, R.string.vs_rooms_title, R.string.vs_profile, R.string.vs_look_title),
        ) { s ->
            val p = LocalPalette.current
            val me by SocialIdentity.state.collectAsState()
            androidx.compose.runtime.LaunchedEffect(Unit) { SocialIdentity.current(s.screen.graph.app) }
            val tasks = androidx.compose.runtime.rememberCoroutineScope()
            val user = me?.username
            if (user == null) {
                VsAuthForm(onDone = {})
            } else {
                fun row(label: Int, target: Route) = @Composable {
                    Row(Modifier.fillMaxWidth().clickable { s.screen.open(target) }.padding(horizontal = 20.dp, vertical = 18.dp)) {
                        Text(stringResource(label), color = p.text, fontSize = 16.sp)
                    }
                }
                Column {
                    Text(stringResource(R.string.vs_signed_in_as, user), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp))
                    row(R.string.vs_profile, Route.Feature(VsProfileHome.ID))()
                    row(R.string.vs_look_title, Route.Feature(VsProfileScreen.ID))()
                    row(R.string.vs_open, Route.Feature(VsScreen.ID))()
                    row(R.string.vs_rooms_title, Route.Feature(VsRoomScreen.ID))()
                    row(R.string.vs_link_discord, Route.Settings("discord"))()
                    Row(Modifier.fillMaxWidth().clickable { tasks.launch { VsAuth.logout(s.screen.graph.app) } }.padding(horizontal = 20.dp, vertical = 18.dp)) {
                        Text(stringResource(R.string.vs_logout), color = p.error, fontSize = 16.sp)
                    }
                }
            }
        },
    )
}
