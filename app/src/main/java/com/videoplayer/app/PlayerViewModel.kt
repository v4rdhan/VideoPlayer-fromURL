package com.videoplayer.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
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
        _playerState.update { it.copy(videoUrl = trimmedUrl, error = null) }
        val mediaItem = MediaItem.fromUri(trimmedUrl)
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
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
