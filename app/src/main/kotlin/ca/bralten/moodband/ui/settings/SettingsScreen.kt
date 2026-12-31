package ca.bralten.moodband.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.bralten.moodband.R
import ca.bralten.moodband.data.exchange.CompanionSyncReminderEvaluator
import ca.bralten.moodband.data.exchange.CompanionSyncReminderState
import ca.bralten.moodband.data.health.HealthConnectAvailability
import ca.bralten.moodband.data.health.HealthConnectSleepRepository
import ca.bralten.moodband.data.health.HealthConnectSleepSource
import ca.bralten.moodband.data.health.SleepBatchFetchResult
import ca.bralten.moodband.data.health.SleepRawRecordsResult
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.data.repository.MedicationRepository
import ca.bralten.moodband.data.repository.MoodLogRepository
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.AppModality
import ca.bralten.moodband.domain.model.ManualSleepReminderMode
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.SleepSource
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.domain.model.ThreePeriodReminderMode
import ca.bralten.moodband.domain.model.UserPreferences
import ca.bralten.moodband.export.GeneratedDebugSleepExport
import ca.bralten.moodband.export.HealthConnectSleepDebugExporter
import ca.bralten.moodband.notifications.ReminderScheduler
import ca.bralten.moodband.ui.common.formatLocalTime
import ca.bralten.moodband.ui.exchange.PasteObserverLinkDialog
import ca.bralten.moodband.ui.exchange.QrCodeHelper
import ca.bralten.moodband.ui.exchange.RequestCompanionSyncDialog
import ca.bralten.moodband.ui.exchange.SeedConfigShareDialog
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val activeMedicationCount: Int = 0,
    val healthConnectAvailability: HealthConnectAvailability = HealthConnectAvailability.UNAVAILABLE,
    val hasHealthConnectPermission: Boolean = false,
    val discoveredSleepSources: List<HealthConnectSleepSource> = emptyList(),
    val isLoadingSleepSources: Boolean = false,
    val isResyncingSleep: Boolean = false,
    val isExportingDebugSleep: Boolean = false,
    val companionSyncState: CompanionSyncReminderState = CompanionSyncReminderState(),
)

