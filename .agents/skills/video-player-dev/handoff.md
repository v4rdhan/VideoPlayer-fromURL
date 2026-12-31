# Project Handoff — VideoPlayer-fromURL

> **Note:** The original workspace directory `c:\Users\vhars\Desktop\Nvidia-nemotron-3-ultra-550b-a55b\VideoPlayer-fromURL` was not found when generating this handoff (likely moved/renamed). Copy this file to `.agents/handoff.md` inside the current project root.

---

## 1. Architecture Decisions

- **Language, UI & Theme**: Kotlin, Jetpack Compose, Material 3, dark YouTube-inspired UI (`#0F0F0F` background, `#212121` surface, `#FF0000` accent).
- **MVVM State Management**: Single `PlayerViewModel` (`AndroidViewModel`) exposing `StateFlow`s (`playerState`, `recentUrls`, `availableQualities`, `selectedQuality`, `activeVideoHeight`, `activeYouTubeVideoId`, `captionsEnabled`).
- **Dual-Engine Playback**:
  - **Direct streams (`.mp4`, `.m3u8`, `.mpd`)**: `androidx.media3` (`media3-exoplayer`, `media3-exoplayer-hls`, `media3-ui`, `media3-session`) with `useController = false`. Default test URL: `https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8`.
  - **YouTube URLs (`youtube.com/watch?v=`, `youtu.be/`, `/shorts/`, `/embed/`)**: `com.pierfrancescosoffritti.androidyoutubeplayer:core:13.1.0`, initialized manually (`enableAutomaticInitialization = false`) with `IFramePlayerOptions.Builder(context).controls(0).ccLoadPolicy(0).rel(0).ivLoadPolicy(3).build()`.
  - `positionPollingJob` polls `exoPlayer` every `250` ms only when `activeYouTubeVideoId.value == null`; YouTube pushes `onCurrentSecond` every `100` ms.
- **Unified Compose Gesture Layer & WebView Isolation**:
  - `YouTubePlayerView` has `isFocusable = false` and `isFocusableInTouchMode = false`, wrapped in a `FrameLayout` with `FOCUS_BLOCK_DESCENDANTS` and `dispatchTouchEvent = false` so its internal `WebView` cannot steal focus or swallow taps/swipes.
  - `YouTubePlayerControls` uses `pointerInput(Unit)` with `rememberUpdatedState` so position ticks never cancel gestures mid-flight.
  - Interactive controls (Play/Pause, PiP, CC, Settings gear, Fullscreen, `YouTubeScrubber`) sit above Layer 1 so they respond on the first click.
- **Controls & Seeking**:
  - Single-tap toggles overlay visibility; auto-hides after `3` seconds while playing (paused during scrubbing or when the Settings `ModalBottomSheet` is open).
  - Double-tap left/right thirds triggers text-only cumulative seeking (`-5s` / `+5s` → `±10s` → `±15s`, etc.) within a `650` ms chain window; `lastRewindSeconds` / `lastForwardSeconds` are preserved so the final total stays intact through fade-out.
  - Bottom controls have `16.dp` horizontal padding, `12.dp` (portrait) / `24.dp` (fullscreen) bottom padding + `navigationBarsPadding()` in fullscreen, and a `32.dp` scrubber hit target (`3.dp` track, `12.dp` thumb).
- **Floating PiP-Style Mini-Player**:
  - `EXPANDED` (top 16:9) ↔ `MINIMIZED` (floating rounded 16:9 card with `12.dp` corners, border, elevation, and bottom `3.dp` red progress bar).
  - Smooth spring-based minimize (`velocityThreshold = 400.dp/s`, `positionalThreshold = 0.35f`, `spring(NoBouncy, MediumLow)`), anchored to the user's remembered `resolvedMiniYPx`.
  - Zero-recomposition 2D dragging via `Animatable` (`miniAnimX`, `miniAnimY`) read only inside `.offset { ... }`, parent-space `grabOffset` tracking, and `VelocityTracker` momentum glide on release.
  - Two-finger GPU-scaled pinch-to-resize (`graphicsLayer`) allowing temporary overscroll past screen bounds and smooth spring-back capped at full screen width (`containerWidth`).
  - Single tap on mini-player expands to `EXPANDED` (swipe-up on mini-player removed).
  - Compact `22.dp` corner controls (**Play/Pause** top-left, **Close `X`** top-right) remain visible and clickable; only their translucent circular backdrop fades out after `3` seconds (reappearing briefly on minimize, drag, pinch, or Play/Pause tap).
  - Remembers last mini-player position and size (`miniPosXPx`, `miniPosYPx`, `miniPlayerWidthDp`) across subsequent minimizations.
