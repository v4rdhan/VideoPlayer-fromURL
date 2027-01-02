package com.videoplayer.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

const val YOUTUBE_HOME_URL = "https://m.youtube.com"
private const val JS_BRIDGE_NAME = "AndroidYouTubeBridge"
private const val DUPLICATE_CLICK_WINDOW_MS = 500L
private const val YOUTUBE_BG_COLOR = 0xFF0F0F0F.toInt()
private const val REFRESH_TIMEOUT_MS = 10_000L
private const val MAX_DISPLAY_HISTORY_ITEMS = 100
private val PULL_TRIGGER_THRESHOLD_DP = 72.dp
private val PULL_MAX_DISTANCE_DP = 110.dp
private val VALID_VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

private val ALLOWED_WEB_HOSTS = setOf(
    "youtube.com",
    "m.youtube.com",
    "www.youtube.com",
    "youtu.be",
    "accounts.google.com",
    "accounts.youtube.com",
    "consent.youtube.com",
    "myaccount.google.com",
    "gstatic.com",
    "www.gstatic.com",
)

@Stable
class YouTubeBrowserController {
    internal var webView: WebView? = null

    var canGoBack by mutableStateOf(false)
        internal set

    fun goBack() {
        val view = webView ?: return
        if (view.canGoBack()) {
            view.goBack()
            canGoBack = view.canGoBack()
        }
    }

    fun reload() {
        val view = webView ?: return
        view.reload()
    }

    fun pauseMedia() {
        val view = webView ?: return
        view.post {
            view.evaluateJavascript(PAUSE_MEDIA_SCRIPT, null)
        }
    }

    internal fun updateCanGoBack() {
        canGoBack = webView?.canGoBack() == true
    }
}

