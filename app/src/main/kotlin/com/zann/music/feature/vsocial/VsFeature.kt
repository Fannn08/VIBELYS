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
    }

    override fun screens(): Map<String, FeatureScreen> = mapOf(
        VsScreen.ID to FeatureScreen { VsScreen.Content(it) },
        VsProfileScreen.ID to FeatureScreen { VsProfileScreen.Content(it) },
        VsProfileHome.ID to FeatureScreen { VsProfileHome.Content(it) },
        VsRoomScreen.ID to FeatureScreen { VsRoomScreen.Content(it) },
    )

    override fun settingsPages(): List<SettingsPage> = listOf(
        SettingsPage(
            id = "vsocial",
            group = SettingsGroup.ACCOUNT,
            title = R.string.vs_title,
            icon = AuIcons.User,
            order = 20,
            rows = listOf(R.string.vs_open, R.string.vs_rooms_title, R.string.vs_profile, R.string.vs_look_title),
        ) { s ->
            val p = LocalPalette.current
            Column {
                Row(Modifier.fillMaxWidth().clickable { s.screen.open(Route.Feature(VsScreen.ID)) }.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Text(stringResource(R.string.vs_open), color = p.text, fontSize = 16.sp)
                }
                Row(Modifier.fillMaxWidth().clickable { s.screen.open(Route.Feature(VsRoomScreen.ID)) }.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Text(stringResource(R.string.vs_rooms_title), color = p.text, fontSize = 16.sp)
                }
                Row(Modifier.fillMaxWidth().clickable { s.screen.open(Route.Feature(VsProfileHome.ID)) }.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Text(stringResource(R.string.vs_profile), color = p.text, fontSize = 16.sp)
                }
                Row(Modifier.fillMaxWidth().clickable { s.screen.open(Route.Feature(VsProfileScreen.ID)) }.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Text(stringResource(R.string.vs_look_title), color = p.text, fontSize = 16.sp)
                }
            }
        },
    )
}