- **Fullscreen & Android OS PiP**:
  - Fullscreen locks `SCREEN_ORIENTATION_SENSOR_LANDSCAPE`, hides system bars with `WindowInsetsControllerCompat` (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`), expands to `fillMaxSize()`, and intercepts Back (`BackHandler`).
  - OS PiP enabled via `android:supportsPictureInPicture="true"`, 16:9 `PictureInPictureParams`, `setAutoEnterEnabled` (API 31+), and `onUserLeaveHint()` fallback (API 26–30).
  - Playback pauses on **`ON_STOP`** (not `ON_PAUSE`) so swiping up to go Home keeps the video playing in PiP.
  - `youTubePlayerView.enableBackgroundPlayback(isInPipMode || playerState.isPlaying)` prevents `YouTubePlayerView` from self-pausing during PiP entry.
- **Persistence & UX**:
  - Recent URLs persisted locally via `SharedPreferences` (`video_player_prefs`, deduplicated, max `15`).
  - Top URL `OutlinedTextField` uses `TextFieldValue` + `MutableInteractionSource` + `pendingSelectAll` + `withFrameNanos` to select the full URL on focus/tap.
- **Build & CI**:
  - Removed hardcoded Windows `org.gradle.java.home` from `gradle.properties` (breaks Linux GitHub Actions runners).
  - Locally on Windows, build with `JAVA_HOME=C:\jdk17` (Gradle 8.9 / Kotlin compiler incompatible with Java 25 JBR).
  - Disabled `NullSafeMutableLiveData` lint check in `app/build.gradle.kts` to fix the AGP 8.7.3 + Lifecycle 2.8.7 `KaCallableMemberCall` `IncompatibleClassChangeError` in `:app:lintVitalAnalyzeRelease`.

---

## 2. Modified & Created Files

| File | Summary of Changes |
| --- | --- |
| `app/src/main/AndroidManifest.xml` | Added `android:supportsPictureInPicture="true"` on `.MainActivity`. |
| `app/build.gradle.kts` | Added `material-icons-extended`, `androidyoutubeplayer:core:13.1.0`, and `lint { disable += "NullSafeMutableLiveData" }`. |
| `gradle/libs.versions.toml` | Added `androidx-material-icons-extended`. |
| `gradle.properties` | Removed hardcoded `org.gradle.java.home=C\:\\jdk17`. |
| `.gitignore` | Updated for `*/build/`, `.kotlin/`, `.gradle/`, `.idea/`, `*.apk`, `*.aab`, `*.dex`, `Thumbs.db`. |
| `GEMINI.md` | Updated rules for dual-engine playback, WebView touch isolation, architecture, and build/CI hygiene. |
| `.agents/skills/video-player-dev/SKILL.md` | Created workspace skill documenting architecture ownership, gesture rules, and JDK 17 build/lint commands. |
| `app/src/main/java/com/videoplayer/app/MainActivity.kt` | Added `isInPipMode` state, 16:9 `PictureInPictureParams`, `setAutoEnterEnabled` (API 31+), `onUserLeaveHint()` fallback, and `enterPipMode()`. |
| `app/src/main/java/com/videoplayer/app/PlayerViewModel.kt` | Added `extractYouTubeVideoId`, `activeYouTubeVideoId`, dual-engine `play`/`pause`/`seekTo`/`setPlaybackSpeed`/`stop`, `VideoQualityOption` (`onTracksChanged` + `onYouTubePlaybackQualityChanged`), `captionsEnabled` + `toggleCaptions()`, `youTubeCaptionsApplier`, `SharedPreferences` recent URLs, and `250` ms ExoPlayer polling. |
| `app/src/main/java/com/videoplayer/app/MainScreen.kt` | Implemented floating pinch-resizable 2D-draggable mini-player with smooth spring transitions and remembered placement, `UrlInputCard` full-URL select-on-tap, `RecentUrlRow` feed, fullscreen + PiP immersive layout, `ON_STOP` pause handling, `FrameLayout` touch/focus block around `YouTubePlayerView`, `applyYouTubeCaptions` live JS toggle, and `IFramePlayerOptions` (`.rel(0)`, `.ivLoadPolicy(3)`). |
| `app/src/main/java/com/videoplayer/app/YouTubePlayerControls.kt` | Built unified gesture layer (`pointerInput(Unit)`), 3s auto-hide, text-only cumulative `±5s` double-tap seek (with fade-out fix), top-right PiP / CC / Settings buttons, Settings `ModalBottomSheet` (Quality, Speed, Video Fit), and lifted bottom controls with `32.dp` scrubber hit target. |

*(Git index also had `597` staged `D app/build/...` deletions from untracking previously committed build outputs.)*

---

## 3. Remaining Bugs & Known Limitations

1. **YouTube manual quality selection**: `androidyoutubeplayer:core:13.1.0` exposes no `setPlaybackQuality` or `getAvailableQualityLevels` API (and YouTube's IFrame API deprecated manual quality override). Only live read-only ABR reporting (`Auto (720p)` / `Auto (1080p)`) is shown.
2. **YouTube CC / subtitles reliability**: `applyYouTubeCaptions` relies on undocumented internal IFrame methods (`loadModule('captions')`, `unloadModule('captions')`, `setOption('captions', 'track', ...)`) via `WebView.evaluateJavascript`. It avoids reloading, though YouTube may ignore or change these internals on some videos or future IFrame updates.
3. **YouTube built-in metadata overlay**: The video title, "More videos" shelf, and native pause icon are rendered inside YouTube's cross-origin `<iframe>` and cannot be completely removed (only minimized via `.rel(0)` and `.ivLoadPolicy(3)`).
4. **Deprecation warning in `MainScreen.kt`**: `AnchoredDraggableState` constructor is deprecated in the current Compose Foundation version (recommends migrating thresholds/specs to `AnchoredDraggableDefaults.flingBehavior(...)`).
5. **Unverified workspace path**: Could not inspect live `git status` at the end because `c:\Users\vhars\Desktop\Nvidia-nemotron-3-ultra-550b-a55b\VideoPlayer-fromURL` was missing on disk.

---

## 4. Next Steps

1. **Confirm repo path & copy handoff**: Place this file at `.agents/handoff.md` in the current project root, verify `git status`, and commit the staged `app/build/` removals + source changes if not already committed.
2. **Manual device testing**: Verify on a physical device:
   - YouTube CC toggle (default off → on → off without reload) on videos with standard and auto-generated captions.
   - Smoothness of swipe-down minimize, 2D drag + momentum glide, pinch overscroll/spring-back up to full width, and remembered placement across re-minimizations.
   - Swipe-up to Home keeps both ExoPlayer and YouTube playing in OS PiP, and closing PiP pauses playback on `ON_STOP`.
3. **Migrate `AnchoredDraggableState` deprecation**: Move `positionalThreshold`, `velocityThreshold`, `snapAnimationSpec`, and `decayAnimationSpec` to `AnchoredDraggableDefaults.flingBehavior(...)` to eliminate the compiler warning.
4. **CI release verification**: Push to `main` and confirm `.github/workflows/android-release.yml` passes `:app:lintVitalAnalyzeRelease` and `assembleRelease`.
5. **Optional enhancements**: Add Play/Pause `RemoteAction` controls inside the OS PiP window, and add a "Clear / Remove" action for individual Recent URLs.
