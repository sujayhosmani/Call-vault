package com.example.data

import android.media.MediaRecorder

enum class CallType(val label: String) {
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MANUAL("Manual"),
    IMPORTED("Imported")
}

enum class RecordMode(val title: String, val description: String) {
    ALL_CALLS("All calls", "Automatically capture every incoming and outgoing call"),
    EXCLUDE_LIST("Except excluded", "Record all calls except numbers on your exclude list"),
    ALLOW_LIST("Only selected", "Only record numbers saved in your always-record list")
}

enum class RuleMode(val label: String) {
    EXCLUDE("Exclude"),
    ALWAYS_RECORD("Always record")
}

enum class AudioQuality(
    val title: String,
    val detail: String,
    val sampleRate: Int,
    val bitrate: Int,
    val extension: String,
    val outputFormat: Int,
    val audioEncoder: Int
) {
    HIGH(
        title = "High · AAC",
        detail = "44.1 kHz · 128 kbps (.m4a)",
        sampleRate = 44100,
        bitrate = 128000,
        extension = "m4a",
        outputFormat = MediaRecorder.OutputFormat.MPEG_4,
        audioEncoder = MediaRecorder.AudioEncoder.AAC
    ),
    STANDARD(
        title = "Standard · AAC",
        detail = "22.05 kHz · 64 kbps (.m4a)",
        sampleRate = 22050,
        bitrate = 64000,
        extension = "m4a",
        outputFormat = MediaRecorder.OutputFormat.MPEG_4,
        audioEncoder = MediaRecorder.AudioEncoder.AAC
    ),
    COMPACT(
        title = "Compact · AMR-NB",
        detail = "8 kHz · 12.2 kbps (.3gp)",
        sampleRate = 8000,
        bitrate = 12200,
        extension = "3gp",
        outputFormat = MediaRecorder.OutputFormat.THREE_GPP,
        audioEncoder = MediaRecorder.AudioEncoder.AMR_NB
    )
}

enum class AudioSourceOption(
    val title: String,
    val detail: String,
    val sourceInt: Int
) {
    VOICE_RECOGNITION(
        title = "Voice Recognition",
        detail = "Cleanest speech clarity on most Android devices",
        sourceInt = MediaRecorder.AudioSource.VOICE_RECOGNITION
    ),
    MIC(
        title = "Microphone",
        detail = "Standard mic capture; best with speakerphone",
        sourceInt = MediaRecorder.AudioSource.MIC
    ),
    VOICE_COMMUNICATION(
        title = "Voice Communication",
        detail = "Tuned for voice calls with echo cancellation",
        sourceInt = MediaRecorder.AudioSource.VOICE_COMMUNICATION
    )
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

enum class RecordingFilter(val label: String) {
    ALL("All"),
    STARRED("Starred"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MANUAL("Manual"),
    WORK("Work"),
    PERSONAL("Personal"),
    IMPORTANT("Important")
}

val RECORDING_CATEGORIES = listOf("General", "Work", "Personal", "Important", "Follow-up")

data class RecorderSettings(
    val autoRecordEnabled: Boolean = true,
    val recordMode: RecordMode = RecordMode.ALL_CALLS,
    val recordIncoming: Boolean = true,
    val recordOutgoing: Boolean = true,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val audioSource: AudioSourceOption = AudioSourceOption.VOICE_RECOGNITION,
    val startDelayMs: Int = 500,
    val minDurationSec: Int = 3,
    val autoDeleteDays: Int = 0,
    val showPostCallNotification: Boolean = true,
    val keepMonitoringInBackground: Boolean = true,
    val showCallOverlay: Boolean = true,
    val legalDisclosureAccepted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK
)

data class BackgroundStatus(
    val isMonitorRunning: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val canDrawOverlays: Boolean = false
)

data class ActiveRecordingState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val isPendingDelay: Boolean = false,
    val title: String = "",
    val phoneNumber: String = "",
    val callType: CallType = CallType.MANUAL,
    val elapsedMs: Long = 0L,
    val currentAmplitude: Float = 0f,
    val liveWaveform: List<Float> = emptyList(),
    val errorMessage: String? = null
)

data class PlaybackState(
    val activeRecordingId: Long? = null,
    val isPlaying: Boolean = false,
    val isPrepared: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f
)

data class PermissionStatus(
    val hasRecordAudio: Boolean = false,
    val hasPhoneState: Boolean = false,
    val hasNotifications: Boolean = true,
    val hasContacts: Boolean = false
) {
    val hasCorePermissions: Boolean
        get() = hasRecordAudio && hasPhoneState
}

sealed class RecordingListState {
    data object Loading : RecordingListState()
    data class Success(val recordings: List<CallRecordingEntity>) : RecordingListState()
    data class Error(val message: String) : RecordingListState()
}

enum class AppDestination {
    CALLS,
    RULES,
    SETTINGS
}
