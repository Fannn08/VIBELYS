package com.zann.music.feature.vsocial

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import com.zann.music.ui.components.AvatarFx
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.zann.music.data.profile.NameEffect
import com.zann.music.ui.components.EffectName
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.ProfileCatalog
import com.zann.music.data.profile.ProfileCover
import com.zann.music.data.profile.ProfileFx
import com.zann.music.ui.components.AuraWash
import com.zann.music.ui.components.FrameWash
import com.zann.music.ui.components.FramedAvatar
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.theme.LocalPalette

/** Kartu profil teman: sampul, aura, bingkai, dan efek nama pilihannya. */
@Composable
internal fun VsProfileCard(user: VsUser, onOpen: () -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    Dialog(onDismissRequest = onClose) {
        Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(24.dp)).background(p.surfaceHigh), contentAlignment = Alignment.Center) {
            FrameWash(user.frame, user.cover, Modifier.fillMaxSize())
            if (user.fx != ProfileFx.NONE) AuraWash(user.fx, Modifier.fillMaxSize())
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
                VsAvatar(user, 96.dp)
                EffectName(user.username, user.effect, 22.sp)
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)) { Pill(stringResource(R.string.vs_profile), onClick = onOpen) }
        }
    }
}

/**
 * Hiasan profil: efek nama, aura animasi, bingkai foto, dan sampul eksklusif.
 *
 * - Aura dan bingkai adalah DUA layer terpisah dan boleh dipakai bersamaan (begitu juga sampul dan efek nama);
 *   memilih satu tidak pernah melepas yang lain. Ketuk pilihan yang aktif untuk melepasnya.
 * - Memilih = pratinjau SEKETIKA (draft di memori; pratinjau tetap di atas, tidak ikut tergulir).
 * - Tombol Simpan menyimpan ke HP + mengubah state app seketika, lalu mengirim ke server ([VsLookStore]).
 * - Semua hiasan terbuka untuk semua orang (seperti 2.1.17), jadi tidak ada lagi pemeriksaan "dimiliki" di sini.
 */
object VsProfileScreen {
    const val ID = "vibelys_profile_look"

    private enum class SaveState { Idle, Saving, Saved, Offline }

    private val NAMES = NameEffect.entries.filter { it != NameEffect.NONE }
    private val AURAS = ProfileFx.entries.filter { it != ProfileFx.NONE }
    // Tahap 2: item baru punya bagian sendiri (tampil di atas); yang lama tetap. Semuanya enum yang sama.
    private val FRAMES = ProfileCatalog.classicFrames
    private val NEW_FRAMES = ProfileCatalog.newFrames
    private val COVERS = ProfileCatalog.classicCovers
    private val NEW_COVERS = ProfileCatalog.newCovers

