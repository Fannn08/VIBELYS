package com.zann.music.feature.vsocial

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.feature.social.SocialIdentity
import com.zann.music.feature.social.SocialUser
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.nav.Route
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal data class VsSaved(val username: String, val token: String, val createdAt: Long)

/**
 * Akun VIBELYS yang tersimpan di HP ini, untuk ganti akun tanpa mengetik password lagi.
 * Disimpan di noBackupFilesDir supaya token tidak ikut cadangan Android. Tidak pernah dicatat ke log.
 */
internal object VsAccounts {
    private val lock = Mutex()

    private fun file(context: Context) = File(context.applicationContext.noBackupFilesDir, "vs_accounts.json")

    private fun read(context: Context): List<VsSaved> = runCatching {
        val a = JSONArray(file(context).readText())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            VsSaved(o.getString("u"), o.getString("s"), o.optLong("at"))
        }
    }.getOrDefault(emptyList())

    private fun write(context: Context, list: List<VsSaved>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("u", it.username).put("s", it.token).put("at", it.createdAt)) }
        val target = file(context)
        val temp = File(target.path + ".tmp")
        temp.writeText(a.toString())
        temp.renameTo(target)
    }

    suspend fun all(context: Context): List<VsSaved> = lock.withLock { withContext(Dispatchers.IO) { read(context) } }

    suspend fun remember(context: Context, user: SocialUser) {
        val name = user.username ?: return
        lock.withLock {
            withContext(Dispatchers.IO) {
                val list = read(context)
                val entry = VsSaved(name, user.token, user.createdAt)
                val at = list.indexOfFirst { it.username.equals(name, ignoreCase = true) }
                write(context, if (at < 0) list + entry else list.toMutableList().also { it[at] = entry })
            }
        }
    }

    suspend fun forget(context: Context, username: String) {
        lock.withLock {
            withContext(Dispatchers.IO) { write(context, read(context).filterNot { it.username.equals(username, ignoreCase = true) }) }
        }
    }

    /** Pindah sesi ke [account]. */
    suspend fun switchTo(context: Context, account: VsSaved) {
        SocialIdentity.current(context.applicationContext)?.let { remember(context, it) }
        SocialIdentity.adopt(
            context.applicationContext, id = account.username.lowercase(), name = account.username, token = account.token,
            createdAt = account.createdAt, username = account.username,
        )
        syncLook(context)
    }

    /** Pilihan hiasan di HP disamakan dengan akun yang aktif, supaya hiasan akun lama tidak ikut terkirim. */
    suspend fun syncLook(context: Context) {
        val edit = context.getSharedPreferences("vibelys_look", Context.MODE_PRIVATE).edit().clear()
        edit.apply()
        val name = VsApi.me(context) ?: return
        val user = VsApi.profile(context, name)?.user ?: return
        edit.putString("effect", user.effect.key).putString("frame", user.frame.key)
            .putString("fx", user.fx.key).putString("cover", user.cover.key).apply()
    }
}

/** Kelola akun: akun aktif, ganti akun / pindah sesi, tambah akun, dan pengaturan akun. */
object VsAccountsScreen {
    const val ID = "vibelys_accounts"

