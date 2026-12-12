package com.zann.music.feature.vsocial

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.music.feature.social.SocialIdentity
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Pemulihan akun ("Lupa password"): password tidak pernah ada di server, jadi yang diganti adalah "rahasia sinkron"
 * (turunan username + password baru). Dua jalur, dua-duanya memakai rute server yang sama (`admin-server/src/recovery.js`):
 *  - kode 6 digit yang dikirim ke email pemulihan akun (`/v1/recover/request`, berlaku 15 menit), atau
 *  - kode 8 karakter dari admin (panel admin > Pemulihan, berlaku 24 jam).
 * Keduanya ditukar dengan password baru lewat `/v1/recover/confirm`. Email pemulihan diatur dari Edit profil
 * (`/v1/auth/email-set` + `/v1/auth/email-verify`).
 */
object VsRecovery {
    enum class MailErr { BAD_EMAIL, NOT_READY, TOO_SOON, FAILED, BAD_CODE, OFFLINE, SIGNED_OUT }

    class MailStatus(val email: String, val verified: Boolean, val ready: Boolean)

    /** Kode benar-benar dikirim? Server selalu menjawab "ok" supaya akun tidak bisa ditebak; null = permintaan diterima. */
    suspend fun request(username: String): VsAuth.Err? {
        val name = username.trim()
        if (!VsAuth.validUsername(name)) return VsAuth.Err.USERNAME_INVALID
        val r = VsAuth.postRaw("/v1/recover/request", JSONObject().put("u", name)) ?: return VsAuth.Err.OFFLINE
        return if (r.code == 200) null else VsAuth.Err.OFFLINE
    }

    /** Tukar kode dengan password baru, lalu langsung masuk. null = berhasil. */
    suspend fun confirm(context: Context, username: String, code: String, password: String, confirm: String): VsAuth.Err? {
        val name = username.trim()
        if (!VsAuth.validUsername(name)) return VsAuth.Err.USERNAME_INVALID
        val clean = code.filter { it.isLetterOrDigit() }
        if (clean.length < 6) return VsAuth.Err.BAD_CODE
        if (password.length < VsAuth.PASSWORD_MIN) return VsAuth.Err.PASSWORD_SHORT
        if (password != confirm) return VsAuth.Err.MISMATCH
        val s = VsAuth.secret(name, password)
        val r = VsAuth.postRaw("/v1/recover/confirm", JSONObject().put("u", name).put("code", clean).put("s", s)) ?: return VsAuth.Err.OFFLINE
        return when {
            r.code == 200 -> VsAuth.login(context, name, password)
            r.code == 400 -> VsAuth.Err.BAD_CODE
            else -> VsAuth.Err.OFFLINE
        }
    }

    private suspend fun creds(context: Context): Pair<String, String>? {
        val me = SocialIdentity.current(context.applicationContext) ?: return null
        val u = me.username ?: return null
        return u to me.token
    }

    /** Email pemulihan akun yang sedang masuk (alamatnya disamarkan server). null = tidak bisa dimuat. */
    suspend fun mailStatus(context: Context): MailStatus? {
        val (u, s) = creds(context) ?: return null
        val r = VsAuth.postRaw("/v1/auth/email-status", JSONObject().put("u", u).put("s", s)) ?: return null
        val j = r.json
        if (r.code != 200 || j == null) return null
        return MailStatus(j.optString("email"), j.optBoolean("verified"), j.optBoolean("mail_ready"))
    }

    /** Kirim kode verifikasi ke [email]. null = terkirim. */
    suspend fun mailSet(context: Context, email: String): MailErr? {
        val (u, s) = creds(context) ?: return MailErr.SIGNED_OUT
        val r = VsAuth.postRaw("/v1/auth/email-set", JSONObject().put("u", u).put("s", s).put("email", email.trim())) ?: return MailErr.OFFLINE
        return when (r.code) {
            200 -> null
            400 -> MailErr.BAD_EMAIL
            403 -> MailErr.SIGNED_OUT
            429 -> MailErr.TOO_SOON
            502 -> MailErr.FAILED
            503 -> MailErr.NOT_READY
            else -> MailErr.OFFLINE
        }
    }