@Composable
fun rememberYouTubeBrowserController(): YouTubeBrowserController {
    return remember { YouTubeBrowserController() }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeBrowserView(
    controller: YouTubeBrowserController,
    watchProgress: Map<String, VideoProgress>,
    onVideoSelected: (String, VideoMetadata?) -> Unit,
    onRemoveHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnVideoSelected by rememberUpdatedState(onVideoSelected)
    val currentOnRemoveHistoryItem by rememberUpdatedState(onRemoveHistoryItem)
    val currentOnClearHistory by rememberUpdatedState(onClearHistory)
    val syncPayload = remember(watchProgress) { buildSyncPayload(watchProgress) }
    val currentSyncPayload by rememberUpdatedState(syncPayload)
    val lifecycleOwner = LocalLifecycleOwner.current

    var loadingProgress by remember { mutableIntStateOf(0) }
    var hasError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pullDistancePx by remember { mutableFloatStateOf(0f) }
    var isRefreshing by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val triggerThresholdPx = with(density) { PULL_TRIGGER_THRESHOLD_DP.toPx() }
    val maxPullPx = with(density) { PULL_MAX_DISTANCE_DP.toPx() }
    val spinnerRestingOffsetPx = with(density) { 18.dp.toPx() }
    val spinnerStartOffsetPx = with(density) { (-48).dp.toPx() }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            delay(REFRESH_TIMEOUT_MS)
            isRefreshing = false
        }
    }

    var lastVideoId by remember { mutableStateOf<String?>(null) }
    var lastVideoTimeMs by remember { mutableStateOf(0L) }

    val dispatchVideoSelection: (WebView, String, VideoMetadata?) -> Unit = remember {
        { webView, rawUrl, metadata ->
            val canonicalUrl = buildCanonicalYouTubeUrl(rawUrl)
            val videoId = canonicalUrl?.let { extractYouTubeVideoId(it) }
            if (canonicalUrl != null && videoId != null) {
                val now = SystemClock.elapsedRealtime()
                val isDuplicate = videoId == lastVideoId &&
                    (now - lastVideoTimeMs) < DUPLICATE_CLICK_WINDOW_MS
                if (!isDuplicate) {
                    lastVideoId = videoId
                    lastVideoTimeMs = now
                    webView.evaluateJavascript(PAUSE_MEDIA_SCRIPT, null)
                    currentOnVideoSelected(canonicalUrl, metadata)
                }
            }
        }
    }

    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    val pullContainerRef = remember { mutableStateOf<PullToRefreshWebContainer?>(null) }

    LaunchedEffect(isRefreshing, pullContainerRef.value) {
        pullContainerRef.value?.isRefreshing = isRefreshing
    }

    LaunchedEffect(syncPayload, webViewRef.value) {
        val view = webViewRef.value ?: return@LaunchedEffect
        if (isYouTubeHost(view.url.extractHost())) {
            view.evaluateJavascript(buildSyncUpdateScript(syncPayload), null)
        }
    }

    DisposableEffect(lifecycleOwner, webViewRef.value) {
        val view = webViewRef.value
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view?.onResume()
                Lifecycle.Event.ON_STOP -> {
                    view?.evaluateJavascript(PAUSE_MEDIA_SCRIPT, null)
                    view?.onPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            controller.webView?.let { view ->
                view.stopLoading()
                view.removeJavascriptInterface(JS_BRIDGE_NAME)
                view.destroy()
            }
            controller.webView = null
            controller.canGoBack = false
            webViewRef.value = null
            pullContainerRef.value = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(YouTubeBackground),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val container = PullToRefreshWebContainer(
                    context = ctx,
                    refreshTriggerPx = triggerThresholdPx,
                    maxPullPx = maxPullPx,
                    onPullChange = { distance -> pullDistancePx = distance },
                    onRelease = { shouldRefresh ->
                        pullDistancePx = 0f
                        if (shouldRefresh && !hasError) {
                            isRefreshing = true
                            controller.reload()
                        }
                    },
                )

                val webView = WebView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(YOUTUBE_BG_COLOR)
                    isFocusable = true
                    isFocusableInTouchMode = true

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        @Suppress("DEPRECATION")
                        databaseEnabled = true
                        mediaPlaybackRequiresUserGesture = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        builtInZoomControls = false
                        displayZoomControls = false
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }

                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)
                    val existingCookies = cookieManager.getCookie(YOUTUBE_HOME_URL).orEmpty()
                    if (!existingCookies.contains("f6=")) {
                        cookieManager.setCookie(
                            "https://.youtube.com",
                            "PREF=f6=400; Domain=.youtube.com; Path=/; Secure",
                        )
                        cookieManager.flush()
                    }

                    addJavascriptInterface(
                        YouTubeJsBridge(
                            webView = this,
                            onRawVideoUrl = { rawUrl, metadata ->
                                dispatchVideoSelection(this, rawUrl, metadata)
                            },
                            onCanPullRefreshChanged = { canPull ->
                                container.jsCanPullRefresh = canPull
                            },
                            onRemoveHistoryItem = { videoId ->
                                currentOnRemoveHistoryItem(videoId)
                            },
                            onClearHistory = {
                                currentOnClearHistory()
                            },
                        ),
                        JS_BRIDGE_NAME,
                    )

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            loadingProgress = newProgress
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            hasError = false
                            errorMessage = null
                            if (view != null && isYouTubeHost(url.extractHost())) {
                                view.evaluateJavascript(YOUTUBE_INTERCEPT_SCRIPT, null)
                            }
                            controller.updateCanGoBack()
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            isRefreshing = false
                            if (view != null && isYouTubeHost(url.extractHost())) {
                                view.evaluateJavascript(YOUTUBE_INTERCEPT_SCRIPT, null)
                                view.evaluateJavascript(
                                    buildSyncUpdateScript(currentSyncPayload),
                                    null,
                                )
                            }
                            controller.updateCanGoBack()
                        }

                        override fun doUpdateVisitedHistory(
                            view: WebView?,
                            url: String?,
                            isReload: Boolean,
                        ) {
                            super.doUpdateVisitedHistory(view, url, isReload)
                            if (view != null && url != null && isYouTubeHost(url.extractHost())) {
                                val canonicalUrl = buildCanonicalYouTubeUrl(url)
                                if (canonicalUrl != null) {
                                    dispatchVideoSelection(view, url, null)
                                    if (view.canGoBack()) {
                                        view.goBack()
                                    }
                                }
                            }
                            controller.updateCanGoBack()
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val uri = request?.url ?: return false
                            val url = uri.toString()
                            val scheme = uri.scheme?.lowercase()

                            if (scheme != "http" && scheme != "https") {
                                return true
                            }

                            if (view != null && buildCanonicalYouTubeUrl(url) != null) {
                                dispatchVideoSelection(view, url, null)
                                return true
                            }

                            if (isAllowedHost(uri.host)) {
                                return false
                            }

                            runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }
                            return true
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request?.isForMainFrame == true) {
                                isRefreshing = false
                                hasError = true
                                errorMessage = error?.description?.toString()
                                    ?.takeIf { it.isNotBlank() }
                                    ?: "Unable to load YouTube."
                            }
                        }
                    }

                    controller.webView = this
                    webViewRef.value = this
                    loadUrl(YOUTUBE_HOME_URL)
                }

                container.attachWebView(webView)
                pullContainerRef.value = container
                container
            },
        )

        // Floating pull-to-refresh indicator (YouTube dark circle + red spinner)
        val pullFraction = (pullDistancePx / triggerThresholdPx).coerceIn(0f, 1f)
        val showIndicator = pullDistancePx > 0f || isRefreshing
        val targetIndicatorY = when {
            isRefreshing -> spinnerRestingOffsetPx
            pullDistancePx > 0f -> (spinnerStartOffsetPx + pullDistancePx * 0.75f)
                .coerceAtMost(spinnerRestingOffsetPx + with(density) { 28.dp.toPx() })
            else -> spinnerStartOffsetPx
        }
        val animatedIndicatorY by animateFloatAsState(
            targetValue = targetIndicatorY,
            animationSpec = tween(durationMillis = if (pullDistancePx > 0f) 0 else 180),
            label = "pullRefreshY",
        )
        val indicatorAlpha by animateFloatAsState(
            targetValue = when {
                isRefreshing -> 1f
                pullDistancePx > 0f -> pullFraction.coerceIn(0.25f, 1f)
                else -> 0f
            },
            animationSpec = tween(durationMillis = if (pullDistancePx > 0f) 0 else 160),
            label = "pullRefreshAlpha",
        )
        if (showIndicator || indicatorAlpha > 0.01f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        translationY = animatedIndicatorY
                        alpha = indicatorAlpha
                    }
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(YouTubeSurface)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        color = YouTubeAccent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    CircularProgressIndicator(
                        progress = { pullFraction },
                        color = YouTubeAccent,
                        trackColor = Color.White.copy(alpha = 0.15f),
                        strokeWidth = 2.5.dp,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = pullFraction * 270f },
                    )
                }
            }
        }

        // Thin YouTube-red loading indicator along top edge
        if (loadingProgress in 1..99 && !hasError) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.12f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(loadingProgress / 100f)
                        .fillMaxHeight()
                        .background(YouTubeAccent),
                )
            }
        }

        // Offline / load-error recovery overlay
        if (hasError) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(YouTubeBackground)
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Can't load YouTube",
                    color = YouTubeOnSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = errorMessage ?: "Check your internet connection and try again.",
                    color = Color(0xFFAAAAAA),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = {
                        hasError = false
                        errorMessage = null
                        controller.reload()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = YouTubeAccent,
                        contentColor = YouTubeOnSurface,
                    ),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Text(
                        text = "Retry",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

private class PullToRefreshWebContainer(
    context: Context,
    private val refreshTriggerPx: Float,
    private val maxPullPx: Float,
    private val onPullChange: (Float) -> Unit,
    private val onRelease: (Boolean) -> Unit,
) : FrameLayout(context) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var webView: WebView? = null
    private var downX = 0f
    private var downY = 0f
    private var pullStartY = 0f
    private var currentPullPx = 0f
    private var isDragging = false
    private var gestureRejected = false

    @Volatile
    var jsCanPullRefresh: Boolean = true

    @Volatile
    var isRefreshing: Boolean = false

    fun attachWebView(view: WebView) {
        webView = view
        addView(view)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        val child = webView ?: return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                isDragging = false
                gestureRejected = false
                return false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (!isDragging) {
                    gestureRejected = true
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (isRefreshing || gestureRejected || ev.pointerCount > 1) return false
                if (isDragging) return true

                val dx = ev.x - downX
                val dy = ev.y - downY
                if (abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                    gestureRejected = true
                    return false
                }
                if (dy < -touchSlop) {
                    gestureRejected = true
                    return false
                }
                if (dy > touchSlop) {
                    val atTop = !child.canScrollVertically(-1) &&
                        child.scrollY == 0 &&
                        jsCanPullRefresh
                    if (atTop && dy > abs(dx) * 1.4f) {
                        isDragging = true
                        pullStartY = ev.y
                        currentPullPx = 0f
                        return true
                    } else {
                        gestureRejected = true
                        return false
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                gestureRejected = false
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!isDragging) return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val rawPull = (ev.y - pullStartY).coerceAtLeast(0f)
                val damped = (rawPull * 0.5f).coerceAtMost(maxPullPx)
                currentPullPx = damped
                onPullChange(damped)
                return true
            }
            MotionEvent.ACTION_UP -> {
                val shouldRefresh = currentPullPx >= refreshTriggerPx
                isDragging = false
                currentPullPx = 0f
                onRelease(shouldRefresh)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                currentPullPx = 0f
                onRelease(false)
                return true
            }
        }
        return true
    }
}

