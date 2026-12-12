package com.zann.music.feature.vsocial

import android.content.Context
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zann.music.BuildConfig
import com.zann.music.R
import com.zann.music.feature.social.SocialIdentity
import com.zann.music.feature.social.SocialUser
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Masuk dengan username + password seperti VIBELYS 2.1.17 (tanpa Google). Password tidak pernah dikirim atau disimpan:
 * yang dipakai "rahasia sinkron" (PBKDF2 dari username + password), sama persis dengan 2.1.17, jadi akun lama masuk
 * dengan password yang sama. Server: /v1/auth/login untuk masuk, /v1/sync untuk membuat akun baru.
 */
object VsAuth {
    enum class Err { USERNAME_INVALID, PASSWORD_SHORT, MISMATCH, WRONG, NOT_FOUND, TAKEN, LOCKED, OFFLINE, BAD_CODE }

    const val USERNAME_MIN = 3
    const val USERNAME_MAX = 20
    const val PASSWORD_MIN = 6
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private val USERNAME_RE = Regex("^[A-Za-z0-9_.]+$")
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }

    fun validUsername(name: String): Boolean = name.trim().let { it.length in USERNAME_MIN..USERNAME_MAX && USERNAME_RE.matches(it) }

    /** Rahasia sinkron akun (hex 64), sama dengan ProfileStore.syncSecret di 2.1.17. */
    suspend fun secret(username: String, password: String): String = withContext(Dispatchers.Default) {
        val salt = ("vibelys-sync:" + username.trim().lowercase()).toByteArray()
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.joinToString("") { "%02x".format(it) }
        } finally {
            spec.clearPassword()
        }
    }

    private suspend fun post(path: String, body: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
        val base = BuildConfig.ANALYTICS_URL
        if (base.isBlank()) return@withContext null
        runCatching {
            val req = Request.Builder().url(base.trimEnd('/') + path).header("x-zann-key", BuildConfig.ANALYTICS_KEY)
                .post(body.toString().toRequestBody(JSON)).build()
            client.newCall(req).execute().use { r -> if (r.isSuccessful) JSONObject(r.body?.string().orEmpty()) else null }
        }.getOrNull()
    }

    private suspend fun store(context: Context, name: String, secret: String) {
        SocialIdentity.save(context.applicationContext, SocialUser(id = name.lowercase(), name = name, token = secret, createdAt = System.currentTimeMillis(), username = name))
    }

    /** Masuk ke akun yang sudah ada. null = berhasil. */
    suspend fun login(context: Context, username: String, password: String): Err? {
        val name = username.trim()
        if (!validUsername(name)) return Err.USERNAME_INVALID
        if (password.length < PASSWORD_MIN) return Err.PASSWORD_SHORT
        val s = secret(name, password)
        val o = post("/v1/auth/login", JSONObject().put("u", name).put("s", s)) ?: return Err.OFFLINE
        return when (o.optString("status")) {
            "ok" -> { store(context, o.optString("username").ifBlank { name }, s); null }
            // Setelah admin mereset pemilik akun, hanya /v1/sync yang bisa mengklaimnya lagi.
            "wrong" -> {
                val claim = post("/v1/sync", JSONObject().put("u", name).put("s", s).put("v", BuildConfig.VERSION_NAME).put("device", android.os.Build.MODEL))
                if (claim?.optString("status") == "ok") { store(context, name, s); null } else Err.WRONG
            }
            "not_found" -> Err.NOT_FOUND
            "locked" -> Err.LOCKED
            else -> Err.OFFLINE
        }
    }

    /** Membuat akun baru; kalau username sudah ada dengan password yang sama, langsung masuk. null = berhasil. */
    suspend fun register(context: Context, username: String, password: String, confirm: String): Err? {
        val name = username.trim()
        if (!validUsername(name)) return Err.USERNAME_INVALID
        if (password.length < PASSWORD_MIN) return Err.PASSWORD_SHORT
        if (password != confirm) return Err.MISMATCH
        val s = secret(name, password)
        val check = post("/v1/auth/login", JSONObject().put("u", name).put("s", s)) ?: return Err.OFFLINE
        when (check.optString("status")) {
            "ok" -> { store(context, check.optString("username").ifBlank { name }, s); return null }
            "wrong" -> return Err.TAKEN
            "locked" -> return Err.LOCKED
            "not_found" -> Unit
            else -> return Err.OFFLINE
        }
        val made = post("/v1/sync", JSONObject().put("u", name).put("s", s).put("v", BuildConfig.VERSION_NAME).put("device", android.os.Build.MODEL)) ?: return Err.OFFLINE
        return when (made.optString("status")) {
            "ok" -> { store(context, name, s); null }
            "taken" -> Err.TAKEN
            else -> Err.OFFLINE
        }
    }

    /** Minta kode pemulihan ke email yang terverifikasi. Server selalu menjawab sama agar akun tidak bisa ditebak. */
    suspend fun requestCode(username: String): Err? {
        val name = username.trim()
        if (!validUsername(name)) return Err.USERNAME_INVALID
        return if (post("/v1/recover/request", JSONObject().put("u", name)) == null) Err.OFFLINE else null
    }

    /** Ganti password dengan kode dari email atau dari admin, lalu langsung masuk. null = berhasil. */
    suspend fun reset(context: Context, username: String, code: String, password: String, confirm: String): Err? {
        val name = username.trim()
        if (!validUsername(name)) return Err.USERNAME_INVALID
        if (password.length < PASSWORD_MIN) return Err.PASSWORD_SHORT
        if (password != confirm) return Err.MISMATCH
        val s = secret(name, password)
        post("/v1/recover/confirm", JSONObject().put("u", name).put("code", code.trim()).put("s", s)) ?: return Err.BAD_CODE
        store(context, name, s)
        return null
    }

    suspend fun logout(context: Context) = SocialIdentity.wipe(context.applicationContext)

    fun message(e: Err): Int = when (e) {
        Err.USERNAME_INVALID -> R.string.vs_auth_err_username
        Err.PASSWORD_SHORT -> R.string.vs_auth_err_short
        Err.MISMATCH -> R.string.vs_auth_err_mismatch
        Err.WRONG -> R.string.vs_auth_err_wrong
        Err.NOT_FOUND -> R.string.vs_auth_err_not_found
        Err.TAKEN -> R.string.vs_auth_err_taken
        Err.LOCKED -> R.string.vs_auth_err_locked
        Err.OFFLINE -> R.string.vs_auth_err_offline
        Err.BAD_CODE -> R.string.vs_auth_err_code
    }
}

