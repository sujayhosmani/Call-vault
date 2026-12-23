package com.example.ui

import android.app.Application
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.CallVaultApp
import com.example.data.ActiveRecordingState
import com.example.data.AppDestination
import com.example.data.AudioQuality
import com.example.data.AudioSourceOption
import com.example.data.BackgroundStatus
import com.example.data.CallRecordingEntity
import com.example.data.CallType
import com.example.data.ExclusionRuleEntity
import com.example.data.PermissionStatus
import com.example.data.PlaybackState
import com.example.data.RecordMode
import com.example.data.RecorderSettings
import com.example.data.RecordingFilter
import com.example.data.RecordingListState
import com.example.data.RuleMode
import com.example.data.ThemeMode
import com.example.service.CallMonitorService
import com.example.service.CallRecordingService
import com.example.util.PermissionHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StorageStats(
    val totalCount: Int = 0,
    val totalBytes: Long = 0L,
    val totalDurationMs: Long = 0L,
    val starredCount: Int = 0
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CallVaultApp
    private val repository = app.repository
    private val settingsRepo = app.settingsRepository
    private val playbackManager = app.playbackManager

    private val _currentDestination = MutableStateFlow(AppDestination.CALLS)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSearchOpen = MutableStateFlow(false)
    val isSearchOpen: StateFlow<Boolean> = _isSearchOpen.asStateFlow()

    private val _activeFilter = MutableStateFlow(RecordingFilter.ALL)
    val activeFilter: StateFlow<RecordingFilter> = _activeFilter.asStateFlow()

    private val _selectedRecordingId = MutableStateFlow<Long?>(null)
    val selectedRecordingId: StateFlow<Long?> = _selectedRecordingId.asStateFlow()

    private val _showNewRecordingSheet = MutableStateFlow(false)
    val showNewRecordingSheet: StateFlow<Boolean> = _showNewRecordingSheet.asStateFlow()

    private val _showAddRuleDialog = MutableStateFlow(false)
    val showAddRuleDialog: StateFlow<Boolean> = _showAddRuleDialog.asStateFlow()

    private val _showLegalNoticeDialog = MutableStateFlow(false)
    val showLegalNoticeDialog: StateFlow<Boolean> = _showLegalNoticeDialog.asStateFlow()

    private val _pendingExportRecording = MutableStateFlow<CallRecordingEntity?>(null)
    val pendingExportRecording: StateFlow<CallRecordingEntity?> = _pendingExportRecording.asStateFlow()

    private val _permissionStatus = MutableStateFlow(PermissionHelper.getStatus(application))
    val permissionStatus: StateFlow<PermissionStatus> = _permissionStatus.asStateFlow()

    private val _ignoringBatteryOpt = MutableStateFlow(checkIgnoringBatteryOptimizations())
    private val _canDrawOverlays = MutableStateFlow(Settings.canDrawOverlays(app))

    val backgroundStatus: StateFlow<BackgroundStatus> = combine(
        CallMonitorService.isRunning,
        _ignoringBatteryOpt,
        _canDrawOverlays
    ) { running, ignoring, overlays ->
        BackgroundStatus(
            isMonitorRunning = running,
            isIgnoringBatteryOptimizations = ignoring,
            canDrawOverlays = overlays
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BackgroundStatus())

    private fun checkIgnoringBatteryOptimizations(): Boolean {
        return runCatching {
            val pm = app.getSystemService(PowerManager::class.java)
            pm?.isIgnoringBatteryOptimizations(app.packageName) == true
        }.getOrDefault(false)
    }

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val settings: StateFlow<RecorderSettings> = settingsRepo.settings
    val activeRecording: StateFlow<ActiveRecordingState> = CallRecordingService.activeState
    val playbackState: StateFlow<PlaybackState> = playbackManager.state

    val allRecordings: StateFlow<List<CallRecordingEntity>> = repository.allRecordings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredRecordingsState: StateFlow<RecordingListState> = combine(
        repository.allRecordings,
        _searchQuery,
        _activeFilter
    ) { recordings, query, filter ->
        val trimmed = query.trim().lowercase()
        val filtered = recordings.filter { rec ->
            val matchesFilter = when (filter) {
                RecordingFilter.ALL -> true
                RecordingFilter.STARRED -> rec.isStarred
                RecordingFilter.INCOMING -> rec.parsedCallType == CallType.INCOMING
                RecordingFilter.OUTGOING -> rec.parsedCallType == CallType.OUTGOING
                RecordingFilter.MANUAL -> rec.parsedCallType == CallType.MANUAL
                RecordingFilter.WORK -> rec.category.equals("Work", ignoreCase = true)
                RecordingFilter.PERSONAL -> rec.category.equals("Personal", ignoreCase = true)
                RecordingFilter.IMPORTANT -> rec.category.equals("Important", ignoreCase = true)
            }
            val matchesQuery = trimmed.isEmpty() ||
                rec.title.lowercase().contains(trimmed) ||
                rec.phoneNumber.lowercase().contains(trimmed) ||
                rec.notes.lowercase().contains(trimmed) ||
                rec.category.lowercase().contains(trimmed)
            matchesFilter && matchesQuery
        }
        RecordingListState.Success(filtered) as RecordingListState
    }
        .catch { emit(RecordingListState.Error(it.localizedMessage ?: "Failed to load recordings")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RecordingListState.Loading)

    val storageStats: StateFlow<StorageStats> = allRecordings
        .map { list ->
            StorageStats(
                totalCount = list.size,
                totalBytes = list.sumOf { it.fileSizeBytes },
                totalDurationMs = list.sumOf { it.durationMs },
                starredCount = list.count { it.isStarred }
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StorageStats())

    val rules: StateFlow<List<ExclusionRuleEntity>> = repository.allRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedRecording: StateFlow<CallRecordingEntity?> = combine(
        allRecordings,
        _selectedRecordingId
    ) { list, id ->
        if (id == null) null else list.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activePlaybackRecording: StateFlow<CallRecordingEntity?> = combine(
        allRecordings,
        playbackState
    ) { list, playback ->
        val id = playback.activeRecordingId ?: return@combine null
        list.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun refreshPermissions() {
        _permissionStatus.value = PermissionHelper.getStatus(app)
        _ignoringBatteryOpt.value = checkIgnoringBatteryOptimizations()
        _canDrawOverlays.value = Settings.canDrawOverlays(app)
        app.syncMonitorService()
    }

    fun selectDestination(destination: AppDestination) {
        _currentDestination.value = destination
    }

    fun setSearchOpen(open: Boolean) {
        _isSearchOpen.value = open
        if (!open) _searchQuery.value = ""
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectFilter(filter: RecordingFilter) {
        _activeFilter.value = filter
    }

    fun clearFilters() {
        _searchQuery.value = ""
        _activeFilter.value = RecordingFilter.ALL
        _isSearchOpen.value = false
    }

    fun openRecordingPlayer(recording: CallRecordingEntity) {
        _selectedRecordingId.value = recording.id
    }

    fun closeRecordingPlayer() {
        _selectedRecordingId.value = null
    }

    fun setShowNewRecordingSheet(show: Boolean) {
        _showNewRecordingSheet.value = show
    }

    fun setShowAddRuleDialog(show: Boolean) {
        _showAddRuleDialog.value = show
    }

    fun setShowLegalNoticeDialog(show: Boolean) {
        _showLegalNoticeDialog.value = show
    }

    fun acceptLegalNotice() {
        settingsRepo.setLegalDisclosureAccepted(true)
        _showLegalNoticeDialog.value = false
    }

    fun clearServiceError() {
        CallRecordingService.clearError()
    }

    // Recording actions
    fun startManualRecording(title: String, phoneNumber: String, callType: CallType) {
        refreshPermissions()
        if (!_permissionStatus.value.hasRecordAudio) {
            emitMessage("Microphone permission is needed to start recording.")
            return
        }
        val cleanTitle = title.trim().ifBlank {
            when (callType) {
                CallType.INCOMING -> "Incoming Call Note"
                CallType.OUTGOING -> "Outgoing Call Note"
                else -> "Voice Recording"
            }
        }
        playbackManager.pause()
        CallRecordingService.startRecording(
            context = app,
            title = cleanTitle,
            phoneNumber = phoneNumber.trim(),
            callType = callType,
            isAuto = false
        )
        _showNewRecordingSheet.value = false
    }

    fun togglePauseResumeRecording() {
        if (activeRecording.value.isPaused) {
            CallRecordingService.resumeRecording(app)
        } else {
            CallRecordingService.pauseRecording(app)
        }
    }

    fun stopAndSaveRecording() {
        CallRecordingService.stopRecording(app, discard = false)
        emitMessage("Recording saved to CallVault")
    }

    fun discardActiveRecording() {
        CallRecordingService.stopRecording(app, discard = true)
        emitMessage("Recording discarded")
    }

    // Playback actions
    fun togglePlayPause(recording: CallRecordingEntity) {
        val played = playbackState.value.activeRecordingId == recording.id
        if (!played) {
            val ok = playbackManager.playRecording(recording)
            if (!ok) emitMessage("Audio file could not be played.")
        } else {
            playbackManager.togglePlayPause(recording)
        }
    }

    fun seekToFraction(fraction: Float) {
        playbackManager.seekToFraction(fraction)
    }

    fun skipPlaybackBy(deltaMs: Long) {
        playbackManager.skipBy(deltaMs)
    }

    fun cyclePlaybackSpeed() {
        playbackManager.cycleSpeed()
    }

    fun stopPlayback() {
        playbackManager.stop()
    }

    // Recording CRUD
    fun toggleStar(recording: CallRecordingEntity) {
        viewModelScope.launch {
            repository.setStarred(recording.id, !recording.isStarred)
        }
    }

    fun updateNotes(recordingId: Long, notes: String) {
        viewModelScope.launch {
            repository.updateNotes(recordingId, notes)
            emitMessage("Notes saved")
        }
    }

    fun updateCategory(recordingId: Long, category: String) {
        viewModelScope.launch {
            repository.updateCategory(recordingId, category)
        }
    }

    fun updateMetadata(recordingId: Long, title: String, phoneNumber: String, category: String) {
        viewModelScope.launch {
            repository.updateMetadata(
                id = recordingId,
                title = title.trim().ifBlank { "Untitled Recording" },
                phoneNumber = phoneNumber.trim(),
                category = category
            )
            emitMessage("Recording updated")
        }
    }

    fun deleteRecording(recording: CallRecordingEntity) {
        viewModelScope.launch {
            if (playbackState.value.activeRecordingId == recording.id) {
                playbackManager.stop()
            }
            if (_selectedRecordingId.value == recording.id) {
                _selectedRecordingId.value = null
            }
            repository.deleteRecording(recording)
            emitMessage("Recording deleted")
        }
    }

    fun deleteAllRecordings() {
        viewModelScope.launch {
            playbackManager.stop()
            _selectedRecordingId.value = null
            repository.deleteAllRecordings()
            emitMessage("All recordings deleted")
        }
    }

    // Import & Export
    fun importAudio(uri: Uri) {
        viewModelScope.launch {
            repository.importAudioFromUri(uri)
                .onSuccess { emitMessage("Imported \"${it.title}\"") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to import audio file") }
        }
    }

    fun setPendingExport(recording: CallRecordingEntity?) {
        _pendingExportRecording.value = recording
    }

    fun exportPendingRecording(targetUri: Uri) {
        val recording = _pendingExportRecording.value ?: return
        _pendingExportRecording.value = null
        viewModelScope.launch {
            repository.exportRecordingToUri(recording, targetUri)
                .onSuccess { emitMessage("Exported \"${recording.title}\"") }
                .onFailure { emitMessage(it.localizedMessage ?: "Export failed") }
        }
    }

    fun getShareUri(recording: CallRecordingEntity): Uri? = repository.getShareableUri(recording)
    fun getMimeType(recording: CallRecordingEntity): String = repository.mimeTypeFor(recording)

    // Rules
    fun addRule(phoneNumber: String, displayName: String, mode: RuleMode) {
        val trimmedNumber = phoneNumber.trim()
        if (trimmedNumber.isBlank()) {
            emitMessage("Enter a valid phone number")
            return
        }
        viewModelScope.launch {
            repository.addRule(trimmedNumber, displayName, mode)
            _showAddRuleDialog.value = false
            emitMessage("Rule saved")
        }
    }

    fun deleteRule(rule: ExclusionRuleEntity) {
        viewModelScope.launch {
            repository.deleteRule(rule.id)
            emitMessage("Rule removed")
        }
    }

    // Settings
    fun toggleAutoRecord(enabled: Boolean) {
        if (enabled && !settings.value.legalDisclosureAccepted) {
            _showLegalNoticeDialog.value = true
        }
        settingsRepo.setAutoRecordEnabled(enabled)
        app.syncMonitorService()
    }

    fun setKeepMonitoringInBackground(enabled: Boolean) {
        settingsRepo.setKeepMonitoringInBackground(enabled)
        app.syncMonitorService()
    }

    fun setShowCallOverlay(enabled: Boolean) {
        settingsRepo.setShowCallOverlay(enabled)
    }

    fun previewCallOverlay() {
        if (!Settings.canDrawOverlays(app)) {
            emitMessage("Allow \"Display over other apps\" first to preview the floating menu.")
            return
        }
        app.overlayController.showCallConnectedMenu(
            title = "Phone Call",
            phoneNumber = "",
            callType = CallType.INCOMING,
            autoStartRecording = false
        )
    }

    fun setRecordMode(mode: RecordMode) = settingsRepo.setRecordMode(mode)
    fun setRecordIncoming(enabled: Boolean) = settingsRepo.setRecordIncoming(enabled)
    fun setRecordOutgoing(enabled: Boolean) = settingsRepo.setRecordOutgoing(enabled)
    fun setAudioQuality(quality: AudioQuality) = settingsRepo.setAudioQuality(quality)
    fun setAudioSource(source: AudioSourceOption) = settingsRepo.setAudioSource(source)
    fun setStartDelayMs(delayMs: Int) = settingsRepo.setStartDelayMs(delayMs)
    fun setMinDurationSec(seconds: Int) = settingsRepo.setMinDurationSec(seconds)
    fun setAutoDeleteDays(days: Int) = settingsRepo.setAutoDeleteDays(days)
    fun setShowPostCallNotification(enabled: Boolean) = settingsRepo.setShowPostCallNotification(enabled)
    fun setThemeMode(mode: ThemeMode) = settingsRepo.setThemeMode(mode)

    fun runCleanupNow() {
        val days = settings.value.autoDeleteDays
        if (days <= 0) {
            emitMessage("Set an auto-delete window first")
            return
        }
        viewModelScope.launch {
            val count = repository.cleanupOlderThanDays(days)
            emitMessage(
                if (count == 0) "No expired recordings found"
                else "Removed $count expired recording${if (count == 1) "" else "s"}"
            )
        }
    }

    fun emitMessage(text: String) {
        _messages.tryEmit(text)
    }
}