private class YouTubeJsBridge(
    private val webView: WebView,
    private val onRawVideoUrl: (String, VideoMetadata?) -> Unit,
    private val onCanPullRefreshChanged: (Boolean) -> Unit,
    private val onRemoveHistoryItem: (String) -> Unit,
    private val onClearHistory: () -> Unit,
) {
    @JavascriptInterface
    fun onVideoClicked(rawUrl: String, metaJson: String?) {
        if (rawUrl.isBlank()) return
        val metadata = parseVideoMetadata(metaJson)
        webView.post {
            val currentHost = webView.url.extractHost()
            if (!isYouTubeHost(currentHost)) return@post
            onRawVideoUrl(rawUrl, metadata)
        }
    }

    @JavascriptInterface
    fun onVideoClicked(rawUrl: String) {
        onVideoClicked(rawUrl, null)
    }

    @JavascriptInterface
    fun setCanPullRefresh(canPull: Boolean) {
        onCanPullRefreshChanged(canPull)
    }

    @JavascriptInterface
    fun removeHistoryItem(videoId: String) {
        if (!VALID_VIDEO_ID_REGEX.matches(videoId)) return
        webView.post {
            if (!isYouTubeHost(webView.url.extractHost())) return@post
            onRemoveHistoryItem(videoId)
        }
    }

    @JavascriptInterface
    fun clearAppHistory() {
        webView.post {
            if (!isYouTubeHost(webView.url.extractHost())) return@post
            onClearHistory()
        }
    }
}

