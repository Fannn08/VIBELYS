package com.zann.music.feature.vsocial

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.zann.music.R
import com.zann.music.ui.components.AvatarFx
import com.zann.music.ui.components.EffectName
import com.zann.music.ui.components.FramedAvatar
import com.zann.music.core.feature.ScreenScope
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Layar "Teman & Chat": daftar chat, daftar teman (permintaan masuk, terkirim, cari), dan ruang chat. */
object VsScreen {
    const val ID = "vibelys_social"

    @Composable
    fun Content(scope: ScreenScope) {
        val p = LocalPalette.current
        val context = LocalContext.current
        var me by remember { mutableStateOf<String?>(null) }
        var ready by remember { mutableStateOf(false) }
        var peer by remember { mutableStateOf<VsUser?>(scope.args["peer"]?.takeIf { it.isNotBlank() }?.let { VsUser(it, relation = "friends") }) }
        var tab by remember { mutableStateOf(0) }
        var card by remember { mutableStateOf<VsUser?>(null) }
        card?.let { c -> VsProfileCard(c, onOpen = { card = null; scope.open(com.zann.music.ui.nav.Route.Feature(VsProfileHome.ID, mapOf("user" to c.username))) }) { card = null } }
        LaunchedEffect(Unit) { me = VsApi.me(context); ready = true }
        BackHandler(enabled = peer != null) { peer = null }

        Column(Modifier.fillMaxSize().background(p.background)) {
            Row(Modifier.fillMaxWidth().padding(top = 36.dp, start = 8.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { if (peer != null) peer = null else scope.back() }, contentAlignment = Alignment.Center) {
                    Icon(AuIcons.Back, null, tint = p.text)
                }
                val open = peer
                if (open != null) {
                    // ketuk nama untuk melihat hiasan profilnya
                    Box(Modifier.clickable { card = open }) { EffectName(open.username, open.effect, 20.sp, fontWeight = FontWeight.Bold) }
                } else {
                    Text(stringResource(R.string.vs_title), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            when {
                !ready -> Unit
                me == null -> Notice(stringResource(R.string.vs_need_login))
                peer != null -> Chat(me!!, peer!!)
                else -> {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TabChip(stringResource(R.string.vs_tab_chat), tab == 0) { tab = 0 }
                        TabChip(stringResource(R.string.vs_tab_friends), tab == 1) { tab = 1 }
                    }
                    if (tab == 0) Rooms(onOpen = { peer = it }, onFriends = { tab = 1 }) else Friends(onOpen = { peer = it }, onProfile = { scope.open(com.zann.music.ui.nav.Route.Feature(VsProfileHome.ID, mapOf("user" to it))) })
                }
            }
        }
    }
}

@Composable
internal fun Notice(text: String) {
    val p = LocalPalette.current
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) { Text(text, color = p.muted, fontSize = 15.sp) }
}

@Composable
internal fun TabChip(label: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (on) p.accent else p.surfaceHigh).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp),
    ) { Text(label, color = if (on) p.onAccent else p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

private val letterColors = listOf(0xFF5B8DEF, 0xFFE4668A, 0xFF4CB782, 0xFFE9A23B, 0xFF8E6CEF, 0xFF3CB8C9, 0xFFE2674B)

@Composable
internal fun VsAvatar(user: VsUser, size: Dp) {
    val fill = remember(user.username) { Color(letterColors[(user.username.lowercase().hashCode() and 0x7fffffff) % letterColors.size]) }
    val url = remember(user.username, user.av) { VsApi.avatarUrl(user.username, user.av) }
    AvatarFx(user.fx, size) {
        FramedAvatar(user.frame, size) {
            Box(Modifier.fillMaxSize().background(fill), contentAlignment = Alignment.Center) {
                Text(user.username.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp)
                if (url != null) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
internal fun Row2(user: VsUser, sub: String?, trailing: @Composable () -> Unit = {}, onClick: (() -> Unit)? = null) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VsAvatar(user, 46.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            EffectName(user.username, user.effect, 16.sp, fontWeight = FontWeight.SemiBold)
            if (!sub.isNullOrBlank()) Text(sub, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
internal fun Pill(label: String, strong: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.padding(start = 6.dp).clip(RoundedCornerShape(50)).background(if (strong) p.accent else p.surfaceHigh).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    ) { Text(label, color = if (strong) p.onAccent else p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

internal fun clock(ts: Long): String = runCatching { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts)) }.getOrDefault("")

@Composable
private fun Rooms(onOpen: (VsUser) -> Unit, onFriends: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    var rooms by remember { mutableStateOf<List<VsRoom>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            val r = VsApi.rooms(context)
            if (r != null) { rooms = r; failed = false } else failed = true
            delay(10_000)
        }
    }
    val list = rooms
    when {
        list == null && failed -> Notice(stringResource(R.string.vs_offline))
        list == null -> Unit
        list.isEmpty() -> Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(stringResource(R.string.vs_no_chats), color = p.muted, fontSize = 15.sp)
            Spacer(Modifier.height(12.dp))
            Pill(stringResource(R.string.vs_find_friends), onClick = onFriends)
        }
        else -> LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.user.username }) { r ->
                val last = if (r.last.deleted) stringResource(R.string.vs_deleted) else when (r.last.kind) {
                    "image" -> stringResource(R.string.vs_kind_image)
                    "voice" -> stringResource(R.string.vs_kind_voice)
                    else -> r.last.text
                }
                Row2(r.user, (if (r.last.mine) stringResource(R.string.vs_you) + " " else "") + last, trailing = {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(clock(r.last.ts), color = p.faint, fontSize = 12.sp)
                        if (r.unread > 0) {
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.clip(CircleShape).background(p.accent).padding(horizontal = 7.dp, vertical = 2.dp)) {
                                Text(r.unread.toString(), color = p.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }, onClick = { onOpen(r.user) })
            }
        }
    }
}

@Composable
private fun Friends(onOpen: (VsUser) -> Unit, onProfile: (String) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lists by remember { mutableStateOf<VsLists?>(null) }
    var failed by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<VsUser>?>(null) }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(tick) {
        val l = VsApi.lists(context)
        if (l != null) { lists = l; failed = false } else failed = true
    }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { found = null; return@LaunchedEffect }
        delay(350)
        found = VsApi.search(context, q)
    }
    fun act(block: suspend () -> Boolean) { scope.launch { block(); tick++; if (query.trim().length >= 2) found = VsApi.search(context, query.trim()) } }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            BasicTextField(
                value = query, onValueChange = { query = it.take(32) }, singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = 15.sp),
                cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surfaceHigh).padding(horizontal = 14.dp, vertical = 12.dp)) {
                        if (query.isEmpty()) Text(stringResource(R.string.vs_search_hint), color = p.faint, fontSize = 15.sp)
                        inner()
                    }
                },
            )
        }
        val results = found
        if (results != null) {
            if (results.isEmpty()) item { Text(stringResource(R.string.vs_no_results), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(16.dp)) }
            items(results, key = { "s" + it.username }) { u ->
                Row2(u, null, trailing = {
                    when (u.relation) {
                        "friends" -> Pill(stringResource(R.string.vs_chat), onClick = { onOpen(u) })
                        "sent" -> Pill(stringResource(R.string.vs_cancel), strong = false, onClick = { act { VsApi.remove(context, u.username) } })
                        "incoming" -> Pill(stringResource(R.string.vs_accept), onClick = { act { VsApi.respond(context, u.username, true) } })
                        else -> Pill(stringResource(R.string.vs_add), onClick = { act { VsApi.add(context, u.username) } })
                    }
                })
            }
        } else {
            val l = lists
            if (l == null) {
                item { if (failed) Text(stringResource(R.string.vs_offline), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(16.dp)) }
            } else {
                if (l.incoming.isNotEmpty()) {
                    item { Header(stringResource(R.string.vs_incoming)) }
                    items(l.incoming, key = { "i" + it.username }) { u ->
                        Row2(u, null, trailing = {
                            Pill(stringResource(R.string.vs_accept), onClick = { act { VsApi.respond(context, u.username, true) } })
                            Pill(stringResource(R.string.vs_decline), strong = false, onClick = { act { VsApi.respond(context, u.username, false) } })
                        })
                    }
                }
                if (l.sent.isNotEmpty()) {
                    item { Header(stringResource(R.string.vs_sent)) }
                    items(l.sent, key = { "o" + it.username }) { u ->
                        Row2(u, null, trailing = { Pill(stringResource(R.string.vs_cancel), strong = false, onClick = { act { VsApi.remove(context, u.username) } }) })
                    }
                }
                item { Header(stringResource(R.string.vs_friends) + " (" + l.friends.size + ")") }
                if (l.friends.isEmpty()) item { Text(stringResource(R.string.vs_no_friends), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(16.dp)) }
                items(l.friends, key = { "f" + it.username }) { u ->
                    Row2(u, null, trailing = {
                        Pill(stringResource(R.string.vs_profile), strong = false, onClick = { onProfile(u.username) })
                        Pill(stringResource(R.string.vs_remove), strong = false, onClick = { act { VsApi.remove(context, u.username) } })
                    }, onClick = { onOpen(u) })
                }
            }
        }
    }
}

