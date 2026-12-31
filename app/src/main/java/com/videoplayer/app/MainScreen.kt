package com.videoplayer.app

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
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
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// YouTube dark background color
val YouTubeBackground = Color(0xFF0F0F0F)
val YouTubeSurface = Color(0xFF212121)
val YouTubeOnSurface = Color(0xFFFFFFFF)
val YouTubeAccent = Color(0xFFFF0000)

private enum class PlayerDockState {
    EXPANDED,
    MINIMIZED,
}

private val DEFAULT_MINI_PLAYER_WIDTH = 200.dp
private val MIN_MINI_PLAYER_WIDTH = 140.dp
private val MINI_PLAYER_MARGIN = 12.dp
private val MINI_PLAYER_CORNER_RADIUS = 12.dp
private const val MINI_BACKDROP_TIMEOUT_MS = 3_000L

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
fun MainScreen(
    playerViewModel: PlayerViewModel = viewModel(),
    isInPipMode: Boolean = false,
    isPipSupported: Boolean = false,
    onEnterPip: () -> Unit = {},
    onPipEligibilityChanged: (Boolean) -> Unit = {},
) {
    val playerState by playerViewModel.playerState.collectAsStateWithLifecycle()
    val recentUrls by playerViewModel.recentUrls.collectAsStateWithLifecycle()
    val availableQualities by playerViewModel.availableQualities.collectAsStateWithLifecycle()
    val selectedQuality by playerViewModel.selectedQuality.collectAsStateWithLifecycle()
    val activeVideoHeight by playerViewModel.activeVideoHeight.collectAsStateWithLifecycle()
    val activeYouTubeVideoId by playerViewModel.activeYouTubeVideoId.collectAsStateWithLifecycle()
    val captionsEnabled by playerViewModel.captionsEnabled.collectAsStateWithLifecycle()

    var urlInput by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(DEFAULT_VIDEO_URL))
    }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var isPlayerVisible by rememberSaveable { mutableStateOf(true) }
    var resizeMode by rememberSaveable { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var miniPlayerWidthDp by rememberSaveable { mutableFloatStateOf(DEFAULT_MINI_PLAYER_WIDTH.value) }
    var miniPosXPx by rememberSaveable { mutableFloatStateOf(Float.NaN) }
    var miniPosYPx by rememberSaveable { mutableFloatStateOf(Float.NaN) }
    // Live transform state read strictly inside placement/graphicsLayer lambdas (zero recomposition).
    // Using MutableFloatState allows atomic single-frame commits via Snapshot.withMutableSnapshot.
    var miniXLive by remember { mutableFloatStateOf(0f) }
    var miniYLive by remember { mutableFloatStateOf(0f) }
    var miniScaleLive by remember { mutableFloatStateOf(1f) }
    var miniSettleJob by remember { mutableStateOf<Job?>(null) }
    var isMiniDragging by remember { mutableStateOf(false) }
    var isMiniPinching by remember { mutableStateOf(false) }
    var miniBackdropVisible by remember { mutableStateOf(true) }
    var miniInteractionCounter by remember { mutableIntStateOf(0) }

    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val anchoredDraggableState = remember(density) {
        AnchoredDraggableState(
            initialValue = PlayerDockState.EXPANDED,
            positionalThreshold = { totalDistance -> totalDistance * 0.35f },
            velocityThreshold = { with(density) { 900.dp.toPx() } },
            snapAnimationSpec = tween(
                durationMillis = 420,
                easing = FastOutSlowInEasing,
            ),
            decayAnimationSpec = exponentialDecay(frictionMultiplier = 5f),
        )
    }

    val loadAndExpand: (String) -> Unit = { url ->
        val trimmed = url.trim()
        if (trimmed.isNotBlank()) {
            urlInput = TextFieldValue(trimmed, TextRange(trimmed.length))
            isPlayerVisible = true
            playerViewModel.loadVideo(trimmed)
            scope.launch {
                anchoredDraggableState.animateTo(PlayerDockState.EXPANDED)
            }
        }
    }

    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
    }

    BackHandler(
        enabled = !isFullscreen &&
            isPlayerVisible &&
            anchoredDraggableState.currentValue == PlayerDockState.EXPANDED
    ) {
        scope.launch {
            anchoredDraggableState.animateTo(PlayerDockState.MINIMIZED)
        }
    }

    LaunchedEffect(isPlayerVisible, playerState.isPlaying) {
        onPipEligibilityChanged(isPlayerVisible && playerState.isPlaying)
    }

    LaunchedEffect(isFullscreen, isInPipMode) {
        if (isInPipMode) return@LaunchedEffect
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

    // Pause playback when the activity is actually stopped (backgrounded without PiP
    // or when the user closes the PiP window). Do not pause on ON_PAUSE because Android
    // delivers ON_PAUSE before onPictureInPictureModeChanged(true) on swipe-up to Home.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, playerViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                playerViewModel.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isImmersive = isFullscreen || isInPipMode

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(YouTubeBackground)
            .then(if (isImmersive) Modifier else Modifier.systemBarsPadding())
    ) {
        val containerWidth = maxWidth
        val containerHeight = maxHeight
        val expandedHeight = containerWidth * 9f / 16f
        val maxMiniWidth = containerWidth.coerceAtLeast(MIN_MINI_PLAYER_WIDTH)
        val miniWidth = miniPlayerWidthDp.dp.coerceIn(MIN_MINI_PLAYER_WIDTH, maxMiniWidth)
        val miniHeight = miniWidth * 9f / 16f
        val marginPx = with(density) { MINI_PLAYER_MARGIN.toPx() }
        val containerWidthPx = with(density) { containerWidth.toPx() }
        val containerHeightPx = with(density) { containerHeight.toPx() }
        val miniWidthPx = with(density) { miniWidth.toPx() }
        val miniHeightPx = with(density) { miniHeight.toPx() }
        val effectiveMarginX = if (miniWidthPx >= containerWidthPx - marginPx * 2f) {
            ((containerWidthPx - miniWidthPx) / 2f).coerceAtLeast(0f)
        } else {
            marginPx
        }
        val maxMiniXPx = (containerWidthPx - miniWidthPx - effectiveMarginX).coerceAtLeast(effectiveMarginX)
        val maxMiniYPx = (containerHeightPx - miniHeightPx - marginPx).coerceAtLeast(marginPx)
        val resolvedMiniXPx = (if (miniPosXPx.isNaN()) maxMiniXPx else miniPosXPx).coerceIn(effectiveMarginX, maxMiniXPx)
        val resolvedMiniYPx = (if (miniPosYPx.isNaN()) maxMiniYPx else miniPosYPx).coerceIn(marginPx, maxMiniYPx)
        // Use the user's remembered Y position as the MINIMIZED anchor so subsequent
        // swipe-downs smoothly glide directly back to where they left the mini-player.
        val minimizedTopOffsetPx = resolvedMiniYPx

        SideEffect {
            anchoredDraggableState.updateAnchors(
                DraggableAnchors {
                    PlayerDockState.EXPANDED at 0f
                    PlayerDockState.MINIMIZED at minimizedTopOffsetPx
                },
                newTarget = anchoredDraggableState.targetValue,
            )
        }

        val currentOffsetPx = if (isImmersive) {
            0f
        } else {
            anchoredDraggableState.offset.takeIf { !it.isNaN() } ?: 0f
        }

        val isMinimizedSettled = !isImmersive &&
            anchoredDraggableState.settledValue == PlayerDockState.MINIMIZED &&
            !anchoredDraggableState.isAnimationRunning

        // Pin dragProgress to 1f while minimized, dragging, or pinching so anchor updates
        // during resize never dip dragProgress below 1f and jump/flicker the feed behind it.
        val dragProgress = when {
            isImmersive || !isPlayerVisible -> 1f
            isMinimizedSettled || isMiniPinching || isMiniDragging -> 1f
            else -> (currentOffsetPx / minimizedTopOffsetPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        }

        val expandedHeightPx = with(density) { expandedHeight.toPx() }
        val currentFeedDragProgress by rememberUpdatedState(dragProgress)
        val feedBottomPadding = if (isPlayerVisible && (isMinimizedSettled || dragProgress > 0.5f)) {
            miniHeight + MINI_PLAYER_MARGIN + 12.dp
        } else {
            16.dp
        }

        // ── Scrollable Feed (URL input card + Recent URLs) ────────────────
        // Translate on the GPU layer instead of animating paddingTop so the
        // LazyColumn does not re-layout on every frame during swipe-down.
        if (!isImmersive) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = if (!isPlayerVisible) {
                            0f
                        } else {
                            expandedHeightPx * (1f - currentFeedDragProgress)
                        }
                    },
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 12.dp,
                    bottom = feedBottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "url_input_card") {
                    UrlInputCard(
                        urlInput = urlInput,
                        onUrlChange = { urlInput = it },
                        onLoadClick = { loadAndExpand(urlInput.text) },
                        error = playerState.error,
                    )
                }

                item(key = "recent_header") {
                    Text(
                        text = "Recent URLs",
                        color = YouTubeOnSurface,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                    )
                }

                if (recentUrls.isEmpty()) {
                    item(key = "recent_empty") {
                        Text(
                            text = "No recent streams yet. Tap Load above to start watching.",
                            color = Color(0xFF888888),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    items(items = recentUrls, key = { it }) { url ->
                        RecentUrlRow(
                            url = url,
                            isCurrent = isPlayerVisible && url == playerState.videoUrl,
                            onClick = { loadAndExpand(url) },
                        )
                    }
                }
            }
        }

        // ── Draggable Video Player (Expanded 16:9 <-> Floating PiP Mini-player) ──
        if (isPlayerVisible) {
            val currentPlayerWidth = if (isImmersive) {
                containerWidth
            } else {
                lerp(containerWidth, miniWidth, dragProgress)
            }
            val currentPlayerHeight = if (isImmersive) {
                containerHeight
            } else {
                lerp(expandedHeight, miniHeight, dragProgress)
            }
            val isMinimized = !isImmersive &&
                anchoredDraggableState.currentValue == PlayerDockState.MINIMIZED
            val useMiniAnimOffset = isMinimizedSettled

            val currentCornerRadius = if (isImmersive) {
                0.dp
            } else {
                lerp(0.dp, MINI_PLAYER_CORNER_RADIUS, dragProgress)
            }

            // Initialize live coordinates when entering minimized mode and keep clamped after resize
            LaunchedEffect(isMinimized, effectiveMarginX, maxMiniXPx, maxMiniYPx) {
                if (isMinimized && !isMiniDragging && !isMiniPinching) {
                    val targetX = resolvedMiniXPx.coerceIn(effectiveMarginX, maxMiniXPx)
                    val targetY = resolvedMiniYPx.coerceIn(marginPx, maxMiniYPx)
                    if (miniXLive != targetX || miniYLive != targetY || miniPosXPx != targetX || miniPosYPx != targetY) {
                        Snapshot.withMutableSnapshot {
                            miniXLive = targetX
                            miniYLive = targetY
                            miniPosXPx = targetX
                            miniPosYPx = targetY
                        }
                    }
                }
            }

            // Keep corner icon translucent backdrop visible while dragging/pinching, then fade after timeout
            LaunchedEffect(isMinimized) {
                if (isMinimized) {
                    miniBackdropVisible = true
                    miniInteractionCounter++
                }
            }
            LaunchedEffect(isMinimized, isMiniDragging, isMiniPinching, miniBackdropVisible, miniInteractionCounter) {
                if (isMinimized && miniBackdropVisible && !isMiniDragging && !isMiniPinching) {
                    delay(MINI_BACKDROP_TIMEOUT_MS)
                    miniBackdropVisible = false
                }
            }
            val miniBackdropAlpha by animateFloatAsState(
                targetValue = if (miniBackdropVisible) 0.45f else 0f,
                animationSpec = tween(durationMillis = 300),
                label = "miniBackdropAlpha",
            )

            val currentMaxMiniWidth by rememberUpdatedState(maxMiniWidth)
            val currentMiniWidth by rememberUpdatedState(miniWidth)
            val currentEffectiveMarginX by rememberUpdatedState(effectiveMarginX)
            val currentMaxMiniXPx by rememberUpdatedState(maxMiniXPx)
            val currentMaxMiniYPx by rememberUpdatedState(maxMiniYPx)
            val currentIsImmersive by rememberUpdatedState(isImmersive)
            val currentIsMinimized by rememberUpdatedState(isMinimized)
            val currentUseMiniAnimOffset by rememberUpdatedState(useMiniAnimOffset)
            val currentResolvedMiniXPx by rememberUpdatedState(resolvedMiniXPx)
            val currentDragProgress by rememberUpdatedState(dragProgress)
            val currentAnchoredOffsetPx by rememberUpdatedState(currentOffsetPx)

            val showMiniChrome = !isImmersive && (isMinimized || dragProgress > 0.35f)
            Surface(
                color = Color.Black,
                shape = RoundedCornerShape(currentCornerRadius),
                border = if (showMiniChrome) {
                    BorderStroke(1.dp, Color.White.copy(alpha = 0.16f * dragProgress))
                } else {
                    null
                },
                shadowElevation = if (showMiniChrome) 12.dp else 0.dp,
                modifier = Modifier
                    .width(currentPlayerWidth)
                    .height(currentPlayerHeight)
                    // Read live transform state strictly inside placement/layer lambdas -> zero recomposition
                    .offset {
                        val x = when {
                            currentIsImmersive -> 0f
                            currentUseMiniAnimOffset -> miniXLive
                            else -> currentResolvedMiniXPx * currentDragProgress
                        }
                        val y = when {
                            currentIsImmersive -> 0f
                            currentUseMiniAnimOffset -> miniYLive
                            else -> currentAnchoredOffsetPx
                        }
                        IntOffset(x.roundToInt(), y.roundToInt())
                    }
                    .graphicsLayer {
                        val s = if (currentIsMinimized) miniScaleLive else 1f
                        scaleX = s
                        scaleY = s
                    }
                    .anchoredDraggable(
                        state = anchoredDraggableState,
                        orientation = Orientation.Vertical,
                        enabled = !isImmersive && !isMinimized,
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .then(
                            if (isMinimized) {
                                Modifier
                                    // Smooth GPU-scaled two-finger pinch with temporary overscroll
                                    // and atomic commit on settle so there is zero double-scale flicker.
                                    .pointerInput(Unit) {
                                        val settleSpec = spring<Float>(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        )
                                        awaitEachGesture {
                                            var didPinch = false
                                            var accumulatedScale = 1f
                                            do {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                val pressedCount = event.changes.count { it.pressed }
                                                if (pressedCount >= 2) {
                                                    if (!didPinch) {
                                                        miniSettleJob?.cancel()
                                                        didPinch = true
                                                        isMiniPinching = true
                                                        miniBackdropVisible = true
                                                        accumulatedScale = miniScaleLive
                                                    }
                                                    val zoom = event.calculateZoom()
                                                    if (zoom != 1f) {
                                                        val minScale = MIN_MINI_PLAYER_WIDTH.value / currentMiniWidth.value
                                                        val maxOverscrollScale =
                                                            (currentMaxMiniWidth.value / currentMiniWidth.value) * 1.35f
                                                        accumulatedScale = (accumulatedScale * zoom)
                                                            .coerceIn(minScale * 0.85f, maxOverscrollScale.coerceAtLeast(1.35f))
                                                        miniScaleLive = accumulatedScale
                                                    }
                                                    event.changes.forEach { it.consume() }
                                                }
                                            } while (event.changes.any { it.pressed })

                                            if (didPinch) {
                                                val oldWidthDp = currentMiniWidth.value
                                                val oldWidthPx = with(density) { currentMiniWidth.toPx() }
                                                val oldHeightPx = oldWidthPx * 9f / 16f
                                                val centerX = miniXLive + oldWidthPx / 2f
                                                val centerY = miniYLive + oldHeightPx / 2f

                                                val newWidthDp = (oldWidthDp * accumulatedScale)
                                                    .coerceIn(MIN_MINI_PLAYER_WIDTH.value, currentMaxMiniWidth.value)
                                                val clampedScale = (newWidthDp / oldWidthDp).coerceAtLeast(0.01f)
                                                val newWidthPx = with(density) { newWidthDp.dp.toPx() }
                                                val newHeightPx = newWidthPx * 9f / 16f
                                                val newMarginX = if (newWidthPx >= containerWidthPx - marginPx * 2f) {
                                                    ((containerWidthPx - newWidthPx) / 2f).coerceAtLeast(0f)
                                                } else {
                                                    marginPx
                                                }
                                                val newMaxX = (containerWidthPx - newWidthPx - newMarginX).coerceAtLeast(newMarginX)
                                                val newMaxY = (containerHeightPx - newHeightPx - marginPx).coerceAtLeast(marginPx)
                                                val targetX = (centerX - newWidthPx / 2f).coerceIn(newMarginX, newMaxX)
                                                val targetY = (centerY - newHeightPx / 2f).coerceIn(marginPx, newMaxY)
                                                // Keep center anchored to the target while scaling from oldWidth -> newWidth
                                                val scaledAnimX = targetX + (newWidthPx - oldWidthPx) / 2f
                                                val scaledAnimY = targetY + (newHeightPx - oldHeightPx) / 2f

                                                miniSettleJob?.cancel()
                                                miniSettleJob = scope.launch {
                                                    // 1) Spring scale to clampedScale & glide center inside bounds
                                                    //    with zero layout changes during the animation.
                                                    val scaleAnim = Animatable(miniScaleLive)
                                                    val xAnim = Animatable(miniXLive)
                                                    val yAnim = Animatable(miniYLive)
                                                    val j1 = launch {
                                                        scaleAnim.animateTo(clampedScale, settleSpec) {
                                                            miniScaleLive = value
                                                        }
                                                    }
                                                    val j2 = launch {
                                                        xAnim.animateTo(scaledAnimX, settleSpec) {
                                                            miniXLive = value
                                                        }
                                                    }
                                                    val j3 = launch {
                                                        yAnim.animateTo(scaledAnimY, settleSpec) {
                                                            miniYLive = value
                                                        }
                                                    }
                                                    joinAll(j1, j2, j3)

                                                    // 2) Truly atomic single-frame Compose snapshot:
                                                    //    scale, offset, and final width update together so there
                                                    //    is zero intermediate frame or post-resize flicker.
                                                    Snapshot.withMutableSnapshot {
                                                        miniScaleLive = 1f
                                                        miniXLive = targetX
                                                        miniYLive = targetY
                                                        miniPlayerWidthDp = newWidthDp
                                                        miniPosXPx = targetX
                                                        miniPosYPx = targetY
                                                        isMiniPinching = false
                                                    }
                                                    miniInteractionCounter++
                                                }
                                            }
                                        }
                                    }
                                    // Single tap on the mini-player immediately expands to normal player
                                    .pointerInput(Unit) {
                                        detectTapGestures(
                                            onTap = {
                                                scope.launch {
                                                    anchoredDraggableState.animateTo(
                                                        PlayerDockState.EXPANDED
                                                    )
                                                }
                                            }
                                        )
                                    }
                                    // Smooth zero-recomposition 2D drag with momentum glide on release
                                    .pointerInput(Unit) {
                                        val velocityTracker = VelocityTracker()
                                        var grabOffsetX = 0f
                                        var grabOffsetY = 0f
                                        detectDragGestures(
                                            onDragStart = { startOffset ->
                                                miniSettleJob?.cancel()
                                                velocityTracker.resetTracking()
                                                grabOffsetX = startOffset.x
                                                grabOffsetY = startOffset.y
                                                isMiniDragging = true
                                                miniBackdropVisible = true
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val parentX = miniXLive + change.position.x
                                                val parentY = miniYLive + change.position.y
                                                velocityTracker.addPosition(
                                                    change.uptimeMillis,
                                                    androidx.compose.ui.geometry.Offset(parentX, parentY),
                                                )
                                                miniXLive = (parentX - grabOffsetX)
                                                    .coerceIn(currentEffectiveMarginX, currentMaxMiniXPx)
                                                miniYLive = (parentY - grabOffsetY)
                                                    .coerceIn(marginPx, currentMaxMiniYPx)
                                            },
                                            onDragEnd = {
                                                val velocity = velocityTracker.calculateVelocity()
                                                val projectedX = (miniXLive + velocity.x * 0.14f)
                                                    .coerceIn(currentEffectiveMarginX, currentMaxMiniXPx)
                                                val projectedY = (miniYLive + velocity.y * 0.14f)
                                                    .coerceIn(marginPx, currentMaxMiniYPx)
                                                val glideSpec = spring<Float>(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMediumLow,
                                                )
                                                isMiniDragging = false
                                                miniInteractionCounter++
                                                miniSettleJob?.cancel()
                                                miniSettleJob = scope.launch {
                                                    val xAnim = Animatable(miniXLive)
                                                    val yAnim = Animatable(miniYLive)
                                                    val j1 = launch {
                                                        xAnim.animateTo(projectedX, glideSpec) {
                                                            miniXLive = value
                                                        }
                                                    }
                                                    val j2 = launch {
                                                        yAnim.animateTo(projectedY, glideSpec) {
                                                            miniYLive = value
                                                        }
                                                    }
                                                    joinAll(j1, j2)
                                                    Snapshot.withMutableSnapshot {
                                                        miniPosXPx = projectedX
                                                        miniPosYPx = projectedY
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                isMiniDragging = false
                                                miniInteractionCounter++
                                                miniPosXPx = miniXLive
                                                miniPosYPx = miniYLive
                                            },
                                        )
                                    }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    VideoPlayerSurface(
                        playerViewModel = playerViewModel,
                        resizeMode = resizeMode,
                        activeYouTubeVideoId = activeYouTubeVideoId,
                        keepYouTubeAliveInBackground = isInPipMode || playerState.isPlaying,
                    )

                    if (!isInPipMode && (isFullscreen || dragProgress < 0.25f)) {
                        val controlsAlpha = if (isFullscreen) {
                            1f
                        } else {
                            (1f - dragProgress * 4f).coerceIn(0f, 1f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(controlsAlpha)
                        ) {
                            YouTubePlayerControls(
                                playerState = playerState,
                                isFullscreen = isFullscreen,
                                resizeMode = resizeMode,
                                availableQualities = availableQualities,
                                selectedQuality = selectedQuality,
                                activeVideoHeight = activeVideoHeight,
                                captionsEnabled = captionsEnabled,
                                isYouTube = activeYouTubeVideoId != null,
                                showPipButton = isPipSupported,
                                onEnterPip = onEnterPip,
                                onPlayPauseToggle = {
                                    if (playerState.isPlaying) {
                                        playerViewModel.pause()
                                    } else {
                                        playerViewModel.play()
                                    }
                                },
                                onSeekTo = { positionMs ->
                                    playerViewModel.seekTo(positionMs)
                                },
                                onToggleFullscreen = { isFullscreen = !isFullscreen },
                                onPlaybackSpeedChange = { speed ->
                                    playerViewModel.setPlaybackSpeed(speed)
                                },
                                onSelectQuality = { quality ->
                                    playerViewModel.selectQuality(quality)
                                },
                                onToggleCaptions = {
                                    playerViewModel.toggleCaptions()
                                },
                                onToggleResizeMode = {
                                    resizeMode =
                                        if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        } else {
                                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        }
                                },
                            )
                        }
                    }

                    // Minimal floating PiP-style overlay controls when minimized
                    if (!isImmersive && dragProgress > 0.35f) {
                        val miniAlpha = ((dragProgress - 0.35f) / 0.65f).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(miniAlpha)
                        ) {
                            // Top-left Play/Pause button (compact circle backdrop fades after timeout)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(5.dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = miniBackdropAlpha))
                                    .clickable {
                                        if (playerState.isPlaying) {
                                            playerViewModel.pause()
                                        } else {
                                            playerViewModel.play()
                                        }
                                        miniBackdropVisible = true
                                        miniInteractionCounter++
                                    },
                            ) {
                                Icon(
                                    imageVector = if (playerState.isPlaying) {
                                        Icons.Filled.Pause
                                    } else {
                                        Icons.Filled.PlayArrow
                                    },
                                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                    tint = YouTubeOnSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            // Top-right Close (X) button (compact circle backdrop fades after timeout)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(5.dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = miniBackdropAlpha))
                                    .clickable {
                                        playerViewModel.stop()
                                        isPlayerVisible = false
                                    },
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss player",
                                    tint = YouTubeOnSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            // Thin red progress bar along bottom edge
                            val progress = if (playerState.duration > 0L) {
                                (playerState.currentPosition.toFloat() / playerState.duration.toFloat())
                                    .coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(Color.White.copy(alpha = 0.25f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress)
                                        .fillMaxHeight()
                                        .background(YouTubeAccent)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UrlInputCard(
    urlInput: TextFieldValue,
    onUrlChange: (TextFieldValue) -> Unit,
    onLoadClick: () -> Unit,
    error: String?,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    var pendingSelectAll by remember { mutableStateOf(false) }
    val currentUrlInput by rememberUpdatedState(urlInput)
    val currentOnUrlChange by rememberUpdatedState(onUrlChange)

    LaunchedEffect(isFocused) {
        if (isFocused) {
            pendingSelectAll = true
            withFrameNanos { }
            if (currentUrlInput.text.isNotEmpty()) {
                currentOnUrlChange(
                    currentUrlInput.copy(selection = TextRange(0, currentUrlInput.text.length))
                )
            }
            pendingSelectAll = false
        } else {
            pendingSelectAll = false
        }
    }

    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                withFrameNanos { }
                if (currentUrlInput.text.isNotEmpty() && currentUrlInput.selection.collapsed) {
                    currentOnUrlChange(
                        currentUrlInput.copy(selection = TextRange(0, currentUrlInput.text.length))
                    )
                }
            }
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = YouTubeSurface),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { newValue ->
                        val updated = if (
                            pendingSelectAll &&
                            newValue.text == currentUrlInput.text &&
                            newValue.selection.collapsed &&
                            newValue.text.isNotEmpty()
                        ) {
                            pendingSelectAll = false
                            newValue.copy(selection = TextRange(0, newValue.text.length))
                        } else {
                            newValue
                        }
                        onUrlChange(updated)
                    },
                    interactionSource = interactionSource,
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
                    keyboardActions = KeyboardActions(onGo = { onLoadClick() }),
                )

                Button(
                    onClick = onLoadClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = YouTubeAccent,
                        contentColor = YouTubeOnSurface,
                    ),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text("Load", style = MaterialTheme.typography.labelMedium)
                }
            }

            error?.let { errorMsg ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "⚠ $errorMsg",
                    color = YouTubeAccent,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun RecentUrlRow(
    url: String,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = Color(0xFF181818),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (isCurrent) Icons.Filled.PlayArrow else Icons.Filled.History,
                contentDescription = null,
                tint = if (isCurrent) YouTubeAccent else Color(0xFFAAAAAA),
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = url,
                color = if (isCurrent) YouTubeOnSurface else Color(0xFFE0E0E0),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerSurface(
    playerViewModel: PlayerViewModel,
    resizeMode: Int,
    activeYouTubeVideoId: String?,
    keepYouTubeAliveInBackground: Boolean,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    if (activeYouTubeVideoId != null) {
        val youTubePlayerView = remember {
            YouTubePlayerView(context).apply {
                isFocusable = false
                isFocusableInTouchMode = false
                enableAutomaticInitialization = false
                val options = IFramePlayerOptions.Builder(context)
                    .controls(0)
                    .ccLoadPolicy(0)
                    .rel(0)
                    .ivLoadPolicy(3)
                    .build()
                initialize(
                    object : AbstractYouTubePlayerListener() {
                        override fun onReady(youTubePlayer: YouTubePlayer) {
                            playerViewModel.attachYouTubePlayer(youTubePlayer)
                        }

                        override fun onStateChange(
                            youTubePlayer: YouTubePlayer,
                            state: PlayerConstants.PlayerState,
                        ) {
                            playerViewModel.onYouTubeStateChanged(state)
                        }

                        override fun onApiChange(youTubePlayer: YouTubePlayer) {
                            playerViewModel.onYouTubeApiChange()
                        }

                        override fun onPlaybackQualityChange(
                            youTubePlayer: YouTubePlayer,
                            playbackQuality: PlayerConstants.PlaybackQuality,
                        ) {
                            playerViewModel.onYouTubePlaybackQualityChanged(playbackQuality)
                        }

                        override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                            playerViewModel.onYouTubeCurrentSecond(second)
                        }

                        override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                            playerViewModel.onYouTubeVideoDuration(duration)
                        }

                        override fun onError(
                            youTubePlayer: YouTubePlayer,
                            error: PlayerConstants.PlayerError,
                        ) {
                            playerViewModel.onYouTubeError(error)
                        }
                    },
                    options,
                )
            }
        }

        LaunchedEffect(youTubePlayerView, keepYouTubeAliveInBackground) {
            youTubePlayerView.enableBackgroundPlayback(keepYouTubeAliveInBackground)
        }

        DisposableEffect(lifecycleOwner, youTubePlayerView) {
            lifecycleOwner.lifecycle.addObserver(youTubePlayerView)
            playerViewModel.attachYouTubeCaptionsApplier { enabled ->
                applyYouTubeCaptions(youTubePlayerView, enabled)
            }
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(youTubePlayerView)
                playerViewModel.attachYouTubeCaptionsApplier(null)
                playerViewModel.detachYouTubePlayer()
                youTubePlayerView.release()
            }
        }

        AndroidView(
            factory = { ctx ->
                // Short-circuit touch dispatch & block descendant focus so YouTubePlayerView's
                // internal WebView never steals touch-mode focus or swallows taps/drags.
                object : FrameLayout(ctx) {
                    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean = false
                    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = true
                    override fun onTouchEvent(event: MotionEvent?): Boolean = false
                }.apply {
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    isFocusable = false
                    isFocusableInTouchMode = false
                    isClickable = false
                    addView(
                        youTubePlayerView,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        // Inflate PlayerView with surface_type="texture_view" so graphicsLayer pinch scaling,
        // rounded corners, and minimize transitions never trigger SurfaceView tearing/flicker.
        val playerView = remember {
            (LayoutInflater.from(context).inflate(R.layout.player_view, null) as PlayerView).apply {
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
}

private fun findWebView(view: View): WebView? {
    if (view is WebView) return view
    if (view is ViewGroup) {
        for (i in 0 until view.childCount) {
            findWebView(view.getChildAt(i))?.let { return it }
        }
    }
    return null
}

private fun applyYouTubeCaptions(youTubePlayerView: YouTubePlayerView, enabled: Boolean) {
    val webView = findWebView(youTubePlayerView) ?: return
    val script = if (enabled) {
        """
        (function() {
          function enableCaptions() {
            if (typeof player === 'undefined' || !player) return;
            try {
              if (player.loadModule) { player.loadModule('captions'); }
              if (player.setOption && player.getOption) {
                var tracks = player.getOption('captions', 'tracklist');
                if (tracks && tracks.length > 0) {
                  var preferred = tracks.find(function(t) {
                    return t.languageCode && t.languageCode.indexOf('en') === 0;
                  }) || tracks[0];
                  player.setOption('captions', 'track', preferred);
                } else {
                  player.setOption('captions', 'track', { languageCode: 'en' });
                }
              }
            } catch (e) {}
          }
          enableCaptions();
          setTimeout(enableCaptions, 250);
        })();
        """.trimIndent()
    } else {
        """
        (function() {
          if (typeof player !== 'undefined' && player) {
            try {
              if (player.unloadModule) { player.unloadModule('captions'); player.unloadModule('cc'); }
              if (player.setOption) { player.setOption('captions', 'track', {}); }
            } catch (e) {}
          }
        })();
        """.trimIndent()
    }
    webView.post { webView.evaluateJavascript(script, null) }
}
