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
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay5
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

// ── Constants ─────────────────────────────────────────────────────────────────

private enum class SeekDirection { REWIND, FORWARD }

private data class SeekFeedbackEvent(val direction: SeekDirection, val id: Int)

private const val SEEK_STEP_MS = 5_000L
private const val AUTO_HIDE_DELAY_MS = 3_000L
private const val POSITION_POLL_MS = 250L

private val PLAYBACK_SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

// ── Main composable ────────────────────────────────────────────────────────────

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
    // ── UI state ───────────────────────────────────────────────────────────
    var controlsVisible by remember { mutableStateOf(true) }

    // Incremented by any user interaction to reset the auto-hide countdown
    var interactionCounter by remember { mutableIntStateOf(0) }

    // Scrub state — owned entirely in UI; only committed to player on release
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    // Local position updated at 250 ms while playing (smoother than ViewModel's 500 ms)
    var localPositionMs by remember { mutableLongStateOf(playerState.currentPosition) }

    // Double-tap feedback
    var seekFeedback by remember { mutableStateOf<SeekFeedbackEvent?>(null) }
    var feedbackCounter by remember { mutableIntStateOf(0) }

    // Settings sheet
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSpeedPicker by remember { mutableStateOf(false) }

    // ── 250 ms position poll (smooth seek bar while playing) ───────────────
    // Pauses itself when scrubbing so the scrub thumb isn't jerked back.
    LaunchedEffect(playerState.isPlaying) {
        while (playerState.isPlaying) {
            if (!isScrubbing) {
                localPositionMs = playerState.currentPosition
            }
            delay(POSITION_POLL_MS)
        }
    }
    // Keep local position in sync when not playing (e.g. after a seek while paused)
    if (!playerState.isPlaying && !isScrubbing) {
        localPositionMs = playerState.currentPosition
    }

    // ── Auto-hide: never hides while scrubbing or paused ──────────────────
    LaunchedEffect(controlsVisible, playerState.isPlaying, isScrubbing, interactionCounter, showSettingsSheet) {
        if (controlsVisible && playerState.isPlaying && !isScrubbing && !showSettingsSheet) {
            delay(AUTO_HIDE_DELAY_MS)
            controlsVisible = false
        }
    }

    // ── Auto-clear double-tap seek animation ───────────────────────────────
    LaunchedEffect(seekFeedback?.id) {
        if (seekFeedback != null) {
            delay(650L)
            seekFeedback = null
        }
    }

    // The position shown in the scrubber / timestamp
    val displayedPositionMs = if (isScrubbing) scrubPositionMs else localPositionMs

    // ── Root container ─────────────────────────────────────────────────────
    Box(modifier = modifier.fillMaxSize()) {

        // ── LAYER 1: Tap/double-tap scrim (BEHIND all interactive children) ──
        // This Box fills the full area but sits at the bottom of the z-order.
        // It handles single-tap (toggle controls) and double-tap (seek ±5s).
        // Interactive children placed in LAYER 2+ are drawn on top of it and
        // receive touch events first — so they are never swallowed here.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(playerState.currentPosition, playerState.duration) {
                    detectTapGestures(
                        onTap = {
                            controlsVisible = !controlsVisible
                            interactionCounter++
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
                                    interactionCounter++
                                }
                                offset.x > width * 2f / 3f -> {
                                    val maxPos = playerState.duration.coerceAtLeast(playerState.currentPosition)
                                    val target = (playerState.currentPosition + SEEK_STEP_MS)
                                        .coerceAtMost(maxPos)
                                    onSeekTo(target)
                                    feedbackCounter++
                                    seekFeedback = SeekFeedbackEvent(SeekDirection.FORWARD, feedbackCounter)
                                    interactionCounter++
                                }
                            }
                        },
                    )
                }
        )

        // ── LAYER 2: Controls overlay (scrim + buttons + seek bar) ───────────
        // AnimatedVisibility wraps the dark scrim but the interactive children
        // (IconButtons, scrubber) are placed directly in Box so their touch
        // targets are always correct — they draw ABOVE the tap scrim.
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Dark gradient scrim — purely visual, no gesture handling of its own
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
            ) {
                // ── Top-right Settings button ──────────────────────────────
                IconButton(
                    onClick = {
                        showSpeedPicker = false
                        showSettingsSheet = true
                        interactionCounter++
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

                // ── Center Play / Pause button (48 dp min touch target) ────
                // Hidden while buffering — CircularProgressIndicator takes its place.
                if (!playerState.isBuffering) {
                    IconButton(
                        onClick = {
                            onPlayPauseToggle()
                            interactionCounter++
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            // 48 dp is Material's minimum recommended touch target
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                    ) {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }

                // ── Bottom bar: timestamp + fullscreen + seek bar ──────────
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.70f))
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
                            text = "${formatTime(displayedPositionMs)} / ${formatTime(playerState.duration)}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        IconButton(
                            onClick = {
                                onToggleFullscreen()
                                interactionCounter++
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                contentDescription = if (isFullscreen) "Exit fullscreen" else "Enter fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    // Seek bar — has its own independent gesture handling so the
                    // tap-scrim in LAYER 1 never interferes with slider drags.
                    YouTubeScrubber(
                        currentPositionMs = displayedPositionMs,
                        bufferedPositionMs = playerState.bufferedPosition,
                        durationMs = playerState.duration,
                        isScrubbing = isScrubbing,
                        onScrubStart = { pos ->
                            isScrubbing = true
                            scrubPositionMs = pos
                            interactionCounter++
                        },
                        onScrubMove = { pos ->
                            scrubPositionMs = pos
                            // Don't increment interactionCounter here — it's
                            // already prevented from hiding by isScrubbing==true
                        },
                        onScrubEnd = { pos ->
                            isScrubbing = false
                            localPositionMs = pos          // snap local display
                            onSeekTo(pos)                  // commit to player
                            interactionCounter++
                        },
                    )
                }
            }
        }

        // ── LAYER 3: Buffering spinner (always on top) ─────────────────────
        if (playerState.isBuffering) {
            CircularProgressIndicator(
                color = YouTubeAccent,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp),
            )
        }

        // ── LAYER 4: Double-tap seek feedback animations ───────────────────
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

    // ── Settings bottom sheet (outside Box so it isn't clipped) ───────────
    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showSettingsSheet = false
                showSpeedPicker = false
                interactionCounter++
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
                        interactionCounter++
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
                        interactionCounter++
                    },
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

