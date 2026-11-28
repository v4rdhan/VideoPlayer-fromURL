# VideoPlayer

An Android video player app built with Kotlin, Jetpack Compose, Material 3, and AndroidX Media3 (`ExoPlayer`). It features a YouTube-inspired dark UI (`#0F0F0F` background) and plays video streams from a URL, including HLS (`.m3u8`) streams.

## Features

- **Play from URL**: Enter any video stream URL (defaults to `https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8`).
- **YouTube-style Dark UI**: Built with Jetpack Compose and Material 3 using a dark `#0F0F0F` theme.
- **Custom Player Controls**: Play/pause, seek bar with buffered progress, playback speed control, aspect ratio resize modes, and fullscreen landscape toggle.
- **Lifecycle-aware Playback**: Automatically pauses playback when the app moves to the background.
- **MVVM Architecture**: State managed via `PlayerViewModel` and Kotlin `StateFlow`.

## Tech Stack

- **Language**: Kotlin (JVM target 11)
- **UI**: Jetpack Compose, Material 3, Material Icons Extended
- **Media Playback**: `androidx.media3` (`media3-exoplayer`, `media3-exoplayer-hls`, `media3-ui`, `media3-session`)
- **Architecture**: MVVM (`AndroidViewModel` + `StateFlow`)
- **SDK**: `minSdk 24`, `compileSdk 35`, `targetSdk 35`

## Project Structure

```text
app/src/main/java/com/videoplayer/app/
├── MainActivity.kt          # App entry point
├── MainScreen.kt            # Main Compose screen, URL input, fullscreen & lifecycle handling
├── PlayerViewModel.kt       # ExoPlayer instance and StateFlow-backed PlayerState
├── YouTubePlayerControls.kt # Custom player overlay controls
└── ui/theme/                # Material 3 theme and typography
```

## Getting Started

1. Open the project in Android Studio (or build from the command line).
2. Build a debug APK using the Gradle wrapper:

   ```bash
   ./gradlew assembleDebug
   ```

   On Windows:

   ```powershell
   .\gradlew.bat assembleDebug
   ```

3. Run the app on an Android emulator or physical device (API 24+).