    @Composable
    fun Content(scope: ScreenScope) {
        val p = LocalPalette.current
        val context = LocalContext.current
        val tasks = rememberCoroutineScope()
        val identity by SocialIdentity.state.collectAsState()
        val current = identity?.username
        var saved by remember { mutableStateOf<List<VsSaved>>(emptyList()) }
        var profile by remember { mutableStateOf<VsProfile?>(null) }
        var tick by remember { mutableStateOf(0) }
        var busy by remember { mutableStateOf(false) }
        var adding by remember { mutableStateOf(false) }
        var signingOut by remember { mutableStateOf(false) }
        var removing by remember { mutableStateOf<VsSaved?>(null) }
        LaunchedEffect(current, tick) {
            SocialIdentity.current(context.applicationContext)?.let { VsAccounts.remember(context, it) }
            saved = VsAccounts.all(context)
            profile = null
            if (current != null) profile = VsApi.profile(context, current)
        }
        val others = saved.filterNot { it.username.equals(current, ignoreCase = true) }

        Column(
            Modifier.fillMaxSize().background(p.background).statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(bottom = scope.bottomPadding.calculateBottomPadding() + 32.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { scope.back() }, contentAlignment = Alignment.Center) {
                    Icon(AuIcons.Back, null, tint = p.text)
                }
                Text(stringResource(R.string.account_manage), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }

            if (current != null) {
                Title(stringResource(R.string.vsp_active_account))
                Group {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        VsAvatar(profile?.user ?: VsUser(current), 56.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("@$current", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.vs_signed_in_as, current), color = p.muted, fontSize = 13.sp)
                        }
                    }
                }
                Title(stringResource(R.string.vsp_account_settings))
                Group {
                    Item(stringResource(R.string.vsp_view_profile)) { scope.open(Route.Feature(VsProfileHome.ID)) }
                    Item(stringResource(R.string.vs_edit_profile)) { scope.open(Route.Feature(VsProfileEdit.ID)) }
                    Item(stringResource(R.string.vs_look_title)) { scope.open(Route.Feature(VsProfileScreen.ID)) }
                    Item(stringResource(R.string.vsp_more_settings)) { scope.open(Route.Settings("vsocial")) }
                }
            }

            if (others.isNotEmpty()) {
                Title(stringResource(R.string.vsp_switch_account))
                Group {
                    others.forEach { account ->
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = !busy) {
                                busy = true
                                tasks.launch {
                                    try { VsAccounts.switchTo(context, account) } finally { busy = false; tick++ }
                                }
                            }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VsAvatar(VsUser(account.username), 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("@" + account.username, color = p.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Text(
                                stringResource(R.string.vsp_remove), color = p.muted, fontSize = 13.sp,
                                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { removing = account }.padding(8.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Group {
                Item(stringResource(if (current == null) R.string.vs_auth_both else R.string.vsp_add_account)) { adding = true }
                if (current != null) Item(stringResource(R.string.vsp_sign_out_this), danger = true) { signingOut = true }
            }
            Text(stringResource(R.string.vsp_shared_data), color = p.faint, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
        }

        if (adding) {
            VsAuthDialog(onDismiss = { adding = false }) {
                adding = false
                tasks.launch {
                    SocialIdentity.current(context.applicationContext)?.let { VsAccounts.remember(context, it) }
                    VsAccounts.syncLook(context)
                    tick++
                }
            }
        }
        if (signingOut) {
            Confirm(stringResource(R.string.vsp_sign_out_ask), stringResource(R.string.vsp_sign_out_this), { signingOut = false }) {
                signingOut = false
                tasks.launch { VsAuth.logout(context); tick++ }
            }
        }
        removing?.let { account ->
            Confirm(stringResource(R.string.vsp_remove_ask, account.username), stringResource(R.string.vsp_remove), { removing = null }) {
                removing = null
                tasks.launch { VsAccounts.forget(context, account.username); tick++ }
            }
        }
    }

    @Composable
    private fun Title(text: String) {
        Text(text, color = LocalPalette.current.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 24.dp, top = 18.dp, bottom = 8.dp))
    }

    @Composable
    private fun Group(content: @Composable () -> Unit) {
        val p = LocalPalette.current
        val shape = RoundedCornerShape(24.dp)
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(shape).background(p.surfaceHigh).border(1.dp, p.faint.copy(alpha = 0.2f), shape)) { content() }
    }

    @Composable
    private fun Item(label: String, danger: Boolean = false, onClick: () -> Unit) {
        val p = LocalPalette.current
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = if (danger) p.error else p.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text("›", color = p.faint, fontSize = 20.sp)
        }
    }

    @Composable
    private fun Confirm(text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
        AlertDialog(
            onDismissRequest = onDismiss,
            text = { Text(text) },
            confirmButton = { TextButton(onClick = onConfirm) { Text(action) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.vs_cancel)) } },
        )
    }
}
