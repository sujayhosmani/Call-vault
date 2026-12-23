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

        processCallState(app, stateStr, incomingNumber) {
            pendingResult.finish()
        }
    }

    companion object {
        fun processCallState(
            app: CallVaultApp,
            stateStr: String,
            incomingNumber: String,
            onComplete: (() -> Unit)? = null
        ) {
            app.applicationScope.launch {
                try {
                    when (stateStr) {
                        TelephonyManager.EXTRA_STATE_RINGING -> {
                            app.settingsRepository.setCallRinging(incomingNumber)
                        }

                        TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                            // Deduplicate if both BroadcastReceiver and CallMonitorService fire
                            val active = CallRecordingService.activeState.value
                            if (active.isRecording || active.isPendingDelay) return@launch

                            if (incomingNumber.isNotBlank()) {
                                app.settingsRepository.updateLastCallNumber(incomingNumber)
                            }
                            val isIncoming = app.settingsRepository.getCallWasRinging()
                            val number = incomingNumber.ifBlank {
                                app.settingsRepository.getLastCallNumber()
                            }
                            val settings = app.settingsRepository.current()
                            val perms = PermissionHelper.getStatus(app)
                            if (!perms.hasRecordAudio) return@launch

                            val shouldRecord = app.repository.shouldAutoRecordCall(
                                settings = settings,
                                phoneNumber = number,
                                isOutgoing = !isIncoming
                            )
                            if (shouldRecord) {
                                val contactName = PermissionHelper.resolveContactName(app, number)
                                val title = when {
                                    !contactName.isNullOrBlank() -> contactName
                                    number.isNotBlank() -> number
                                    isIncoming -> "Incoming Call"
                                    else -> "Outgoing Call"
                                }
                                val callType = if (isIncoming) CallType.INCOMING else CallType.OUTGOING
                                val useOverlay = settings.showCallOverlay &&
                                    app.overlayController.canShowOverlay()
                                if (useOverlay) {
                                    app.overlayController.showCallConnectedMenu(
                                        title = title,
                                        phoneNumber = number,
                                        callType = callType,
                                        autoStartRecording = true
                                    )
                                } else {
                                    CallRecordingService.startRecording(
                                        context = app,
                                        title = title,
                                        phoneNumber = number,
                                        callType = callType,
                                        isAuto = true
                                    )
                                }
                            }
                        }

                        TelephonyManager.EXTRA_STATE_IDLE -> {
                            CallRecordingService.cancelPromptNotification(app)
                            app.overlayController.dismiss()
                            val active = CallRecordingService.activeState.value
                            if (active.isRecording || active.isPendingDelay) {
                                CallRecordingService.stopRecording(app, discard = false)
                            }
                            app.settingsRepository.clearCallState()
                        }
                    }
                } finally {
                    onComplete?.invoke()
                }
            }
        }
    }
}