// ── Settings menus ─────────────────────────────────────────────────────────────

@OptIn(UnstableApi::class)
@Composable
private fun SettingsMainMenu(
    playbackSpeed: Float,
    resizeMode: Int,
    onPlaybackSpeedClick: () -> Unit,
    onToggleResizeMode: () -> Unit,
) {
    val speedLabel = formatSpeedLabel(playbackSpeed)
    val fitLabel = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) "Fill screen" else "Original"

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
            Text(text = speedLabel, color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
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
            Text(text = fitLabel, color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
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
            Text(text = "Playback speed", color = Color.White, style = MaterialTheme.typography.titleMedium)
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

// ── Seek bar ───────────────────────────────────────────────────────────────────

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
        return ((x / width.toFloat()).coerceIn(0f, 1f) * durationMs).toLong()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)                              // generous hit-target height
            // Tap to seek (single tap on the track)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    val target = offsetToPosition(offset.x, size.width)
                    onScrubEnd(target)
                }
            }
            // Drag to scrub — independent of the outer tap-scrim detector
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
                    onDragEnd = { onScrubEnd(latestPos) },
                    onDragCancel = { onScrubEnd(latestPos) },
                )
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
        ) {
            val trackY = size.height - 3.dp.toPx()
            val trackStroke = if (isScrubbing) 4.dp.toPx() else 3.dp.toPx()
            val thumbRadius = if (isScrubbing) 7.dp.toPx() else 5.dp.toPx()
            val w = size.width

            // Background track
            drawLine(
                color = Color.White.copy(alpha = 0.30f),
                start = Offset(0f, trackY),
                end = Offset(w, trackY),
                strokeWidth = trackStroke,
                cap = StrokeCap.Butt,
            )

            // Buffered (light gray)
            if (bufferedFraction > 0f) {
                drawLine(
                    color = Color(0xFFBDBDBD),
                    start = Offset(0f, trackY),
                    end = Offset(w * bufferedFraction, trackY),
                    strokeWidth = trackStroke,
                    cap = StrokeCap.Butt,
                )
            }

            // Played (YouTube red)
            val playedX = w * playedFraction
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
                center = Offset(
                    playedX.coerceIn(thumbRadius, (w - thumbRadius).coerceAtLeast(thumbRadius)),
                    trackY,
                ),
            )
        }
    }
}

// ── Double-tap seek animation ──────────────────────────────────────────────────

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
                    imageVector = if (isForward) Icons.Filled.Forward5 else Icons.Filled.Replay5,
                    contentDescription = if (isForward) "Forward 5 seconds" else "Rewind 5 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
                Text(
                    text = if (isForward) "+5s" else "-5s",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ── Helpers ────────────────────────────────────────────────────────────────────

private fun formatSpeedLabel(speed: Float): String =
    if (speed == 1.0f) "Normal" else "${speed}x"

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