private fun parseVideoMetadata(metaJson: String?): VideoMetadata? {
    if (metaJson.isNullOrBlank()) return null
    return runCatching {
        val obj = JSONObject(metaJson)
        val title = obj.optString("title", "").trim()
        val channel = obj.optString("channel", "").trim()
        val thumb = obj.optString("thumb", "").trim()
        if (title.isBlank() && channel.isBlank() && thumb.isBlank()) {
            null
        } else {
            VideoMetadata(title = title, channel = channel, thumbnailUrl = thumb)
        }
    }.getOrNull()
}

private fun String?.extractHost(): String? {
    if (this.isNullOrBlank()) return null
    return runCatching { Uri.parse(this).host }.getOrNull()
}

private fun isAllowedHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    val normalized = host.lowercase()
    return ALLOWED_WEB_HOSTS.any { allowed ->
        normalized == allowed || normalized.endsWith(".$allowed")
    }
}

private fun isYouTubeHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    val normalized = host.lowercase()
    return normalized == "youtube.com" ||
        normalized.endsWith(".youtube.com") ||
        normalized == "youtu.be"
}

private data class BrowserSyncPayload(
    val progressJson: String,
    val historyJson: String,
    val version: String,
)

private fun buildSyncPayload(progressMap: Map<String, VideoProgress>): BrowserSyncPayload {
    val progressObj = JSONObject()
    val historyArray = JSONArray()
    var versionHash = 17

    val sortedEntries = progressMap.entries
        .filter { VALID_VIDEO_ID_REGEX.matches(it.key) }
        .sortedByDescending { it.value.updatedAtMs }
        .take(MAX_DISPLAY_HISTORY_ITEMS)

    sortedEntries.forEach { (videoId, entry) ->
        val fraction = entry.fraction
        if (fraction.isFinite() && fraction >= MIN_DISPLAY_PROGRESS_FRACTION) {
            progressObj.put(videoId, fraction.toDouble())
        }
        val safeUrl = entry.url.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: "https://www.youtube.com/watch?v=$videoId"
        val safeThumb = entry.thumbnailUrl
            .takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        val itemObj = JSONObject()
            .put("id", videoId)
            .put("url", safeUrl)
            .put("title", entry.title)
            .put("channel", entry.channel)
            .put("thumb", safeThumb)
            .put("pos", entry.positionMs)
            .put("dur", entry.durationMs)
            .put("frac", if (fraction.isFinite()) fraction.toDouble() else 0.0)
        historyArray.put(itemObj)

        versionHash = 31 * versionHash + videoId.hashCode()
        versionHash = 31 * versionHash + (entry.positionMs / 1000L).toInt()
        versionHash = 31 * versionHash + (entry.durationMs / 1000L).toInt()
        versionHash = 31 * versionHash + entry.title.hashCode()
        versionHash = 31 * versionHash + entry.channel.hashCode()
    }

    val version = "${sortedEntries.size}:$versionHash"
    return BrowserSyncPayload(
        progressJson = progressObj.toString(),
        historyJson = historyArray.toString(),
        version = version,
    )
}

private fun buildSyncUpdateScript(payload: BrowserSyncPayload): String {
    return "window.__vpProgressMap = ${payload.progressJson}; " +
        "window.__vpHistoryItems = ${payload.historyJson}; " +
        "window.__vpHistoryVersion = ${JSONObject.quote(payload.version)}; " +
        "if (window.__vpApplyProgressBars) { window.__vpApplyProgressBars(); } " +
        "if (window.__vpRenderAppHistory) { window.__vpRenderAppHistory(); }"
}

private val PAUSE_MEDIA_SCRIPT = """
    (function() {
      document.querySelectorAll('video, audio').forEach(function(el) {
        try {
          el.pause();
          el.muted = true;
        } catch (e) {}
      });
    })();
""".trimIndent()

