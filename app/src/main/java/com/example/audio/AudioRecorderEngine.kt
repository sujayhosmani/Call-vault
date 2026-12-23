package com.example.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.example.data.AudioQuality
import com.example.data.AudioSourceOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

data class CompletedRecording(
    val file: File,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val waveformData: String,
    val quality: AudioQuality
)

class AudioRecorderEngine(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var activeQuality: AudioQuality = AudioQuality.HIGH
    private var tickerJob: Job? = null

    private var accumulatedMs: Long = 0L
    private var segmentStartMs: Long = 0L
    private var isPaused: Boolean = false
    private val allAmplitudes = mutableListOf<Float>()

    var isActiveRecording: Boolean = false
        private set

    fun start(
        file: File,
        quality: AudioQuality,
        source: AudioSourceOption,
        onTick: (elapsedMs: Long, amplitude: Float, waveformTail: List<Float>) -> Unit
    ): Result<Unit> {
        stopSilently()
        return runCatching {
            val recorder = createMediaRecorder()
            try {
                recorder.setAudioSource(source.sourceInt)
            } catch (_: Exception) {
                // Fallback to standard MIC if requested source is rejected by OEM firmware
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            recorder.setOutputFormat(quality.outputFormat)
            recorder.setAudioEncoder(quality.audioEncoder)
            recorder.setAudioSamplingRate(quality.sampleRate)
            recorder.setAudioEncodingBitRate(quality.bitrate)
            recorder.setAudioChannels(1)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()

            mediaRecorder = recorder
            outputFile = file
            activeQuality = quality
            accumulatedMs = 0L
            segmentStartMs = System.currentTimeMillis()
            isPaused = false
            isActiveRecording = true
            allAmplitudes.clear()

            startTicker(onTick)
        }.onFailure {
            stopSilently()
            runCatching { file.delete() }
        }
    }

    private fun startTicker(
        onTick: (elapsedMs: Long, amplitude: Float, waveformTail: List<Float>) -> Unit
    ) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && isActiveRecording) {
                if (!isPaused) {
                    val elapsed = accumulatedMs + (System.currentTimeMillis() - segmentStartMs)
                    val rawAmp = runCatching { mediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    // Square-root compression makes conversational speech clearly visible on meters
                    val normalized = sqrt((rawAmp / 32767f).coerceIn(0f, 1f)).coerceIn(0.06f, 1f)
                    allAmplitudes.add(normalized)
                    val tail = allAmplitudes.takeLast(64)
                    onTick(elapsed, normalized, tail)
                }
                delay(100L)
            }
        }
    }

    fun pause(): Boolean {
        if (!isActiveRecording || isPaused) return false
        return runCatching {
            mediaRecorder?.pause()
            accumulatedMs += (System.currentTimeMillis() - segmentStartMs)
            isPaused = true
            true
        }.getOrDefault(false)
    }

    fun resume(): Boolean {
        if (!isActiveRecording || !isPaused) return false
        return runCatching {
            mediaRecorder?.resume()
            segmentStartMs = System.currentTimeMillis()
            isPaused = false
            true
        }.getOrDefault(false)
    }

    fun stopAndBuild(): CompletedRecording? {
        if (!isActiveRecording) return null
        val file = outputFile ?: return null
        val duration = if (isPaused) {
            accumulatedMs
        } else {
            accumulatedMs + (System.currentTimeMillis() - segmentStartMs)
        }
        val quality = activeQuality
        val waveform = downsampleWaveform(allAmplitudes, targetBars = 72)

        tickerJob?.cancel()
        tickerJob = null
        isActiveRecording = false
        isPaused = false

        val stoppedCleanly = runCatching {
            mediaRecorder?.stop()
        }.isSuccess

        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        outputFile = null

        if (!stoppedCleanly || !file.exists() || file.length() == 0L) {
            runCatching { file.delete() }
            return null
        }

        return CompletedRecording(
            file = file,
            durationMs = duration.coerceAtLeast(100L),
            fileSizeBytes = file.length(),
            waveformData = waveform,
            quality = quality
        )
    }

    fun discard() {
        val file = outputFile
        stopSilently()
        file?.let { runCatching { if (it.exists()) it.delete() } }
    }

    private fun stopSilently() {
        tickerJob?.cancel()
        tickerJob = null
        isActiveRecording = false
        isPaused = false
        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        outputFile = null
    }

    private fun createMediaRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    private fun downsampleWaveform(samples: List<Float>, targetBars: Int): String {
        if (samples.isEmpty()) return ""
        val bucketed = if (samples.size <= targetBars) {
            samples
        } else {
            List(targetBars) { idx ->
                val start = (idx.toFloat() / targetBars * samples.size).toInt()
                    .coerceIn(0, samples.lastIndex)
                val end = (((idx + 1).toFloat() / targetBars) * samples.size).toInt()
                    .coerceIn(start + 1, samples.size)
                var peak = 0f
                for (i in start until end) {
                    if (samples[i] > peak) peak = samples[i]
                }
                peak
            }
        }
        return bucketed.joinToString(",") {
            String.format(Locale.US, "%.2f", it.coerceIn(0.06f, 1.0f))
        }
    }
}
