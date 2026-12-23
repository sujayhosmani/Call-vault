package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<RecorderSettings> = _settings.asStateFlow()

    fun current(): RecorderSettings = _settings.value

    private fun loadSettings(): RecorderSettings {
        val recordMode = runCatching {
            RecordMode.valueOf(prefs.getString(KEY_RECORD_MODE, RecordMode.ALL_CALLS.name)!!)
        }.getOrDefault(RecordMode.ALL_CALLS)

        val quality = runCatching {
            AudioQuality.valueOf(prefs.getString(KEY_AUDIO_QUALITY, AudioQuality.HIGH.name)!!)
        }.getOrDefault(AudioQuality.HIGH)

        val source = runCatching {
            AudioSourceOption.valueOf(
                prefs.getString(KEY_AUDIO_SOURCE, AudioSourceOption.VOICE_RECOGNITION.name)!!
            )
        }.getOrDefault(AudioSourceOption.VOICE_RECOGNITION)

        val theme = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name)!!)
        }.getOrDefault(ThemeMode.DARK)

        return RecorderSettings(
            autoRecordEnabled = prefs.getBoolean(KEY_AUTO_RECORD, true),
            recordMode = recordMode,
            recordIncoming = prefs.getBoolean(KEY_RECORD_INCOMING, true),
            recordOutgoing = prefs.getBoolean(KEY_RECORD_OUTGOING, true),
            audioQuality = quality,
            audioSource = source,
            startDelayMs = prefs.getInt(KEY_START_DELAY_MS, 500),
            minDurationSec = prefs.getInt(KEY_MIN_DURATION_SEC, 3),
            autoDeleteDays = prefs.getInt(KEY_AUTO_DELETE_DAYS, 0),
            showPostCallNotification = prefs.getBoolean(KEY_POST_CALL_NOTIF, true),
            keepMonitoringInBackground = prefs.getBoolean(KEY_KEEP_MONITOR, true),
            showCallOverlay = prefs.getBoolean(KEY_SHOW_CALL_OVERLAY, true),
            legalDisclosureAccepted = prefs.getBoolean(KEY_LEGAL_ACCEPTED, false),
            themeMode = theme
        )
    }

    private fun update(transform: (RecorderSettings) -> RecorderSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putBoolean(KEY_AUTO_RECORD, next.autoRecordEnabled)
            .putString(KEY_RECORD_MODE, next.recordMode.name)
            .putBoolean(KEY_RECORD_INCOMING, next.recordIncoming)
            .putBoolean(KEY_RECORD_OUTGOING, next.recordOutgoing)
            .putString(KEY_AUDIO_QUALITY, next.audioQuality.name)
            .putString(KEY_AUDIO_SOURCE, next.audioSource.name)
            .putInt(KEY_START_DELAY_MS, next.startDelayMs)
            .putInt(KEY_MIN_DURATION_SEC, next.minDurationSec)
            .putInt(KEY_AUTO_DELETE_DAYS, next.autoDeleteDays)
            .putBoolean(KEY_POST_CALL_NOTIF, next.showPostCallNotification)
            .putBoolean(KEY_KEEP_MONITOR, next.keepMonitoringInBackground)
            .putBoolean(KEY_SHOW_CALL_OVERLAY, next.showCallOverlay)
            .putBoolean(KEY_LEGAL_ACCEPTED, next.legalDisclosureAccepted)
            .putString(KEY_THEME_MODE, next.themeMode.name)
            .apply()
    }

    fun setAutoRecordEnabled(enabled: Boolean) = update { it.copy(autoRecordEnabled = enabled) }
    fun setRecordMode(mode: RecordMode) = update { it.copy(recordMode = mode) }
    fun setRecordIncoming(enabled: Boolean) = update { it.copy(recordIncoming = enabled) }
    fun setRecordOutgoing(enabled: Boolean) = update { it.copy(recordOutgoing = enabled) }
    fun setAudioQuality(quality: AudioQuality) = update { it.copy(audioQuality = quality) }
    fun setAudioSource(source: AudioSourceOption) = update { it.copy(audioSource = source) }
    fun setStartDelayMs(delayMs: Int) = update { it.copy(startDelayMs = delayMs) }
    fun setMinDurationSec(seconds: Int) = update { it.copy(minDurationSec = seconds) }
    fun setAutoDeleteDays(days: Int) = update { it.copy(autoDeleteDays = days) }
    fun setShowPostCallNotification(enabled: Boolean) =
        update { it.copy(showPostCallNotification = enabled) }
    fun setKeepMonitoringInBackground(enabled: Boolean) =
        update { it.copy(keepMonitoringInBackground = enabled) }
    fun setShowCallOverlay(enabled: Boolean) =
        update { it.copy(showCallOverlay = enabled) }
    fun setLegalDisclosureAccepted(accepted: Boolean) =
        update { it.copy(legalDisclosureAccepted = accepted) }
    fun setThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }

    // Durable call-state tracking survives process death between RINGING, OFFHOOK, and IDLE
    fun setCallRinging(number: String) {
        prefs.edit()
            .putBoolean(KEY_CALL_WAS_RINGING, true)
            .apply {
                if (number.isNotBlank()) putString(KEY_CALL_LAST_NUMBER, number)
            }
            .apply()
    }

    fun updateLastCallNumber(number: String) {
        if (number.isNotBlank()) {
            prefs.edit().putString(KEY_CALL_LAST_NUMBER, number).apply()
        }
    }

    fun getCallWasRinging(): Boolean = prefs.getBoolean(KEY_CALL_WAS_RINGING, false)
    fun getLastCallNumber(): String = prefs.getString(KEY_CALL_LAST_NUMBER, "").orEmpty()

    fun clearCallState() {
        prefs.edit()
            .putBoolean(KEY_CALL_WAS_RINGING, false)
            .putString(KEY_CALL_LAST_NUMBER, "")
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "callvault_settings"
        private const val KEY_AUTO_RECORD = "auto_record_enabled"
        private const val KEY_RECORD_MODE = "record_mode"
        private const val KEY_RECORD_INCOMING = "record_incoming"
        private const val KEY_RECORD_OUTGOING = "record_outgoing"
        private const val KEY_AUDIO_QUALITY = "audio_quality"
        private const val KEY_AUDIO_SOURCE = "audio_source"
        private const val KEY_START_DELAY_MS = "start_delay_ms"
        private const val KEY_MIN_DURATION_SEC = "min_duration_sec"
        private const val KEY_AUTO_DELETE_DAYS = "auto_delete_days"
        private const val KEY_POST_CALL_NOTIF = "post_call_notif"
        private const val KEY_KEEP_MONITOR = "keep_monitor_bg"
        private const val KEY_SHOW_CALL_OVERLAY = "show_call_overlay"
        private const val KEY_LEGAL_ACCEPTED = "legal_accepted"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_CALL_WAS_RINGING = "call_was_ringing"
        private const val KEY_CALL_LAST_NUMBER = "call_last_number"
    }
}
