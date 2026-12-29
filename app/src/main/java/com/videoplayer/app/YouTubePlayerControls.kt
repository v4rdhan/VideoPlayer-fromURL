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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaptionOff
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import kotlinx.coroutines.delay
import kotlin.math.abs
import java.util.Locale

// ── Constants ─────────────────────────────────────────────────────────────────

private enum class SeekDirection { REWIND, FORWARD }
private data class SeekFeedbackEvent(
    val direction: SeekDirection,
    val totalSeconds: Int,
    val targetPositionMs: Long,
    val id: Int,
)

private const val SEEK_STEP_MS         = 5_000L
private const val SEEK_STEP_SECONDS    = 5
private const val SEEK_CHAIN_WINDOW_MS = 650L
private const val AUTO_HIDE_DELAY_MS   = 3_000L
private const val POSITION_POLL_MS     = 250L
/** Max ms between two taps to be considered a double-tap. */
private const val DOUBLE_TAP_WINDOW_MS = 250L
/** Min vertical swipe distance (px ≈ dp) to trigger fullscreen toggle. */
private const val SWIPE_THRESHOLD_DP  = 60

private val PLAYBACK_SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

private enum class SettingsSubMenu {
    NONE,
    SPEED,
    QUALITY,
}

// ── Main composable ────────────────────────────────────────────────────────────

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubePlayerControls(
    playerState: PlayerState,
    isFullscreen: Boolean,
    resizeMode: Int,
    availableQualities: List<VideoQualityOption>,
    selectedQuality: VideoQualityOption,
    activeVideoHeight: Int?,
    captionsEnabled: Boolean,
    isYouTube: Boolean,
    showPipButton: Boolean,
    onEnterPip: () -> Unit,
    onPlayPauseToggle: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onSelectQuality: (VideoQualityOption) -> Unit,
    onToggleCaptions: () -> Unit,
    onToggleResizeMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // ── UI state ───────────────────────────────────────────────────────────
    var controlsVisible  by remember { mutableStateOf(true) }
    var interactionCounter by remember { mutableIntStateOf(0) }

    var isScrubbing      by remember { mutableStateOf(false) }
    var scrubPositionMs  by remember { mutableLongStateOf(0L) }

    var seekFeedback     by remember { mutableStateOf<SeekFeedbackEvent?>(null) }
    var feedbackCounter  by remember { mutableIntStateOf(0) }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var settingsSubMenu   by remember { mutableStateOf(SettingsSubMenu.NONE) }

    val viewConfig = LocalViewConfiguration.current

    // ── Auto-hide ──────────────────────────────────────────────────────────
    LaunchedEffect(controlsVisible, playerState.isPlaying, isScrubbing, interactionCounter, showSettingsSheet) {
        if (controlsVisible && playerState.isPlaying && !isScrubbing && !showSettingsSheet) {
            delay(AUTO_HIDE_DELAY_MS)
            controlsVisible = false
        }
    }

    // ── Auto-clear seek animation ──────────────────────────────────────────
    LaunchedEffect(seekFeedback?.id) {
        if (seekFeedback != null) {
            delay(SEEK_CHAIN_WINDOW_MS)
            seekFeedback = null
        }
    }

    val displayedPositionMs = if (isScrubbing) scrubPositionMs else playerState.currentPosition
    val currentIsFullscreen by rememberUpdatedState(isFullscreen)
    val currentPlayerState by rememberUpdatedState(playerState)
    val currentSeekFeedback by rememberUpdatedState(seekFeedback)
    val currentOnToggleFullscreen by rememberUpdatedState(onToggleFullscreen)
    val currentOnSeekTo by rememberUpdatedState(onSeekTo)

    // ── Root container ─────────────────────────────────────────────────────
    Box(modifier = modifier.fillMaxSize()) {

        // ══════════════════════════════════════════════════════════════════
        // LAYER 1 — Custom instant-tap + double-tap seek + vertical swipe
        //
        //  Strategy:
        //  • awaitEachGesture runs one gesture at a time (no overlap).
        //  • pointerInput(Unit) stays stable across position ticks so active
        //    taps, double-taps, and vertical swipes are never cancelled mid-gesture.
        //  • On finger-up:
        //      – If drag distance > swipeThresholdPx in Y → vertical swipe → fullscreen
        //      – If drag distance > touchSlop in X → horizontal drag, ignore
        //      – Else → it's a tap:
        //          ∙ If a previous tap was within DOUBLE_TAP_WINDOW_MS AND
        //            the new tap is in the left/right third → double-tap seek
        //          ∙ Otherwise → single-tap: toggle controls IMMEDIATELY
        //  • We use PointerEventPass.Main so interactive children (buttons,
        //    scrubber) handle events on the Initial pass and consume them
        //    before this handler sees them → buttons are never blocked.
        // ══════════════════════════════════════════════════════════════════
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    val touchSlop = viewConfig.touchSlop
                    val swipeThresholdPx = with(this) { SWIPE_THRESHOLD_DP.dp.toPx() }

                    // Track last-tap to detect double-tap and chained cumulative seeks
                    var lastTapTimeMs = 0L
                    var lastSeekTapTimeMs = 0L
                    var lastTapOffset = Offset.Zero

                    awaitEachGesture {
                        // Wait for finger down (pass=Main, requireUnconsumed=false so
                        // we see taps that fall through from consumed children too)
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                        val downPosition = down.position

                        var upPosition = downPosition
                        var wasConsumedByChild = down.isConsumed

                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) {
                                wasConsumedByChild = true
                            }
                            upPosition = change.position
                            if (!change.pressed) {
                                break
                            }
                        }

                        if (wasConsumedByChild) return@awaitEachGesture

                        val dx = upPosition.x - downPosition.x
                        val dy = upPosition.y - downPosition.y
                        val dragDist = kotlin.math.sqrt(dx * dx + dy * dy)

                        // ── Vertical swipe → fullscreen toggle ────────────
                        if (abs(dy) > abs(dx) && abs(dy) > swipeThresholdPx) {
                            if (dy < 0 && !currentIsFullscreen) {
                                // Swipe UP → enter fullscreen
                                currentOnToggleFullscreen()
                            } else if (dy > 0 && currentIsFullscreen) {
                                // Swipe DOWN → exit fullscreen
                                currentOnToggleFullscreen()
                            }
                            // Reset tap tracking so a swipe never triggers a tap
                            lastTapTimeMs = 0L
                            return@awaitEachGesture
                        }

                        // ── Horizontal drag → ignore (scrubber handles it) ─
                        if (dragDist > touchSlop) return@awaitEachGesture

                        // ── It's a tap ─────────────────────────────────────
                        val nowMs = System.currentTimeMillis()
                        val width = size.width.toFloat()
                        val tapDirection = when {
                            width > 0f && downPosition.x < width / 3f -> SeekDirection.REWIND
                            width > 0f && downPosition.x > width * 2f / 3f -> SeekDirection.FORWARD
                            else -> null
                        }
                        val activeFeedback = currentSeekFeedback
                        val isChainedSeek = tapDirection != null &&
                            activeFeedback != null &&
                            activeFeedback.direction == tapDirection &&
                            (nowMs - lastSeekTapTimeMs) < SEEK_CHAIN_WINDOW_MS
                        val isDoubleTap = (nowMs - lastTapTimeMs) < DOUBLE_TAP_WINDOW_MS

                        if (isChainedSeek || isDoubleTap) {
                            val latestState = currentPlayerState
                            if (tapDirection != null) {
                                val maxPos = latestState.duration.coerceAtLeast(latestState.currentPosition)
                                val basePos = if (isChainedSeek) {
                                    activeFeedback!!.targetPositionMs
                                } else {
                                    latestState.currentPosition
                                }
                                val target = when (tapDirection) {
                                    SeekDirection.REWIND -> (basePos - SEEK_STEP_MS).coerceAtLeast(0L)
                                    SeekDirection.FORWARD -> (basePos + SEEK_STEP_MS).coerceAtMost(maxPos)
                                }
                                val totalSeconds = if (isChainedSeek) {
                                    activeFeedback!!.totalSeconds + SEEK_STEP_SECONDS
                                } else {
                                    SEEK_STEP_SECONDS
                                }
                                currentOnSeekTo(target)
                                feedbackCounter++
                                seekFeedback = SeekFeedbackEvent(
                                    direction = tapDirection,
                                    totalSeconds = totalSeconds,
                                    targetPositionMs = target,
                                    id = feedbackCounter,
                                )
                                interactionCounter++
                                lastSeekTapTimeMs = nowMs
                            } else {
                                // Middle third double-tap → toggle controls
                                controlsVisible = !controlsVisible
                                interactionCounter++
                            }
                            lastTapTimeMs = 0L
                        } else {
                            // Single tap — fire IMMEDIATELY on release (no timeout wait)
                            controlsVisible = !controlsVisible
                            interactionCounter++
                            lastTapTimeMs = nowMs
                            lastTapOffset = downPosition
                        }
                    }
                }
        )

        // ══════════════════════════════════════════════════════════════════
        // LAYER 2 — Controls overlay (scrim + interactive buttons + seek bar)
        // Drawn on top of LAYER 1; IconButtons consume touches on the Initial
        // pass, so LAYER 1's Main-pass handler skips them (up.isConsumed).
        // ══════════════════════════════════════════════════════════════════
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
                // Top-right PiP + CC toggle + Settings buttons
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showPipButton) {
                        IconButton(
                            onClick = {
                                onEnterPip()
                                interactionCounter++
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PictureInPictureAlt,
                                contentDescription = "Picture-in-Picture",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            onToggleCaptions()
                            interactionCounter++
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = if (captionsEnabled) {
                                Icons.Filled.ClosedCaption
                            } else {
                                Icons.Filled.ClosedCaptionOff
                            },
                            contentDescription = if (captionsEnabled) {
                                "Turn off subtitles"
                            } else {
                                "Turn on subtitles"
                            },
                            tint = if (captionsEnabled) Color.White else Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            settingsSubMenu = SettingsSubMenu.NONE
                            showSettingsSheet = true
                            interactionCounter++
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Playback settings",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                // Center Play / Pause (64 dp, min 48 dp touch target)
                if (!playerState.isBuffering) {
                    IconButton(
                        onClick = {
                            onPlayPauseToggle()
                            interactionCounter++
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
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

                // Bottom bar: timestamp + fullscreen button + seek bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.70f))
                            )
                        )
                        .then(if (isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = if (isFullscreen) 24.dp else 12.dp,
                        )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                contentDescription = if (isFullscreen) "Exit fullscreen" else "Enter fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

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
                        },
                        onScrubEnd = { pos ->
                            isScrubbing = false
                            onSeekTo(pos)
                            interactionCounter++
                        },
                    )
                }
            }
        }

        // ── LAYER 3: Buffering spinner ─────────────────────────────────────
        if (playerState.isBuffering) {
            CircularProgressIndicator(
                color = YouTubeAccent,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp),
            )
        }

        // ── LAYER 4: Double-tap seek feedback ─────────────────────────────
        var lastRewindSeconds by remember { mutableIntStateOf(SEEK_STEP_SECONDS) }
        var lastForwardSeconds by remember { mutableIntStateOf(SEEK_STEP_SECONDS) }
        seekFeedback?.let { fb ->
            if (fb.direction == SeekDirection.REWIND) {
                lastRewindSeconds = fb.totalSeconds
            } else {
                lastForwardSeconds = fb.totalSeconds
            }
        }
        DoubleTapSeekOverlay(
            visible = seekFeedback?.direction == SeekDirection.REWIND,
            totalSeconds = lastRewindSeconds,
            isForward = false,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.35f)
                .fillMaxHeight(),
        )
        DoubleTapSeekOverlay(
            visible = seekFeedback?.direction == SeekDirection.FORWARD,
            totalSeconds = lastForwardSeconds,
            isForward = true,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(0.35f)
                .fillMaxHeight(),
        )
    }

    // ── Settings bottom sheet ──────────────────────────────────────────────
    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showSettingsSheet = false
                settingsSubMenu = SettingsSubMenu.NONE
                interactionCounter++
            },
            sheetState = sheetState,
            containerColor = YouTubeSurface,
            contentColor = YouTubeOnSurface,
        ) {
            when (settingsSubMenu) {
                SettingsSubMenu.NONE -> {
                    SettingsMainMenu(
                        playbackSpeed = playerState.playbackSpeed,
                        resizeMode = resizeMode,
                        selectedQuality = selectedQuality,
                        activeVideoHeight = activeVideoHeight,
                        onQualityClick = { settingsSubMenu = SettingsSubMenu.QUALITY },
                        onPlaybackSpeedClick = { settingsSubMenu = SettingsSubMenu.SPEED },
                        onToggleResizeMode = {
                            onToggleResizeMode()
                            interactionCounter++
                        },
                    )
                }
                SettingsSubMenu.SPEED -> {
                    PlaybackSpeedPicker(
                        currentSpeed = playerState.playbackSpeed,
                        onBack = { settingsSubMenu = SettingsSubMenu.NONE },
                        onSelectSpeed = { speed ->
                            onPlaybackSpeedChange(speed)
                            settingsSubMenu = SettingsSubMenu.NONE
                            showSettingsSheet = false
                            interactionCounter++
                        },
                    )
                }
                SettingsSubMenu.QUALITY -> {
                    VideoQualityPicker(
                        qualities = availableQualities,
                        selectedQuality = selectedQuality,
                        activeVideoHeight = activeVideoHeight,
                        isYouTube = isYouTube,
                        onBack = { settingsSubMenu = SettingsSubMenu.NONE },
                        onSelectQuality = { quality ->
                            onSelectQuality(quality)
                            settingsSubMenu = SettingsSubMenu.NONE
                            showSettingsSheet = false
                            interactionCounter++
                        },
                    )
                }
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
    selectedQuality: VideoQualityOption,
    activeVideoHeight: Int?,
    onQualityClick: () -> Unit,
    onPlaybackSpeedClick: () -> Unit,
    onToggleResizeMode: () -> Unit,
) {
    val qualityLabel = when (selectedQuality) {
        is VideoQualityOption.Auto -> if (activeVideoHeight != null) {
            "Auto (${activeVideoHeight}p)"
        } else {
            "Auto"
        }
        is VideoQualityOption.Resolution -> selectedQuality.label
    }
    val speedLabel = formatSpeedLabel(playbackSpeed)
    val fitLabel = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) "Fill screen" else "Original"

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onQualityClick)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = Icons.Filled.HighQuality, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = "Quality", color = Color.White, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(text = qualityLabel, color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onPlaybackSpeedClick)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = Icons.Filled.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = "Playback speed", color = Color.White, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(text = speedLabel, color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleResizeMode)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = Icons.Filled.AspectRatio, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = "Video fit", color = Color.White, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(text = fitLabel, color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun VideoQualityPicker(
    qualities: List<VideoQualityOption>,
    selectedQuality: VideoQualityOption,
    activeVideoHeight: Int?,
    isYouTube: Boolean,
    onBack: () -> Unit,
    onSelectQuality: (VideoQualityOption) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onBack)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(text = "Quality", color = Color.White, style = MaterialTheme.typography.titleMedium)
        }
        HorizontalDivider(color = Color(0xFF333333))
        qualities.forEach { option ->
            val isSelected = option == selectedQuality
            val displayText = when (option) {
                is VideoQualityOption.Auto -> if (activeVideoHeight != null) {
                    "Auto (${activeVideoHeight}p)"
                } else {
                    "Auto"
                }
                is VideoQualityOption.Resolution -> option.label
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectQuality(option) }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSelected) {
                    Icon(imageVector = Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(20.dp))
                } else {
                    Spacer(modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = displayText,
                    color = if (isSelected) Color.White else Color(0xFFE0E0E0),
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        if (isYouTube) {
            Text(
                text = "Quality is managed automatically by YouTube based on network and screen size.",
                color = Color(0xFFAAAAAA),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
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
            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(22.dp))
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
                    Icon(imageVector = Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(20.dp))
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
    val playedFraction   = (currentPositionMs.toFloat() / safeDuration).coerceIn(0f, 1f)
    val bufferedFraction = (bufferedPositionMs.toFloat() / safeDuration).coerceIn(0f, 1f)

    fun offsetToPosition(x: Float, width: Int): Long {
        if (width <= 0 || durationMs <= 0L) return 0L
        return ((x / width.toFloat()).coerceIn(0f, 1f) * durationMs).toLong()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(durationMs) {
                // Single tap on the track → instant seek
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                    val dx = abs(up.position.x - down.position.x)
                    val dy = abs(up.position.y - down.position.y)
                    if (dx < 10f && dy < 10f) {
                        onScrubEnd(offsetToPosition(up.position.x, size.width))
                    }
                }
            }
            .pointerInput(durationMs) {
                // Drag to scrub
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
                    onDragEnd    = { onScrubEnd(latestPos) },
                    onDragCancel = { onScrubEnd(latestPos) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
            val trackY      = size.height / 2f
            val trackStroke = if (isScrubbing) 4.dp.toPx() else 3.dp.toPx()
            val thumbRadius = if (isScrubbing) 7.dp.toPx() else 6.dp.toPx()
            val w           = size.width

            drawLine(color = Color.White.copy(alpha = 0.30f), start = Offset(0f, trackY), end = Offset(w, trackY), strokeWidth = trackStroke, cap = StrokeCap.Butt)
            if (bufferedFraction > 0f) {
                drawLine(color = Color(0xFFBDBDBD), start = Offset(0f, trackY), end = Offset(w * bufferedFraction, trackY), strokeWidth = trackStroke, cap = StrokeCap.Butt)
            }
            val playedX = w * playedFraction
            if (playedFraction > 0f) {
                drawLine(color = YouTubeAccent, start = Offset(0f, trackY), end = Offset(playedX, trackY), strokeWidth = trackStroke, cap = StrokeCap.Butt)
            }
            drawCircle(
                color = YouTubeAccent,
                radius = thumbRadius,
                center = Offset(playedX.coerceIn(thumbRadius, (w - thumbRadius).coerceAtLeast(thumbRadius)), trackY),
            )
        }
    }
}

// ── Double-tap seek animation ──────────────────────────────────────────────────

@Composable
private fun DoubleTapSeekOverlay(
    visible: Boolean,
    totalSeconds: Int,
    isForward: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.85f, animationSpec = tween(180)),
        exit = fadeOut(tween(250)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isForward) "+${totalSeconds}s" else "-${totalSeconds}s",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

// ── Helpers ────────────────────────────────────────────────────────────────────

private fun formatSpeedLabel(speed: Float): String =
    if (speed == 1.0f) "Normal" else "${speed}x"

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours   = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
