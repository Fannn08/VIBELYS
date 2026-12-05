package com.zann.music.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zann.music.R
import com.zann.music.data.library.LibraryManager
import com.zann.music.data.library.SongOverrides
import com.zann.music.data.youtube.SimpleItem
import com.zann.music.playback.PlayerManager
import kotlinx.coroutines.launch

/**
 * Edit a song: its title, its artist name and its cover photo. The edit is the person's own and lives on this
 * device (see [SongOverrides]); "Reset" brings the original back.
 */
@Composable
fun EditSongDialog(item: SimpleItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shown = remember(item.id) { SongOverrides.apply(item) }
    val hadEdit = remember(item.id) { SongOverrides.get(item.id) != null }
    var title by remember { mutableStateOf(shown.title) }
    var artist by remember { mutableStateOf(shown.artist) }
    var cover by remember { mutableStateOf(shown.thumbnail) }
    var pickedCover by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val failed = stringResource(R.string.edit_song_photo_failed)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val saved = SongOverrides.saveCover(context, item.id, uri)
                busy = false
                if (saved == null) {
                    Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
                } else {
                    pickedCover?.let { SongOverrides.discardCover(context, it) }
                    pickedCover = saved
                    cover = saved
                }
            }
        }
    }

    fun close() {
        pickedCover?.let { SongOverrides.discardCover(context, it) }
        onDismiss()
    }

    fun save() {
        val old = SongOverrides.get(item.id)
        val raw = SongOverrides.raw(item)
        val t = title.trim()
        val a = artist.trim()
        val newTitle = if (t.isNotEmpty() && t != shown.title) t else old?.title
        val newArtist = if (a.isNotEmpty() && a != shown.artist) a else old?.artist
        val newCover = pickedCover ?: old?.cover
        SongOverrides.set(
            context, item.id,
            SongOverrides.Edit(
                title = newTitle, artist = newArtist, cover = newCover,
                origTitle = raw.title, origArtist = raw.artist, origCover = raw.thumbnail,
            ),
        )
        pickedCover = null
        LibraryManager.songEdited(item.id)
        PlayerManager.refreshMetadata(raw)
        onDismiss()
    }

    fun reset() {
        val raw = SongOverrides.raw(item)
        SongOverrides.clear(context, item.id)
        pickedCover?.let { SongOverrides.discardCover(context, it) }
        pickedCover = null
        LibraryManager.songEdited(item.id)
        PlayerManager.refreshMetadata(raw)
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = ::close,
        title = { Text(stringResource(R.string.edit_song)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(132.dp)
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = !busy) { picker.launch("image/*") },
                    contentAlignment = Alignment.Center,
                ) {
                    if (cover != null) {
                        AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(132.dp))
                    }
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(28.dp))
                    } else {
                        Icon(
                            Icons.Default.AddPhotoAlternate, null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                                .padding(6.dp)
                                .size(20.dp),
                        )
                    }
                }
                Text(
                    stringResource(R.string.edit_song_photo_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = title, onValueChange = { title = it }, singleLine = true,
                    label = { Text(stringResource(R.string.edit_song_title)) }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = artist, onValueChange = { artist = it }, singleLine = true,
                    label = { Text(stringResource(R.string.edit_song_artist)) }, modifier = Modifier.fillMaxWidth(),
                )
                if (hadEdit) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = ::reset) { Text(stringResource(R.string.edit_song_reset)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = ::save, enabled = !busy) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = ::close) { Text(stringResource(R.string.cancel)) } },
    )
}
