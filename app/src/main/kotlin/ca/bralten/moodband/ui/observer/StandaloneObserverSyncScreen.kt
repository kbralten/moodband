package ca.bralten.moodband.ui.observer

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.bralten.moodband.R
import ca.bralten.moodband.data.exchange.GeneratedMoodbandFile
import ca.bralten.moodband.data.exchange.ObserverExportRange
import ca.bralten.moodband.data.exchange.ObserverSyncManager
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.UserPreferences
import ca.bralten.moodband.ui.exchange.SingleDayObsShareDialog
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StandaloneObserverSyncUiState(
    val preferences: UserPreferences = UserPreferences(),
    val allLogs: List<ObserverLog> = emptyList(),
    val today: LocalDate = LocalDate.now(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class StandaloneObserverSyncViewModel(
    observerLogRepository: ObserverLogRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val observerSyncManager: ObserverSyncManager,
    private val clock: Clock,
) : ViewModel() {

    private val logsFlow = preferencesRepository.preferences
        .map { it.standaloneObserverId to it.pairedSubjectId.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { (obsId, subjId) ->
            if (obsId.isBlank() || subjId.isBlank()) {
                flowOf(emptyList())
            } else {
                observerLogRepository.observeLogsForObserverAndSubject(obsId, subjId)
            }
        }

    val uiState: StateFlow<StandaloneObserverSyncUiState> = combine(
        preferencesRepository.preferences,
        logsFlow,
    ) { prefs, logs ->
        StandaloneObserverSyncUiState(
            preferences = prefs,
            allLogs = logs,
            today = LocalDate.now(clock),
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        StandaloneObserverSyncUiState(today = LocalDate.now(clock)),
    )

    suspend fun exportLogs(logs: List<ObserverLog>): GeneratedMoodbandFile {
        val prefs = preferencesRepository.getCurrent()
        val generated = observerSyncManager.exportBatchFile(
            subjectId = prefs.pairedSubjectId.orEmpty(),
            observerId = prefs.standaloneObserverId,
            observerLabel = prefs.standaloneObserverLabel,
            logs = logs,
        )
        preferencesRepository.setLastExportedAtEpochMillis(generated.exportedAtEpochMillis)
        return generated
    }

    class Factory(
        private val observerLogRepository: ObserverLogRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val observerSyncManager: ObserverSyncManager,
        private val clock: Clock,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StandaloneObserverSyncViewModel(
                observerLogRepository = observerLogRepository,
                preferencesRepository = preferencesRepository,
                observerSyncManager = observerSyncManager,
                clock = clock,
            ) as T
        }
    }
}

@Composable
fun StandaloneObserverSyncScreen(
    viewModel: StandaloneObserverSyncViewModel,
    syncRequestPromptDays: Int? = null,
    onDismissSyncRequestPrompt: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedRangeName by rememberSaveable { mutableStateOf(ObserverExportRange.SINCE_LAST_EXPORT.name) }
    var isExporting by remember { mutableStateOf(false) }
    var showLatestQrDialog by rememberSaveable { mutableStateOf(false) }

    val selectedRange = runCatching { ObserverExportRange.valueOf(selectedRangeName) }
        .getOrDefault(ObserverExportRange.SINCE_LAST_EXPORT)

    val lastExportMillis = state.preferences.lastExportedAtEpochMillis
    val lastExportLabel = remember(lastExportMillis) {
        if (lastExportMillis <= 0L) {
            null
        } else {
            DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(lastExportMillis))
        }
    }

    val sinceLastLogs = remember(state.allLogs, lastExportMillis, state.today) {
        ObserverSyncManager.filterForExport(state.allLogs, ObserverExportRange.SINCE_LAST_EXPORT, lastExportMillis, state.today)
    }
    val last30Logs = remember(state.allLogs, lastExportMillis, state.today) {
        ObserverSyncManager.filterForExport(state.allLogs, ObserverExportRange.LAST_30_DAYS, lastExportMillis, state.today)
    }
    val allLogs = remember(state.allLogs) { state.allLogs.sortedBy { it.date } }
    val latestLog = remember(allLogs) { allLogs.lastOrNull() }

    val chosenLogs = when (selectedRange) {
        ObserverExportRange.SINCE_LAST_EXPORT -> sinceLastLogs
        ObserverExportRange.LAST_30_DAYS -> last30Logs
        ObserverExportRange.ALL_DATA -> allLogs
    }

    LaunchedEffect(syncRequestPromptDays, sinceLastLogs.size, last30Logs.size, allLogs.size) {
        if (syncRequestPromptDays != null) {
            selectedRangeName = when {
                sinceLastLogs.isNotEmpty() -> ObserverExportRange.SINCE_LAST_EXPORT.name
                last30Logs.isNotEmpty() -> ObserverExportRange.LAST_30_DAYS.name
                else -> ObserverExportRange.ALL_DATA.name
            }
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "intro") {
                Text(
                    text = stringResource(R.string.standalone_sync_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (syncRequestPromptDays != null) {
                item(key = "sync_requested_banner") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Sync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = stringResource(R.string.standalone_sync_requested_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = stringResource(R.string.standalone_sync_requested_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            IconButton(onClick = onDismissSyncRequestPrompt) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "range_card") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.standalone_sync_range_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = lastExportLabel?.let {
                                stringResource(R.string.standalone_sync_last_export, it)
                            } ?: stringResource(R.string.standalone_sync_never_exported),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        Column(modifier = Modifier.selectableGroup()) {
                            ExportRangeRow(
                                title = stringResource(R.string.standalone_sync_since_last),
                                subtitle = stringResource(R.string.standalone_sync_entries_count, sinceLastLogs.size),
                                selected = selectedRange == ObserverExportRange.SINCE_LAST_EXPORT,
                                onClick = { selectedRangeName = ObserverExportRange.SINCE_LAST_EXPORT.name },
                            )
                            ExportRangeRow(
                                title = stringResource(R.string.standalone_sync_last_30),
                                subtitle = stringResource(R.string.standalone_sync_entries_count, last30Logs.size),
                                selected = selectedRange == ObserverExportRange.LAST_30_DAYS,
                                onClick = { selectedRangeName = ObserverExportRange.LAST_30_DAYS.name },
                            )
                            ExportRangeRow(
                                title = stringResource(R.string.standalone_sync_all_data),
                                subtitle = stringResource(R.string.standalone_sync_entries_count, allLogs.size),
                                selected = selectedRange == ObserverExportRange.ALL_DATA,
                                onClick = { selectedRangeName = ObserverExportRange.ALL_DATA.name },
                            )
                        }
                    }
                }
            }

            item(key = "export_btn") {
                Button(
                    enabled = chosenLogs.isNotEmpty() && !isExporting,
                    onClick = {
                        scope.launch {
                            isExporting = true
                            try {
                                val exported = viewModel.exportLogs(chosenLogs)
                                onDismissSyncRequestPrompt()
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/octet-stream"
                                    putExtra(Intent.EXTRA_STREAM, exported.contentUri)
                                    putExtra(Intent.EXTRA_SUBJECT, "Moodband Observer Sync (${exported.entryCount} days)")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(
                                    Intent.createChooser(shareIntent, "Share .moodband File"),
                                )
                            } catch (t: Throwable) {
                                snackbarHostState.showSnackbar("Export failed: ${t.message ?: "Unknown error"}")
                            } finally {
                                isExporting = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.standalone_sync_exporting))
                    } else {
                        Icon(Icons.Outlined.FileUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            stringResource(
                                R.string.standalone_sync_export_btn,
                                chosenLogs.size,
                            ),
                        )
                    }
                }
            }

            item(key = "how_it_works") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.standalone_sync_how_it_works),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            if (latestLog != null) {
                item(key = "quick_single_day_share") {
                    val shortDateFmt = remember { DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()) }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.standalone_sync_quick_single_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(
                                    R.string.standalone_sync_quick_single_body,
                                    latestLog.date.format(shortDateFmt),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = { showLatestQrDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.standalone_sync_quick_single_btn))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLatestQrDialog && latestLog != null) {
        SingleDayObsShareDialog(
            log = latestLog,
            onDismiss = { showLatestQrDialog = false },
        )
    }
}

@Composable
private fun ExportRangeRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
