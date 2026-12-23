package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.CallVaultApp
import com.example.MainActivity
import com.example.R
import com.example.audio.AudioRecorderEngine
import com.example.data.ActiveRecordingState
import com.example.data.CallRecordingEntity
import com.example.data.CallType
import com.example.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

class CallRecordingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var recorderEngine: AudioRecorderEngine
    private var startDelayJob: Job? = null
    private var lastNotificationSec: Long = -1L

    private var activeTitle: String = "Call Recording"
    private var activePhone: String = ""
    private var activeCallType: CallType = CallType.MANUAL
    private var isAutoTriggered: Boolean = false

    override fun onCreate() {
        super.onCreate()
        recorderEngine = AudioRecorderEngine(applicationContext)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Call Recording" }
                val phone = intent.getStringExtra(EXTRA_PHONE).orEmpty()
                val typeName = intent.getStringExtra(EXTRA_CALL_TYPE) ?: CallType.MANUAL.name
                val callType = runCatching { CallType.valueOf(typeName) }.getOrDefault(CallType.MANUAL)
                val isAuto = intent.getBooleanExtra(EXTRA_IS_AUTO, false)
                handleStart(title, phone, callType, isAuto)
            }
            ACTION_PAUSE -> handlePause()
            ACTION_RESUME -> handleResume()
            ACTION_STOP -> handleStop(discard = false)
            ACTION_DISCARD -> handleStop(discard = true)
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun handleStart(title: String, phone: String, callType: CallType, isAuto: Boolean) {
        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _activeState.value = ActiveRecordingState(
                errorMessage = "Microphone permission is required to record audio."
            )
            stopSelf()
            return
        }

        if (recorderEngine.isActiveRecording || startDelayJob?.isActive == true) {
            return
        }

        activeTitle = title
        activePhone = phone
        activeCallType = callType
        isAutoTriggered = isAuto
        lastNotificationSec = -1L

        val startError = runCatching {
            val notification = buildRecordingNotification(
                title = activeTitle,
                elapsedText = "00:00",
                isPaused = false
            )
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIF_ID_RECORDING, notification, fgsType)
        }.exceptionOrNull()

        if (startError != null) {
            if (isAuto) {
                postRecordPromptNotification(this, activeTitle, activePhone, activeCallType)
            } else {
                _activeState.value = ActiveRecordingState(
                    errorMessage = "Unable to start foreground recording service."
                )
            }
            stopSelf()
            return
        }

        cancelPromptNotification(this)

        val app = application as CallVaultApp
        val settings = app.settingsRepository.current()
        val delayMs = if (isAuto) settings.startDelayMs.toLong() else 0L

        startDelayJob = serviceScope.launch {
            if (delayMs > 0L) {
                _activeState.value = ActiveRecordingState(
                    isRecording = false,
                    isPendingDelay = true,
                    title = activeTitle,
                    phoneNumber = activePhone,
                    callType = activeCallType
                )
                delay(delayMs)
            }

            val targetFile = app.repository.createNewRecordingFile(settings.audioQuality.extension)
            val result = recorderEngine.start(
                file = targetFile,
                quality = settings.audioQuality,
                source = settings.audioSource
            ) { elapsedMs, amp, tail ->
                _activeState.value = ActiveRecordingState(
                    isRecording = true,
                    isPaused = false,
                    isPendingDelay = false,
                    title = activeTitle,
                    phoneNumber = activePhone,
                    callType = activeCallType,
                    elapsedMs = elapsedMs,
                    currentAmplitude = amp,
                    liveWaveform = tail
                )
                val sec = elapsedMs / 1000L
                if (sec != lastNotificationSec) {
                    lastNotificationSec = sec
                    updateNotification(
                        title = activeTitle,
                        elapsedText = Formatters.formatDuration(elapsedMs),
                        isPaused = false
                    )
                }
            }

            result.onSuccess {
                _activeState.value = ActiveRecordingState(
                    isRecording = true,
                    isPaused = false,
                    isPendingDelay = false,
                    title = activeTitle,
                    phoneNumber = activePhone,
                    callType = activeCallType
                )
            }.onFailure { err ->
                _activeState.value = ActiveRecordingState(
                    errorMessage = err.localizedMessage ?: "Failed to start microphone recorder."
                )
                stopForegroundCleanly()
                stopSelf()
            }
        }
    }

    private fun handlePause() {
        if (recorderEngine.pause()) {
            val prev = _activeState.value
            _activeState.value = prev.copy(isPaused = true, currentAmplitude = 0.05f)
            updateNotification(
                title = activeTitle,
                elapsedText = Formatters.formatDuration(prev.elapsedMs),
                isPaused = true
            )
        }
    }

    private fun handleResume() {
        if (recorderEngine.resume()) {
            val prev = _activeState.value
            _activeState.value = prev.copy(isPaused = false)
            updateNotification(
                title = activeTitle,
                elapsedText = Formatters.formatDuration(prev.elapsedMs),
                isPaused = false
            )
        }
    }

    private fun handleStop(discard: Boolean) {
        startDelayJob?.cancel()
        startDelayJob = null

        if (discard) {
            recorderEngine.discard()
            _activeState.value = ActiveRecordingState()
            stopForegroundCleanly()
            stopSelf()
            return
        }

        val completed = recorderEngine.stopAndBuild()
        _activeState.value = ActiveRecordingState()
        stopForegroundCleanly()

        if (completed == null) {
            stopSelf()
            return
        }

        val app = application as CallVaultApp
        val settings = app.settingsRepository.current()
        val minMs = if (isAutoTriggered) settings.minDurationSec * 1000L else 0L

        if (minMs > 0L && completed.durationMs < minMs) {
            runCatching { completed.file.delete() }
            stopSelf()
            return
        }

        val entity = CallRecordingEntity(
            title = activeTitle,
            phoneNumber = activePhone,
            callType = activeCallType.name,
            filePath = completed.file.absolutePath,
            timestamp = System.currentTimeMillis(),
            durationMs = completed.durationMs,
            fileSizeBytes = completed.fileSizeBytes,
            audioFormat = completed.quality.extension.uppercase(Locale.US),
            sampleRate = completed.quality.sampleRate,
            bitrate = completed.quality.bitrate,
            waveformData = completed.waveformData,
            category = "General"
        )

        val notifySaved = isAutoTriggered && settings.showPostCallNotification
        val savedTitle = activeTitle
        val savedDuration = completed.durationMs

        app.applicationScope.launch {
            val insertedId = app.repository.insertRecording(entity)
            if (notifySaved) {
                postSavedNotification(insertedId.toInt(), savedTitle, savedDuration)
            }
            if (settings.autoDeleteDays > 0) {
                app.repository.cleanupOlderThanDays(settings.autoDeleteDays)
            }
        }
        stopSelf()
    }

    private fun buildRecordingNotification(
        title: String,
        elapsedText: String,
        isPaused: Boolean
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 100, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, CallRecordingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 101, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseResumeIntent = Intent(this, CallRecordingService::class.java).apply {
            action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
        }
        val pauseResumePending = PendingIntent.getService(
            this, 102, pauseResumeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusLabel = if (isPaused) {
            getString(R.string.notif_recording_paused)
        } else {
            getString(R.string.notif_recording_title)
        }

        return NotificationCompat.Builder(this, CallVaultApp.CHANNEL_RECORDING)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("$statusLabel · $elapsedText")
            .setContentText(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(
                0,
                getString(if (isPaused) R.string.notif_action_resume else R.string.notif_action_pause),
                pauseResumePending
            )
            .addAction(0, getString(R.string.notif_action_stop), stopPending)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(title: String, elapsedText: String, isPaused: Boolean) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIF_ID_RECORDING, buildRecordingNotification(title, elapsedText, isPaused))
    }

    private fun postSavedNotification(notifKey: Int, title: String, durationMs: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 200 + (notifKey % 1000), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CallVaultApp.CHANNEL_SAVED)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.notif_saved_title))
            .setContentText("$title · ${Formatters.formatDuration(durationMs)}")
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIF_ID_SAVED_BASE + (notifKey % 1000), notification)
    }

    private fun stopForegroundCleanly() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    override fun onDestroy() {
        startDelayJob?.cancel()
        if (recorderEngine.isActiveRecording) {
            recorderEngine.discard()
            _activeState.value = ActiveRecordingState()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.action.RECORD_START"
        const val ACTION_PAUSE = "com.example.action.RECORD_PAUSE"
        const val ACTION_RESUME = "com.example.action.RECORD_RESUME"
        const val ACTION_STOP = "com.example.action.RECORD_STOP"
        const val ACTION_DISCARD = "com.example.action.RECORD_DISCARD"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_PHONE = "extra_phone"
        const val EXTRA_CALL_TYPE = "extra_call_type"
        const val EXTRA_IS_AUTO = "extra_is_auto"

        private const val NOTIF_ID_RECORDING = 4101
        private const val NOTIF_ID_PROMPT = 4102
        private const val NOTIF_ID_SAVED_BASE = 5000

        private val _activeState = MutableStateFlow(ActiveRecordingState())
        val activeState: StateFlow<ActiveRecordingState> = _activeState.asStateFlow()

        fun clearError() {
            if (_activeState.value.errorMessage != null) {
                _activeState.value = _activeState.value.copy(errorMessage = null)
            }
        }

        fun postRecordPromptNotification(
            context: Context,
            title: String,
            phoneNumber: String,
            callType: CallType
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val recordIntent = Intent(context, CallRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_PHONE, phoneNumber)
                putExtra(EXTRA_CALL_TYPE, callType.name)
                putExtra(EXTRA_IS_AUTO, true)
            }
            val recordPending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(
                    context, 401, recordIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                PendingIntent.getService(
                    context, 401, recordIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_AUTO_START_RECORDING, true)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_PHONE, phoneNumber)
                putExtra(EXTRA_CALL_TYPE, callType.name)
            }
            val openPending = PendingIntent.getActivity(
                context, 402, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CallVaultApp.CHANNEL_PROMPT)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle(context.getString(R.string.notif_prompt_title))
                .setContentText(context.getString(R.string.notif_prompt_text))
                .setAutoCancel(true)
                .setContentIntent(openPending)
                .addAction(0, context.getString(R.string.notif_prompt_action), recordPending)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()

            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.notify(NOTIF_ID_PROMPT, notification)
        }

        fun cancelPromptNotification(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.cancel(NOTIF_ID_PROMPT)
        }

        const val EXTRA_AUTO_START_RECORDING = "extra_auto_start_recording"

        fun startRecording(
            context: Context,
            title: String,
            phoneNumber: String,
            callType: CallType,
            isAuto: Boolean
        ) {
            val intent = Intent(context, CallRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_PHONE, phoneNumber)
                putExtra(EXTRA_CALL_TYPE, callType.name)
                putExtra(EXTRA_IS_AUTO, isAuto)
            }
            val error = runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.exceptionOrNull()
            if (error != null && isAuto) {
                postRecordPromptNotification(context, title, phoneNumber, callType)
            }
        }

        fun pauseRecording(context: Context) {
            val intent = Intent(context, CallRecordingService::class.java).apply {
                action = ACTION_PAUSE
            }
            runCatching { context.startService(intent) }
        }

        fun resumeRecording(context: Context) {
            val intent = Intent(context, CallRecordingService::class.java).apply {
                action = ACTION_RESUME
            }
            runCatching { context.startService(intent) }
        }

        fun stopRecording(context: Context, discard: Boolean = false) {
            val intent = Intent(context, CallRecordingService::class.java).apply {
                action = if (discard) ACTION_DISCARD else ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
