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
        startPositionPolling()
    }

    private fun startPositionPolling() {
        positionPollingJob?.cancel()
        positionPollingJob = viewModelScope.launch {
            while (isActive) {
                _playerState.update {
                    it.copy(
                        currentPosition = exoPlayer.currentPosition.coerceAtLeast(0L),
                        bufferedPosition = exoPlayer.bufferedPosition.coerceAtLeast(0L),
                        duration = exoPlayer.duration.coerceAtLeast(0L),
                    )
                }
                delay(500L)
            }
        }
    }

    fun loadVideo(url: String) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank()) return
        saveRecentUrl(trimmedUrl)
        _availableQualities.value = listOf(VideoQualityOption.Auto)
        _activeVideoHeight.value = null
        selectQuality(VideoQualityOption.Auto)
        _playerState.update { it.copy(videoUrl = trimmedUrl, error = null) }
        val mediaItem = MediaItem.fromUri(trimmedUrl)
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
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

    fun stop() {
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _availableQualities.value = listOf(VideoQualityOption.Auto)
        _activeVideoHeight.value = null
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
        exoPlayer.play()
    }

    fun pause() {
        exoPlayer.pause()
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer.setPlaybackSpeed(speed)
        _playerState.update { it.copy(playbackSpeed = speed) }
    }

    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
    }

    override fun onCleared() {
        super.onCleared()
        positionPollingJob?.cancel()
        exoPlayer.release()
    }
}
