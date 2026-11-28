package com.videoplayer.app

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

// YouTube dark background color
val YouTubeBackground = Color(0xFF0F0F0F)
val YouTubeSurface = Color(0xFF212121)
val YouTubeOnSurface = Color(0xFFFFFFFF)
val YouTubeAccent = Color(0xFFFF0000)

@OptIn(UnstableApi::class)
@Composable
fun MainScreen(
    playerViewModel: PlayerViewModel = viewModel(),
) {
    val playerState by playerViewModel.playerState.collectAsStateWithLifecycle()
    var urlInput by rememberSaveable { mutableStateOf(DEFAULT_VIDEO_URL) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var resizeMode by rememberSaveable { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    val context = LocalContext.current

    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
    }

    LaunchedEffect(isFullscreen) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (isFullscreen) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Lifecycle-aware pause when the app goes into the background
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, playerViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                playerViewModel.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(YouTubeBackground)
            .then(if (isFullscreen) Modifier else Modifier.systemBarsPadding())
    ) {
        // ── URL input bar ──────────────────────────────────────────────
        if (!isFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YouTubeSurface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            text = "Enter stream URL…",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF888888),
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = YouTubeOnSurface,
                        unfocusedTextColor = YouTubeOnSurface,
                        focusedBorderColor = YouTubeAccent,
                        unfocusedBorderColor = Color(0xFF444444),
                        cursorColor = YouTubeAccent,
                        focusedContainerColor = Color(0xFF181818),
                        unfocusedContainerColor = Color(0xFF181818),
                    ),
                    textStyle = MaterialTheme.typography.bodySmall,
                    keyboardOptions = KeyboardOptions.Default.copy(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = { playerViewModel.loadVideo(urlInput) }
                    ),
                )

                Button(
                    onClick = { playerViewModel.loadVideo(urlInput) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = YouTubeAccent,
                        contentColor = YouTubeOnSurface,
                    ),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text("Load", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // ── 16:9 Video container (expands to fillMaxSize in fullscreen) ─
        Box(
            modifier = if (isFullscreen) {
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
            },
            contentAlignment = Alignment.Center,
        ) {
            VideoPlayerSurface(
                playerViewModel = playerViewModel,
                resizeMode = resizeMode,
            )

            YouTubePlayerControls(
                playerState = playerState,
                isFullscreen = isFullscreen,
                resizeMode = resizeMode,
                onPlayPauseToggle = {
                    if (playerState.isPlaying) {
                        playerViewModel.pause()
                    } else {
                        playerViewModel.play()
                    }
                },
                onSeekTo = { positionMs -> playerViewModel.seekTo(positionMs) },
                onToggleFullscreen = { isFullscreen = !isFullscreen },
                onPlaybackSpeedChange = { speed -> playerViewModel.setPlaybackSpeed(speed) },
                onToggleResizeMode = {
                    resizeMode = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
            )
        }

        // ── Error message ──────────────────────────────────────────────
        if (!isFullscreen) {
            playerState.error?.let { errorMsg ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "⚠ $errorMsg",
                    color = YouTubeAccent,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerSurface(
    playerViewModel: PlayerViewModel,
    resizeMode: Int,
) {
    val context = LocalContext.current

    // Remember the PlayerView to avoid recreating it on recomposition
    val playerView = remember {
        PlayerView(context).apply {
            useController = false          // We build our own overlay
            player = playerViewModel.exoPlayer
            this.resizeMode = resizeMode
        }
    }

    // Update player reference if it somehow changes (defensive)
    playerView.player = playerViewModel.exoPlayer

    AndroidView(
        factory = { playerView },
        update = { pv -> pv.resizeMode = resizeMode },
        modifier = Modifier.fillMaxSize(),
        onRelease = { pv -> pv.player = null },
    )
}
