# Project Rules

Follow these strict rules for all Android app development in this project:

## Language & UI
- Use **Kotlin**, **Jetpack Compose**, and **Material 3**.
- Enforce **Dark Theme by default**, mimicking YouTube's dark UI (`#0F0F0F` background).

## Media Playback
- Strictly use **`androidx.media3`** (`media3-exoplayer`, `media3-ui`, `media3-session`) for direct video stream playback (`.mp4`, `.m3u8`, `.mpd`).
- **Never** use legacy `com.google.android.exoplayer2`.
- `com.pierfrancescosoffritti.androidyoutubeplayer:core` is allowed strictly for YouTube URLs (`youtube.com`, `youtu.be`, YouTube Shorts).

## Architecture
- Use **MVVM** architecture with `ViewModel` and `StateFlow`.

## Default Test Video Stream
- Always use `https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8` as the default test video stream URL.
