package com.videoplayer.app

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

const val DEFAULT_VIDEO_URL = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
private const val PREFS_NAME = "video_player_prefs"
private const val KEY_RECENT_URLS = "recent_urls"
private const val KEY_WATCH_PROGRESS = "youtube_watch_progress"
private const val URL_SEPARATOR = "\n"
private const val MAX_RECENT_URLS = 15
private const val MAX_PROGRESS_ENTRIES = 200
private const val MIN_RESUME_POSITION_MS = 5_000L
private const val END_BUFFER_MS = 5_000L
private const val RESUME_SEEK_TOLERANCE_MS = 2_000L
private const val COMPLETED_FRACTION_THRESHOLD = 0.95f
internal const val MIN_DISPLAY_PROGRESS_FRACTION = 0.02f
private const val PROGRESS_SAVE_INTERVAL_MS = 5_000L

data class VideoMetadata(
    val title: String = "",
    val channel: String = "",
    val thumbnailUrl: String = "",
)

data class VideoProgress(
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long,
    val url: String = "",
    val title: String = "",
    val channel: String = "",
    val thumbnailUrl: String = "",
) {
    val fraction: Float
        get() = if (durationMs <= 0L) {
            0f
        } else {
            val raw = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            if (raw >= COMPLETED_FRACTION_THRESHOLD) 1f else raw
        }
}

private val YOUTUBE_ID_REGEX = Regex(
    "(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|embed/)|youtu\\.be/)([A-Za-z0-9_-]{11})"
)

fun extractYouTubeVideoId(url: String): String? {
    return YOUTUBE_ID_REGEX.find(url.trim())?.groupValues?.getOrNull(1)
}

fun buildCanonicalYouTubeUrl(url: String): String? {
    val trimmed = url.trim()
    val videoId = extractYouTubeVideoId(trimmed) ?: return null
    return if (trimmed.contains("/shorts/", ignoreCase = true)) {
        "https://www.youtube.com/shorts/$videoId"
    } else {
        "https://www.youtube.com/watch?v=$videoId"
    }
}

sealed interface VideoQualityOption {
    val label: String

    data object Auto : VideoQualityOption {
        override val label: String = "Auto"
    }

    data class Resolution(val height: Int) : VideoQualityOption {
        override val label: String = "${height}p"
    }
}