@Composable
internal fun Header(text: String) {
    val p = LocalPalette.current
    Text(text, color = p.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 2.dp))
}

@Composable
private fun Chat(me: String, peer: VsUser) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val server = remember(peer.username) { mutableStateListOf<VsMessage>() }
    val local = remember(peer.username) { mutableStateListOf<VsMessage>() }
    var receipts by remember { mutableStateOf<Map<Long, Pair<Boolean, Boolean>>>(emptyMap()) }
    var gone by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var hidden by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var streak by remember { mutableStateOf(VsStreak()) }
    var offline by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf<VsMessage?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(peer.username) {
        while (true) {
            val after = server.maxOfOrNull { it.id } ?: 0L
            val t = VsApi.messages(context, peer.username, after, true)
            if (t == null) offline = true else {
                offline = false
                val have = server.map { it.id }.toSet()
                server.addAll(t.messages.filter { it.id !in have })
                receipts = receipts + t.receipts
                gone = gone + t.gone
                hidden = hidden + t.hidden
                streak = t.streak
            }
            delay(3_000)
        }
    }

    fun send(m: VsMessage) {
        scope.launch {
            val sent = VsApi.send(context, peer.username, m.text)
            val i = local.indexOfFirst { it.localId == m.localId }
            if (sent != null) {
                if (i >= 0) local.removeAt(i)
                if (server.none { it.id == sent.id }) server.add(sent)
            } else if (i >= 0) local[i] = m.copy(pending = false, failed = true)
        }
    }

    val shown = (server.filter { it.id !in hidden }.sortedBy { it.id } + local)
    LaunchedEffect(shown.size) { if (shown.isNotEmpty()) listState.animateScrollToItem(shown.size - 1) }

    Column(Modifier.fillMaxSize()) {
        if (streak.count > 0) {
            Text(
                stringResource(R.string.vs_streak, streak.count) + if (streak.atRisk) "  ⏳" else "",
                color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (offline) Text(stringResource(R.string.vs_offline), color = p.error, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(shown, key = { if (it.id > 0) it.id else -it.localId }) { m ->
                val deleted = m.deleted || m.id in gone
                val mine = m.mine
                Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(
                        Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (mine) p.accent else p.surfaceHigh)
                            .clickable(enabled = m.id > 0 && !deleted) { menu = m }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        val ink = if (mine) p.onAccent else p.text
                        Text(
                            when {
                                deleted -> stringResource(R.string.vs_deleted)
                                m.kind == "image" -> stringResource(R.string.vs_kind_image) + (if (m.text.isNotBlank()) "\n" + m.text else "")
                                m.kind == "voice" -> stringResource(R.string.vs_kind_voice)
                                else -> m.text
                            },
                            color = if (deleted) ink.copy(alpha = 0.6f) else ink, fontSize = 15.sp,
                        )
                        val r = receipts[m.id]
                        val tick = when {
                            !mine -> ""
                            m.pending -> "⏱"
                            m.failed -> "!"
                            r?.second == true || m.read -> "✓✓"
                            r?.first == true || m.delivered -> "✓✓"
                            else -> "✓"
                        }
                        Text(clock(m.ts) + if (tick.isEmpty()) "" else "  $tick", color = ink.copy(alpha = 0.6f), fontSize = 11.sp, modifier = Modifier.align(Alignment.End))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = text, onValueChange = { text = it.take(2000) },
                textStyle = TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = SolidColor(p.accent),
                maxLines = 5, modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.surfaceHigh).padding(horizontal = 16.dp, vertical = 12.dp)) {
                        if (text.isEmpty()) Text(stringResource(R.string.vs_message_hint), color = p.faint, fontSize = 15.sp)
                        inner()
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(p.accent).clickable(enabled = text.isNotBlank()) {
                    val m = VsMessage(0L, true, text.trim(), System.currentTimeMillis(), localId = System.nanoTime(), pending = true)
                    text = ""
                    local.add(m)
                    send(m)
                },
                contentAlignment = Alignment.Center,
            ) { Icon(AuIcons.Send, null, tint = p.onAccent, modifier = Modifier.size(20.dp)) }
        }
    }

    val target = menu
    if (target != null) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { menu = null }) {
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(p.sheet).padding(vertical = 8.dp)) {
                MenuItem(stringResource(R.string.vs_delete_me)) {
                    menu = null
                    scope.launch { if (VsApi.delete(context, peer.username, target.id, false)) hidden = hidden + target.id }
                }
                if (target.mine) MenuItem(stringResource(R.string.vs_delete_all)) {
                    menu = null
                    scope.launch { if (VsApi.delete(context, peer.username, target.id, true)) gone = gone + target.id }
                }
            }
        }
    }
}

@Composable
internal fun MenuItem(label: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Text(label, color = p.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp))
}
