package com.videoplayer.app

import android.app.Application
import android.content.Context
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

const val DEFAULT_VIDEO_URL = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
private const val PREFS_NAME = "video_player_prefs"
private const val KEY_RECENT_URLS = "recent_urls"
private const val URL_SEPARATOR = "\n"
private const val MAX_RECENT_URLS = 15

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

    fun loadVideo(url: String) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank()) return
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
            _activeYouTubeVideoId.value = youtubeId
            _playerState.update {
                it.copy(
                    videoUrl = trimmedUrl,
                    isPlaying = false,
                    isBuffering = true,
                    currentPosition = 0L,
                    duration = 0L,
                    bufferedPosition = 0L,
                    error = null,
                )
            }
            youTubePlayer?.loadVideo(youtubeId, 0f)
        } else {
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
            player.loadVideo(videoId, 0f)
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
            PlayerConstants.PlayerState.PAUSED,
            PlayerConstants.PlayerState.ENDED,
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
        _playerState.update { it.copy(currentPosition = (second * 1000L).toLong().coerceAtLeast(0L)) }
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

    fun play() {
        if (_activeYouTubeVideoId.value != null) {
            youTubePlayer?.play()
        } else {
            exoPlayer.play()
        }
    }

    fun pause() {
        if (_activeYouTubeVideoId.value != null) {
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
            youTubePlayer?.seekTo(positionMs / 1000f)
            _playerState.update { it.copy(currentPosition = positionMs.coerceAtLeast(0L)) }
        } else {
            exoPlayer.seekTo(positionMs)
        }
    }

    override fun onCleared() {
        super.onCleared()
        positionPollingJob?.cancel()
        exoPlayer.release()
    }
}