    @Composable
    fun Content(scope: ScreenScope) {
        val p = LocalPalette.current
        val context = LocalContext.current
        var me by remember { mutableStateOf<String?>(null) }
        // yang sudah disimpan vs yang sedang dipilih (pratinjau)
        var committed by remember { mutableStateOf(VsLookStore.initial(context)) }
        var draft by remember { mutableStateOf(committed) }
        var saveState by remember { mutableStateOf(SaveState.Idle) }
        var askLeave by remember { mutableStateOf(false) }
        val dirty = draft != committed
        val base = remember { VsMeCache.read(context)?.user }

        LaunchedEffect(Unit) { me = VsApi.me(context) }
        // perubahan yang dulu gagal terkirim (offline) dicoba lagi
        LaunchedEffect(Unit) {
            if (VsLookStore.hasPending(context)) saveState = if (VsLookStore.flushPending(context)) SaveState.Saved else SaveState.Offline
        }

        fun save() {
            if (!dirty || saveState == SaveState.Saving) return
            val look = draft
            VsLookStore.applyLocal(context, look)      // HP + state app: seketika, tanpa jaringan
            committed = look
            saveState = SaveState.Saving
            VsLookStore.send(context, look) { ok -> saveState = if (ok) SaveState.Saved else SaveState.Offline }
        }

        fun leave() { if (dirty) askLeave = true else scope.back() }
        BackHandler(enabled = dirty) { askLeave = true }

        Column(Modifier.fillMaxSize().background(p.background)) {
            Row(Modifier.fillMaxWidth().padding(top = 36.dp, start = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { leave() }, contentAlignment = Alignment.Center) {
                    Icon(AuIcons.Back, null, tint = p.text)
                }
                Text(stringResource(R.string.vs_look_title), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }

            // pratinjau tetap di atas: persis tampilan di profil (VsAvatar + sampul + aura halaman)
            val previewUser = (base ?: VsUser(me.orEmpty())).withLook(draft)
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(190.dp)
                    .clip(RoundedCornerShape(20.dp)).background(p.surfaceHigher),
                contentAlignment = Alignment.Center,
            ) {
                FrameWash(draft.frame, draft.cover, Modifier.fillMaxSize())
                if (draft.fx != ProfileFx.NONE) AuraWash(draft.fx, Modifier.fillMaxSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    VsAvatar(previewUser, 84.dp)
                    EffectName(previewUser.username, draft.effect, 20.sp)
                }
            }
            Text(
                stringResource(R.string.vs_look_hint), color = p.faint, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            // LazyColumn: hanya baris yang terlihat yang digambar. Sebelumnya semua ~50 pratinjau beranimasi berjalan
            // sekaligus di Column biasa, sehingga pilihan terasa lambat/tersendat.
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 12.dp)) {
                item(key = "h-names") { Section(stringResource(R.string.vs_look_names)) }
                items(NAMES, key = { "n-" + it.key }) { n ->
                    LookRow(n == draft.effect, { draft = draft.copy(effect = if (n == draft.effect) NameEffect.NONE else n) }, n.label ?: n.key.replaceFirstChar { it.uppercase() }, null, {
                        EffectName("@" + me.orEmpty(), n, 20.sp)
                    }, showTitle = false)
                }
                item(key = "h-auras") { Section(stringResource(R.string.vs_look_auras)) }
                items(AURAS, key = { "a-" + it.key }) { e ->
                    // hanya mengubah aura: bingkai tidak disentuh
                    LookRow(e == draft.fx, { draft = draft.copy(fx = if (e == draft.fx) ProfileFx.NONE else e) }, e.label, null, {
                        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                            AvatarFx(e, 36.dp) { Box(Modifier.size(36.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.7f))) }
                        }
                    })
                }
                item(key = "h-frames-new") { Section(stringResource(R.string.vs_look_frames_new)) }
                items(NEW_FRAMES, key = { "f-" + it.key }) { v ->
                    FrameRow(v, draft, stringResource(R.string.vs_look_new)) { draft = it }
                }
                item(key = "h-frames") { Section(stringResource(R.string.vs_look_frames)) }
                items(FRAMES, key = { "f-" + it.key }) { v ->
                    FrameRow(v, draft, stringResource(R.string.vs_look_exclusive)) { draft = it }
                }
                item(key = "h-covers-new") { Section(stringResource(R.string.vs_look_covers_new)) }
                items(NEW_COVERS, key = { "c-" + it.key }) { c ->
                    CoverRow(c, draft, stringResource(R.string.vs_look_new)) { draft = it }
                }
                item(key = "h-covers") { Section(stringResource(R.string.vs_look_covers)) }
                items(COVERS, key = { "c-" + it.key }) { c ->
                    CoverRow(c, draft, stringResource(R.string.vs_look_exclusive)) { draft = it }
                }
            }

            SaveBar(
                dirty = dirty, state = saveState, onSave = ::save,
                modifier = Modifier.padding(bottom = scope.bottomPadding.calculateBottomPadding()),
            )
        }

        if (askLeave) AlertDialog(
            onDismissRequest = { askLeave = false },
            containerColor = p.surfaceHigh,
            titleContentColor = p.text,
            textContentColor = p.muted,
            shape = RoundedCornerShape(26.dp),
            title = { Text(stringResource(R.string.vs_look_leave_title)) },
            text = { Text(stringResource(R.string.vs_look_leave_body)) },
            confirmButton = {
                TextButton(onClick = { askLeave = false; save(); scope.back() }) { Text(stringResource(R.string.vs_save), color = p.accent) }
            },
            dismissButton = {
                TextButton(onClick = { askLeave = false; scope.back() }) { Text(stringResource(R.string.vs_look_discard), color = p.muted) }
            },
        )
    }

    /** Baris bawah yang selalu terlihat: status + tombol Simpan. */
    @Composable
    private fun SaveBar(dirty: Boolean, state: SaveState, onSave: () -> Unit, modifier: Modifier = Modifier) {
        val p = LocalPalette.current
        val saving = state == SaveState.Saving
        val enabled = dirty && !saving
        val status = when {
            dirty -> R.string.vs_look_dirty
            saving -> R.string.vs_look_saving
            state == SaveState.Saved -> R.string.vs_saved
            state == SaveState.Offline -> R.string.vs_look_local
            else -> null
        }
        Row(
            modifier.fillMaxWidth().background(p.background).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (status != null) stringResource(status) else "", color = if (dirty) p.text else p.muted, fontSize = 13.sp,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (enabled) p.accent else p.surfaceHigh)
                    .clickable(enabled = enabled, onClick = onSave).padding(horizontal = 32.dp, vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.vs_save), color = if (enabled) p.onAccent else p.faint,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    /** Satu baris bingkai. Hanya mengubah bingkai: aura, sampul, dan efek nama tidak disentuh. Ketuk lagi = lepas. */
    @Composable
    private fun FrameRow(v: AvatarFrame, draft: VsLook, subtitle: String, onChange: (VsLook) -> Unit) {
        val p = LocalPalette.current
        LookRow(v == draft.frame, { onChange(draft.copy(frame = if (v == draft.frame) AvatarFrame.NONE else v)) }, v.label, subtitle, {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                FramedAvatar(v, 56.dp) { Box(Modifier.fillMaxSize().background(p.accent.copy(alpha = 0.7f))) }
            }
        })
    }

    /** Satu baris sampul. Hanya mengubah sampul: bingkai, aura, dan efek nama tidak disentuh. Ketuk lagi = lepas. */
    @Composable
    private fun CoverRow(c: ProfileCover, draft: VsLook, subtitle: String, onChange: (VsLook) -> Unit) {
        LookRow(c == draft.cover, { onChange(draft.copy(cover = if (c == draft.cover) ProfileCover.NONE else c)) }, c.label, subtitle, {
            Box(Modifier.width(88.dp).height(52.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B1B26))) {
                FrameWash(AvatarFrame.NONE, c, Modifier.fillMaxSize())
            }
        })
    }

    @Composable
    private fun Section(text: String) {
        Text(text, color = LocalPalette.current.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp))
    }

    /** Satu baris pilihan seperti di 2.1.17: pratinjau di kiri, judul, bingkai tebal kalau terpilih. */
    @Composable
    private fun LookRow(selected: Boolean, onClick: () -> Unit, title: String, subtitle: String?, preview: @Composable () -> Unit, showTitle: Boolean = true) {
        val p = LocalPalette.current
        val shape = RoundedCornerShape(18.dp)
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp).fillMaxWidth().clip(shape).background(p.surfaceHigh)
                .border(if (selected) 2.dp else 1.dp, if (selected) p.accent else p.faint.copy(alpha = 0.25f), shape)
                .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showTitle) { preview(); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) {
                if (!showTitle) { preview(); Text(title, color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)) }
                else {
                    Text(title, color = p.text, fontSize = 16.sp)
                    if (subtitle != null) Text(subtitle, color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            if (selected) Text("✓", color = p.accent, fontSize = 16.sp)
        }
    }
}