private val YOUTUBE_INTERCEPT_SCRIPT = """
    (function() {
      try {
        document.documentElement.setAttribute('dark', '');
      } catch (e) {}

      if (window.__vpInterceptInstalled) return;
      window.__vpInterceptInstalled = true;

      var YT_VIDEO_RE = /(?:youtube\.com\/(?:watch\?(?:.*&)?v=|shorts\/|embed\/)|youtu\.be\/)([A-Za-z0-9_-]{11})/i;

      function resolveUrl(raw) {
        if (!raw) return null;
        try {
          return new URL(raw, location.href).href;
        } catch (e) {
          return null;
        }
      }

      function pauseAllMedia() {
        document.querySelectorAll('video, audio').forEach(function(el) {
          try {
            el.pause();
            el.muted = true;
          } catch (e) {}
        });
      }

      function notifyVideo(url, meta) {
        pauseAllMedia();
        try {
          if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.onVideoClicked) {
            window.$JS_BRIDGE_NAME.onVideoClicked(url, meta ? JSON.stringify(meta) : null);
          }
        } catch (e) {}
      }

      function scrapeCardMetadata(anchor, resolvedUrl) {
        try {
          var match = YT_VIDEO_RE.exec(resolvedUrl);
          var videoId = match ? match[1] : null;
          var card = anchor.closest(
            'ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-rich-item-renderer, ytm-playlist-video-renderer, ytm-reel-item-renderer, ytm-shorts-lockup-view-model, yt-lockup-view-model, ytm-media-item'
          );
          var root = card || anchor;
          var title = '';
          var titleSelectors = ['h3', 'h4', '.media-item-headline', '.yt-core-attributed-string'];
          for (var i = 0; i < titleSelectors.length; i++) {
            var tEl = root.querySelector(titleSelectors[i]);
            if (tEl && tEl.textContent && tEl.textContent.trim()) {
              title = tEl.textContent.trim();
              break;
            }
          }
          if (!title) {
            title = (anchor.getAttribute('title') || anchor.getAttribute('aria-label') || '').trim();
          }

          var channel = '';
          var channelSelectors = [
            'ytm-badge-and-byline-renderer .ytm-badge-and-byline-item-byline',
            '.subhead',
            '.yt-content-metadata-view-model-wiz__metadata-text'
          ];
          for (var j = 0; j < channelSelectors.length; j++) {
            var cEl = root.querySelector(channelSelectors[j]);
            if (cEl && cEl.textContent && cEl.textContent.trim()) {
              channel = cEl.textContent.trim();
              break;
            }
          }

          var thumb = '';
          var imgEl = root.querySelector('img');
          if (imgEl) {
            thumb = (imgEl.currentSrc || imgEl.getAttribute('src') || '').trim();
          }
          if ((!thumb || thumb.indexOf('http') !== 0) && videoId) {
            thumb = 'https://i.ytimg.com/vi/' + videoId + '/hqdefault.jpg';
          }

          return { title: title, channel: channel, thumb: thumb };
        } catch (e) {
          return null;
        }
      }

      function maybeInterceptUrl(raw, meta) {
        var resolved = resolveUrl(raw);
        if (resolved && YT_VIDEO_RE.test(resolved)) {
          notifyVideo(resolved, meta || null);
          return true;
        }
        return false;
      }

      document.addEventListener('click', function(e) {
        var target = e.target;
        if (!target || !target.closest) return;

        // Let our injected history section handle its own clicks (play, remove, clear)
        if (target.closest('#vp-app-history-section')) {
          return;
        }

        // Allow 3-dot card menus and action buttons to behave normally
        if (target.closest('ytm-menu-renderer, .media-item-menu, button[aria-label*="menu" i], button[aria-label*="More" i]')) {
          return;
        }

        var anchor = target.closest('a[href]');
        if (!anchor) return;
        var href = anchor.getAttribute('href');
        var resolved = resolveUrl(href);
        if (!resolved || !YT_VIDEO_RE.test(resolved)) return;
        var meta = scrapeCardMetadata(anchor, resolved);
        if (maybeInterceptUrl(resolved, meta)) {
          e.preventDefault();
          e.stopPropagation();
          e.stopImmediatePropagation();
        }
      }, true);

      var origPushState = history.pushState;
      history.pushState = function(state, title, url) {
        if (url && maybeInterceptUrl(String(url))) {
          return;
        }
        var res = origPushState.apply(this, arguments);
        if (window.__vpScheduleProgressApply) window.__vpScheduleProgressApply();
        return res;
      };

      var origReplaceState = history.replaceState;
      history.replaceState = function(state, title, url) {
        if (url && maybeInterceptUrl(String(url))) {
          return;
        }
        var res = origReplaceState.apply(this, arguments);
        if (window.__vpScheduleProgressApply) window.__vpScheduleProgressApply();
        return res;
      };

      window.addEventListener('yt-navigate-start', function(e) {
        try {
          var ep = e && e.detail && e.detail.endpoint;
          var webUrl = ep && ep.commandMetadata && ep.commandMetadata.webCommandMetadata && ep.commandMetadata.webCommandMetadata.url;
          if (webUrl && maybeInterceptUrl(webUrl)) {
            if (e.preventDefault) e.preventDefault();
            if (e.stopPropagation) e.stopPropagation();
          }
        } catch (err) {}
      }, true);

      window.addEventListener('popstate', function() {
        if (maybeInterceptUrl(location.href)) {
          history.forward();
        }
      });

      document.addEventListener('touchstart', function(e) {
        try {
          var pageScrollTop = Math.max(
            window.scrollY || 0,
            document.documentElement ? document.documentElement.scrollTop : 0,
            document.body ? document.body.scrollTop : 0
          );
          var canPull = pageScrollTop <= 1;

          if (canPull) {
            var overlays = document.querySelectorAll(
              'ytm-engagement-panel-section-list-renderer[visibility="ENGAGEMENT_PANEL_VISIBILITY_EXPANDED"], ytm-menu-popup-renderer, tp-yt-paper-dialog[opened], dialog[open]'
            );
            for (var j = 0; j < overlays.length; j++) {
              var ov = overlays[j];
              var ovStyle = window.getComputedStyle(ov);
              if (ovStyle && ovStyle.display !== 'none' && ovStyle.visibility !== 'hidden') {
                canPull = false;
                break;
              }
            }
          }

          if (canPull && e.target && e.target.nodeType === 1) {
            var el = e.target;
            while (el && el !== document.body && el !== document.documentElement) {
              var st = window.getComputedStyle(el);
              if (
                st &&
                (st.overflowY === 'auto' || st.overflowY === 'scroll') &&
                el.scrollHeight > el.clientHeight + 1 &&
                el.scrollTop > 1
              ) {
                canPull = false;
                break;
              }
              el = el.parentElement;
            }
          }

          if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.setCanPullRefresh) {
            window.$JS_BRIDGE_NAME.setCanPullRefresh(canPull);
          }
        } catch (err) {}
      }, { capture: true, passive: true });

      if (!window.__vpProgressInstalled) {
        window.__vpProgressInstalled = true;
        window.__vpProgressMap = window.__vpProgressMap || {};

        var TRACK_CSS = 'position:absolute;left:0;right:0;bottom:0;height:3px;background:rgba(255,255,255,0.28);z-index:20;pointer-events:none;display:block;';

        function isUsableThumbBox(el) {
          if (!el || !el.getBoundingClientRect) return false;
          var r = el.getBoundingClientRect();
          return r.width >= 60 && r.height >= 40;
        }

        function findThumbnailHost(anchor) {
          var card = anchor.closest(
            'ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-rich-item-renderer, ytm-playlist-video-renderer, ytm-reel-item-renderer, ytm-shorts-lockup-view-model, yt-lockup-view-model, ytm-media-item'
          );
          var root = card || anchor;

          var selectors = [
            '.video-thumbnail-container-large',
            '.video-thumbnail-container-compact',
            'yt-thumbnail-view-model',
            'ytm-thumbnail-cover',
            '.ytThumbnailViewModelImage',
            '.ytm-shorts-lockup-view-model-thumbnail-container',
            'a.media-item-thumbnail-container',
            '.reel-item-endpoint'
          ];
          for (var s = 0; s < selectors.length; s++) {
            var candidate = root.querySelector(selectors[s]);
            if (candidate && isUsableThumbBox(candidate)) return candidate;
          }

          var imgs = root.querySelectorAll('img');
          for (var k = 0; k < imgs.length; k++) {
            var img = imgs[k];
            if (isUsableThumbBox(img) && img.parentElement) {
              return img.parentElement;
            }
          }
          return null;
        }

        function applyProgressBars() {
          var map = window.__vpProgressMap || {};
          var seen = new Set();
          var anchors = document.querySelectorAll('a[href*="/watch"], a[href*="/shorts/"], a[href*="youtu.be/"]');
          for (var i = 0; i < anchors.length; i++) {
            try {
              var anchor = anchors[i];
              if (anchor.closest && anchor.closest('#vp-app-history-section')) continue;
              var resolved = resolveUrl(anchor.getAttribute('href'));
              if (!resolved) continue;
              var match = YT_VIDEO_RE.exec(resolved);
              if (!match) continue;
              var videoId = match[1];
              var host = findThumbnailHost(anchor);
              if (!host || seen.has(host)) continue;
              seen.add(host);

              var fraction = map[videoId];
              var existing = host.querySelector(':scope > .vp-progress-track');
              if (typeof fraction === 'number' && fraction >= 0.02) {
                var pct = Math.min(100, Math.max(0, fraction * 100)).toFixed(2) + '%';
                var computed = window.getComputedStyle(host);
                if (computed && computed.position === 'static') {
                  host.style.position = 'relative';
                }
                if (computed && computed.overflow === 'visible') {
                  host.style.overflow = 'hidden';
                }
                if (!existing) {
                  existing = document.createElement('div');
                  existing.className = 'vp-progress-track';
                  existing.style.cssText = TRACK_CSS;
                  var fill = document.createElement('div');
                  fill.className = 'vp-progress-fill';
                  fill.style.cssText = 'height:100%;background:#FF0000;display:block;width:' + pct + ';';
                  existing.appendChild(fill);
                  host.appendChild(existing);
                } else {
                  existing.style.cssText = TRACK_CSS;
                  var existingFill = existing.firstElementChild;
                  if (existingFill) {
                    existingFill.style.cssText = 'height:100%;background:#FF0000;display:block;width:' + pct + ';';
                  }
                }
                existing.setAttribute('data-vp-video-id', videoId);
              } else if (existing) {
                existing.remove();
              }
            } catch (e) {}
          }
        }

        window.__vpApplyProgressBars = applyProgressBars;

        function formatTimeMs(ms) {
          var totalSec = Math.max(0, Math.floor((ms || 0) / 1000));
          var h = Math.floor(totalSec / 3600);
          var m = Math.floor((totalSec % 3600) / 60);
          var s = totalSec % 60;
          var ss = (s < 10 ? '0' : '') + s;
          if (h > 0) {
            var mm = (m < 10 ? '0' : '') + m;
            return h + ':' + mm + ':' + ss;
          }
          return m + ':' + ss;
        }

        function findHistoryContainer() {
          var list = document.querySelector('ytm-section-list-renderer');
          if (list) return { el: list, needsTopMargin: false };
          var browse = document.querySelector('ytm-browse');
          if (browse) return { el: browse, needsTopMargin: false };
          var main = document.querySelector('[role="main"], main');
          if (main) return { el: main, needsTopMargin: false };
          if (document.body) return { el: document.body, needsTopMargin: true };
          return null;
        }

        function renderAppHistorySection() {
          var isHistoryPage = (location.pathname || '').indexOf('/feed/history') === 0;
          var existing = document.getElementById('vp-app-history-section');
          if (!isHistoryPage) {
            if (existing && existing.parentNode) {
              existing.parentNode.removeChild(existing);
            }
            return;
          }

          var items = window.__vpHistoryItems || [];
          var version = window.__vpHistoryVersion || '0:0';
          if (existing && existing.getAttribute('data-vp-version') === version) {
            return;
          }

          var target = findHistoryContainer();
          if (!target || !target.el) return;

          var section = document.createElement('div');
          section.id = 'vp-app-history-section';
          section.setAttribute('data-vp-version', version);
          section.style.cssText =
            'background:#0F0F0F;color:#FFFFFF;padding:12px 12px 8px 12px;border-bottom:1px solid rgba(255,255,255,0.12);font-family:Roboto,Arial,sans-serif;' +
            (target.needsTopMargin ? 'margin-top:56px;' : '');

          var header = document.createElement('div');
          header.style.cssText = 'display:flex;align-items:center;justify-content:space-between;margin-bottom:10px;';

          var heading = document.createElement('div');
          heading.textContent = 'Watched in this app';
          heading.style.cssText = 'font-size:15px;font-weight:600;color:#FFFFFF;letter-spacing:0.1px;';
          header.appendChild(heading);

          if (items.length > 0) {
            var clearBtn = document.createElement('button');
            clearBtn.type = 'button';
            clearBtn.textContent = 'Clear';
            clearBtn.style.cssText =
              'background:rgba(255,255,255,0.10);color:#FFFFFF;border:none;border-radius:14px;padding:5px 12px;font-size:12px;font-weight:500;cursor:pointer;';
            clearBtn.addEventListener('click', function(ev) {
              ev.preventDefault();
              ev.stopPropagation();
              try {
                if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.clearAppHistory) {
                  window.$JS_BRIDGE_NAME.clearAppHistory();
                }
              } catch (e) {}
            });
            header.appendChild(clearBtn);
          }
          section.appendChild(header);

          if (items.length === 0) {
            var empty = document.createElement('div');
            empty.textContent = 'Videos you watch in this app will appear here.';
            empty.style.cssText = 'font-size:13px;color:#AAAAAA;padding:8px 0 6px 0;';
            section.appendChild(empty);
          } else {
            for (var i = 0; i < items.length; i++) {
              (function(item) {
                var row = document.createElement('div');
                row.style.cssText =
                  'display:flex;align-items:flex-start;gap:10px;padding:6px 0;cursor:pointer;';
                row.addEventListener('click', function(ev) {
                  ev.preventDefault();
                  ev.stopPropagation();
                  notifyVideo(item.url, {
                    title: item.title || '',
                    channel: item.channel || '',
                    thumb: item.thumb || ''
                  });
                });

                var thumbWrap = document.createElement('div');
                thumbWrap.style.cssText =
                  'position:relative;flex:0 0 124px;width:124px;height:70px;border-radius:8px;overflow:hidden;background:#212121;';

                var img = document.createElement('img');
                img.src = item.thumb || ('https://i.ytimg.com/vi/' + item.id + '/hqdefault.jpg');
                img.alt = '';
                img.style.cssText = 'width:100%;height:100%;object-fit:cover;display:block;';
                thumbWrap.appendChild(img);

                var frac = typeof item.frac === 'number' ? item.frac : 0;
                if (frac >= 0.02) {
                  var pct = Math.min(100, Math.max(0, frac * 100)).toFixed(2) + '%';
                  var track = document.createElement('div');
                  track.style.cssText =
                    'position:absolute;left:0;right:0;bottom:0;height:3px;background:rgba(255,255,255,0.28);pointer-events:none;';
                  var fill = document.createElement('div');
                  fill.style.cssText = 'height:100%;background:#FF0000;width:' + pct + ';';
                  track.appendChild(fill);
                  thumbWrap.appendChild(track);
                }

                if (item.dur > 0) {
                  var badge = document.createElement('div');
                  badge.textContent = frac >= 0.95
                    ? 'Watched'
                    : (formatTimeMs(item.pos) + ' / ' + formatTimeMs(item.dur));
                  badge.style.cssText =
                    'position:absolute;right:4px;bottom:6px;background:rgba(0,0,0,0.82);color:#FFFFFF;font-size:10px;font-weight:500;padding:1px 4px;border-radius:3px;pointer-events:none;';
                  thumbWrap.appendChild(badge);
                }

                row.appendChild(thumbWrap);

                var info = document.createElement('div');
                info.style.cssText = 'flex:1;min-width:0;display:flex;flex-direction:column;gap:3px;';

                var titleEl = document.createElement('div');
                titleEl.textContent = item.title || 'YouTube video';
                titleEl.style.cssText =
                  'font-size:13px;font-weight:500;line-height:17px;color:#FFFFFF;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;';
                info.appendChild(titleEl);

                if (item.channel) {
                  var chanEl = document.createElement('div');
                  chanEl.textContent = item.channel;
                  chanEl.style.cssText =
                    'font-size:11px;color:#AAAAAA;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;';
                  info.appendChild(chanEl);
                }

                row.appendChild(info);

                var removeBtn = document.createElement('button');
                removeBtn.type = 'button';
                removeBtn.textContent = '\u00D7';
                removeBtn.setAttribute('aria-label', 'Remove from history');
                removeBtn.style.cssText =
                  'flex:0 0 28px;width:28px;height:28px;border:none;background:transparent;color:#AAAAAA;font-size:18px;line-height:28px;text-align:center;cursor:pointer;padding:0;';
                removeBtn.addEventListener('click', function(ev) {
                  ev.preventDefault();
                  ev.stopPropagation();
                  try {
                    if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.removeHistoryItem) {
                      window.$JS_BRIDGE_NAME.removeHistoryItem(item.id);
                    }
                  } catch (e) {}
                });
                row.appendChild(removeBtn);

                section.appendChild(row);
              })(items[i]);
            }
          }

          if (existing && existing.parentNode) {
            existing.parentNode.replaceChild(section, existing);
          } else if (target.el.firstChild) {
            target.el.insertBefore(section, target.el.firstChild);
          } else {
            target.el.appendChild(section);
          }
        }

        window.__vpRenderAppHistory = renderAppHistorySection;

        var progressTimer = null;
        function scheduleApply() {
          if (progressTimer) return;
          progressTimer = setTimeout(function() {
            progressTimer = null;
            applyProgressBars();
            renderAppHistorySection();
          }, 200);
        }
        window.__vpScheduleProgressApply = scheduleApply;

        window.addEventListener('scroll', scheduleApply, { passive: true });
        window.addEventListener('yt-navigate-finish', scheduleApply, { passive: true });
        window.addEventListener('popstate', scheduleApply, { passive: true });

        function attachObserver() {
          if (!document.body) {
            setTimeout(attachObserver, 150);
            return;
          }
          var observer = new MutationObserver(scheduleApply);
          observer.observe(document.body, { childList: true, subtree: true });
          applyProgressBars();
          renderAppHistorySection();
        }
        attachObserver();
      }
    })();
""".trimIndent()