/** Layar penuh Masuk / Daftar (dipakai Selamat datang dan Pengaturan). [onDone] jalan setelah berhasil. */
@Composable
fun VsAuthDialog(onDismiss: () -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
            VsAuthForm(onDone = onDone)
            Text(
                stringResource(R.string.vs_auth_later), color = p.muted, fontSize = 14.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).clip(RoundedCornerShape(50)).clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
fun VsAuthForm(onDone: () -> Unit) {
    val p = LocalPalette.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var register by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<VsAuth.Err?>(null) }
    var forgot by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var codeSent by remember { mutableStateOf(false) }

    fun sendCode() {
        if (busy) return
        busy = true; error = null; codeSent = false
        scope.launch {
            val r = VsAuth.requestCode(username)
            busy = false
            if (r == null) codeSent = true else error = r
        }
    }

    fun submit() {
        if (busy) return
        busy = true; error = null
        scope.launch {
            val r = when {
                forgot -> VsAuth.reset(context, username, code, password, confirm)
                register -> VsAuth.register(context, username, password, confirm)
                else -> VsAuth.login(context, username, password)
            }
            busy = false
            if (r == null) onDone() else error = r
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(72.dp))
        Image(painterResource(R.drawable.vibelys_mark), null, Modifier.size(96.dp))
        Spacer(Modifier.height(14.dp))
        Text("VIBELYS", color = p.text, fontSize = 30.sp, fontWeight = FontWeight.Black)
        Text(stringResource(R.string.vs_auth_tagline), color = p.muted, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(28.dp))

        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(p.surfaceHigh).padding(4.dp)) {
            for ((isReg, label) in listOf(false to R.string.vs_auth_login, true to R.string.vs_auth_register)) {
                val on = register == isReg
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) p.accent else p.surfaceHigh)
                        .clickable { register = isReg; forgot = false; error = null }.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(label), color = if (on) p.onAccent else p.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp) }
            }
        }
        Spacer(Modifier.height(20.dp))

        AuthField(username, { username = it.filter { c -> !c.isWhitespace() }.take(VsAuth.USERNAME_MAX) }, stringResource(R.string.vs_auth_username))
        if (forgot) {
            Text(
                stringResource(R.string.vs_auth_send_code), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) { sendCode() }.padding(vertical = 10.dp, horizontal = 4.dp),
            )
            if (codeSent) Text(stringResource(R.string.vs_auth_code_sent), color = p.muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp, start = 4.dp))
            AuthField(code, { code = it.filter { c -> !c.isWhitespace() }.take(12) }, stringResource(R.string.vs_auth_code))
        }
        Spacer(Modifier.height(10.dp))
        AuthField(password, { password = it }, stringResource(R.string.vs_auth_password), secret = !show, trailing = if (show) stringResource(R.string.vs_auth_hide) else stringResource(R.string.vs_auth_show)) { show = !show }
        if (register || forgot) {
            Spacer(Modifier.height(10.dp))
            AuthField(confirm, { confirm = it }, stringResource(R.string.vs_auth_confirm), secret = !show)
            Text(stringResource(R.string.vs_auth_rules), color = p.faint, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = 4.dp))
        }
        if (!register) Text(
            stringResource(if (forgot) R.string.vs_auth_back else R.string.vs_auth_forgot), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable { forgot = !forgot; error = null; password = ""; confirm = "" }.padding(top = 14.dp, bottom = 4.dp),
        )
        error?.let { Text(stringResource(VsAuth.message(it)), color = p.error, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp)) }
        Spacer(Modifier.height(22.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(p.accent).clickable(enabled = !busy) { submit() }.padding(vertical = 15.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(if (busy) R.string.vs_auth_wait else if (forgot) R.string.vs_auth_reset else if (register) R.string.vs_auth_register else R.string.vs_auth_login), color = p.onAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun AuthField(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false, trailing: String? = null, onTrailing: () -> Unit = {}) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(16.dp)
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = TextStyle(color = p.text, fontSize = 16.sp), cursorBrush = SolidColor(p.accent),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Ascii),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().clip(shape).background(p.surfaceHigh).border(1.dp, p.faint.copy(alpha = 0.25f), shape).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(hint, color = p.faint, fontSize = 16.sp)
                    inner()
                }
                if (trailing != null) Text(trailing, color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onTrailing).padding(start = 10.dp))
            }
        },
    )
}
