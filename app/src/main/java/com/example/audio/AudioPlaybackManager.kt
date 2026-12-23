package com.example.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import com.example.data.CallRecordingEntity
import com.example.data.PlaybackState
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
import java.io.File

class AudioPlaybackManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var playbackSpeed: Float = 1.0f

    fun togglePlayPause(recording: CallRecordingEntity) {
        val current = _state.value
        if (current.activeRecordingId == recording.id && current.isPrepared) {
            if (current.isPlaying) pause() else resume()
            return
        }
        playRecording(recording)
    }

    fun playRecording(recording: CallRecordingEntity): Boolean {
        val file = File(recording.filePath)
        if (!file.exists()) {
            stop()
            return false
        }

        releasePlayer()
        return runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        positionMs = _state.value.durationMs
                    )
                }
            }
            applySpeedTo(player, playbackSpeed)
            player.start()
            mediaPlayer = player

            _state.value = PlaybackState(
                activeRecordingId = recording.id,
                isPlaying = true,
                isPrepared = true,
                positionMs = 0L,
                durationMs = player.duration.toLong().coerceAtLeast(recording.durationMs),
                speed = playbackSpeed
            )
            startProgressTicker()
            true
        }.getOrElse {
            stop()
            false
        }
    }

    fun pause() {
        val player = mediaPlayer ?: return
        runCatching {
            if (player.isPlaying) player.pause()
        }
        progressJob?.cancel()
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun resume() {
        val player = mediaPlayer ?: return
        runCatching {
            val current = _state.value
            if (current.durationMs > 0 && current.positionMs >= current.durationMs - 150L) {
                player.seekTo(0)
            }
            applySpeedTo(player, playbackSpeed)
            player.start()
            _state.value = _state.value.copy(isPlaying = true)
            startProgressTicker()
        }
    }

    fun seekToFraction(fraction: Float) {
        val current = _state.value
        val targetMs = (fraction.coerceIn(0f, 1f) * current.durationMs).toLong()
        seekTo(targetMs)
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        runCatching {
            player.seekTo(clamped.toInt())
            _state.value = _state.value.copy(positionMs = clamped)
        }
    }

    fun skipBy(deltaMs: Long) {
        val target = _state.value.positionMs + deltaMs
        seekTo(target)
    }

    fun cycleSpeed(): Float {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val currentIndex = speeds.indexOfFirst { it == playbackSpeed }
        val next = speeds[(currentIndex + 1) % speeds.size]
        playbackSpeed = next
        mediaPlayer?.let { player ->
            if (_state.value.isPlaying) {
                applySpeedTo(player, next)
            }
        }
        _state.value = _state.value.copy(speed = next)
        return next
    }

    private fun applySpeedTo(player: MediaPlayer, speed: Float) {
        runCatching {
            val params = PlaybackParams().setSpeed(speed)
            player.playbackParams = params
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                val playing = runCatching { player.isPlaying }.getOrDefault(false)
                if (!playing) break
                val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                _state.value = _state.value.copy(positionMs = pos)
                delay(50L)
            }
        }
    }

    fun stop() {
        releasePlayer()
        _state.value = PlaybackState(speed = playbackSpeed)
    }

    private fun releasePlayer() {
        progressJob?.cancel()
        progressJob = null
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
        mediaPlayer = null
    }
}
