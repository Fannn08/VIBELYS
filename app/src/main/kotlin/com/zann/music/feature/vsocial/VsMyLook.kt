package com.zann.music.feature.vsocial

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * The signed-in user's own username with the frame, aura and name effect they chose, read like any other member's look
 * ([VsLooks], cached 10 minutes). Null while signed out or until the username is known.
 */
@Composable
internal fun rememberMyLook(): VsUser? {
    val context = LocalContext.current
    val looks by VsLooks.looks.collectAsState()
    var me by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        me = VsApi.me(context)
        me?.let { VsLooks.ensure(context, listOf(it)) }
    }
    val name = me ?: return null
    return VsLooks.styled(looks, name)
}
