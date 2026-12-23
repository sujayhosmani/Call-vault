package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.audio.AudioPlaybackManager
import com.example.data.AppDatabase
import com.example.data.CallVaultRepository
import com.example.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CallVaultApp : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AppDatabase
        private set
    lateinit var repository: CallVaultRepository
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var playbackManager: AudioPlaybackManager
        private set
    val overlayController: com.example.service.CallOverlayController by lazy {
        com.example.service.CallOverlayController(this)
    }

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        repository = CallVaultRepository(
            context = this,
            recordingDao = database.callRecordingDao(),
            ruleDao = database.exclusionRuleDao()
        )
        settingsRepository = SettingsRepository(this)
        playbackManager = AudioPlaybackManager()

        createNotificationChannels()

        // Keep background monitor synced if permissions and settings permit
        syncMonitorService()

        // Enforce retention policy on app launch
        val retentionDays = settingsRepository.current().autoDeleteDays
        if (retentionDays > 0) {
            applicationScope.launch {
                repository.cleanupOlderThanDays(retentionDays)
            }
        }
    }

    fun syncMonitorService() {
        val s = settingsRepository.current()
        val perms = com.example.util.PermissionHelper.getStatus(this)
        if (s.autoRecordEnabled && s.keepMonitoringInBackground && perms.hasCorePermissions) {
            com.example.service.CallMonitorService.start(this)
        } else {
            com.example.service.CallMonitorService.stop(this)
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return

            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR,
                getString(R.string.channel_monitor_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_monitor_desc)
                setShowBadge(false)
            }

            val recordingChannel = NotificationChannel(
                CHANNEL_RECORDING,
                getString(R.string.channel_recording_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_recording_desc)
                setShowBadge(false)
            }

            val promptChannel = NotificationChannel(
                CHANNEL_PROMPT,
                getString(R.string.channel_prompt_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.channel_prompt_desc)
            }

            val savedChannel = NotificationChannel(
                CHANNEL_SAVED,
                getString(R.string.channel_saved_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = getString(R.string.channel_saved_desc)
            }

            manager.createNotificationChannel(monitorChannel)
            manager.createNotificationChannel(recordingChannel)
            manager.createNotificationChannel(promptChannel)
            manager.createNotificationChannel(savedChannel)
        }
    }

    companion object {
        const val CHANNEL_MONITOR = "callvault_monitor"
        const val CHANNEL_RECORDING = "callvault_recording"
        const val CHANNEL_PROMPT = "callvault_prompt"
        const val CHANNEL_SAVED = "callvault_saved"
    }
}