    /** Cocokkan kode dari email. null = email terverifikasi. */
    suspend fun mailVerify(context: Context, code: String): MailErr? {
        val (u, s) = creds(context) ?: return MailErr.SIGNED_OUT
        val clean = code.filter { it.isLetterOrDigit() }
        val r = VsAuth.postRaw("/v1/auth/email-verify", JSONObject().put("u", u).put("s", s).put("code", clean)) ?: return MailErr.OFFLINE
        return when (r.code) {
            200 -> null
            400 -> MailErr.BAD_CODE
            403 -> MailErr.SIGNED_OUT
            else -> MailErr.OFFLINE
        }
    }

    fun message(e: MailErr): Int = when (e) {
        MailErr.BAD_EMAIL -> R.string.vs_mail_err_bad
        MailErr.NOT_READY -> R.string.vs_mail_err_not_ready
        MailErr.TOO_SOON -> R.string.vs_mail_err_soon
        MailErr.FAILED -> R.string.vs_mail_err_failed
        MailErr.BAD_CODE -> R.string.vs_rec_err_code
        MailErr.OFFLINE -> R.string.vs_auth_err_offline
        MailErr.SIGNED_OUT -> R.string.vs_mail_err_signed_out
    }
}

@Composable
private fun LinkText(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Text(
        text, color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** Layar "Pulihkan akun" dari layar masuk. Langkah 1: username + kirim kode. Langkah 2: kode + password baru. */
@Composable
fun VsRecoverForm(initialUsername: String, onBack: () -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(1) }
    var username by remember { mutableStateOf(initialUsername) }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var cooldown by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<VsAuth.Err?>(null) }

    // jeda kirim ulang 60 detik, sama dengan jeda di server
    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1000)
            cooldown -= 1
        }
    }

    fun send() {
        if (busy || cooldown > 0) return
        busy = true; error = null
        scope.launch {
            val r = VsRecovery.request(username)
            busy = false
            if (r == null) { sent = true; step = 2; cooldown = 60 } else error = r
        }
    }

    fun haveCode() {
        if (!VsAuth.validUsername(username)) { error = VsAuth.Err.USERNAME_INVALID; return }
        error = null; sent = false; step = 2
    }

    fun change() {
        if (busy) return
        busy = true; error = null
        scope.launch {
            val r = VsRecovery.confirm(context, username, code, password, confirm)
            busy = false
            if (r == null) onDone() else error = r
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(72.dp))
        Image(painterResource(R.drawable.vibelys_mark), null, Modifier.size(72.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.vs_rec_title), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(24.dp))

        if (step == 1) {
            Text(stringResource(R.string.vs_rec_intro), color = p.muted, fontSize = 14.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            AuthField(username, { username = it.filter { c -> !c.isWhitespace() }.take(VsAuth.USERNAME_MAX) }, stringResource(R.string.vs_auth_username))
        } else {
            Text("@" + username.trim(), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            if (sent) {
                Text(stringResource(R.string.vs_rec_sent), color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                Text(stringResource(R.string.vs_rec_no_email), color = p.faint, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            } else {
                Text(stringResource(R.string.vs_rec_have_code_hint), color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(16.dp))
            AuthField(code, { code = it.filter { c -> c.isLetterOrDigit() }.uppercase().take(12) }, stringResource(R.string.vs_rec_code))
            Spacer(Modifier.height(10.dp))
            AuthField(password, { password = it }, stringResource(R.string.vs_rec_new_password), secret = !show, trailing = if (show) stringResource(R.string.vs_auth_hide) else stringResource(R.string.vs_auth_show)) { show = !show }
            Spacer(Modifier.height(10.dp))
            AuthField(confirm, { confirm = it }, stringResource(R.string.vs_auth_confirm), secret = !show)
        }

        error?.let { Text(stringResource(VsAuth.message(it)), color = p.error, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp)) }
        Spacer(Modifier.height(20.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(p.accent).clickable(enabled = !busy) { if (step == 1) send() else change() }.padding(vertical = 15.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(if (busy) R.string.vs_auth_wait else if (step == 1) R.string.vs_rec_send else R.string.vs_rec_change),
                color = p.onAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        if (step == 1) {
            LinkText(stringResource(R.string.vs_rec_have_code)) { haveCode() }
        } else {
            Row {
                LinkText(if (cooldown > 0) stringResource(R.string.vs_rec_resend_in, cooldown) else stringResource(R.string.vs_rec_resend)) { send() }
                LinkText(stringResource(R.string.vs_rec_other_user)) { step = 1; error = null }
            }
        }
        LinkText(stringResource(R.string.vs_rec_back)) { onBack() }
        Spacer(Modifier.height(32.dp))
    }
}

/** Baris "Email pemulihan" di Edit profil: tanpa email terverifikasi, password yang lupa hanya bisa dipulihkan admin. */
@Composable
fun VsMailSection() {
    val p = LocalPalette.current
    val context = LocalContext.current
    var status by remember { mutableStateOf<VsRecovery.MailStatus?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        status = VsRecovery.mailStatus(context)
        loaded = true
    }
    val st = status
    Text(stringResource(R.string.vs_mail_title), color = p.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    when {
        !loaded -> Text(stringResource(R.string.vs_auth_wait), color = p.muted, fontSize = 13.sp)
        st == null -> Text(stringResource(R.string.vs_auth_err_offline), color = p.muted, fontSize = 13.sp)
        st.verified -> Text(stringResource(R.string.vs_mail_ok, st.email), color = p.muted, fontSize = 13.sp)
        else -> Text(stringResource(R.string.vs_mail_none), color = p.muted, fontSize = 13.sp)
    }
    if (loaded && st != null) {
        Row {
            Pill(stringResource(if (st.verified) R.string.vs_mail_change else R.string.vs_mail_set)) { open = true }
        }
    }
    if (open) MailDialog(onClose = { open = false; tick++ })
}

@Composable
private fun MailDialog(onClose: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(1) }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<VsRecovery.MailErr?>(null) }

    fun go() {
        if (busy) return
        busy = true; err = null
        scope.launch {
            if (step == 1) {
                val r = VsRecovery.mailSet(context, email)
                if (r == null) step = 2 else err = r
            } else {
                val r = VsRecovery.mailVerify(context, code)
                if (r == null) done = true else err = r
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = p.surfaceHigh,
        titleContentColor = p.text,
        shape = RoundedCornerShape(26.dp),
        title = { Text(stringResource(R.string.vs_mail_title)) },
        text = {
            Column {
                when {
                    done -> Text(stringResource(R.string.vs_mail_saved), color = p.muted, fontSize = 14.sp)
                    step == 1 -> {
                        Text(stringResource(R.string.vs_mail_hint), color = p.muted, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        AuthField(email, { email = it.filter { c -> !c.isWhitespace() }.take(254) }, stringResource(R.string.vs_mail_field))
                    }
                    else -> {
                        Text(stringResource(R.string.vs_mail_sent_to, email.trim()), color = p.muted, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        AuthField(code, { code = it.filter { c -> c.isLetterOrDigit() }.take(8) }, stringResource(R.string.vs_mail_code))
                    }
                }
                err?.let { Text(stringResource(VsRecovery.message(it)), color = p.error, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = done || !busy, onClick = { if (done) onClose() else go() }) {
                Text(
                    stringResource(if (done) R.string.vsx_close else if (busy) R.string.vs_auth_wait else if (step == 1) R.string.vs_mail_send else R.string.vs_mail_verify),
                    color = p.accent,
                )
            }
        },
        dismissButton = { if (!done) TextButton(onClick = onClose) { Text(stringResource(R.string.vsx_cancel), color = p.muted) } },
    )
}
