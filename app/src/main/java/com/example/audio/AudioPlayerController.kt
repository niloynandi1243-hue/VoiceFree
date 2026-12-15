package com.example.audio

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackState(
    val activeClipId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

class AudioPlayerController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    fun togglePlay(clipId: Long, filePath: String, fallbackDurationMs: Long = 0L) {
        val current = _playbackState.value
        if (current.activeClipId == clipId && mediaPlayer != null) {
            if (current.isPlaying) {
                pause()
            } else {
                resume()
            }
            return
        }
        playNew(clipId, filePath, fallbackDurationMs)
    }

    fun playNew(clipId: Long, filePath: String, fallbackDurationMs: Long = 0L) {
        releasePlayer()
        try {
            val player = MediaPlayer().apply {
                setDataSource(filePath)
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val speed = _playbackState.value.playbackSpeed
                    if (speed != 1.0f) {
                        playbackParams = PlaybackParams().setSpeed(speed)
                    }
                }
                setOnCompletionListener {
                    stopProgressTicker()
                    _playbackState.value = _playbackState.value.copy(
                        isPlaying = false,
                        positionMs = 0L
                    )
                }
                start()
            }
            mediaPlayer = player
            val resolvedDuration = player.duration.toLong().takeIf { it > 0L } ?: fallbackDurationMs
            _playbackState.value = _playbackState.value.copy(
                activeClipId = clipId,
                isPlaying = true,
                positionMs = 0L,
                durationMs = resolvedDuration,
                errorMessage = null
            )
            startProgressTicker()
        } catch (e: Exception) {
            releasePlayer()
            _playbackState.value = _playbackState.value.copy(
                activeClipId = clipId,
                isPlaying = false,
                errorMessage = e.localizedMessage ?: "Unable to play audio clip."
            )
        }
    }

    fun pause() {
        val player = mediaPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        }
        stopProgressTicker()
        _playbackState.value = _playbackState.value.copy(
            isPlaying = false,
            positionMs = player.currentPosition.toLong()
        )
    }

    fun resume() {
        val player = mediaPlayer ?: return
        if (!player.isPlaying) {
            player.start()
            _playbackState.value = _playbackState.value.copy(isPlaying = true, errorMessage = null)
            startProgressTicker()
        }
    }

    fun seekToFraction(fraction: Float) {
        val player = mediaPlayer ?: return
        val duration = _playbackState.value.durationMs
        if (duration <= 0L) return
        val targetMs = (fraction.coerceIn(0f, 1f) * duration).toInt()
        player.seekTo(targetMs)
        _playbackState.value = _playbackState.value.copy(positionMs = targetMs.toLong())
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.75f, 1.75f)
        _playbackState.value = _playbackState.value.copy(playbackSpeed = clamped)
        val player = mediaPlayer
        if (player != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val wasPlaying = player.isPlaying
                player.playbackParams = PlaybackParams().setSpeed(clamped)
                if (!wasPlaying && player.isPlaying) {
                    player.pause()
                }
            } catch (_: Exception) {
            }
        }
    }

    fun stopIfPlayingClip(clipId: Long) {
        if (_playbackState.value.activeClipId == clipId) {
            stop()
        }
    }

    fun stop() {
        releasePlayer()
        _playbackState.value = PlaybackState(playbackSpeed = _playbackState.value.playbackSpeed)
    }

    private fun startProgressTicker() {
        stopProgressTicker()
        progressJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer
                if (player != null && player.isPlaying) {
                    _playbackState.value = _playbackState.value.copy(
                        positionMs = player.currentPosition.toLong(),
                        durationMs = player.duration.toLong().coerceAtLeast(_playbackState.value.durationMs)
                    )
                }
                delay(50L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun releasePlayer() {
        stopProgressTicker()
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun release() {
        releasePlayer()
    }
}
