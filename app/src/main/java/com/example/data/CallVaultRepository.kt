package com.example.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs

class CallVaultRepository(
    private val context: Context,
    private val recordingDao: CallRecordingDao,
    private val ruleDao: ExclusionRuleDao
) {
    val recordingsDir: File
        get() = File(context.filesDir, "recordings").apply { if (!exists()) mkdirs() }

    val allRecordings: Flow<List<CallRecordingEntity>> = recordingDao.observeAllRecordings()
    val allRules: Flow<List<ExclusionRuleEntity>> = ruleDao.observeAllRules()

    fun createNewRecordingFile(extension: String): File {
        val safeExt = extension.trimStart('.').lowercase(Locale.US).ifBlank { "m4a" }
        val fileName = "call_${System.currentTimeMillis()}.$safeExt"
        return File(recordingsDir, fileName)
    }

    suspend fun insertRecording(recording: CallRecordingEntity): Long =
        recordingDao.insertRecording(recording)

    suspend fun setStarred(id: Long, starred: Boolean) =
        recordingDao.setStarred(id, starred)

    suspend fun updateNotes(id: Long, notes: String) =
        recordingDao.updateNotes(id, notes)

    suspend fun updateMetadata(id: Long, title: String, phoneNumber: String, category: String) =
        recordingDao.updateMetadata(id, title, phoneNumber, category)

    suspend fun updateCategory(id: Long, category: String) =
        recordingDao.updateCategory(id, category)

    suspend fun deleteRecording(recording: CallRecordingEntity) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(recording.filePath)
            if (file.exists()) file.delete()
        }
        recordingDao.deleteById(recording.id)
    }

    suspend fun deleteAllRecordings() = withContext(Dispatchers.IO) {
        val all = recordingDao.getAllRecordingsOnce()
        all.forEach { rec ->
            runCatching {
                val file = File(rec.filePath)
                if (file.exists()) file.delete()
            }
        }
        // Clean up any leftover files in recordingsDir
        recordingsDir.listFiles()?.forEach { file -> runCatching { file.delete() } }
        recordingDao.deleteAll()
    }

    suspend fun cleanupOlderThanDays(days: Int): Int = withContext(Dispatchers.IO) {
        if (days <= 0) return@withContext 0
        val cutoff = System.currentTimeMillis() - days.toLong() * 24L * 60L * 60L * 1000L
        val expired = recordingDao.getRecordingsOlderThan(cutoff)
        expired.forEach { rec ->
            runCatching {
                val file = File(rec.filePath)
                if (file.exists()) file.delete()
            }
            recordingDao.deleteById(rec.id)
        }
        expired.size
    }

    suspend fun addRule(phoneNumber: String, displayName: String, mode: RuleMode): Long {
        val normalized = Formatters.normalizePhoneNumber(phoneNumber)
        return ruleDao.insertRule(
            ExclusionRuleEntity(
                phoneNumber = phoneNumber.trim(),
                normalizedNumber = normalized,
                displayName = displayName.trim(),
                mode = mode.name
            )
        )
    }

    suspend fun deleteRule(id: Long) = ruleDao.deleteRuleById(id)

    suspend fun shouldAutoRecordCall(
        settings: RecorderSettings,
        phoneNumber: String,
        isOutgoing: Boolean
    ): Boolean {
        if (!settings.autoRecordEnabled) return false
        if (isOutgoing && !settings.recordOutgoing) return false
        if (!isOutgoing && !settings.recordIncoming) return false

        val rules = ruleDao.getAllRulesOnce()
        return when (settings.recordMode) {
            RecordMode.ALL_CALLS -> true
            RecordMode.EXCLUDE_LIST -> {
                if (phoneNumber.isBlank()) true
                else rules.none {
                    it.parsedMode == RuleMode.EXCLUDE &&
                        Formatters.numbersMatch(it.phoneNumber, phoneNumber)
                }
            }
            RecordMode.ALLOW_LIST -> {
                if (phoneNumber.isBlank()) false
                else rules.any {
                    it.parsedMode == RuleMode.ALWAYS_RECORD &&
                        Formatters.numbersMatch(it.phoneNumber, phoneNumber)
                }
            }
        }
    }

    suspend fun importAudioFromUri(uri: Uri): Result<CallRecordingEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                var displayName = "Imported Audio"
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                }

                val ext = displayName.substringAfterLast('.', "m4a")
                    .lowercase(Locale.US)
                    .takeIf { it.length in 2..5 && it.all { c -> c.isLetterOrDigit() } }
                    ?: "m4a"

                val destFile = createNewRecordingFile(ext)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Unable to open selected audio file")

                if (!destFile.exists() || destFile.length() == 0L) {
                    destFile.delete()
                    error("Selected audio file is empty")
                }

                val retriever = MediaMetadataRetriever()
                var durationMs = 0L
                var sampleRate = 44100
                var bitrate = 128000
                try {
                    retriever.setDataSource(destFile.absolutePath)
                    durationMs = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    sampleRate = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                        ?.toIntOrNull() ?: 44100
                    bitrate = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                        ?.toIntOrNull() ?: 128000
                } finally {
                    runCatching { retriever.release() }
                }

                val title = displayName.substringBeforeLast('.').ifBlank { "Imported Audio" }
                val waveform = computeEnvelopeFromFile(destFile, 72)

                val entity = CallRecordingEntity(
                    title = title,
                    phoneNumber = "",
                    callType = CallType.IMPORTED.name,
                    filePath = destFile.absolutePath,
                    timestamp = System.currentTimeMillis(),
                    durationMs = durationMs,
                    fileSizeBytes = destFile.length(),
                    audioFormat = ext.uppercase(Locale.US),
                    sampleRate = sampleRate,
                    bitrate = bitrate,
                    waveformData = waveform,
                    category = "General"
                )
                val id = recordingDao.insertRecording(entity)
                entity.copy(id = id)
            }
        }

    suspend fun exportRecordingToUri(recording: CallRecordingEntity, targetUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val source = File(recording.filePath)
                if (!source.exists()) error("Audio file not found")
                context.contentResolver.openOutputStream(targetUri)?.use { output ->
                    FileInputStream(source).use { input ->
                        input.copyTo(output)
                    }
                } ?: error("Cannot write to destination")
                Unit
            }
        }

    fun getShareableUri(recording: CallRecordingEntity): Uri? {
        val file = File(recording.filePath)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }.getOrNull()
    }

    fun mimeTypeFor(recording: CallRecordingEntity): String {
        return when (recording.audioFormat.lowercase(Locale.US)) {
            "m4a", "mp4", "aac" -> "audio/mp4"
            "3gp", "amr" -> "audio/3gpp"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            else -> "audio/*"
        }
    }

    /**
     * Reads byte energy across file chunks to derive a deterministic visual envelope
     * when importing pre-recorded audio files.
     */
    private fun computeEnvelopeFromFile(file: File, barCount: Int): String {
        val size = file.length()
        if (size <= 0L) return ""
        val chunkSize = (size / barCount).coerceAtLeast(1L)
        val buffer = ByteArray(1024)
        val peaks = mutableListOf<Float>()
        runCatching {
            FileInputStream(file).use { fis ->
                var barIdx = 0
                while (barIdx < barCount) {
                    val toRead = minOf(buffer.size.toLong(), chunkSize).toInt()
                    val read = fis.read(buffer, 0, toRead)
                    if (read <= 0) break
                    var energy = 0.0
                    for (i in 0 until read) {
                        energy += abs(buffer[i].toInt())
                    }
                    val avg = (energy / read / 128.0).toFloat()
                    peaks.add(avg.coerceIn(0.10f, 1.0f))
                    val skipRemaining = chunkSize - read
                    if (skipRemaining > 0) {
                        fis.skip(skipRemaining)
                    }
                    barIdx++
                }
            }
        }
        if (peaks.isEmpty()) return ""
        val maxVal = peaks.maxOrNull()?.coerceAtLeast(0.1f) ?: 1f
        return peaks.joinToString(",") {
            String.format(Locale.US, "%.2f", (it / maxVal).coerceIn(0.12f, 1.0f))
        }
    }
}