data class PlayerState(
    val videoUrl: String = DEFAULT_VIDEO_URL,
    val isPlaying: Boolean = false,
    val currentPosition: Long = 0L,
    val duration: Long = 0L,
    val bufferedPosition: Long = 0L,
    val isBuffering: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val error: String? = null,
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val _playerState = MutableStateFlow(PlayerState())
    val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _recentUrls = MutableStateFlow(loadRecentUrlsFromPrefs())
    val recentUrls: StateFlow<List<String>> = _recentUrls.asStateFlow()

    private val _watchProgress = MutableStateFlow(loadWatchProgressFromPrefs())
    val watchProgress: StateFlow<Map<String, VideoProgress>> = _watchProgress.asStateFlow()

    private val _availableQualities =
        MutableStateFlow<List<VideoQualityOption>>(listOf(VideoQualityOption.Auto))
    val availableQualities: StateFlow<List<VideoQualityOption>> = _availableQualities.asStateFlow()

    private val _selectedQuality = MutableStateFlow<VideoQualityOption>(VideoQualityOption.Auto)
    val selectedQuality: StateFlow<VideoQualityOption> = _selectedQuality.asStateFlow()

    private val _activeVideoHeight = MutableStateFlow<Int?>(null)
    val activeVideoHeight: StateFlow<Int?> = _activeVideoHeight.asStateFlow()

    private val _activeYouTubeVideoId = MutableStateFlow<String?>(null)
    val activeYouTubeVideoId: StateFlow<String?> = _activeYouTubeVideoId.asStateFlow()

    private val _captionsEnabled = MutableStateFlow(false)
    val captionsEnabled: StateFlow<Boolean> = _captionsEnabled.asStateFlow()

    private var youTubePlayer: YouTubePlayer? = null
    private var youTubeCaptionsApplier: ((Boolean) -> Unit)? = null
    private var pendingResumeVideoId: String? = null
    private var pendingResumeTargetMs: Long = 0L
    private var lastProgressPersistMs: Long = 0L

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(application).build().also { player ->
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playerState.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val isBuffering = playbackState == Player.STATE_BUFFERING
                val duration = player.duration.coerceAtLeast(0L)
                _playerState.update { it.copy(isBuffering = isBuffering, duration = duration) }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val heights = linkedSetOf<Int>()
                var selectedHeight: Int? = null

                for (group in tracks.groups) {
                    if (group.type == C.TRACK_TYPE_VIDEO) {
                        for (i in 0 until group.length) {
                            if (group.isTrackSupported(i)) {
                                val height = group.getTrackFormat(i).height
                                if (height > 0) {
                                    heights.add(height)
                                    if (group.isTrackSelected(i)) {
                                        selectedHeight = height
                                    }
                                }
                            }
                        }
                    }
                }

                _availableQualities.value = buildList {
                    add(VideoQualityOption.Auto)
                    heights.sortedDescending().forEach { add(VideoQualityOption.Resolution(it)) }
                }
                if (selectedHeight != null) {
                    _activeVideoHeight.value = selectedHeight
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0) {
                    _activeVideoHeight.value = videoSize.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _playerState.update { it.copy(error = error.message, isBuffering = false) }
            }
        })
    }

    private var positionPollingJob: Job? = null

    init {
        applyExoCaptionsPreference(false)
        startPositionPolling()
    }

    private fun startPositionPolling() {
        positionPollingJob?.cancel()
        positionPollingJob = viewModelScope.launch {
            while (isActive) {
                if (_activeYouTubeVideoId.value == null) {
                    _playerState.update {
                        it.copy(
                            currentPosition = exoPlayer.currentPosition.coerceAtLeast(0L),
                            bufferedPosition = exoPlayer.bufferedPosition.coerceAtLeast(0L),
                            duration = exoPlayer.duration.coerceAtLeast(0L),
                        )
                    }
                }
                delay(250L)
            }
        }
    }

    fun loadUrl(url: String) = loadVideo(url)

    fun loadVideo(url: String, metadata: VideoMetadata? = null) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank()) return
        // Flush outgoing YouTube video's progress before changing active ID / resetting position
        recordCurrentYouTubeProgress(force = true)
        saveRecentUrl(trimmedUrl)
        _availableQualities.value = listOf(VideoQualityOption.Auto)
        _activeVideoHeight.value = null
        _captionsEnabled.value = false
        selectQuality(VideoQualityOption.Auto)

        val youtubeId = extractYouTubeVideoId(trimmedUrl)
        if (youtubeId != null) {
            exoPlayer.pause()
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            recordVideoOpened(youtubeId, trimmedUrl, metadata)
            val resumeSeconds = getResumePositionSeconds(youtubeId)
            val resumeMs = (resumeSeconds * 1000L).toLong()
            val savedDurationMs = _watchProgress.value[youtubeId]?.durationMs ?: 0L
            if (resumeMs > 0L) {
                pendingResumeVideoId = youtubeId
                pendingResumeTargetMs = resumeMs
            } else {
                pendingResumeVideoId = null
                pendingResumeTargetMs = 0L
            }
            lastProgressPersistMs = SystemClock.elapsedRealtime()
            _activeYouTubeVideoId.value = youtubeId
            _playerState.update {
                it.copy(
                    videoUrl = trimmedUrl,
                    isPlaying = false,
                    isBuffering = true,
                    currentPosition = resumeMs,
                    duration = savedDurationMs,
                    bufferedPosition = 0L,
                    error = null,
                )
            }
            youTubePlayer?.loadVideo(youtubeId, resumeSeconds)
        } else {
            pendingResumeVideoId = null
            pendingResumeTargetMs = 0L
            _activeYouTubeVideoId.value = null
            youTubePlayer = null
            youTubeCaptionsApplier = null
            applyExoCaptionsPreference(false)
            _playerState.update { it.copy(videoUrl = trimmedUrl, error = null) }
            val mediaItem = MediaItem.fromUri(trimmedUrl)
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
    }

    fun attachYouTubePlayer(player: YouTubePlayer) {
        youTubePlayer = player
        _activeYouTubeVideoId.value?.let { videoId ->
            val resumeSeconds = getResumePositionSeconds(videoId)
            if (resumeSeconds > 0f) {
                pendingResumeVideoId = videoId
                pendingResumeTargetMs = (resumeSeconds * 1000L).toLong()
            } else {
                pendingResumeVideoId = null
                pendingResumeTargetMs = 0L
            }
            player.loadVideo(videoId, resumeSeconds)
        }
    }

    fun attachYouTubeCaptionsApplier(applier: ((Boolean) -> Unit)?) {
        youTubeCaptionsApplier = applier
    }

    fun onYouTubeApiChange() {
        youTubeCaptionsApplier?.invoke(_captionsEnabled.value)
    }

    fun onYouTubePlaybackQualityChanged(quality: PlayerConstants.PlaybackQuality) {
        val height = when (quality) {
            PlayerConstants.PlaybackQuality.SMALL -> 240
            PlayerConstants.PlaybackQuality.MEDIUM -> 360
            PlayerConstants.PlaybackQuality.LARGE -> 480
            PlayerConstants.PlaybackQuality.HD720 -> 720
            PlayerConstants.PlaybackQuality.HD1080 -> 1080
            PlayerConstants.PlaybackQuality.HIGH_RES -> 2160
            else -> null
        }
        if (height != null) {
            _activeVideoHeight.value = height
        }
    }

    fun toggleCaptions() {
        val next = !_captionsEnabled.value
        _captionsEnabled.value = next
        if (_activeYouTubeVideoId.value != null) {
            youTubeCaptionsApplier?.invoke(next)
        } else {
            applyExoCaptionsPreference(next)
        }
    }

    private fun applyExoCaptionsPreference(enabled: Boolean) {
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
            .build()
    }

    fun detachYouTubePlayer() {
        youTubePlayer = null
    }

    fun onYouTubeStateChanged(state: PlayerConstants.PlayerState) {
        when (state) {
            PlayerConstants.PlayerState.PLAYING -> {
                _playerState.update { it.copy(isPlaying = true, isBuffering = false) }
                youTubeCaptionsApplier?.invoke(_captionsEnabled.value)
            }
            PlayerConstants.PlayerState.PAUSED -> {
                _playerState.update { it.copy(isPlaying = false, isBuffering = false) }
                recordCurrentYouTubeProgress(force = true)
            }
            PlayerConstants.PlayerState.ENDED -> {
                _playerState.update { it.copy(isPlaying = false, isBuffering = false) }
                recordCurrentYouTubeProgress(force = true, markCompleted = true)
            }
            PlayerConstants.PlayerState.VIDEO_CUED,
            PlayerConstants.PlayerState.UNSTARTED -> {
                _playerState.update { it.copy(isPlaying = false, isBuffering = false) }
            }
            PlayerConstants.PlayerState.BUFFERING -> {
                _playerState.update { it.copy(isBuffering = true) }
            }
            else -> Unit
        }
    }

    fun onYouTubeCurrentSecond(second: Float) {
        val positionMs = (second * 1000L).toLong().coerceAtLeast(0L)
        val activeId = _activeYouTubeVideoId.value
        if (activeId != null && pendingResumeVideoId == activeId) {
            if (positionMs < pendingResumeTargetMs - RESUME_SEEK_TOLERANCE_MS) {
                // Ignore stale pre-seek 0s callback so we never wipe saved resume progress
                return
            }
            pendingResumeVideoId = null
            pendingResumeTargetMs = 0L
        }
        _playerState.update { it.copy(currentPosition = positionMs) }
        if (_playerState.value.isPlaying) {
            recordCurrentYouTubeProgress(force = false)
        }
    }

    fun onYouTubeVideoDuration(duration: Float) {
        _playerState.update { it.copy(duration = (duration * 1000L).toLong().coerceAtLeast(0L)) }
    }

    fun onYouTubeError(error: PlayerConstants.PlayerError) {
        _playerState.update { it.copy(error = "YouTube error: ${error.name}", isBuffering = false) }
    }

    fun selectQuality(option: VideoQualityOption) {
        _selectedQuality.value = option
        exoPlayer.trackSelectionParameters = when (option) {
            is VideoQualityOption.Auto -> {
                exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .clearVideoSizeConstraints()
                    .setForceHighestSupportedBitrate(false)
                    .build()
            }
            is VideoQualityOption.Resolution -> {
                exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setMaxVideoSize(Int.MAX_VALUE, option.height)
                    .setMinVideoSize(0, option.height)
                    .build()
            }
        }
    }

    fun clearError() {
        _playerState.update { it.copy(error = null) }
    }

    fun stop() {
        recordCurrentYouTubeProgress(force = true)
        pendingResumeVideoId = null
        pendingResumeTargetMs = 0L
        youTubePlayer?.pause()
        youTubePlayer = null
        youTubeCaptionsApplier = null
        _activeYouTubeVideoId.value = null
        _captionsEnabled.value = false
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _availableQualities.value = listOf(VideoQualityOption.Auto)
        _activeVideoHeight.value = null
        applyExoCaptionsPreference(false)
        selectQuality(VideoQualityOption.Auto)
        _playerState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                currentPosition = 0L,
                duration = 0L,
                bufferedPosition = 0L,
            )
        }
    }

    private fun loadRecentUrlsFromPrefs(): List<String> {
        val raw = prefs.getString(KEY_RECENT_URLS, null).orEmpty()
        return raw.split(URL_SEPARATOR)
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }

    private fun saveRecentUrl(url: String) {
        val updated = buildList {
            add(url)
            addAll(_recentUrls.value.filterNot { it == url })
        }.take(MAX_RECENT_URLS)
        _recentUrls.value = updated
        prefs.edit().putString(KEY_RECENT_URLS, updated.joinToString(URL_SEPARATOR)).apply()
    }

    fun removeWatchHistoryItem(videoId: String) {
        if (pendingResumeVideoId == videoId) {
            pendingResumeVideoId = null
            pendingResumeTargetMs = 0L
        }
        val currentMap = _watchProgress.value
        if (!currentMap.containsKey(videoId)) return
        val updated = currentMap - videoId
        _watchProgress.value = updated
        saveWatchProgressToPrefs(updated)
    }

    fun clearWatchHistory() {
        pendingResumeVideoId = null
        pendingResumeTargetMs = 0L
        _watchProgress.value = emptyMap()
        prefs.edit().remove(KEY_WATCH_PROGRESS).apply()
    }

    private fun recordVideoOpened(
        videoId: String,
        canonicalUrl: String,
        metadata: VideoMetadata?,
    ) {
        val currentMap = _watchProgress.value
        val existing = currentMap[videoId]
        val defaultThumb = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        val resolvedTitle = metadata?.title?.trim()?.takeIf { it.isNotBlank() }
            ?: existing?.title.orEmpty()
        val resolvedChannel = metadata?.channel?.trim()?.takeIf { it.isNotBlank() }
            ?: existing?.channel.orEmpty()
        val resolvedThumb = metadata?.thumbnailUrl?.trim()
            ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: existing?.thumbnailUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: defaultThumb

        val entry = VideoProgress(
            positionMs = existing?.positionMs ?: 0L,
            durationMs = existing?.durationMs ?: 0L,
            updatedAtMs = System.currentTimeMillis(),
            url = canonicalUrl,
            title = resolvedTitle,
            channel = resolvedChannel,
            thumbnailUrl = resolvedThumb,
        )
        val updated = trimProgressMap(currentMap + (videoId to entry))
        _watchProgress.value = updated
        saveWatchProgressToPrefs(updated)

        if (resolvedTitle.isBlank()) {
            fetchYouTubeMetadataInBackground(videoId)
        }
    }

    private fun fetchYouTubeMetadataInBackground(videoId: String) {
        viewModelScope.launch {
            val fetched = withContext(Dispatchers.IO) {
                runCatching {
                    val encoded = URLEncoder.encode(
                        "https://www.youtube.com/watch?v=$videoId",
                        Charsets.UTF_8.name(),
                    )
                    val connection = (URL("https://www.youtube.com/oembed?url=$encoded&format=json")
                        .openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5_000
                        readTimeout = 5_000
                        requestMethod = "GET"
                    }
                    try {
                        if (connection.responseCode !in 200..299) return@runCatching null
                        val body = connection.inputStream.bufferedReader().use { it.readText() }
                        val json = JSONObject(body)
                        VideoMetadata(
                            title = json.optString("title", "").trim(),
                            channel = json.optString("author_name", "").trim(),
                            thumbnailUrl = json.optString("thumbnail_url", "").trim(),
                        )
                    } finally {
                        connection.disconnect()
                    }
                }.getOrNull()
            } ?: return@launch

            if (fetched.title.isBlank() && fetched.channel.isBlank()) return@launch
            val currentMap = _watchProgress.value
            val existing = currentMap[videoId] ?: return@launch
            val updatedEntry = existing.copy(
                title = existing.title.ifBlank { fetched.title },
                channel = existing.channel.ifBlank { fetched.channel },
                thumbnailUrl = fetched.thumbnailUrl
                    .takeIf { it.startsWith("http://") || it.startsWith("https://") }
                    ?: existing.thumbnailUrl,
            )
            val updated = currentMap + (videoId to updatedEntry)
            _watchProgress.value = updated
            saveWatchProgressToPrefs(updated)
        }
    }

    private fun trimProgressMap(map: Map<String, VideoProgress>): Map<String, VideoProgress> {
        return if (map.size > MAX_PROGRESS_ENTRIES) {
            map.entries
                .sortedByDescending { it.value.updatedAtMs }
                .take(MAX_PROGRESS_ENTRIES)
                .associate { it.key to it.value }
        } else {
            map
        }
    }

    private fun getResumePositionSeconds(videoId: String): Float {
        val entry = _watchProgress.value[videoId] ?: return 0f
        if (entry.durationMs <= 0L) return 0f
        if (entry.positionMs < MIN_RESUME_POSITION_MS) return 0f
        if (entry.positionMs >= entry.durationMs - END_BUFFER_MS) return 0f
        if (entry.fraction >= COMPLETED_FRACTION_THRESHOLD) return 0f
        return entry.positionMs / 1000f
    }

    private fun recordCurrentYouTubeProgress(
        force: Boolean,
        markCompleted: Boolean = false,
        overridePositionMs: Long? = null,
    ) {
        val videoId = _activeYouTubeVideoId.value ?: return
        if (!markCompleted && overridePositionMs == null && pendingResumeVideoId == videoId) {
            return
        }
        val state = _playerState.value
        val durationMs = state.duration
        if (durationMs <= 0L) return

        val elapsedNow = SystemClock.elapsedRealtime()
        if (!force && !markCompleted && (elapsedNow - lastProgressPersistMs) < PROGRESS_SAVE_INTERVAL_MS) {
            return
        }

        val rawPositionMs = overridePositionMs ?: state.currentPosition
        val positionMs = if (markCompleted) {
            durationMs
        } else {
            rawPositionMs.coerceIn(0L, durationMs)
        }

        val currentMap = _watchProgress.value
        val existing = currentMap[videoId]
        val updatedMap = if (!markCompleted && positionMs < MIN_RESUME_POSITION_MS) {
            if (overridePositionMs != null && existing != null) {
                // User explicitly sought back near 0: keep the history item but reset its saved position
                currentMap + (
                    videoId to existing.copy(
                        positionMs = 0L,
                        durationMs = durationMs,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                )
            } else {
                return
            }
        } else {
            val defaultThumb = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            val entry = VideoProgress(
                positionMs = positionMs,
                durationMs = durationMs,
                updatedAtMs = System.currentTimeMillis(),
                url = existing?.url?.takeIf { it.isNotBlank() }
                    ?: "https://www.youtube.com/watch?v=$videoId",
                title = existing?.title.orEmpty(),
                channel = existing?.channel.orEmpty(),
                thumbnailUrl = existing?.thumbnailUrl?.takeIf { it.isNotBlank() } ?: defaultThumb,
            )
            trimProgressMap(currentMap + (videoId to entry))
        }

        lastProgressPersistMs = elapsedNow
        _watchProgress.value = updatedMap
        saveWatchProgressToPrefs(updatedMap)
    }

    private fun loadWatchProgressFromPrefs(): Map<String, VideoProgress> {
        val raw = prefs.getString(KEY_WATCH_PROGRESS, null).orEmpty()
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = linkedMapOf<String, VideoProgress>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val videoId = keys.next()
                val obj = root.optJSONObject(videoId) ?: continue
                val pos = obj.optLong("pos", 0L).coerceAtLeast(0L)
                val dur = obj.optLong("dur", 0L).coerceAtLeast(0L)
                val ts = obj.optLong("ts", 0L).coerceAtLeast(0L)
                val url = obj.optString("url", "")
                val title = obj.optString("title", "")
                val channel = obj.optString("channel", "")
                val thumb = obj.optString("thumb", "")
                if (dur > 0L || title.isNotBlank() || url.isNotBlank()) {
                    result[videoId] = VideoProgress(
                        positionMs = pos,
                        durationMs = dur,
                        updatedAtMs = ts,
                        url = url,
                        title = title,
                        channel = channel,
                        thumbnailUrl = thumb,
                    )
                }
            }
            result.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun saveWatchProgressToPrefs(progressMap: Map<String, VideoProgress>) {
        val root = JSONObject()
        progressMap.forEach { (videoId, entry) ->
            val obj = JSONObject()
                .put("pos", entry.positionMs)
                .put("dur", entry.durationMs)
                .put("ts", entry.updatedAtMs)
                .put("url", entry.url)
                .put("title", entry.title)
                .put("channel", entry.channel)
                .put("thumb", entry.thumbnailUrl)
            root.put(videoId, obj)
        }
        prefs.edit().putString(KEY_WATCH_PROGRESS, root.toString()).apply()
    }

    fun play() {
        if (_activeYouTubeVideoId.value != null) {
            youTubePlayer?.play()
        } else {
            exoPlayer.play()
        }
    }

    fun pause() {
        if (_activeYouTubeVideoId.value != null) {
            recordCurrentYouTubeProgress(force = true)
            youTubePlayer?.pause()
        } else {
            exoPlayer.pause()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        if (_activeYouTubeVideoId.value != null) {
            val rate = when (speed) {
                0.5f -> PlayerConstants.PlaybackRate.RATE_0_5
                0.75f -> PlayerConstants.PlaybackRate.RATE_0_75
                1.25f -> PlayerConstants.PlaybackRate.RATE_1_25
                1.5f -> PlayerConstants.PlaybackRate.RATE_1_5
                2.0f -> PlayerConstants.PlaybackRate.RATE_2
                else -> PlayerConstants.PlaybackRate.RATE_1
            }
            youTubePlayer?.setPlaybackRate(rate)
        } else {
            exoPlayer.setPlaybackSpeed(speed)
        }
        _playerState.update { it.copy(playbackSpeed = speed) }
    }

    fun seekTo(positionMs: Long) {
        if (_activeYouTubeVideoId.value != null) {
            val clamped = positionMs.coerceAtLeast(0L)
            pendingResumeVideoId = null
            pendingResumeTargetMs = 0L
            youTubePlayer?.seekTo(clamped / 1000f)
            _playerState.update { it.copy(currentPosition = clamped) }
            recordCurrentYouTubeProgress(force = true, overridePositionMs = clamped)
        } else {
            exoPlayer.seekTo(positionMs)
        }
    }

    override fun onCleared() {
        super.onCleared()
        recordCurrentYouTubeProgress(force = true)
        positionPollingJob?.cancel()
        exoPlayer.release()
    }
}
