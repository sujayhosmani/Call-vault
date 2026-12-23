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

        // Enforce retention policy on app launch
        val retentionDays = settingsRepository.current().autoDeleteDays
        if (retentionDays > 0) {
            applicationScope.launch {
                repository.cleanupOlderThanDays(retentionDays)
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return

            val recordingChannel = NotificationChannel(
                CHANNEL_RECORDING,
                getString(R.string.channel_recording_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_recording_desc)
                setShowBadge(false)
            }

            val savedChannel = NotificationChannel(
                CHANNEL_SAVED,
                getString(R.string.channel_saved_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = getString(R.string.channel_saved_desc)
            }

            manager.createNotificationChannel(recordingChannel)
            manager.createNotificationChannel(savedChannel)
        }
    }

    companion object {
        const val CHANNEL_RECORDING = "callvault_recording"
        const val CHANNEL_SAVED = "callvault_saved"
    }
}
