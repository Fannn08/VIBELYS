package com.nanzbeatles.nanas.ui.screens.wrapped.pages

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanzbeatles.nanas.R
import com.nanzbeatles.nanas.ui.screens.wrapped.LocalWrappedManager
import com.nanzbeatles.nanas.ui.screens.wrapped.PlaylistCreationState
import com.nanzbeatles.nanas.ui.screens.wrapped.WrappedConstants
import com.nanzbeatles.nanas.ui.screens.wrapped.components.AnimatedBackground
import com.nanzbeatles.nanas.ui.screens.wrapped.components.ShapeType
import com.nanzbeatles.nanas.ui.theme.bbh_bartle
import kotlinx.coroutines.delay

@Composable
fun PlaylistPage() {
    val manager = LocalWrappedManager.current
    val state by manager.state.collectAsState()
    val playlistCreationState = state.playlistCreationState

    val playlistImageRes = R.drawable.wrapped_playlist
    val playlistImageName = "wrapped_playlist"

    var startAnimation by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(200)
        startAnimation = true
    }

    val contentAlpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 800),
        label = "PlaylistAlpha"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedBackground(shapeTypes = listOf(ShapeType.Circle))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp)
                .alpha(contentAlpha),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val resolvedUiFont = com.nanzbeatles.nanas.ui.theme.LocalResolvedFonts.current.ui.fontFamily
            val resolvedDisplayFont = com.nanzbeatles.nanas.ui.theme.LocalResolvedFonts.current.display.fontFamily
            Text(
                text = stringResource(R.string.wrapped_playlist_ready),
                style = TextStyle(
                    fontFamily = resolvedDisplayFont,
                    fontSize = 32.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            )
            Spacer(modifier = Modifier.height(24.dp))
            Image(
                painter = painterResource(id = playlistImageRes),
                contentDescription = stringResource(R.string.album_cover_desc),
                modifier = Modifier
                    .size(220.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.wrapped_playlist_title, WrappedConstants.displayMonthYear),
                style = TextStyle(
                    fontFamily = resolvedDisplayFont,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = {
                    if (playlistCreationState == PlaylistCreationState.Idle) {
                        manager.createPlaylist(playlistImageName)
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                modifier = Modifier.height(50.dp)
            ) {
                when (playlistCreationState) {
                    is PlaylistCreationState.Idle -> Text(
                        text = stringResource(R.string.wrapped_create_playlist),
                        style = TextStyle(fontFamily = resolvedUiFont, color = Color.Black, fontWeight = FontWeight.Bold)
                    )
                    is PlaylistCreationState.Creating -> CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color.Black,
                        strokeWidth = 2.dp
                    )
                    is PlaylistCreationState.Success -> Text(
                        text = stringResource(R.string.wrapped_playlist_saved),
                        style = TextStyle(fontFamily = resolvedUiFont, color = Color.Black, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}
