package com.videoplayer.app

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

const val YOUTUBE_HOME_URL = "https://m.youtube.com"
private const val JS_BRIDGE_NAME = "AndroidYouTubeBridge"
private const val DUPLICATE_CLICK_WINDOW_MS = 500L
private const val YOUTUBE_BG_COLOR = 0xFF0F0F0F.toInt()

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
    onVideoSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnVideoSelected by rememberUpdatedState(onVideoSelected)
    val lifecycleOwner = LocalLifecycleOwner.current

    var loadingProgress by remember { mutableIntStateOf(0) }
    var hasError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var lastVideoId by remember { mutableStateOf<String?>(null) }
    var lastVideoTimeMs by remember { mutableStateOf(0L) }

    val dispatchVideoSelection: (WebView, String) -> Unit = remember {
        { webView, rawUrl ->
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
                    currentOnVideoSelected(canonicalUrl)
                }
            }
        }
    }

    val webViewRef = remember { mutableStateOf<WebView?>(null) }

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
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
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
                            onRawVideoUrl = { rawUrl ->
                                dispatchVideoSelection(this, rawUrl)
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
                            if (view != null && isYouTubeHost(url.extractHost())) {
                                view.evaluateJavascript(YOUTUBE_INTERCEPT_SCRIPT, null)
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
                                    dispatchVideoSelection(view, url)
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
                                dispatchVideoSelection(view, url)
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
            },
        )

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

private class YouTubeJsBridge(
    private val webView: WebView,
    private val onRawVideoUrl: (String) -> Unit,
) {
    @JavascriptInterface
    fun onVideoClicked(rawUrl: String) {
        if (rawUrl.isBlank()) return
        webView.post {
            val currentHost = webView.url.extractHost()
            if (!isYouTubeHost(currentHost)) return@post
            onRawVideoUrl(rawUrl)
        }
    }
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

      function notifyVideo(url) {
        pauseAllMedia();
        try {
          if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.onVideoClicked) {
            window.$JS_BRIDGE_NAME.onVideoClicked(url);
          }
        } catch (e) {}
      }

      function maybeInterceptUrl(raw) {
        var resolved = resolveUrl(raw);
        if (resolved && YT_VIDEO_RE.test(resolved)) {
          notifyVideo(resolved);
          return true;
        }
        return false;
      }

      document.addEventListener('click', function(e) {
        var target = e.target;
        if (!target || !target.closest) return;

        // Allow 3-dot card menus and action buttons to behave normally
        if (target.closest('ytm-menu-renderer, .media-item-menu, button[aria-label*="menu" i], button[aria-label*="More" i]')) {
          return;
        }

        var anchor = target.closest('a[href]');
        if (!anchor) return;
        var href = anchor.getAttribute('href');
        if (maybeInterceptUrl(href)) {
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
        return origPushState.apply(this, arguments);
      };

      var origReplaceState = history.replaceState;
      history.replaceState = function(state, title, url) {
        if (url && maybeInterceptUrl(String(url))) {
          return;
        }
        return origReplaceState.apply(this, arguments);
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
    })();
""".trimIndent()
