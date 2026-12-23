package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "call_recordings")
data class CallRecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val phoneNumber: String = "",
    val callType: String = CallType.INCOMING.name,
    val filePath: String,
    val timestamp: Long = System.currentTimeMillis(),
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val audioFormat: String = "M4A",
    val sampleRate: Int = 44100,
    val bitrate: Int = 128000,
    val waveformData: String = "",
    val isStarred: Boolean = false,
    val notes: String = "",
    val category: String = "General"
) {
    val parsedCallType: CallType
        get() = runCatching { CallType.valueOf(callType) }.getOrDefault(CallType.MANUAL)

    fun parsedWaveform(targetBars: Int = 48): List<Float> {
        val raw = if (waveformData.isBlank()) {
            emptyList()
        } else {
            waveformData.split(",").mapNotNull { it.trim().toFloatOrNull()?.coerceIn(0.06f, 1f) }
        }
        if (raw.isEmpty()) {
            return List(targetBars) { 0.14f }
        }
        if (raw.size == targetBars) return raw
        return List(targetBars) { index ->
            val start = (index.toFloat() / targetBars * raw.size).toInt().coerceIn(0, raw.lastIndex)
            val end = (((index + 1).toFloat() / targetBars) * raw.size).toInt().coerceIn(start + 1, raw.size)
            var sum = 0f
            var count = 0
            for (i in start until end) {
                sum += raw[i]
                count++
            }
            if (count > 0) (sum / count).coerceIn(0.06f, 1f) else raw[start]
        }
    }
}