private data class HealthConnectUiSlice(
    val availability: HealthConnectAvailability,
    val hasPermission: Boolean,
    val discoveredSources: List<HealthConnectSleepSource> = emptyList(),
    val isLoadingSources: Boolean = false,
    val isResyncingSleep: Boolean = false,
    val isExportingDebugSleep: Boolean = false,
    val companionSyncState: CompanionSyncReminderState = CompanionSyncReminderState(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    medicationRepository: MedicationRepository,
    private val moodLogRepository: MoodLogRepository,
    private val healthConnectRepository: HealthConnectSleepRepository,
    private val healthConnectSleepDebugExporter: HealthConnectSleepDebugExporter,
    private val reminderScheduler: ReminderScheduler,
    private val observerLogRepository: ObserverLogRepository? = null,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    private val hcState = MutableStateFlow(
        HealthConnectUiSlice(
            availability = healthConnectRepository.getAvailability(),
            hasPermission = false,
        ),
    )

    private val companionStatusesFlow = preferencesRepository.preferences
        .map { it.localSubjectId }
        .distinctUntilChanged()
        .flatMapLatest { subjectId ->
            if (observerLogRepository == null || subjectId.isBlank()) {
                flowOf(emptyList())
            } else {
                observerLogRepository.observeCompanionSyncStatuses(subjectId)
            }
        }

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferences,
        medicationRepository.observeActiveMedications(),
        hcState,
        companionStatusesFlow,
    ) { prefs, meds, hc, companionStatuses ->
        val syncState = CompanionSyncReminderEvaluator.evaluate(
            statuses = companionStatuses,
            thresholdDays = prefs.companionSyncReminderDays,
            today = LocalDate.now(clock),
            reminderEnabledAtEpochMillis = prefs.companionSyncReminderEnabledAtEpochMillis,
            nowEpochMillis = clock.millis(),
        )
        SettingsUiState(
            preferences = prefs,
            activeMedicationCount = meds.size,
            healthConnectAvailability = hc.availability,
            hasHealthConnectPermission = hc.hasPermission,
            discoveredSleepSources = hc.discoveredSources,
            isLoadingSleepSources = hc.isLoadingSources,
            isResyncingSleep = hc.isResyncingSleep,
            isExportingDebugSleep = hc.isExportingDebugSleep,
            companionSyncState = syncState,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        refreshHealthConnectStatus()
    }

    fun refreshHealthConnectStatus() {
        viewModelScope.launch {
            val avail = healthConnectRepository.getAvailability()
            val perm = if (avail == HealthConnectAvailability.AVAILABLE) {
                healthConnectRepository.hasSleepPermission()
            } else {
                false
            }
            if (avail == HealthConnectAvailability.AVAILABLE && perm) {
                hcState.value = hcState.value.copy(
                    availability = avail,
                    hasPermission = true,
                    isLoadingSources = true,
                )
                val sources = healthConnectRepository.discoverSleepSources()
                hcState.value = hcState.value.copy(
                    availability = avail,
                    hasPermission = true,
                    discoveredSources = sources,
                    isLoadingSources = false,
                )
            } else {
                hcState.value = hcState.value.copy(
                    availability = avail,
                    hasPermission = false,
                    discoveredSources = emptyList(),
                    isLoadingSources = false,
                )
            }
        }
    }

    fun setPreferredHealthConnectSleepSource(packageName: String?) {
        viewModelScope.launch {
            preferencesRepository.setPreferredHealthConnectSleepSource(packageName)
        }
    }

    fun resyncHealthConnectSleep() {
        if (hcState.value.isResyncingSleep) return
        viewModelScope.launch {
            hcState.value = hcState.value.copy(isResyncingSleep = true)
            try {
                val preferredSource = preferencesRepository.getCurrent().preferredHealthConnectSleepSource
                val hcLogs = moodLogRepository.getAllLogs()
                    .filter { it.sleepSource == SleepSource.HEALTH_CONNECT }
                if (hcLogs.isEmpty()) {
                    _events.tryEmit("No previously synced Health Connect sleep entries to update.")
                    return@launch
                }

                when (
                    val result = healthConnectRepository.fetchSleepForWakeDates(
                        wakeDates = hcLogs.map { it.date }.toSet(),
                        preferredSourcePackage = preferredSource,
                    )
                ) {
                    is SleepBatchFetchResult.Success -> {
                        var updatedCount = 0
                        for (log in hcLogs) {
                            val data = result.byDate[log.date] ?: continue
                            val changed = log.sleepMinutes != data.totalMinutes ||
                                log.sleepDeepMinutes != data.deepMinutes ||
                                log.sleepRemMinutes != data.remMinutes ||
                                log.sleepLightMinutes != data.lightMinutes
                            if (changed) {
                                moodLogRepository.saveDailyLog(
                                    log.copy(
                                        sleepMinutes = data.totalMinutes,
                                        sleepSource = SleepSource.HEALTH_CONNECT,
                                        sleepRemMinutes = data.remMinutes,
                                        sleepLightMinutes = data.lightMinutes,
                                        sleepDeepMinutes = data.deepMinutes,
                                    ),
                                )
                                updatedCount++
                            }
                        }
                        val sources = healthConnectRepository.discoverSleepSources()
                        hcState.value = hcState.value.copy(discoveredSources = sources)
                        if (updatedCount > 0) {
                            _events.tryEmit("Re-synced Health Connect sleep: updated $updatedCount of ${hcLogs.size} day(s).")
                        } else {
                            _events.tryEmit("All ${hcLogs.size} Health Connect sleep day(s) are already up to date.")
                        }
                    }
                    SleepBatchFetchResult.PermissionMissing -> {
                        hcState.value = hcState.value.copy(hasPermission = false)
                        _events.tryEmit("Grant Health Connect sleep read permission to re-sync.")
                    }
                    SleepBatchFetchResult.Unavailable -> {
                        _events.tryEmit("Health Connect is unavailable.")
                    }
                    is SleepBatchFetchResult.Error -> {
                        _events.tryEmit("Re-sync failed: ${result.message}")
                    }
                }
            } finally {
                hcState.value = hcState.value.copy(isResyncingSleep = false)
            }
        }
    }

    fun exportRawHealthConnectSleep(onShareReady: (GeneratedDebugSleepExport) -> Unit) {
        if (hcState.value.isExportingDebugSleep) return
        viewModelScope.launch {
            hcState.value = hcState.value.copy(isExportingDebugSleep = true)
            try {
                when (val result = healthConnectRepository.fetchAllRawSleepRecords()) {
                    is SleepRawRecordsResult.Success -> {
                        val preferredSource = preferencesRepository.getCurrent().preferredHealthConnectSleepSource
                        val exported = healthConnectSleepDebugExporter.exportRawSleepRecords(
                            records = result.records,
                            preferredSourcePackage = preferredSource,
                            labelForPackage = healthConnectRepository::resolveAppLabel,
                        )
                        onShareReady(exported)
                    }
                    SleepRawRecordsResult.PermissionMissing -> {
                        hcState.value = hcState.value.copy(hasPermission = false)
                        _events.tryEmit("Grant Health Connect sleep read permission to export raw records.")
                    }
                    SleepRawRecordsResult.Unavailable -> {
                        _events.tryEmit("Health Connect is unavailable.")
                    }
                    is SleepRawRecordsResult.Error -> {
                        _events.tryEmit("Debug export failed: ${result.message}")
                    }
                }
            } catch (t: Throwable) {
                _events.tryEmit("Debug export failed: ${t.message ?: "Unknown error"}")
            } finally {
                hcState.value = hcState.value.copy(isExportingDebugSleep = false)
            }
        }
    }

    fun setOvernightCutoff(hour: Int, minute: Int) {
        viewModelScope.launch {
            preferencesRepository.setOvernightCutoffMinutes(hour * 60 + minute)
        }
    }

    fun setSleepTrackingMode(mode: SleepTrackingMode) {
        viewModelScope.launch {
            preferencesRepository.setSleepTrackingMode(mode)
            val updated = preferencesRepository.getCurrent()
            reminderScheduler.syncSchedules(updated)
            if (mode == SleepTrackingMode.HEALTH_CONNECT) {
                refreshHealthConnectStatus()
            }
        }
    }

    fun setManualSleepReminderMode(mode: ManualSleepReminderMode) {
        viewModelScope.launch {
            preferencesRepository.setManualSleepReminderMode(mode)
            reminderScheduler.syncSchedules(preferencesRepository.getCurrent())
        }
    }

    fun setMoodReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setMoodReminderEnabled(enabled)
            reminderScheduler.syncSchedules(preferencesRepository.getCurrent())
        }
    }

    fun setMoodReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            preferencesRepository.setMoodReminderTimeMinutes(hour * 60 + minute)
            reminderScheduler.syncSchedules(preferencesRepository.getCurrent())
        }
    }

    fun setSleepReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            preferencesRepository.setSleepReminderTimeMinutes(hour * 60 + minute)
            reminderScheduler.syncSchedules(preferencesRepository.getCurrent())
        }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDynamicColorEnabled(enabled)
        }
    }

    fun setPassThePhoneObserverEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setPassThePhoneObserverEnabled(enabled)
        }
    }

    fun setPassThePhoneObserverLabel(label: String) {
        viewModelScope.launch {
            preferencesRepository.setPassThePhoneObserverLabel(label)
        }
    }

    fun setDefaultMoodLoggingMode(mode: MoodLoggingMode) {
        viewModelScope.launch {
            preferencesRepository.setDefaultMoodLoggingMode(mode)
        }
    }

    fun setThreePeriodReminderMode(mode: ThreePeriodReminderMode) {
        viewModelScope.launch {
            preferencesRepository.setThreePeriodReminderMode(mode)
        }
    }

    fun setPassThePhoneDefaultMoodMode(mode: MoodLoggingMode) {
        viewModelScope.launch {
            preferencesRepository.setPassThePhoneDefaultMoodMode(mode)
        }
    }

    fun setCompanionSyncReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setCompanionSyncReminderEnabled(enabled, clock.millis())
            reminderScheduler.syncSchedules(preferencesRepository.getCurrent())
        }
    }

    fun setCompanionSyncReminderDays(days: Int) {
        viewModelScope.launch {
            preferencesRepository.setCompanionSyncReminderDays(days)
        }
    }

    fun switchToStandaloneObserverMode() {
        viewModelScope.launch {
            preferencesRepository.setAppModality(AppModality.STANDALONE_OBSERVER, markChoiceCompleted = true)
            reminderScheduler.syncSchedules(preferencesRepository.getCurrent())
        }
    }

    class Factory(
        private val preferencesRepository: UserPreferencesRepository,
        private val medicationRepository: MedicationRepository,
        private val moodLogRepository: MoodLogRepository,
        private val healthConnectRepository: HealthConnectSleepRepository,
        private val healthConnectSleepDebugExporter: HealthConnectSleepDebugExporter,
        private val reminderScheduler: ReminderScheduler,
        private val observerLogRepository: ObserverLogRepository? = null,
        private val clock: Clock = Clock.systemDefaultZone(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                preferencesRepository = preferencesRepository,
                medicationRepository = medicationRepository,
                moodLogRepository = moodLogRepository,
                healthConnectRepository = healthConnectRepository,
                healthConnectSleepDebugExporter = healthConnectSleepDebugExporter,
                reminderScheduler = reminderScheduler,
                observerLogRepository = observerLogRepository,
                clock = clock,
            ) as T
        }
    }
}

