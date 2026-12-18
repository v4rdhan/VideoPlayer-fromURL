---
name: video-player-dev
description: >-
  Workflow and verification runbook for developing, modifying, and building the
  VideoPlayer-fromURL Android app. Use this skill when adding player features,
  modifying YouTube/Media3 playback, adjusting Compose gestures or mini-player
  transitions, or troubleshooting Gradle/CI builds in this repository.
---

# VideoPlayer-fromURL Development Workflow

Use this runbook when making changes to the Android app or its build/CI setup.

## 1. Check Architecture & Ownership Before Editing

- **Playback state & track/engine switching**: `app/src/main/java/com/videoplayer/app/PlayerViewModel.kt`
  - Direct streams (`.mp4`, `.m3u8`, `.mpd`) route to `exoPlayer` (`androidx.media3`).
  - YouTube links (`extractYouTubeVideoId`) stop `exoPlayer` and route to `youTubePlayer` (`androidyoutubeplayer`).
  - `positionPollingJob` only polls `exoPlayer` when `activeYouTubeVideoId.value == null`.
- **Screen layout, mini-player & AndroidView hosts**: `app/src/main/java/com/videoplayer/app/MainScreen.kt`
  - `AnchoredDraggableState` manages `EXPANDED` (16:9) ↔ `MINIMIZED` (64dp bottom bar).
  - Minimized bar uses separate `pointerInput` on the thumbnail+title area (`-24.dp` swipe-up threshold) so Play/Pause and Close (`X`) buttons stay outside gesture interception.
  - `YouTubePlayerView` is wrapped in a touch-intercepting `FrameLayout` so its `WebView` never steals taps or vertical drags from Compose.
  - Top URL input uses `TextFieldValue` + `MutableInteractionSource` to select the full URL on focus or tap.
- **Overlay controls & settings sheet**: `app/src/main/java/com/videoplayer/app/YouTubePlayerControls.kt`
  - Layer 1 handles single-tap toggle (3s auto-hide while playing), double-tap `±5s` seek, and vertical swipe (`60.dp`) fullscreen toggle.
  - Layer 2 hosts Play/Pause, top-right Settings gear (`ModalBottomSheet` for Quality, Playback Speed, Video Fit), timestamp + fullscreen row, and `YouTubeScrubber` (32dp hit target).

## 2. Gesture & Pointer Rules

- Keep interactive controls (`IconButton`s, `YouTubeScrubber`) in a layer above or sibling to raw gesture detectors so they consume touch events before the background tap/swipe detector sees them.
- When changing `YouTubePlayerView` or `PlayerView` inside `AndroidView`, verify `useController = false` (Media3) and `controls(0)` (YouTube) remain set so native player UIs do not overlap `YouTubePlayerControls`.

## 3. Build & Lint Verification

On Windows, Gradle 8.9 requires JDK 17 (`C:\jdk17`) rather than Android Studio's Java 25 JBR:

```powershell
$env:JAVA_HOME = "C:\jdk17"
.\gradlew.bat assembleDebug
```

To verify the release lint check used by `.github/workflows/android-release.yml`:

```powershell
$env:JAVA_HOME = "C:\jdk17"
.\gradlew.bat :app:lintVitalAnalyzeRelease
```

## 4. Git & CI Hygiene

- Keep `gradle.properties` free of machine-specific `org.gradle.java.home` paths; CI uses `actions/setup-java@v4` (Temurin JDK 17).
- Ensure `.gitignore` continues ignoring `*/build/`, `.gradle/`, `.kotlin/`, `local.properties`, and `*.apk` / `*.keystore`.
