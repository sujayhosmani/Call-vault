package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AppDestination
import com.example.data.CallRecordingEntity
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.RulesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.sheets.AddRuleDialog
import com.example.ui.sheets.LegalNoticeDialog
import com.example.ui.sheets.NewRecordingSheet
import com.example.ui.sheets.RecordingPlayerSheet
import com.example.ui.theme.CallVaultThemeTokens

@Composable
fun CallVaultAppScreen(
    viewModel: MainViewModel,
    onRequestCorePermissions: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onImportAudio: () -> Unit,
    onPickContactForRule: () -> Unit,
    onShareRecording: (CallRecordingEntity) -> Unit,
    onExportRecording: (CallRecordingEntity) -> Unit,
    pickedContactName: String,
    pickedContactNumber: String,
    onConsumePickedContact: () -> Unit
) {
    val destination by viewModel.currentDestination.collectAsStateWithLifecycle()
    val recordingsState by viewModel.filteredRecordingsState.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val permissions by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val backgroundStatus by viewModel.backgroundStatus.collectAsStateWithLifecycle()
    val activeRecording by viewModel.activeRecording.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val activePlaybackRecording by viewModel.activePlaybackRecording.collectAsStateWithLifecycle()
    val selectedRecording by viewModel.selectedRecording.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isSearchOpen by viewModel.isSearchOpen.collectAsStateWithLifecycle()
    val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val showNewRecordingSheet by viewModel.showNewRecordingSheet.collectAsStateWithLifecycle()
    val showAddRuleDialog by viewModel.showAddRuleDialog.collectAsStateWithLifecycle()
    val showLegalNoticeDialog by viewModel.showLegalNoticeDialog.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val accents = CallVaultThemeTokens.accents

    // Return to Calls tab on system back when on secondary tabs
    BackHandler(enabled = destination != AppDestination.CALLS) {
        viewModel.selectDestination(AppDestination.CALLS)
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(activeRecording.errorMessage) {
        val err = activeRecording.errorMessage
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
            viewModel.clearServiceError()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    AppDestination.entries.forEach { dest ->
                        val selected = destination == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectDestination(dest) },
                            icon = { NavIcon(dest, selected) },
                            label = { Text(stringResource(dest.labelRes())) }
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                floatingActionButton = {
                    if (destination == AppDestination.CALLS && !activeRecording.isRecording && !activeRecording.isPendingDelay) {
                        FloatingActionButton(
                            onClick = {
                                if (!permissions.hasRecordAudio) {
                                    onRequestCorePermissions()
                                } else {
                                    viewModel.setShowNewRecordingSheet(true)
                                }
                            },
                            modifier = Modifier.testTag("record_fab"),
                            shape = RoundedCornerShape(18.dp),
                            containerColor = accents.recActive,
                            contentColor = Color.White
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = stringResource(R.string.cd_record_fab),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                },
                bottomBar = {
                    Column {
                        AnimatedVisibility(
                            visible = activePlaybackRecording != null && selectedRecording == null,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut()
                        ) {
                            activePlaybackRecording?.let { rec ->
                                MiniPlayerBar(
                                    recording = rec,
                                    playback = playbackState,
                                    onTogglePlay = { viewModel.togglePlayPause(rec) },
                                    onOpenSheet = { viewModel.openRecordingPlayer(rec) },
                                    onDismiss = { viewModel.stopPlayback() }
                                )
                            }
                        }

                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets.navigationBars,
                                tonalElevation = 0.dp
                            ) {
                                AppDestination.entries.forEach { dest ->
                                    val selected = destination == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectDestination(dest) },
                                        modifier = Modifier.testTag("nav_${dest.name.lowercase()}"),
                                        icon = { NavIcon(dest, selected) },
                                        label = { Text(stringResource(dest.labelRes())) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (destination) {
                        AppDestination.CALLS -> CallsScreen(
                            recordingsState = recordingsState,
                            storageStats = storageStats,
                            settings = settings,
                            permissionStatus = permissions,
                            activeRecording = activeRecording,
                            playbackState = playbackState,
                            searchQuery = searchQuery,
                            isSearchOpen = isSearchOpen,
                            activeFilter = activeFilter,
                            onToggleSearch = viewModel::setSearchOpen,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onSelectFilter = viewModel::selectFilter,
                            onClearFilters = viewModel::clearFilters,
                            onToggleAutoRecord = viewModel::toggleAutoRecord,
                            onRequestPermissions = onRequestCorePermissions,
                            onOpenNewRecording = {
                                if (!permissions.hasRecordAudio) {
                                    onRequestCorePermissions()
                                } else {
                                    viewModel.setShowNewRecordingSheet(true)
                                }
                            },
                            onImportAudio = onImportAudio,
                            onPauseResumeRecording = viewModel::togglePauseResumeRecording,
                            onStopSaveRecording = viewModel::stopAndSaveRecording,
                            onDiscardRecording = viewModel::discardActiveRecording,
                            onOpenRecording = viewModel::openRecordingPlayer,
                            onTogglePlay = viewModel::togglePlayPause,
                            onToggleStar = viewModel::toggleStar
                        )

                        AppDestination.RULES -> RulesScreen(
                            settings = settings,
                            rules = rules,
                            permissionStatus = permissions,
                            backgroundStatus = backgroundStatus,
                            onSelectRecordMode = viewModel::setRecordMode,
                            onToggleIncoming = viewModel::setRecordIncoming,
                            onToggleOutgoing = viewModel::setRecordOutgoing,
                            onToggleKeepMonitoring = viewModel::setKeepMonitoringInBackground,
                            onToggleShowOverlay = viewModel::setShowCallOverlay,
                            onOpenOverlaySettings = onOpenOverlaySettings,
                            onPreviewOverlay = viewModel::previewCallOverlay,
                            onOpenBatterySettings = onOpenBatterySettings,
                            onAddRuleClick = { viewModel.setShowAddRuleDialog(true) },
                            onPickContactClick = onPickContactForRule,
                            onDeleteRule = viewModel::deleteRule,
                            onRequestCorePermissions = onRequestCorePermissions,
                            onRequestContactsPermission = onRequestContactsPermission
                        )

                        AppDestination.SETTINGS -> SettingsScreen(
                            settings = settings,
                            storageStats = storageStats,
                            onSelectQuality = viewModel::setAudioQuality,
                            onSelectSource = viewModel::setAudioSource,
                            onSelectStartDelay = viewModel::setStartDelayMs,
                            onSelectMinDuration = viewModel::setMinDurationSec,
                            onSelectAutoDeleteDays = viewModel::setAutoDeleteDays,
                            onSelectTheme = viewModel::setThemeMode,
                            onTogglePostCallNotification = viewModel::setShowPostCallNotification,
                            onCleanupOldNow = viewModel::runCleanupNow,
                            onImportAudio = onImportAudio,
                            onOpenLegalNotice = { viewModel.setShowLegalNoticeDialog(true) },
                            onClearAllRecordings = viewModel::deleteAllRecordings
                        )
                    }
                }
            }
        }
    }

    selectedRecording?.let { rec ->
        RecordingPlayerSheet(
            recording = rec,
            playback = playbackState,
            onDismiss = viewModel::closeRecordingPlayer,
            onTogglePlay = { viewModel.togglePlayPause(rec) },
            onSeek = viewModel::seekToFraction,
            onSkipBy = viewModel::skipPlaybackBy,
            onCycleSpeed = viewModel::cyclePlaybackSpeed,
            onToggleStar = { viewModel.toggleStar(rec) },
            onUpdateCategory = { cat -> viewModel.updateCategory(rec.id, cat) },
            onSaveNotes = { notes -> viewModel.updateNotes(rec.id, notes) },
            onUpdateMetadata = { title, phone, cat ->
                viewModel.updateMetadata(rec.id, title, phone, cat)
            },
            onShare = { onShareRecording(rec) },
            onExport = { onExportRecording(rec) },
            onDelete = { viewModel.deleteRecording(rec) }
        )
    }

    if (showNewRecordingSheet) {
        NewRecordingSheet(
            onDismiss = { viewModel.setShowNewRecordingSheet(false) },
            onStartRecording = viewModel::startManualRecording
        )
    }

    if (showAddRuleDialog) {
        AddRuleDialog(
            initialName = pickedContactName,
            initialNumber = pickedContactNumber,
            onDismiss = {
                viewModel.setShowAddRuleDialog(false)
                onConsumePickedContact()
            },
            onAddRule = { number, name, mode ->
                viewModel.addRule(number, name, mode)
                onConsumePickedContact()
            }
        )
    }

    if (showLegalNoticeDialog) {
        LegalNoticeDialog(
            onAccept = viewModel::acceptLegalNotice,
            onDismiss = { viewModel.setShowLegalNoticeDialog(false) }
        )
    }
}

private fun AppDestination.labelRes(): Int = when (this) {
    AppDestination.CALLS -> R.string.nav_calls
    AppDestination.RULES -> R.string.nav_rules
    AppDestination.SETTINGS -> R.string.nav_settings
}

@Composable
private fun NavIcon(destination: AppDestination, selected: Boolean) {
    val icon = when (destination) {
        AppDestination.CALLS -> if (selected) Icons.Filled.Call else Icons.Outlined.Call
        AppDestination.RULES -> if (selected) Icons.Filled.Rule else Icons.Outlined.Rule
        AppDestination.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
    }
    Icon(imageVector = icon, contentDescription = null)
}
