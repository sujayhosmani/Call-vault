package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.CallVaultApp
import com.example.MainActivity
import com.example.R
import com.example.receiver.CallStateReceiver
import com.example.util.PermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight persistent foreground service that keeps telephony call-state monitoring
 * alive even when CallVault is minimized or swiped away from the Recents screen.
 */
class CallMonitorService : Service() {
    private var telephonyManager: TelephonyManager? = null
    private var telephonyCallback: TelephonyCallback? = null
    @Suppress("DEPRECATION")
    private var legacyPhoneListener: PhoneStateListener? = null
    private var listenerRegistered: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitorCleanly()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_AUTO -> {
                val app = application as CallVaultApp
                app.settingsRepository.setAutoRecordEnabled(false)
                stopMonitorCleanly()
                return START_NOT_STICKY
            }
            else -> {
                val app = application as CallVaultApp
                val settings = app.settingsRepository.current()
                val perms = PermissionHelper.getStatus(this)
                if (!settings.autoRecordEnabled || !settings.keepMonitoringInBackground || !perms.hasCorePermissions) {
                    stopMonitorCleanly()
                    return START_NOT_STICKY
                }
                startForegroundMonitor()
                registerCallStateListener()
                return START_STICKY
            }
        }
    }

    private fun startForegroundMonitor() {
        val started = runCatching {
            val notification = buildMonitorNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NOTIF_ID_MONITOR,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIF_ID_MONITOR, notification)
            }
        }.isSuccess

        _isRunning.value = started
        if (!started) {
            stopSelf()
        }
    }

    private fun registerCallStateListener() {
        if (listenerRegistered) return
        val perms = PermissionHelper.getStatus(this)
        if (!perms.hasPhoneState) return

        val tm = getSystemService(TelephonyManager::class.java) ?: return
        telephonyManager = tm

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        handleTelephonyState(state)
                    }
                }
                tm.registerTelephonyCallback(mainExecutor, callback)
                telephonyCallback = callback
                listenerRegistered = true
            } else {
                @Suppress("DEPRECATION")
                val listener = object : PhoneStateListener() {
                    @Deprecated("Deprecated in API 31")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        handleTelephonyState(state, phoneNumber.orEmpty())
                    }
                }
                @Suppress("DEPRECATION")
                tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
                legacyPhoneListener = listener
                listenerRegistered = true
            }
        }
    }

    private fun handleTelephonyState(state: Int, phoneNumber: String = "") {
        val app = application as CallVaultApp
        val stateName = when (state) {
            TelephonyManager.CALL_STATE_RINGING -> TelephonyManager.EXTRA_STATE_RINGING
            TelephonyManager.CALL_STATE_OFFHOOK -> TelephonyManager.EXTRA_STATE_OFFHOOK
            TelephonyManager.CALL_STATE_IDLE -> TelephonyManager.EXTRA_STATE_IDLE
            else -> return
        }
        CallStateReceiver.processCallState(app, stateName, phoneNumber)
    }

    private fun unregisterCallStateListener() {
        if (!listenerRegistered) return
        val tm = telephonyManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                telephonyCallback?.let { tm.unregisterTelephonyCallback(it) }
                telephonyCallback = null
            } else {
                @Suppress("DEPRECATION")
                legacyPhoneListener?.let { tm.listen(it, PhoneStateListener.LISTEN_NONE) }
                legacyPhoneListener = null
            }
        }
        listenerRegistered = false
    }

    private fun buildMonitorNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 300, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, CallMonitorService::class.java).apply {
            action = ACTION_PAUSE_AUTO
        }
        val pausePending = PendingIntent.getService(
            this, 301, pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CallVaultApp.CHANNEL_MONITOR)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.notif_monitor_title))
            .setContentText(getString(R.string.notif_monitor_text))
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.notif_monitor_pause), pausePending)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep background monitoring alive after user swipes the app away from Recents
        val app = application as CallVaultApp
        val settings = app.settingsRepository.current()
        if (settings.autoRecordEnabled && settings.keepMonitoringInBackground &&
            PermissionHelper.getStatus(this).hasCorePermissions
        ) {
            start(applicationContext)
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun stopMonitorCleanly() {
        unregisterCallStateListener()
        (application as? CallVaultApp)?.overlayController?.dismiss()
        _isRunning.value = false
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    override fun onDestroy() {
        unregisterCallStateListener()
        (application as? CallVaultApp)?.overlayController?.dismiss()
        _isRunning.value = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.action.MONITOR_START"
        const val ACTION_STOP = "com.example.action.MONITOR_STOP"
        const val ACTION_PAUSE_AUTO = "com.example.action.MONITOR_PAUSE_AUTO"
        private const val NOTIF_ID_MONITOR = 4100

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, CallMonitorService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, CallMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.startService(intent)
            }
        }
    }
}
