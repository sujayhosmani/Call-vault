package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.example.CallVaultApp
import com.example.data.CallType
import com.example.service.CallRecordingService
import com.example.util.PermissionHelper
import kotlinx.coroutines.launch

class CallStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        @Suppress("DEPRECATION")
        val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER).orEmpty()

        val app = context.applicationContext as? CallVaultApp ?: return
        val pendingResult = goAsync()

        app.applicationScope.launch {
            try {
                when (stateStr) {
                    TelephonyManager.EXTRA_STATE_RINGING -> {
                        wasRinging = true
                        if (incomingNumber.isNotBlank()) {
                            lastKnownNumber = incomingNumber
                        }
                    }

                    TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                        val isIncoming = wasRinging
                        val number = incomingNumber.ifBlank { lastKnownNumber }
                        val settings = app.settingsRepository.current()
                        val hasMic = PermissionHelper.getStatus(context).hasRecordAudio
                        if (!hasMic) return@launch

                        val shouldRecord = app.repository.shouldAutoRecordCall(
                            settings = settings,
                            phoneNumber = number,
                            isOutgoing = !isIncoming
                        )
                        if (shouldRecord) {
                            val contactName = PermissionHelper.resolveContactName(context, number)
                            val title = when {
                                !contactName.isNullOrBlank() -> contactName
                                number.isNotBlank() -> number
                                isIncoming -> "Incoming Call"
                                else -> "Outgoing Call"
                            }
                            CallRecordingService.startRecording(
                                context = context.applicationContext,
                                title = title,
                                phoneNumber = number,
                                callType = if (isIncoming) CallType.INCOMING else CallType.OUTGOING,
                                isAuto = true
                            )
                        }
                    }

                    TelephonyManager.EXTRA_STATE_IDLE -> {
                        if (CallRecordingService.activeState.value.isRecording ||
                            CallRecordingService.activeState.value.isPendingDelay
                        ) {
                            CallRecordingService.stopRecording(context.applicationContext, discard = false)
                        }
                        wasRinging = false
                        lastKnownNumber = ""
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        @Volatile
        private var wasRinging: Boolean = false

        @Volatile
        private var lastKnownNumber: String = ""
    }
}
