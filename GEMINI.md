# Project Rules

Follow these strict rules for all Android app development in this project:

## Language & UI
- Use **Kotlin**, **Jetpack Compose**, and **Material 3**.
- Enforce **Dark Theme by default**, mimicking YouTube's dark UI (`#0F0F0F` background, `#212121` surface, `#FF0000` accent).
- Keep system bars edge-to-edge in portrait (`systemBarsPadding()`) and hide them with `WindowInsetsControllerCompat` (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`) + `SCREEN_ORIENTATION_SENSOR_LANDSCAPE` in fullscreen.

## Media Playback (Dual-Engine)
- Strictly use **`androidx.media3`** (`media3-exoplayer`, `media3-exoplayer-hls`, `media3-ui`, `media3-session`) for direct video stream playback (`.mp4`, `.m3u8`, `.mpd`).
- **Never** use legacy `com.google.android.exoplayer2`.
- `com.pierfrancescosoffritti.androidyoutubeplayer:core` is allowed **strictly** for YouTube URLs (`youtube.com/watch?v=`, `youtu.be/`, `youtube.com/shorts/`, `youtube.com/embed/`), initialized manually (`enableAutomaticInitialization = false`) with `IFramePlayerOptions.Builder(context).controls(0).build()`.
- Wrap `YouTubePlayerView` in a touch-intercepting `FrameLayout` (`onInterceptTouchEvent = true`, `onTouchEvent = false`) so its internal `WebView` never swallows taps or swipes intended for `YouTubePlayerControls` or `AnchoredDraggable`.

## Architecture & Key Files
- Use **MVVM** architecture with `ViewModel` (`PlayerViewModel`) and `StateFlow`.
- `app/src/main/java/com/videoplayer/app/PlayerViewModel.kt`: Single `ExoPlayer` + `YouTubePlayer` controller, `extractYouTubeVideoId`, `Tracks` quality selection (`VideoQualityOption`), `SharedPreferences` recent URLs history, and `onCleared()` resource cleanup.
- `app/src/main/java/com/videoplayer/app/MainScreen.kt`: Draggable `AnchoredDraggable` mini-player (`EXPANDED` ↔ `MINIMIZED` 64dp bar), scrollable URL input (`TextFieldValue` with full-text selection on tap/focus) + Recent URLs feed, and `LifecycleEventObserver` auto-pause on `ON_PAUSE`.
- `app/src/main/java/com/videoplayer/app/YouTubePlayerControls.kt`: Unified gesture layer (single-tap toggle with 3s auto-hide, double-tap ±5s seek, vertical swipe fullscreen), custom `YouTubeScrubber` (32dp hit area), and Settings `ModalBottomSheet` (Quality, Playback Speed, Video Fit).

## Build, Lint & CI
- **Never** hardcode `org.gradle.java.home` to a Windows path in `gradle.properties` (breaks Linux GitHub Actions runners).
- Locally on Windows, run Gradle with `JAVA_HOME=C:\jdk17` (Gradle 8.9 / Kotlin compiler is incompatible with Java 25).
- Keep `lint { disable += "NullSafeMutableLiveData" }` in `app/build.gradle.kts` to prevent the AGP 8.7.3 + Lifecycle 2.8.7 `KaCallableMemberCall` lint crash.

## Default Test Video Stream
- Always use `https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8` as the default test video stream URL.
