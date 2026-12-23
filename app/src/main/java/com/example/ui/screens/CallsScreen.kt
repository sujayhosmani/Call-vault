package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ActiveRecordingState
import com.example.data.CallRecordingEntity
import com.example.data.PermissionStatus
import com.example.data.PlaybackState
import com.example.data.RecorderSettings
import com.example.data.RecordingFilter
import com.example.data.RecordingListState
import com.example.ui.StorageStats
import com.example.ui.components.LiveRecordingDeck
import com.example.ui.components.RecordingCard
import com.example.ui.theme.CallVaultThemeTokens
import com.example.util.Formatters

@Composable
fun CallsScreen(
    recordingsState: RecordingListState,
    storageStats: StorageStats,
    settings: RecorderSettings,
    permissionStatus: PermissionStatus,
    activeRecording: ActiveRecordingState,
    playbackState: PlaybackState,
    searchQuery: String,
    isSearchOpen: Boolean,
    activeFilter: RecordingFilter,
    onToggleSearch: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (RecordingFilter) -> Unit,
    onClearFilters: () -> Unit,
    onToggleAutoRecord: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenNewRecording: () -> Unit,
    onImportAudio: () -> Unit,
    onPauseResumeRecording: () -> Unit,
    onStopSaveRecording: () -> Unit,
    onDiscardRecording: () -> Unit,
    onOpenRecording: (CallRecordingEntity) -> Unit,
    onTogglePlay: (CallRecordingEntity) -> Unit,
    onToggleStar: (CallRecordingEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = CallVaultThemeTokens.accents

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar
            item(key = "header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = stringResource(R.string.cd_app_logo),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = onImportAudio,
                        modifier = Modifier.testTag("header_import_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FileUpload,
                            contentDescription = stringResource(R.string.action_import_audio),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { onToggleSearch(!isSearchOpen) },
                        modifier = Modifier.testTag("header_search_button")
                    ) {
                        Icon(
                            imageVector = if (isSearchOpen) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = stringResource(
                                if (isSearchOpen) R.string.cd_close_search else R.string.cd_search
                            ),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Expandable Search bar
            item(key = "search_bar") {
                AnimatedVisibility(
                    visible = isSearchOpen,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_input"),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_placeholder),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.cd_clear_search)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }
            }

            // Hero Auto-Record Status Banner Card
            item(key = "hero_banner") {
                AutoRecordHeroCard(
                    settings = settings,
                    permissionStatus = permissionStatus,
                    storageStats = storageStats,
                    onToggleAutoRecord = onToggleAutoRecord,
                    onRequestPermissions = onRequestPermissions
                )
            }

            // Live Recording Deck (appears automatically while recording)
            if (activeRecording.isRecording || activeRecording.isPendingDelay) {
                item(key = "live_deck") {
                    LiveRecordingDeck(
                        state = activeRecording,
                        onPauseResume = onPauseResumeRecording,
                        onStopSave = onStopSaveRecording,
                        onDiscard = onDiscardRecording
                    )
                }
            }

            // Filter Chips
            item(key = "filters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(RecordingFilter.entries) { filter ->
                        val selected = filter == activeFilter
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFilter(filter) },
                            modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                            label = {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
            }

            // Content State
            when (recordingsState) {
                is RecordingListState.Loading -> {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                is RecordingListState.Error -> {
                    item(key = "error") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = accents.recContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = recordingsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = accents.onRecContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                is RecordingListState.Success -> {
                    val items = recordingsState.recordings
                    if (items.isEmpty()) {
                        val isFiltered = searchQuery.isNotBlank() || activeFilter != RecordingFilter.ALL
                        item(key = "empty") {
                            EmptyVaultCard(
                                isFiltered = isFiltered,
                                onStartRecording = onOpenNewRecording,
                                onImportAudio = onImportAudio,
                                onClearFilters = onClearFilters
                            )
                        }
                    } else {
                        val grouped = items.groupBy { Formatters.dateSectionLabel(it.timestamp) }
                        grouped.forEach { (sectionTitle, sectionItems) ->
                            item(key = "section_$sectionTitle") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 2.dp, start = 2.dp, end = 2.dp)
                                ) {
                                    Text(
                                        text = sectionTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${sectionItems.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            items(sectionItems, key = { it.id }) { rec ->
                                val isActive = playbackState.activeRecordingId == rec.id
                                val progress = if (isActive && playbackState.durationMs > 0) {
                                    (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat())
                                        .coerceIn(0f, 1f)
                                } else 0f
                                RecordingCard(
                                    recording = rec,
                                    isActiveTrack = isActive,
                                    isPlaying = isActive && playbackState.isPlaying,
                                    progress = progress,
                                    onOpenDetail = { onOpenRecording(rec) },
                                    onTogglePlay = { onTogglePlay(rec) },
                                    onToggleStar = { onToggleStar(rec) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoRecordHeroCard(
    settings: RecorderSettings,
    permissionStatus: PermissionStatus,
    storageStats: StorageStats,
    onToggleAutoRecord: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit
) {
    val accents = CallVaultThemeTokens.accents
    val needsPermissions = !permissionStatus.hasCorePermissions
    val isActive = settings.autoRecordEnabled && !needsPermissions

    val statusDotColor = when {
        needsPermissions -> accents.manual
        isActive -> accents.incoming
        else -> Color(0xFF94A3B8)
    }

    val titleRes = when {
        needsPermissions -> R.string.hero_status_permissions
        isActive -> R.string.hero_status_active
        else -> R.string.hero_status_paused
    }
    val subtitleRes = when {
        needsPermissions -> R.string.hero_subtitle_permissions
        isActive -> R.string.hero_subtitle_active
        else -> R.string.hero_subtitle_paused
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hero_status_card"),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0C171B),
        border = BorderStroke(
            1.dp,
            if (isActive) accents.incoming.copy(alpha = 0.4f)
            else Color.White.copy(alpha = 0.1f)
        )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_studio_banner),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                alpha = 0.62f
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xD90A1418),
                                Color(0x990A1418),
                                Color(0xB80A1418)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(statusDotColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (needsPermissions) Icons.Filled.WarningAmber else Icons.Filled.Shield,
                            contentDescription = null,
                            tint = statusDotColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(titleRes),
                            style = MaterialTheme.typography.titleLarge,
                            color = accents.heroTextPrimary
                        )
                        Text(
                            text = stringResource(subtitleRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = accents.heroTextSecondary
                        )
                    }
                    Switch(
                        checked = settings.autoRecordEnabled,
                        onCheckedChange = onToggleAutoRecord,
                        modifier = Modifier.testTag("master_auto_record_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF002421),
                            checkedTrackColor = accents.incoming,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.22f)
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        HeroStatPill(
                            label = "CALLS",
                            value = "${storageStats.totalCount}"
                        )
                        HeroStatPill(
                            label = "STORAGE",
                            value = Formatters.formatFileSize(storageStats.totalBytes)
                        )
                        HeroStatPill(
                            label = "MODE",
                            value = settings.audioQuality.extension.uppercase()
                        )
                    }

                    if (needsPermissions) {
                        Button(
                            onClick = onRequestPermissions,
                            modifier = Modifier.testTag("hero_grant_permissions_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accents.manual,
                                contentColor = Color(0xFF201500)
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.action_grant_access),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatPill(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFF8CA3B0),
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFF1F6F9),
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun EmptyVaultCard(
    isFiltered: Boolean,
    onStartRecording: () -> Unit,
    onImportAudio: () -> Unit,
    onClearFilters: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isFiltered) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_vault),
                    contentDescription = stringResource(R.string.cd_empty_illustration),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
                Spacer(modifier = Modifier.height(20.dp))
            }

            Text(
                text = stringResource(if (isFiltered) R.string.empty_search_title else R.string.empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(if (isFiltered) R.string.empty_search_body else R.string.empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))

            if (isFiltered) {
                OutlinedButton(
                    onClick = onClearFilters,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("empty_clear_filters_button")
                ) {
                    Text(stringResource(R.string.action_clear_filters))
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onImportAudio,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("empty_import_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FileUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_import_audio))
                    }
                    Button(
                        onClick = onStartRecording,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("empty_record_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_record_now))
                    }
                }
            }
        }
    }
}