private enum class ActiveTimePickerTarget {
    OVERNIGHT_CUTOFF,
    MOOD_REMINDER,
    SLEEP_REMINDER,
}

private enum class PendingNotificationAction {
    MOOD_REMINDER,
    MORNING_SLEEP_REMINDER,
    COMPANION_SYNC_REMINDER,
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    healthConnectRepository: HealthConnectSleepRepository,
    onNavigateToIndicators: () -> Unit = {},
    onNavigateToObserverIndicators: () -> Unit = {},
    onNavigateToMedications: () -> Unit,
    onNavigateToExport: () -> Unit,
    onImportMoodbandUri: (Uri) -> Unit = {},
    onHandleObserverUri: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.preferences
    val context = LocalContext.current
    val isDebugBuild = remember(context) {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var timePickerTargetName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingNotificationActionName by rememberSaveable { mutableStateOf<String?>(null) }
    var showObserverLabelDialog by rememberSaveable { mutableStateOf(false) }
    var showSeedConfigDialog by rememberSaveable { mutableStateOf(false) }
    var showSwitchToObserverDialog by rememberSaveable { mutableStateOf(false) }
    var showSingleDayIntakeChooser by rememberSaveable { mutableStateOf(false) }
    var showPasteObsLinkDialog by rememberSaveable { mutableStateOf(false) }
    var showSyncReminderDaysDialog by rememberSaveable { mutableStateOf(false) }
    var showRequestSyncDialog by rememberSaveable { mutableStateOf(false) }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportMoodbandUri(uri)
        }
    }

    val deniedMessage = stringResource(R.string.settings_notif_denied)
    val openSettingsLabel = stringResource(R.string.action_open_settings)

    fun showNotificationDeniedSnackbar() {
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = deniedMessage,
                actionLabel = openSettingsLabel,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                runCatching { context.startActivity(intent) }
            }
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingNotificationActionName
            ?.let { runCatching { PendingNotificationAction.valueOf(it) }.getOrNull() }
        pendingNotificationActionName = null
        if (granted) {
            when (action) {
                PendingNotificationAction.MOOD_REMINDER -> viewModel.setMoodReminderEnabled(true)
                PendingNotificationAction.MORNING_SLEEP_REMINDER ->
                    viewModel.setManualSleepReminderMode(ManualSleepReminderMode.MORNING_REMINDER)
                PendingNotificationAction.COMPANION_SYNC_REMINDER ->
                    viewModel.setCompanionSyncReminderEnabled(true)
                null -> Unit
            }
        } else {
            showNotificationDeniedSnackbar()
        }
    }

    fun requestNotificationAction(action: PendingNotificationAction, onGrantedImmediately: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                onGrantedImmediately()
            } else {
                pendingNotificationActionName = action.name
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            onGrantedImmediately()
        }
    }

    val hcPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) {
        viewModel.refreshHealthConnectStatus()
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshHealthConnectStatus()
        onPauseOrDispose {}
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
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
            // 1. Temporal Rules (Overnight Cutoff)
            item(key = "cutoff_section") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_cutoff_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.settings_cutoff_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { timePickerTargetName = ActiveTimePickerTarget.OVERNIGHT_CUTOFF.name }
                                .padding(vertical = 6.dp),
                        ) {
                            Text(
                                stringResource(R.string.settings_cutoff_time_label),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = formatLocalTime(context, prefs.overnightCutoffTime),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            // 1b. Default Mood Logging Mode
            item(key = "mood_mode_section") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_mood_mode_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.settings_mood_mode_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(modifier = Modifier.selectableGroup()) {
                            SleepModeOptionRow(
                                title = stringResource(R.string.settings_mood_mode_full_day),
                                subtitle = stringResource(R.string.settings_mood_mode_full_day_desc),
                                selected = prefs.defaultMoodLoggingMode == MoodLoggingMode.FULL_DAY,
                                onClick = { viewModel.setDefaultMoodLoggingMode(MoodLoggingMode.FULL_DAY) },
                                tag = "mood_mode_full_day",
                            )
                            SleepModeOptionRow(
                                title = stringResource(R.string.settings_mood_mode_three_period),
                                subtitle = stringResource(R.string.settings_mood_mode_three_period_desc),
                                selected = prefs.defaultMoodLoggingMode == MoodLoggingMode.THREE_PERIOD,
                                onClick = { viewModel.setDefaultMoodLoggingMode(MoodLoggingMode.THREE_PERIOD) },
                                tag = "mood_mode_three_period",
                            )
                        }
                    }
                }
            }

            // 2. Sleep Tracking Mode (3 mutually exclusive modes)
            item(key = "sleep_mode_section") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_sleep_mode_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(8.dp))

                        Column(modifier = Modifier.selectableGroup()) {
                            SleepModeOptionRow(
                                title = stringResource(R.string.settings_sleep_disabled),
                                subtitle = stringResource(R.string.settings_sleep_disabled_desc),
                                selected = prefs.sleepTrackingMode == SleepTrackingMode.DISABLED,
                                onClick = { viewModel.setSleepTrackingMode(SleepTrackingMode.DISABLED) },
                                tag = "sleep_mode_disabled",
                            )
                            SleepModeOptionRow(
                                title = stringResource(R.string.settings_sleep_manual),
                                subtitle = stringResource(R.string.settings_sleep_manual_desc),
                                selected = prefs.sleepTrackingMode == SleepTrackingMode.MANUAL,
                                onClick = { viewModel.setSleepTrackingMode(SleepTrackingMode.MANUAL) },
                                tag = "sleep_mode_manual",
                            )
                            SleepModeOptionRow(
                                title = stringResource(R.string.settings_sleep_hc),
                                subtitle = stringResource(R.string.settings_sleep_hc_desc),
                                selected = prefs.sleepTrackingMode == SleepTrackingMode.HEALTH_CONNECT,
                                onClick = { viewModel.setSleepTrackingMode(SleepTrackingMode.HEALTH_CONNECT) },
                                tag = "sleep_mode_hc",
                            )
                        }

                        if (prefs.sleepTrackingMode == SleepTrackingMode.MANUAL) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Text(
                                text = stringResource(R.string.settings_manual_sleep_timing),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Column(modifier = Modifier.selectableGroup()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(
                                            selected = prefs.manualSleepReminderMode == ManualSleepReminderMode.MORNING_REMINDER,
                                            onClick = {
                                                requestNotificationAction(PendingNotificationAction.MORNING_SLEEP_REMINDER) {
                                                    viewModel.setManualSleepReminderMode(ManualSleepReminderMode.MORNING_REMINDER)
                                                }
                                            },
                                            role = Role.RadioButton,
                                        )
                                        .padding(vertical = 8.dp),
                                ) {
                                    RadioButton(
                                        selected = prefs.manualSleepReminderMode == ManualSleepReminderMode.MORNING_REMINDER,
                                        onClick = null,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.settings_manual_morning_reminder), modifier = Modifier.weight(1f))
                                }
                                if (prefs.manualSleepReminderMode == ManualSleepReminderMode.MORNING_REMINDER) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { timePickerTargetName = ActiveTimePickerTarget.SLEEP_REMINDER.name }
                                            .padding(start = 48.dp, top = 4.dp, bottom = 6.dp),
                                    ) {
                                        Text(
                                            stringResource(R.string.settings_morning_reminder_time),
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Text(
                                            text = formatLocalTime(context, prefs.sleepReminderTime),
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(
                                            selected = prefs.manualSleepReminderMode == ManualSleepReminderMode.WITH_MOOD_CHECKIN,
                                            onClick = {
                                                viewModel.setManualSleepReminderMode(ManualSleepReminderMode.WITH_MOOD_CHECKIN)
                                            },
                                            role = Role.RadioButton,
                                        )
                                        .padding(vertical = 8.dp),
                                ) {
                                    RadioButton(
                                        selected = prefs.manualSleepReminderMode == ManualSleepReminderMode.WITH_MOOD_CHECKIN,
                                        onClick = null,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.settings_manual_with_mood), modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        if (prefs.sleepTrackingMode == SleepTrackingMode.HEALTH_CONNECT) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            when (state.healthConnectAvailability) {
                                HealthConnectAvailability.AVAILABLE -> {
                                    if (state.hasHealthConnectPermission) {
                                        Text(
                                            text = stringResource(R.string.settings_hc_granted),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = stringResource(R.string.settings_hc_source_title),
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_hc_source_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))

                                        val savedSource = prefs.preferredHealthConnectSleepSource
                                        val sourceOptions = remember(state.discoveredSleepSources, savedSource) {
                                            if (savedSource != null && state.discoveredSleepSources.none { it.packageName == savedSource }) {
                                                state.discoveredSleepSources + HealthConnectSleepSource(
                                                    packageName = savedSource,
                                                    appName = healthConnectRepository.resolveAppLabel(savedSource),
                                                )
                                            } else {
                                                state.discoveredSleepSources
                                            }
                                        }

                                        Column(modifier = Modifier.selectableGroup()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .selectable(
                                                        selected = savedSource == null,
                                                        onClick = { viewModel.setPreferredHealthConnectSleepSource(null) },
                                                        role = Role.RadioButton,
                                                    )
                                                    .padding(vertical = 6.dp),
                                            ) {
                                                RadioButton(selected = savedSource == null, onClick = null)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = stringResource(R.string.settings_hc_source_auto),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.settings_hc_source_auto_desc),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }

                                            for (source in sourceOptions) {
                                                val isSelected = savedSource == source.packageName
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .selectable(
                                                            selected = isSelected,
                                                            onClick = {
                                                                viewModel.setPreferredHealthConnectSleepSource(source.packageName)
                                                            },
                                                            role = Role.RadioButton,
                                                        )
                                                        .padding(vertical = 6.dp),
                                                ) {
                                                    RadioButton(selected = isSelected, onClick = null)
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = source.appName,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.Medium,
                                                        )
                                                        if (source.appName != source.packageName) {
                                                            Text(
                                                                text = source.packageName,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (!state.isLoadingSleepSources && sourceOptions.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.settings_hc_source_none_found),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(10.dp))
                                        OutlinedButton(
                                            enabled = !state.isResyncingSleep,
                                            onClick = { viewModel.resyncHealthConnectSleep() },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            if (state.isResyncingSleep) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(stringResource(R.string.settings_hc_resyncing_btn))
                                            } else {
                                                Icon(Icons.Outlined.Refresh, contentDescription = null)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(stringResource(R.string.settings_hc_resync_btn))
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.settings_hc_resync_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (isDebugBuild) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            TextButton(
                                                enabled = !state.isExportingDebugSleep,
                                                onClick = {
                                                    viewModel.exportRawHealthConnectSleep { exported ->
                                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                            type = "application/json"
                                                            putExtra(Intent.EXTRA_STREAM, exported.contentUri)
                                                            putExtra(
                                                                Intent.EXTRA_SUBJECT,
                                                                "Moodband Raw Health Connect Sleep Debug",
                                                            )
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        context.startActivity(
                                                            Intent.createChooser(
                                                                shareIntent,
                                                                "Share Raw Health Connect Sleep JSON",
                                                            ),
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                if (state.isExportingDebugSleep) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp,
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(stringResource(R.string.settings_hc_debug_exporting_btn))
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Outlined.BugReport,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(stringResource(R.string.settings_hc_debug_export_btn))
                                                }
                                            }
                                        }
                                    } else {
                                        FilledTonalButton(
                                            onClick = {
                                                hcPermissionLauncher.launch(healthConnectRepository.requiredPermissions)
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(stringResource(R.string.log_grant_hc_permission))
                                        }
                                    }
                                }
                                HealthConnectAvailability.UPDATE_REQUIRED,
                                HealthConnectAvailability.UNAVAILABLE -> {
                                    Text(
                                        text = stringResource(R.string.settings_hc_unavailable),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(healthConnectRepository.buildHealthConnectInstallOrSettingsIntent())
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(stringResource(R.string.settings_hc_open))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Mood Check-in Reminder
            item(key = "mood_reminder_section") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.settings_mood_reminder_title),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = prefs.moodReminderEnabled,
                                onCheckedChange = { wantEnabled ->
                                    if (wantEnabled) {
                                        requestNotificationAction(PendingNotificationAction.MOOD_REMINDER) {
                                            viewModel.setMoodReminderEnabled(true)
                                        }
                                    } else {
                                        viewModel.setMoodReminderEnabled(false)
                                    }
                                },
                            )
                        }
                        if (prefs.moodReminderEnabled) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { timePickerTargetName = ActiveTimePickerTarget.MOOD_REMINDER.name }
                                    .padding(vertical = 6.dp),
                            ) {
                                Text(stringResource(R.string.settings_reminder_time_label), modifier = Modifier.weight(1f))
                                Text(
                                    text = formatLocalTime(context, prefs.moodReminderTime),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Text(
                                text = stringResource(R.string.settings_reminder_three_period_title),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = stringResource(R.string.settings_reminder_three_period_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Column(modifier = Modifier.selectableGroup()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(
                                            selected = prefs.threePeriodReminderMode == ThreePeriodReminderMode.EVENING_ONLY,
                                            onClick = { viewModel.setThreePeriodReminderMode(ThreePeriodReminderMode.EVENING_ONLY) },
                                            role = Role.RadioButton,
                                        )
                                        .padding(vertical = 6.dp),
                                ) {
                                    RadioButton(
                                        selected = prefs.threePeriodReminderMode == ThreePeriodReminderMode.EVENING_ONLY,
                                        onClick = null,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.settings_reminder_evening_only))
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(
                                            selected = prefs.threePeriodReminderMode == ThreePeriodReminderMode.ALL_THREE_SLOTS,
                                            onClick = { viewModel.setThreePeriodReminderMode(ThreePeriodReminderMode.ALL_THREE_SLOTS) },
                                            role = Role.RadioButton,
                                        )
                                        .padding(vertical = 6.dp),
                                ) {
                                    RadioButton(
                                        selected = prefs.threePeriodReminderMode == ThreePeriodReminderMode.ALL_THREE_SLOTS,
                                        onClick = null,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.settings_reminder_all_three))
                                }
                            }
                        }
                    }
                }
            }

            // 3b. Observer Check-in (Pass-the-Phone)
            item(key = "observer_section") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.PeopleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_observer_title),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    stringResource(R.string.settings_observer_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = prefs.passThePhoneObserverEnabled,
                                onCheckedChange = { viewModel.setPassThePhoneObserverEnabled(it) },
                                modifier = Modifier.testTag("settings_observer_toggle"),
                            )
                        }
                        if (prefs.passThePhoneObserverEnabled) {
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showObserverLabelDialog = true }
                                    .padding(vertical = 10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.settings_observer_label_title),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        text = prefs.passThePhoneObserverLabel.ifBlank {
                                            stringResource(R.string.settings_observer_label_default)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                            HorizontalDivider()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onNavigateToObserverIndicators)
                                    .padding(vertical = 10.dp)
                                    .testTag("settings_observer_indicators_row"),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.settings_observer_indicators_title),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        text = if (prefs.passThePhoneIndicators.isEmpty()) {
                                            stringResource(R.string.settings_indicators_none_enabled)
                                        } else {
                                            stringResource(
                                                R.string.settings_indicators_active_count,
                                                prefs.passThePhoneIndicators.size,
                                                OrthogonalIndicator.entries.size,
                                            )
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                            HorizontalDivider()
                            Column(modifier = Modifier.padding(vertical = 10.dp)) {
                                Text(
                                    stringResource(R.string.settings_observer_default_mode_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.selectableGroup(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .selectable(
                                                selected = prefs.passThePhoneDefaultMoodMode == MoodLoggingMode.FULL_DAY,
                                                onClick = { viewModel.setPassThePhoneDefaultMoodMode(MoodLoggingMode.FULL_DAY) },
                                                role = Role.RadioButton,
                                            )
                                            .padding(vertical = 4.dp),
                                    ) {
                                        RadioButton(
                                            selected = prefs.passThePhoneDefaultMoodMode == MoodLoggingMode.FULL_DAY,
                                            onClick = null,
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.settings_observer_default_mode_full))
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .selectable(
                                                selected = prefs.passThePhoneDefaultMoodMode == MoodLoggingMode.THREE_PERIOD,
                                                onClick = { viewModel.setPassThePhoneDefaultMoodMode(MoodLoggingMode.THREE_PERIOD) },
                                                role = Role.RadioButton,
                                            )
                                            .padding(vertical = 4.dp),
                                    ) {
                                        RadioButton(
                                            selected = prefs.passThePhoneDefaultMoodMode == MoodLoggingMode.THREE_PERIOD,
                                            onClick = null,
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.settings_observer_default_mode_three))
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSeedConfigDialog = true }
                                .padding(vertical = 10.dp),
                        ) {
                            Icon(Icons.Outlined.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_share_seed_config_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    stringResource(R.string.settings_share_seed_config_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { importFileLauncher.launch(arrayOf("*/*")) }
                                .padding(vertical = 10.dp),
                        ) {
                            Icon(Icons.Outlined.FileUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_import_moodband_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    stringResource(R.string.settings_import_moodband_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSingleDayIntakeChooser = true }
                                .padding(vertical = 10.dp),
                        ) {
                            Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_scan_single_day_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    stringResource(R.string.settings_scan_single_day_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        ) {
                            Icon(Icons.Outlined.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_sync_reminder_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    stringResource(R.string.settings_sync_reminder_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = prefs.companionSyncReminderEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        requestNotificationAction(PendingNotificationAction.COMPANION_SYNC_REMINDER) {
                                            viewModel.setCompanionSyncReminderEnabled(true)
                                        }
                                    } else {
                                        viewModel.setCompanionSyncReminderEnabled(false)
                                    }
                                },
                            )
                        }
                        if (prefs.companionSyncReminderEnabled) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showSyncReminderDaysDialog = true }
                                    .padding(start = 36.dp, top = 4.dp, bottom = 10.dp),
                            ) {
                                Text(
                                    stringResource(R.string.settings_sync_reminder_after_label),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.settings_sync_reminder_days_value,
                                        prefs.companionSyncReminderDays,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showRequestSyncDialog = true }
                                .padding(vertical = 10.dp),
                        ) {
                            Icon(Icons.Outlined.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_request_sync_link_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = if (state.companionSyncState.hasStaleCompanions) {
                                        stringResource(
                                            R.string.settings_request_sync_link_overdue,
                                            state.companionSyncState.staleCompanions.size,
                                            prefs.companionSyncReminderDays,
                                        )
                                    } else {
                                        stringResource(R.string.settings_request_sync_link_desc)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (state.companionSyncState.hasStaleCompanions) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSwitchToObserverDialog = true }
                                .padding(vertical = 10.dp),
                        ) {
                            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_switch_to_observer_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    stringResource(R.string.settings_switch_to_observer_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    }
                }
            }

            // 4. Orthogonal Indicators, Medications & Export Navigation Rows
            item(key = "meds_and_export") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onNavigateToIndicators)
                                .padding(16.dp)
                                .testTag("settings_indicators_row"),
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_indicators_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (prefs.enabledIndicators.isEmpty()) {
                                        stringResource(R.string.settings_indicators_none_enabled)
                                    } else {
                                        stringResource(
                                            R.string.settings_indicators_active_count,
                                            prefs.enabledIndicators.size,
                                            OrthogonalIndicator.entries.size,
                                        )
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onNavigateToMedications)
                                .padding(16.dp),
                        ) {
                            Icon(Icons.Outlined.Medication, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_meds_master_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = stringResource(R.string.settings_meds_active_count, state.activeMedicationCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onNavigateToExport)
                                .padding(16.dp),
                        ) {
                            Icon(Icons.Outlined.FileDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_export_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = stringResource(R.string.settings_export_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    }
                }
            }

            // 5. Appearance & Local Backup Info
            item(key = "appearance_and_backup") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.settings_dynamic_color_title), style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = stringResource(R.string.settings_dynamic_color_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = prefs.dynamicColorEnabled,
                                    onCheckedChange = { viewModel.setDynamicColorEnabled(it) },
                                )
                            }
                            HorizontalDivider()
                        }
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Outlined.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(stringResource(R.string.settings_privacy_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = stringResource(R.string.settings_privacy_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val timePickerTarget = timePickerTargetName
        ?.let { runCatching { ActiveTimePickerTarget.valueOf(it) }.getOrNull() }
    timePickerTarget?.let { target ->
        val initialTime: LocalTime = when (target) {
            ActiveTimePickerTarget.OVERNIGHT_CUTOFF -> prefs.overnightCutoffTime
            ActiveTimePickerTarget.MOOD_REMINDER -> prefs.moodReminderTime
            ActiveTimePickerTarget.SLEEP_REMINDER -> prefs.sleepReminderTime
        }
        val title = when (target) {
            ActiveTimePickerTarget.OVERNIGHT_CUTOFF -> "Set Overnight Cutoff"
            ActiveTimePickerTarget.MOOD_REMINDER -> "Set Mood Reminder Time"
            ActiveTimePickerTarget.SLEEP_REMINDER -> "Set Morning Sleep Reminder"
        }
        TimePickerDialog(
            title = title,
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = DateFormat.is24HourFormat(context),
            onDismiss = { timePickerTargetName = null },
            onConfirm = { hour, minute ->
                when (target) {
                    ActiveTimePickerTarget.OVERNIGHT_CUTOFF -> viewModel.setOvernightCutoff(hour, minute)
                    ActiveTimePickerTarget.MOOD_REMINDER -> viewModel.setMoodReminderTime(hour, minute)
                    ActiveTimePickerTarget.SLEEP_REMINDER -> viewModel.setSleepReminderTime(hour, minute)
                }
                timePickerTargetName = null
            },
        )
    }

    if (showObserverLabelDialog) {
        var draftLabel by rememberSaveable(prefs.passThePhoneObserverLabel) {
            mutableStateOf(prefs.passThePhoneObserverLabel)
        }
        AlertDialog(
            onDismissRequest = { showObserverLabelDialog = false },
            title = { Text(stringResource(R.string.settings_observer_label_dialog_title)) },
            text = {
                OutlinedTextField(
                    value = draftLabel,
                    onValueChange = { draftLabel = it.take(32) },
                    label = { Text(stringResource(R.string.settings_observer_label_title)) },
                    placeholder = { Text(stringResource(R.string.observer_default_label)) },
                    singleLine = true,
                    supportingText = { Text(stringResource(R.string.settings_observer_label_dialog_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setPassThePhoneObserverLabel(draftLabel)
                        showObserverLabelDialog = false
                    },
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showObserverLabelDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showSeedConfigDialog) {
        SeedConfigShareDialog(
            prefs = prefs,
            onDismiss = { showSeedConfigDialog = false },
            onCustomizeIndicators = onNavigateToObserverIndicators,
        )
    }

    if (showSwitchToObserverDialog) {
        AlertDialog(
            onDismissRequest = { showSwitchToObserverDialog = false },
            title = { Text(stringResource(R.string.settings_switch_to_observer_dialog_title)) },
            text = { Text(stringResource(R.string.settings_switch_to_observer_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSwitchToObserverDialog = false
                        viewModel.switchToStandaloneObserverMode()
                    },
                ) {
                    Text(stringResource(R.string.action_switch))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchToObserverDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showSingleDayIntakeChooser) {
        AlertDialog(
            onDismissRequest = { showSingleDayIntakeChooser = false },
            title = { Text(stringResource(R.string.settings_scan_single_day_dialog_title)) },
            text = { Text(stringResource(R.string.settings_scan_single_day_dialog_body)) },
            confirmButton = {
                Button(onClick = {
                    showSingleDayIntakeChooser = false
                    QrCodeHelper.launchQrCodeScanner(
                        context = context,
                        onScanned = onHandleObserverUri,
                        onError = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                    )
                }) {
                    Text(stringResource(R.string.pairing_scan_short))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showSingleDayIntakeChooser = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(onClick = {
                        showSingleDayIntakeChooser = false
                        showPasteObsLinkDialog = true
                    }) {
                        Text(stringResource(R.string.pairing_paste_short))
                    }
                }
            },
        )
    }

    if (showPasteObsLinkDialog) {
        PasteObserverLinkDialog(
            onDismiss = { showPasteObsLinkDialog = false },
            onSubmit = { link ->
                showPasteObsLinkDialog = false
                onHandleObserverUri(link)
            },
        )
    }

    if (showSyncReminderDaysDialog) {
        var daysDraft by rememberSaveable(prefs.companionSyncReminderDays) {
            mutableStateOf(prefs.companionSyncReminderDays.toString())
        }
        val parsedDays = daysDraft.toIntOrNull()?.takeIf { it in 1..90 }
        AlertDialog(
            onDismissRequest = { showSyncReminderDaysDialog = false },
            title = { Text(stringResource(R.string.settings_sync_reminder_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.settings_sync_reminder_dialog_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (preset in listOf(7, 14, 21, 30)) {
                            FilterChip(
                                selected = parsedDays == preset,
                                onClick = { daysDraft = preset.toString() },
                                label = { Text("${preset}d") },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = daysDraft,
                        onValueChange = { input -> daysDraft = input.filter(Char::isDigit).take(2) },
                        label = { Text(stringResource(R.string.settings_sync_reminder_days_input_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = parsedDays != null,
                    onClick = {
                        parsedDays?.let { viewModel.setCompanionSyncReminderDays(it) }
                        showSyncReminderDaysDialog = false
                    },
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSyncReminderDaysDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showRequestSyncDialog) {
        RequestCompanionSyncDialog(
            subjectId = prefs.localSubjectId,
            staleCompanions = state.companionSyncState.staleCompanions,
            thresholdDays = prefs.companionSyncReminderDays,
            onDismiss = { showRequestSyncDialog = false },
        )
    }
}

@Composable
private fun SleepModeOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(vertical = 6.dp)
            .testTag(tag),
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    is24Hour: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = is24Hour,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = pickerState) },
        confirmButton = {
            Button(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
