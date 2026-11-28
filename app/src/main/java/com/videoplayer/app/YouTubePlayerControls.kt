package com.videoplayer.app

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import kotlinx.coroutines.delay
import java.util.Locale

private enum class SeekDirection {
    REWIND,
    FORWARD,
}

private data class SeekFeedbackEvent(
    val direction: SeekDirection,
    val id: Int,
)

private const val SEEK_STEP_MS = 10_000L
private const val AUTO_HIDE_DELAY_MS = 3_000L

private val PLAYBACK_SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubePlayerControls(
    playerState: PlayerState,
    isFullscreen: Boolean,
    resizeMode: Int,
    onPlayPauseToggle: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onToggleResizeMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTrigger by remember { mutableIntStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }
    var seekFeedback by remember { mutableStateOf<SeekFeedbackEvent?>(null) }
    var feedbackCounter by remember { mutableIntStateOf(0) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSpeedPicker by remember { mutableStateOf(false) }

    // Auto-hide controls after 3 seconds of inactivity while playing
    LaunchedEffect(
        controlsVisible,
        playerState.isPlaying,
        interactionTrigger,
        isScrubbing,
        showSettingsSheet,
    ) {
        if (controlsVisible && playerState.isPlaying && !isScrubbing && !showSettingsSheet) {
            delay(AUTO_HIDE_DELAY_MS)
            controlsVisible = false
        }
    }

    // Auto-clear double-tap seek animation
    LaunchedEffect(seekFeedback?.id) {
        if (seekFeedback != null) {
            delay(650L)
            seekFeedback = null
        }
    }

    val displayedPosition = if (isScrubbing) scrubPositionMs else playerState.currentPosition

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(playerState.currentPosition, playerState.duration) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                        interactionTrigger++
                    },
                    onDoubleTap = { offset ->
                        val width = size.width.toFloat()
                        if (width <= 0f) return@detectTapGestures
                        when {
                            offset.x < width / 3f -> {
                                val target = (playerState.currentPosition - SEEK_STEP_MS)
                                    .coerceAtLeast(0L)
                                onSeekTo(target)
                                feedbackCounter++
                                seekFeedback = SeekFeedbackEvent(SeekDirection.REWIND, feedbackCounter)
                                interactionTrigger++
                            }
                            offset.x > width * 2f / 3f -> {
                                val maxPos = if (playerState.duration > 0L) {
                                    playerState.duration
                                } else {
                                    Long.MAX_VALUE
                                }
                                val target = (playerState.currentPosition + SEEK_STEP_MS)
                                    .coerceAtMost(maxPos)
                                onSeekTo(target)
                                feedbackCounter++
                                seekFeedback = SeekFeedbackEvent(SeekDirection.FORWARD, feedbackCounter)
                                interactionTrigger++
                            }
                        }
                    },
                )
            }
    ) {
        // ── Semi-transparent dark scrim + bottom bar + center play/pause ──
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
            ) {
                // Top-right Settings (gear) button
                IconButton(
                    onClick = {
                        showSpeedPicker = false
                        showSettingsSheet = true
                        interactionTrigger++
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Playback settings",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }

                // Center Play / Pause button (hidden while buffering)
                if (!playerState.isBuffering) {
                    IconButton(
                        onClick = {
                            onPlayPauseToggle()
                            interactionTrigger++
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                    ) {
                        Icon(
                            imageVector = if (playerState.isPlaying) {
                                Icons.Filled.Pause
                            } else {
                                Icons.Filled.PlayArrow
                            },
                            contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }

                // Bottom bar + pinned scrubber
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))
                            )
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${formatTime(displayedPosition)} / ${formatTime(playerState.duration)}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        IconButton(
                            onClick = {
                                onToggleFullscreen()
                                interactionTrigger++
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) {
                                    Icons.Filled.FullscreenExit
                                } else {
                                    Icons.Filled.Fullscreen
                                },
                                contentDescription = if (isFullscreen) {
                                    "Exit fullscreen"
                                } else {
                                    "Enter fullscreen"
                                },
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    YouTubeScrubber(
                        currentPositionMs = displayedPosition,
                        bufferedPositionMs = playerState.bufferedPosition,
                        durationMs = playerState.duration,
                        isScrubbing = isScrubbing,
                        onScrubStart = { pos ->
                            isScrubbing = true
                            scrubPositionMs = pos
                            interactionTrigger++
                        },
                        onScrubMove = { pos ->
                            scrubPositionMs = pos
                            interactionTrigger++
                        },
                        onScrubEnd = { pos ->
                            isScrubbing = false
                            onSeekTo(pos)
                            interactionTrigger++
                        },
                    )
                }
            }
        }

        // ── Buffering spinner (always visible when buffering) ──────────────
        if (playerState.isBuffering) {
            CircularProgressIndicator(
                color = YouTubeAccent,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp),
            )
        }

        // ── Double-tap seek feedback overlays ─────────────────────────────
        DoubleTapSeekOverlay(
            visible = seekFeedback?.direction == SeekDirection.REWIND,
            feedbackId = seekFeedback?.id ?: 0,
            isForward = false,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.35f)
                .fillMaxHeight(),
        )

        DoubleTapSeekOverlay(
            visible = seekFeedback?.direction == SeekDirection.FORWARD,
            feedbackId = seekFeedback?.id ?: 0,
            isForward = true,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(0.35f)
                .fillMaxHeight(),
        )
    }

    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showSettingsSheet = false
                showSpeedPicker = false
                interactionTrigger++
            },
            sheetState = sheetState,
            containerColor = YouTubeSurface,
            contentColor = YouTubeOnSurface,
        ) {
            if (!showSpeedPicker) {
                SettingsMainMenu(
                    playbackSpeed = playerState.playbackSpeed,
                    resizeMode = resizeMode,
                    onPlaybackSpeedClick = { showSpeedPicker = true },
                    onToggleResizeMode = {
                        onToggleResizeMode()
                        interactionTrigger++
                    },
                )
            } else {
                PlaybackSpeedPicker(
                    currentSpeed = playerState.playbackSpeed,
                    onBack = { showSpeedPicker = false },
                    onSelectSpeed = { speed ->
                        onPlaybackSpeedChange(speed)
                        showSpeedPicker = false
                        showSettingsSheet = false
                        interactionTrigger++
                    },
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun SettingsMainMenu(
    playbackSpeed: Float,
    resizeMode: Int,
    onPlaybackSpeedClick: () -> Unit,
    onToggleResizeMode: () -> Unit,
) {
    val speedLabel = formatSpeedLabel(playbackSpeed)
    val fitLabel = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
        "Fill screen"
    } else {
        "Original"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onPlaybackSpeedClick)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Speed,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = "Playback speed",
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = speedLabel,
                color = Color(0xFFAAAAAA),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleResizeMode)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.AspectRatio,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = "Video fit",
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = fitLabel,
                color = Color(0xFFAAAAAA),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun PlaybackSpeedPicker(
    currentSpeed: Float,
    onBack: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onBack)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Playback speed",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
            )
        }

        HorizontalDivider(color = Color(0xFF333333))

        PLAYBACK_SPEED_OPTIONS.forEach { speed ->
            val isSelected = kotlin.math.abs(currentSpeed - speed) < 0.01f
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectSpeed(speed) }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Spacer(modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = if (speed == 1.0f) "1.0x (Normal)" else "${speed}x",
                    color = if (isSelected) Color.White else Color(0xFFE0E0E0),
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

private fun formatSpeedLabel(speed: Float): String {
    return if (speed == 1.0f) "Normal" else "${speed}x"
}

@Composable
private fun DoubleTapSeekOverlay(
    visible: Boolean,
    feedbackId: Int,
    isForward: Boolean,
    modifier: Modifier = Modifier,
) {
    val rippleScale = remember { Animatable(0.75f) }

    LaunchedEffect(feedbackId, visible) {
        if (visible) {
            rippleScale.snapTo(0.75f)
            rippleScale.animateTo(1f, animationSpec = tween(220))
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.85f, animationSpec = tween(180)),
        exit = fadeOut(tween(250)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = if (isForward) 80.dp else 12.dp,
                        bottomStart = if (isForward) 80.dp else 12.dp,
                        topEnd = if (isForward) 12.dp else 80.dp,
                        bottomEnd = if (isForward) 12.dp else 80.dp,
                    )
                )
                .background(Color.White.copy(alpha = 0.18f * rippleScale.value)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = if (isForward) Icons.Filled.Forward10 else Icons.Filled.Replay10,
                    contentDescription = if (isForward) "Forward 10 seconds" else "Rewind 10 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
                Text(
                    text = if (isForward) "+10s" else "-10s",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun YouTubeScrubber(
    currentPositionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    isScrubbing: Boolean,
    onScrubStart: (Long) -> Unit,
    onScrubMove: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val playedFraction = (currentPositionMs.toFloat() / safeDuration).coerceIn(0f, 1f)
    val bufferedFraction = (bufferedPositionMs.toFloat() / safeDuration).coerceIn(0f, 1f)

    fun offsetToPosition(x: Float, width: Int): Long {
        if (width <= 0 || durationMs <= 0L) return 0L
        val fraction = (x / width.toFloat()).coerceIn(0f, 1f)
        return (fraction * durationMs).toLong()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    val target = offsetToPosition(offset.x, size.width)
                    onScrubEnd(target)
                }
            }
            .pointerInput(durationMs) {
                var latestPos = currentPositionMs
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        latestPos = offsetToPosition(offset.x, size.width)
                        onScrubStart(latestPos)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latestPos = offsetToPosition(change.position.x, size.width)
                        onScrubMove(latestPos)
                    },
                    onDragEnd = {
                        onScrubEnd(latestPos)
                    },
                    onDragCancel = {
                        onScrubEnd(latestPos)
                    },
                )
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val trackY = size.height - 3.dp.toPx()
            val trackStroke = if (isScrubbing) 4.dp.toPx() else 3.dp.toPx()
            val thumbRadius = if (isScrubbing) 7.dp.toPx() else 5.dp.toPx()
            val width = size.width

            // Background track
            drawLine(
                color = Color.White.copy(alpha = 0.30f),
                start = Offset(0f, trackY),
                end = Offset(width, trackY),
                strokeWidth = trackStroke,
                cap = StrokeCap.Butt,
            )

            // Buffered progress (light gray)
            if (bufferedFraction > 0f) {
                drawLine(
                    color = Color(0xFFBDBDBD),
                    start = Offset(0f, trackY),
                    end = Offset(width * bufferedFraction, trackY),
                    strokeWidth = trackStroke,
                    cap = StrokeCap.Butt,
                )
            }

            // Played progress (YouTube red)
            val playedX = width * playedFraction
            if (playedFraction > 0f) {
                drawLine(
                    color = YouTubeAccent,
                    start = Offset(0f, trackY),
                    end = Offset(playedX, trackY),
                    strokeWidth = trackStroke,
                    cap = StrokeCap.Butt,
                )
            }

            // Scrubber thumb
            drawCircle(
                color = YouTubeAccent,
                radius = thumbRadius,
                center = Offset(playedX.coerceIn(thumbRadius, (width - thumbRadius).coerceAtLeast(thumbRadius)), trackY),
            )
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
