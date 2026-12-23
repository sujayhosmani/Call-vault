package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Formatters {
    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatLiveTimer(durationMs: Long): String {
        val safeMs = durationMs.coerceAtLeast(0L)
        val minutes = (safeMs / 60000L)
        val seconds = (safeMs % 60000L) / 1000L
        val tenths = (safeMs % 1000L) / 100L
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }

    fun formatFileSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatTimeOfDay(timestampMs: Long): String {
        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        return fmt.format(Date(timestampMs))
    }

    fun formatFullDateTime(timestampMs: Long): String {
        val fmt = SimpleDateFormat("EEE, MMM d, yyyy · h:mm a", Locale.getDefault())
        return fmt.format(Date(timestampMs))
    }

    fun dateSectionLabel(timestampMs: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = timestampMs }
        return when {
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) -> "Today"

            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 -> "Yesterday"

            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) ->
                SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date(timestampMs))

            else ->
                SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestampMs))
        }
    }

    fun formatSampleRate(hz: Int): String {
        return if (hz >= 1000) {
            val khz = hz / 1000.0
            if (khz % 1.0 == 0.0) "${khz.toInt()} kHz"
            else String.format(Locale.US, "%.1f kHz", khz)
        } else {
            "$hz Hz"
        }
    }

    fun formatBitrate(bps: Int): String {
        val kbps = bps / 1000.0
        return if (kbps % 1.0 == 0.0) "${kbps.toInt()} kbps"
        else String.format(Locale.US, "%.1f kbps", kbps)
    }

    fun normalizePhoneNumber(raw: String): String {
        return raw.filter { it.isDigit() }
    }

    fun numbersMatch(a: String, b: String): Boolean {
        val na = normalizePhoneNumber(a)
        val nb = normalizePhoneNumber(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na == nb) return true
        val tailLen = minOf(na.length, nb.length).coerceAtMost(10)
        return tailLen >= 7 && na.takeLast(tailLen) == nb.takeLast(tailLen)
    }

    fun initialsFor(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.getDefault())
            else -> "${parts[0].first()}${parts[1].first()}".uppercase(Locale.getDefault())
        }
    }
}
