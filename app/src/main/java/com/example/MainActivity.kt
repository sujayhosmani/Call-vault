package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CallRecordingEntity
import com.example.data.CallType
import com.example.service.CallRecordingService
import com.example.ui.CallVaultAppScreen
import com.example.ui.MainViewModel
import com.example.ui.theme.CallVaultTheme
import com.example.util.PermissionHelper

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    private var pickedContactName by mutableStateOf("")
    private var pickedContactNumber by mutableStateOf("")

    private val corePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissions()
    }

    private val contactsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    private val importAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudio(uri)
        }
    }

    private val exportAudioLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("audio/*")
    ) { uri ->
        if (uri != null) {
            viewModel.exportPendingRecording(uri)
        } else {
            viewModel.setPendingExport(null)
        }
    }

    private val pickContactLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@registerForActivityResult
        val parsed = PermissionHelper.readPickedContact(this, uri)
        if (parsed != null) {
            pickedContactName = parsed.first
            pickedContactNumber = parsed.second
            viewModel.setShowAddRuleDialog(true)
        } else {
            viewModel.emitMessage("Could not read phone number from selected contact")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleAutoStartIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            CallVaultTheme(themeMode = settings.themeMode) {
                CallVaultAppScreen(
                    viewModel = viewModel,
                    onRequestCorePermissions = {
                        corePermissionsLauncher.launch(PermissionHelper.requiredCorePermissions())
                    },
                    onRequestContactsPermission = {
                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onOpenBatterySettings = ::openBatteryOptimizationSettings,
                    onOpenOverlaySettings = ::openOverlayPermissionSettings,
                    onImportAudio = {
                        importAudioLauncher.launch(arrayOf("audio/*"))
                    },
                    onPickContactForRule = {
                        val intent = Intent(
                            Intent.ACTION_PICK,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                        )
                        pickContactLauncher.launch(intent)
                    },
                    onShareRecording = ::shareRecording,
                    onExportRecording = ::launchExport,
                    pickedContactName = pickedContactName,
                    pickedContactNumber = pickedContactNumber,
                    onConsumePickedContact = {
                        pickedContactName = ""
                        pickedContactNumber = ""
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAutoStartIntent(intent)
    }

    private fun handleAutoStartIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(CallRecordingService.EXTRA_AUTO_START_RECORDING, false) == true) {
            intent.removeExtra(CallRecordingService.EXTRA_AUTO_START_RECORDING)
            val title = intent.getStringExtra(CallRecordingService.EXTRA_TITLE).orEmpty()
                .ifBlank { "Phone Call" }
            val phone = intent.getStringExtra(CallRecordingService.EXTRA_PHONE).orEmpty()
            val typeName = intent.getStringExtra(CallRecordingService.EXTRA_CALL_TYPE)
                ?: CallType.INCOMING.name
            val callType = runCatching { CallType.valueOf(typeName) }.getOrDefault(CallType.INCOMING)
            CallRecordingService.startRecording(
                context = this,
                title = title,
                phoneNumber = phone,
                callType = callType,
                isAuto = true
            )
        }
    }

    private fun openBatteryOptimizationSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }.onFailure {
            runCatching {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
    }

    private fun openOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        runCatching {
            startActivity(intent)
        }.onFailure {
            runCatching {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }

    private fun shareRecording(recording: CallRecordingEntity) {
        val uri = viewModel.getShareUri(recording)
        if (uri == null) {
            viewModel.emitMessage("Audio file is no longer available")
            return
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = viewModel.getMimeType(recording)
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, recording.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            startActivity(Intent.createChooser(shareIntent, getString(R.string.action_share)))
        }.onFailure {
            viewModel.emitMessage("No app available to share audio")
        }
    }

    private fun launchExport(recording: CallRecordingEntity) {
        val ext = recording.audioFormat.lowercase().ifBlank { "m4a" }
        val safeName = recording.title
            .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
            .trim('_')
            .ifBlank { "call_recording" }
        viewModel.setPendingExport(recording)
        exportAudioLauncher.launch("$safeName.$ext")
    }
}
