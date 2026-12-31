package ca.bralten.moodband.ui.log

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.NightlightRound
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.bralten.moodband.R
import ca.bralten.moodband.data.health.HealthConnectAvailability
import ca.bralten.moodband.domain.model.DailyMedicationLog
import ca.bralten.moodband.domain.model.DayPeriod
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.MedicationMaster
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.SleepSource
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.domain.mood.FieveDunnerScale
import ca.bralten.moodband.domain.mood.MoodPeriodFormatting
import ca.bralten.moodband.ui.common.formatDurationCompact
import ca.bralten.moodband.ui.common.formatLocalTime
import ca.bralten.moodband.ui.exchange.CompanionSyncReminderCard
import ca.bralten.moodband.ui.exchange.RequestCompanionSyncDialog
import ca.bralten.moodband.ui.theme.LocalChartPalette
import ca.bralten.moodband.ui.theme.moodScoreColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class PickerKind { BASELINE, HIGH, LOW, MORNING, AFTERNOON, EVENING }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyLogScreen(
    viewModel: DailyLogViewModel,
    healthConnectPermissions: Set<String>,
    onNavigateToIndicators: () -> Unit = {},
    onNavigateToMedications: () -> Unit,
    onOpenPassThePhoneObserver: (LocalDate) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val activity = context as? Activity

    var activePickerKind by rememberSaveable { mutableStateOf<String?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var pendingDateChangeIso by rememberSaveable { mutableStateOf<String?>(null) }
    var showBackUnsavedDialog by rememberSaveable { mutableStateOf(false) }
    var editingMedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var showAdditionalMedSheet by rememberSaveable { mutableStateOf(false) }
    var showSleepOverrideDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteObserverDialog by rememberSaveable { mutableStateOf(false) }
    var showRequestSyncDialog by rememberSaveable { mutableStateOf(false) }
    var showSwitchToThreeDialog by rememberSaveable { mutableStateOf(false) }
    var showSwitchToFullDialog by rememberSaveable { mutableStateOf(false) }

    val hcPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (granted.containsAll(healthConnectPermissions)) {
            viewModel.refreshHealthConnectSleep(autoOnly = false)
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.onResumeRefreshClock()
        onPauseOrDispose {}
    }

    BackHandler(enabled = state.isDirty) {
        showBackUnsavedDialog = true
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val visibleIndicators = remember(state.preferences.enabledIndicators, state.indicatorScores) {
        OrthogonalIndicator.ordered(state.preferences.enabledIndicators + state.indicatorScores.keys)
    }

    LaunchedEffect(state.scrollToSleepTrigger, visibleIndicators.isNotEmpty()) {
        if (state.scrollToSleepTrigger > 0 && state.preferences.sleepTrackingMode != SleepTrackingMode.DISABLED) {
            val sleepItemIndex = if (visibleIndicators.isNotEmpty()) 3 else 2
            listState.animateScrollToItem(sleepItemIndex)
        }
    }

    fun requestDateSwitch(targetDate: LocalDate) {
        if (state.isDirty) {
            pendingDateChangeIso = targetDate.toString()
        } else {
            viewModel.selectDate(targetDate)
        }
    }

    val editingMedLog = editingMedKey?.let { key ->
        state.medicationLogs.firstOrNull { medKey(it) == key }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    if (state.isDirty) {
                        OutlinedButton(
                            onClick = { viewModel.discardUnsavedChanges() },
                            enabled = !state.isSaving,
                        ) {
                            Text(stringResource(R.string.action_discard))
                        }
                    }
                    Button(
                        onClick = { viewModel.saveCurrentEntry() },
                        enabled = state.canSave && !state.isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_entry_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                state.isSaving -> stringResource(R.string.action_saving)
                                state.hasExistingEntry -> stringResource(R.string.action_save_changes)
                                else -> stringResource(R.string.action_save_entry)
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .testTag("daily_log_list"),
        ) {
            item(key = "date_header") {
                DateNavigationHeader(
                    selectedDate = state.selectedDate,
                    effectiveDefaultDate = state.effectiveDefaultDate,
                    isOvernightAttribution = state.isOvernightCutoffAttribution,
                    cutoffFormatted = formatLocalTime(context, state.preferences.overnightCutoffTime),
                    onPrevDay = { requestDateSwitch(state.selectedDate.minusDays(1)) },
                    onNextDay = { requestDateSwitch(state.selectedDate.plusDays(1)) },
                    onOpenPicker = { showDatePicker = true },
                    onJumpDefault = { requestDateSwitch(state.effectiveDefaultDate) },
                )
            }

            item(key = "mood_card") {
                MoodEntryCard(
                    moodMode = state.moodMode,
                    baselineMood = state.baselineMood,
                    transientHigh = state.transientHigh,
                    transientLow = state.transientLow,
                    morningMood = state.morningMood,
                    afternoonMood = state.afternoonMood,
                    eveningMood = state.eveningMood,
                    dailyNote = state.dailyNote,
                    onPickBaseline = { activePickerKind = PickerKind.BASELINE.name },
                    onPickHigh = {
                        if (state.baselineMood != null) {
                            activePickerKind = PickerKind.HIGH.name
                        }
                    },
                    onPickLow = {
                        if (state.baselineMood != null) {
                            activePickerKind = PickerKind.LOW.name
                        }
                    },
                    onClearHigh = { viewModel.setTransientHigh(null) },
                    onClearLow = { viewModel.setTransientLow(null) },
                    onPickPeriod = { period ->
                        activePickerKind = when (period) {
                            DayPeriod.MORNING -> PickerKind.MORNING.name
                            DayPeriod.AFTERNOON -> PickerKind.AFTERNOON.name
                            DayPeriod.EVENING -> PickerKind.EVENING.name
                            DayPeriod.FULL_DAY -> PickerKind.BASELINE.name
                        }
                    },
                    onClearPeriod = { period -> viewModel.setPeriodMood(period, null) },
                    onRequestSwitchToThreePeriod = {
                        if (state.transientHigh != null || state.transientLow != null) {
                            showSwitchToThreeDialog = true
                        } else {
                            viewModel.switchToThreePeriodMode()
                        }
                    },
                    onRequestSwitchToFullDay = {
                        val filledCount = listOfNotNull(
                            state.morningMood,
                            state.afternoonMood,
                            state.eveningMood,
                        ).size
                        if (filledCount >= 2) {
                            showSwitchToFullDialog = true
                        } else {
                            viewModel.switchToFullDayMode()
                        }
                    },
                    onDailyNoteChange = { viewModel.setDailyNote(it) },
                )
            }

            if (visibleIndicators.isNotEmpty()) {
                item(key = "indicators_card") {
                    OrthogonalIndicatorsCard(
                        indicators = visibleIndicators,
                        enabledIndicators = state.preferences.enabledIndicators,
                        scores = state.indicatorScores,
                        onScoreChange = { indicator, severity ->
                            viewModel.setIndicatorSeverity(indicator, severity)
                        },
                        onManageIndicators = onNavigateToIndicators,
                    )
                }
            }

            if (state.preferences.sleepTrackingMode != SleepTrackingMode.DISABLED) {
                item(key = "sleep_card") {
                    SleepEntryCard(
                        selectedDate = state.selectedDate,
                        sleepSyncVersion = state.sleepSyncVersion,
                        mode = state.preferences.sleepTrackingMode,
                        sleepMinutes = state.sleepMinutes,
                        sleepSource = state.sleepSource,
                        sleepNote = state.sleepNote,
                        sleepRemMinutes = state.sleepRemMinutes,
                        sleepLightMinutes = state.sleepLightMinutes,
                        sleepDeepMinutes = state.sleepDeepMinutes,
                        hcAvailability = state.healthConnectAvailability,
                        hasHcPermission = state.hasHealthConnectPermission,
                        isFetchingHc = state.isFetchingHealthConnect,
                        hcStatusMessage = state.healthConnectStatusMessage,
                        onManualSleepChange = { viewModel.setManualSleepMinutes(it, fromExternalDialog = false) },
                        onSleepNoteChange = { viewModel.setSleepNote(it) },
                        onRefreshHc = { viewModel.refreshHealthConnectSleep(autoOnly = false) },
                        onRequestHcPermission = { hcPermissionLauncher.launch(healthConnectPermissions) },
                        onOverrideHc = { showSleepOverrideDialog = true },
                    )
                }
            }

            item(key = "medications_card") {
                MedicationsEntryCard(
                    medicationLogs = state.medicationLogs,
                    activeMasters = state.activeMedMasters,
                    isScheduledMedsDeferred = state.isScheduledMedsDeferred,
                    onPopulateDeferredMeds = { viewModel.populateDeferredScheduledMedsNow() },
                    onToggleScheduled = { viewModel.toggleScheduledMedication(it) },
                    onAddPrnDose = { viewModel.addPrnDose(it) },
                    onEditMedLog = { editingMedKey = medKey(it) },
                    onOpenAdditionalMedication = { showAdditionalMedSheet = true },
                    onManageMedications = onNavigateToMedications,
                )
            }

            if (state.hasAnyUnknownObserverIndicators) {
                item(key = "observer_unknown_banner") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.observer_unknown_indicators_banner),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            if (state.preferences.passThePhoneObserverEnabled || state.observerEntry != null) {
                item(key = "observer_card") {
                    ObserverComparisonCard(
                        selfMoodMode = state.moodMode,
                        selfBaselineMood = state.baselineMood,
                        selfMorningMood = state.morningMood,
                        selfAfternoonMood = state.afternoonMood,
                        selfEveningMood = state.eveningMood,
                        observerEntry = state.observerEntry,
                        onHandOff = { onOpenPassThePhoneObserver(state.selectedDate) },
                        onDelete = { showDeleteObserverDialog = true },
                    )
                }
            }

            if (state.staleCompanionReminder != null) {
                item(key = "companion_sync_reminder_card") {
                    CompanionSyncReminderCard(
                        reminderState = state.staleCompanionReminder!!,
                        onRequestSync = { showRequestSyncDialog = true },
                        onSnooze = { viewModel.snoozeCompanionSyncReminder() },
                    )
                }
            }
        }
    }

    val activeMoodPicker = when (activePickerKind) {
        PickerKind.BASELINE.name -> MoodPickerMode.Baseline
        PickerKind.MORNING.name -> MoodPickerMode.Period(DayPeriod.MORNING)
        PickerKind.AFTERNOON.name -> MoodPickerMode.Period(DayPeriod.AFTERNOON)
        PickerKind.EVENING.name -> MoodPickerMode.Period(DayPeriod.EVENING)
        PickerKind.HIGH.name -> state.baselineMood?.let { MoodPickerMode.TransientHigh(it) }
        PickerKind.LOW.name -> state.baselineMood?.let { MoodPickerMode.TransientLow(it) }
        else -> null
    }
    activeMoodPicker?.let { mode ->
        val initial = when (mode) {
            MoodPickerMode.Baseline -> state.baselineMood
            is MoodPickerMode.Period -> when (mode.period) {
                DayPeriod.MORNING -> state.morningMood
                DayPeriod.AFTERNOON -> state.afternoonMood
                DayPeriod.EVENING -> state.eveningMood
                DayPeriod.FULL_DAY -> state.baselineMood
            }
            is MoodPickerMode.TransientHigh -> state.transientHigh
            is MoodPickerMode.TransientLow -> state.transientLow
        }
        MoodScorePickerSheet(
            mode = mode,
            initialScore = initial,
            onDismiss = { activePickerKind = null },
            onConfirm = { score ->
                when (mode) {
                    MoodPickerMode.Baseline -> viewModel.setBaselineMood(score)
                    is MoodPickerMode.Period -> viewModel.setPeriodMood(mode.period, score)
                    is MoodPickerMode.TransientHigh -> viewModel.setTransientHigh(score)
                    is MoodPickerMode.TransientLow -> viewModel.setTransientLow(score)
                }
                activePickerKind = null
            },
        )
    }

    if (showSwitchToThreeDialog) {
        AlertDialog(
            onDismissRequest = { showSwitchToThreeDialog = false },
            title = { Text(stringResource(R.string.dialog_switch_to_three_title)) },
            text = { Text(stringResource(R.string.dialog_switch_to_three_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSwitchToThreeDialog = false
                        viewModel.switchToThreePeriodMode()
                    },
                ) {
                    Text(stringResource(R.string.action_switch))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchToThreeDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showSwitchToFullDialog) {
        val roundedMean = listOfNotNull(state.morningMood, state.afternoonMood, state.eveningMood)
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.roundToInt()
            ?.toString()
            ?: "—"
        AlertDialog(
            onDismissRequest = { showSwitchToFullDialog = false },
            title = { Text(stringResource(R.string.dialog_switch_to_full_title)) },
            text = { Text(stringResource(R.string.dialog_switch_to_full_body, roundedMean)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSwitchToFullDialog = false
                        viewModel.switchToFullDayMode()
                    },
                ) {
                    Text(stringResource(R.string.action_switch))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchToFullDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.selectedDate
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = datePickerState.selectedDateMillis
                        showDatePicker = false
                        if (millis != null) {
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            requestDateSwitch(picked)
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_go))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    pendingDateChangeIso?.let { iso ->
        val target = LocalDate.parse(iso)
        AlertDialog(
            onDismissRequest = { pendingDateChangeIso = null },
            title = { Text(stringResource(R.string.dialog_unsaved_title)) },
            text = { Text(stringResource(R.string.dialog_unsaved_switch_body, state.selectedDate.toString())) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDateChangeIso = null
                        viewModel.saveCurrentEntry {
                            viewModel.selectDate(target)
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_save_and_switch))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { pendingDateChangeIso = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            pendingDateChangeIso = null
                            viewModel.selectDate(target)
                        },
                    ) {
                        Text(stringResource(R.string.action_discard))
                    }
                }
            },
        )
    }

    if (showBackUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showBackUnsavedDialog = false },
            title = { Text(stringResource(R.string.dialog_unsaved_title)) },
            text = { Text(stringResource(R.string.dialog_unsaved_leave_body, state.selectedDate.toString())) },
            confirmButton = {
                Button(
                    onClick = {
                        showBackUnsavedDialog = false
                        viewModel.saveCurrentEntry {
                            activity?.finish()
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_save_and_leave))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showBackUnsavedDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            showBackUnsavedDialog = false
                            viewModel.discardUnsavedChanges()
                            activity?.finish()
                        },
                    ) {
                        Text(stringResource(R.string.action_discard))
                    }
                }
            },
        )
    }

    if (showDeleteObserverDialog) {
        val entryToDelete = state.observerEntry
        if (entryToDelete != null) {
            AlertDialog(
                onDismissRequest = { showDeleteObserverDialog = false },
                title = { Text(stringResource(R.string.observer_delete_dialog_title)) },
                text = {
                    Text(
                        stringResource(
                            R.string.observer_delete_dialog_body,
                            entryToDelete.resolvedLabel,
                            entryToDelete.date.toString(),
                        ),
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showDeleteObserverDialog = false
                            viewModel.deleteObserverEntry(entryToDelete)
                        },
                    ) {
                        Text(stringResource(R.string.action_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteObserverDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        } else {
            showDeleteObserverDialog = false
        }
    }

    if (showRequestSyncDialog && state.staleCompanionReminder != null) {
        RequestCompanionSyncDialog(
            subjectId = state.preferences.localSubjectId,
            staleCompanions = state.staleCompanionReminder!!.staleCompanions,
            thresholdDays = state.staleCompanionReminder!!.thresholdDays,
            onDismiss = { showRequestSyncDialog = false },
            onSnooze = { viewModel.snoozeCompanionSyncReminder() },
        )
    }

    editingMedLog?.let { log ->
        MedicationDayOverrideDialog(
            log = log,
            onDismiss = { editingMedKey = null },
            onSave = { newDose, newNote ->
                viewModel.updateMedicationOverride(log, newDose, newNote)
                editingMedKey = null
            },
            onRemove = {
                viewModel.removeMedicationLog(log)
                editingMedKey = null
            },
        )
    }

    if (showAdditionalMedSheet) {
        AdditionalMedicationSheet(
            activeMasters = state.activeMedMasters,
            previousMedications = state.previousMedications,
            onDismiss = { showAdditionalMedSheet = false },
            onConfirmAdd = { masterId, name, unit, doseType, dose, timingNote ->
                viewModel.addAdditionalMedication(
                    masterMedicationId = masterId,
                    name = name,
                    unit = unit,
                    doseType = doseType,
                    dose = dose,
                    timingNote = timingNote,
                )
                showAdditionalMedSheet = false
            },
        )
    }

    if (showSleepOverrideDialog) {
        SleepOverrideDialog(
            initialMinutes = state.sleepMinutes,
            onDismiss = { showSleepOverrideDialog = false },
            onConfirm = { newMinutes ->
                viewModel.setManualSleepMinutes(newMinutes, fromExternalDialog = true)
                showSleepOverrideDialog = false
            },
        )
    }
}

private fun medKey(log: DailyMedicationLog): String =
    "${log.doseType.name}|${log.masterMedicationId ?: -1L}|${log.medicationNameSnapshot.lowercase()}|${log.unitSnapshot.lowercase()}"

@Composable
private fun DateNavigationHeader(
    selectedDate: LocalDate,
    effectiveDefaultDate: LocalDate,
    isOvernightAttribution: Boolean,
    cutoffFormatted: String,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenPicker: () -> Unit,
    onJumpDefault: () -> Unit,
) {
    val headerDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                IconButton(onClick = onPrevDay) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_previous_day),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenPicker)
                        .padding(vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = selectedDate.format(headerDateFormatter),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                IconButton(onClick = onNextDay) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_next_day),
                    )
                }
            }
        }

        if (selectedDate != effectiveDefaultDate) {
            AssistChip(
                onClick = onJumpDefault,
                label = { Text(stringResource(R.string.log_jump_active_day, effectiveDefaultDate.toString())) },
            )
        } else if (isOvernightAttribution) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NightlightRound,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.log_overnight_banner, cutoffFormatted),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoodEntryCard(
    moodMode: MoodLoggingMode,
    baselineMood: Int?,
    transientHigh: Int?,
    transientLow: Int?,
    morningMood: Int?,
    afternoonMood: Int?,
    eveningMood: Int?,
    dailyNote: String,
    onPickBaseline: () -> Unit,
    onPickHigh: () -> Unit,
    onPickLow: () -> Unit,
    onClearHigh: () -> Unit,
    onClearLow: () -> Unit,
    onPickPeriod: (DayPeriod) -> Unit,
    onClearPeriod: (DayPeriod) -> Unit,
    onRequestSwitchToThreePeriod: () -> Unit,
    onRequestSwitchToFullDay: () -> Unit,
    onDailyNoteChange: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = stringResource(R.string.log_mood_section_title),
                style = MaterialTheme.typography.titleMedium,
            )

            if (moodMode == MoodLoggingMode.FULL_DAY) {
                val scoreColor = baselineMood?.let { moodScoreColor(it) } ?: MaterialTheme.colorScheme.surfaceVariant
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (baselineMood != null) scoreColor.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    color = if (baselineMood != null) scoreColor.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onPickBaseline)
                        .testTag("baseline_mood_selector"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (baselineMood != null) scoreColor else MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            Text(
                                text = baselineMood?.toString() ?: "—",
                                style = MaterialTheme.typography.headlineSmall,
                                color = if (baselineMood != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.log_baseline_mood),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = baselineMood?.let { FieveDunnerScale.describeScore(it) }
                                    ?: stringResource(R.string.log_tap_choose_anchor),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.cd_edit_baseline_mood),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.log_transients_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val canPickHigh = baselineMood != null && baselineMood < FieveDunnerScale.MAX_SCORE
                    if (transientHigh != null) {
                        InputChip(
                            selected = true,
                            onClick = onPickHigh,
                            label = { Text("High: $transientHigh") },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Outlined.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_clear_transient_high),
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable(onClick = onClearHigh),
                                )
                            },
                        )
                    } else {
                        OutlinedButton(
                            onClick = onPickHigh,
                            enabled = canPickHigh,
                            modifier = Modifier.testTag("add_transient_high_btn"),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.log_add_high))
                        }
                    }

                    val canPickLow = baselineMood != null && baselineMood > FieveDunnerScale.MIN_SCORE
                    if (transientLow != null) {
                        InputChip(
                            selected = true,
                            onClick = onPickLow,
                            label = { Text("Low: $transientLow") },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Outlined.TrendingDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_clear_transient_low),
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable(onClick = onClearLow),
                                )
                            },
                        )
                    } else {
                        OutlinedButton(
                            onClick = onPickLow,
                            enabled = canPickLow,
                            modifier = Modifier.testTag("add_transient_low_btn"),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.TrendingDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.log_add_low))
                        }
                    }
                }

                TextButton(
                    onClick = onRequestSwitchToThreePeriod,
                    modifier = Modifier.testTag("switch_to_three_period_btn"),
                ) {
                    Text(stringResource(R.string.period_switch_to_three))
                }
            } else {
                val dailyMean = MoodPeriodFormatting.computeDailyMean(
                    mode = MoodLoggingMode.THREE_PERIOD,
                    baseline = null,
                    morning = morningMood,
                    afternoon = afternoonMood,
                    evening = eveningMood,
                )
                if (dailyMean != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.period_daily_mean,
                                MoodPeriodFormatting.formatMeanCompact(dailyMean),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                val slots = listOf(
                    Triple(DayPeriod.MORNING, stringResource(R.string.period_morning_title), morningMood),
                    Triple(DayPeriod.AFTERNOON, stringResource(R.string.period_afternoon_title), afternoonMood),
                    Triple(DayPeriod.EVENING, stringResource(R.string.period_evening_title), eveningMood),
                )
                for ((period, label, score) in slots) {
                    val slotColor = score?.let { moodScoreColor(it) } ?: MaterialTheme.colorScheme.surfaceVariant
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (score != null) slotColor.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        color = if (score != null) slotColor.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPickPeriod(period) }
                            .testTag("period_slot_${period.name}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (score != null) slotColor else MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                Text(
                                    text = score?.toString() ?: "—",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (score != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = score?.let { FieveDunnerScale.describeScore(it) }
                                        ?: stringResource(R.string.period_not_logged),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (score != null) FontWeight.Medium else FontWeight.Normal,
                                )
                            }
                            if (score != null) {
                                IconButton(onClick = { onClearPeriod(period) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.cd_clear_period, period.displayName),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                TextButton(
                    onClick = onRequestSwitchToFullDay,
                    modifier = Modifier.testTag("switch_to_full_day_btn"),
                ) {
                    Text(stringResource(R.string.period_switch_to_full))
                }
            }

            OutlinedTextField(
                value = dailyNote,
                onValueChange = onDailyNoteChange,
                label = { Text(stringResource(R.string.log_daily_note_label)) },
                placeholder = { Text(stringResource(R.string.log_daily_note_placeholder)) },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SleepEntryCard(
    selectedDate: LocalDate,
    sleepSyncVersion: Int,
    mode: SleepTrackingMode,
    sleepMinutes: Int?,
    sleepSource: SleepSource,
    sleepNote: String,
    sleepRemMinutes: Int?,
    sleepLightMinutes: Int?,
    sleepDeepMinutes: Int?,
    hcAvailability: HealthConnectAvailability,
    hasHcPermission: Boolean,
    isFetchingHc: Boolean,
    hcStatusMessage: String?,
    onManualSleepChange: (Int?) -> Unit,
    onSleepNoteChange: (String) -> Unit,
    onRefreshHc: () -> Unit,
    onRequestHcPermission: () -> Unit,
    onOverrideHc: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sleep_entry_card"),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Bedtime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.log_sleep_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (sleepMinutes != null) {
                    Text(
                        text = "${sleepMinutes / 60}h ${sleepMinutes % 60}m",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            when (mode) {
                SleepTrackingMode.MANUAL -> {
                    var hoursText by rememberSaveable(selectedDate.toString(), sleepSyncVersion) {
                        mutableStateOf(sleepMinutes?.let { (it / 60).toString() }.orEmpty())
                    }
                    var minsText by rememberSaveable(selectedDate.toString(), sleepSyncVersion) {
                        mutableStateOf(sleepMinutes?.let { (it % 60).toString() }.orEmpty())
                    }

                    fun commitFields(hStr: String, mStr: String) {
                        if (hStr.isBlank() && mStr.isBlank()) {
                            onManualSleepChange(null)
                            return
                        }
                        val h = (hStr.toIntOrNull() ?: 0).coerceIn(0, 24)
                        val m = (mStr.toIntOrNull() ?: 0).coerceIn(0, 59)
                        onManualSleepChange((h * 60 + m).coerceIn(0, 24 * 60))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = hoursText,
                            onValueChange = { raw ->
                                val filtered = raw.filter { it.isDigit() }.take(2)
                                hoursText = filtered
                                commitFields(filtered, minsText)
                            },
                            label = { Text(stringResource(R.string.log_hours_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sleep_hours_field"),
                        )
                        OutlinedTextField(
                            value = minsText,
                            onValueChange = { raw ->
                                val filtered = raw.filter { it.isDigit() }.take(2)
                                minsText = filtered
                                commitFields(hoursText, filtered)
                            },
                            label = { Text(stringResource(R.string.log_minutes_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sleep_minutes_field"),
                        )
                    }
                }

                SleepTrackingMode.HEALTH_CONNECT -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val badgeLabel = stringResource(
                            when {
                                sleepMinutes == null -> R.string.log_hc_no_sleep
                                sleepSource == SleepSource.HEALTH_CONNECT -> R.string.log_hc_synced
                                sleepSource == SleepSource.MANUAL -> R.string.log_hc_override
                                else -> R.string.log_hc_logged
                            },
                        )
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onRefreshHc,
                            enabled = !isFetchingHc,
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.cd_refresh_hc))
                        }
                        OutlinedButton(onClick = onOverrideHc) {
                            Text(stringResource(R.string.log_override_btn))
                        }
                    }

                    if (hcAvailability == HealthConnectAvailability.AVAILABLE && !hasHcPermission) {
                        FilledTonalButton(
                            onClick = onRequestHcPermission,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.log_grant_hc_permission))
                        }
                    } else if (hcAvailability != HealthConnectAvailability.AVAILABLE) {
                        Text(
                            text = stringResource(R.string.log_hc_unavailable_msg),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    if (!hcStatusMessage.isNullOrBlank()) {
                        Text(
                            text = hcStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (sleepSource == SleepSource.HEALTH_CONNECT &&
                        (sleepRemMinutes != null || sleepLightMinutes != null || sleepDeepMinutes != null)
                    ) {
                        SleepStagesBreakdown(
                            totalMinutes = sleepMinutes,
                            deepMinutes = sleepDeepMinutes,
                            remMinutes = sleepRemMinutes,
                            lightMinutes = sleepLightMinutes,
                        )
                    }
                }

                SleepTrackingMode.DISABLED -> Unit
            }

            OutlinedTextField(
                value = sleepNote,
                onValueChange = onSleepNoteChange,
                label = { Text(stringResource(R.string.log_sleep_note_label)) },
                placeholder = { Text(stringResource(R.string.log_sleep_note_placeholder)) },
                minLines = 1,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sleep_note_field"),
            )
        }
    }
}

@Composable
private fun SleepStagesBreakdown(
    totalMinutes: Int?,
    deepMinutes: Int?,
    remMinutes: Int?,
    lightMinutes: Int?,
) {
    val palette = LocalChartPalette.current
    val deep = (deepMinutes ?: 0).coerceAtLeast(0)
    val rem = (remMinutes ?: 0).coerceAtLeast(0)
    val light = (lightMinutes ?: 0).coerceAtLeast(0)
    val stageSum = deep + rem + light
    val total = (totalMinutes ?: stageSum).coerceAtLeast(stageSum)
    val other = (total - stageSum).coerceAtLeast(0)

    Surface(
        shape = RoundedCornerShape(10.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sleep_stages_breakdown"),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(10.dp),
        ) {
            if (total > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                ) {
                    if (deep > 0) {
                        Box(
                            modifier = Modifier
                                .weight(deep.toFloat())
                                .fillMaxHeight()
                                .background(palette.sleepDeep),
                        )
                    }
                    if (rem > 0) {
                        Box(
                            modifier = Modifier
                                .weight(rem.toFloat())
                                .fillMaxHeight()
                                .background(palette.sleepRem),
                        )
                    }
                    if (light > 0) {
                        Box(
                            modifier = Modifier
                                .weight(light.toFloat())
                                .fillMaxHeight()
                                .background(palette.sleepLight),
                        )
                    }
                    if (other > 0) {
                        Box(
                            modifier = Modifier
                                .weight(other.toFloat())
                                .fillMaxHeight()
                                .background(palette.sleepBar),
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SleepStageMetric(
                    color = palette.sleepDeep,
                    label = stringResource(R.string.sleep_stage_deep),
                    minutes = deepMinutes,
                    modifier = Modifier.weight(1f),
                )
                SleepStageMetric(
                    color = palette.sleepRem,
                    label = stringResource(R.string.sleep_stage_rem),
                    minutes = remMinutes,
                    modifier = Modifier.weight(1f),
                )
                SleepStageMetric(
                    color = palette.sleepLight,
                    label = stringResource(R.string.sleep_stage_light),
                    minutes = lightMinutes,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SleepStageMetric(
    color: Color,
    label: String,
    minutes: Int?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = minutes?.let { formatDurationCompact(it) } ?: "—",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun MedicationsEntryCard(
    medicationLogs: List<DailyMedicationLog>,
    activeMasters: List<MedicationMaster>,
    isScheduledMedsDeferred: Boolean,
    onPopulateDeferredMeds: () -> Unit,
    onToggleScheduled: (DailyMedicationLog) -> Unit,
    onAddPrnDose: (MedicationMaster) -> Unit,
    onEditMedLog: (DailyMedicationLog) -> Unit,
    onOpenAdditionalMedication: () -> Unit,
    onManageMedications: () -> Unit,
) {
    val scheduledLogs = medicationLogs.filter { it.doseType == DoseType.SCHEDULED }
    val prnLogs = medicationLogs.filter { it.doseType == DoseType.PRN }
    val prnMasters = activeMasters.filter { it.isPrn }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Medication,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.log_medications_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onManageMedications) {
                    Text(stringResource(R.string.action_manage))
                }
            }

            if (isScheduledMedsDeferred) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.log_meds_deferred_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        TextButton(
                            onClick = onPopulateDeferredMeds,
                            modifier = Modifier.testTag("populate_deferred_meds_btn"),
                        ) {
                            Text(stringResource(R.string.log_meds_log_now_btn))
                        }
                    }
                }
            } else if (scheduledLogs.isEmpty() && prnLogs.isEmpty() && prnMasters.isEmpty()) {
                Text(
                    text = stringResource(R.string.log_meds_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (scheduledLogs.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.log_meds_scheduled_header),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                for (med in scheduledLogs) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onEditMedLog(med) }
                            .padding(vertical = 4.dp),
                    ) {
                        Checkbox(
                            checked = med.taken,
                            onCheckedChange = { onToggleScheduled(med) },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = med.medicationNameSnapshot,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            val sub = buildString {
                                append(formatDose(med.totalDose, med.unitSnapshot))
                                if (!med.taken) append(" • Skipped")
                                if (med.timingNote.isNotBlank()) append(" • ${med.timingNote}")
                            }
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.cd_adjust_daily_dose),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (prnMasters.isNotEmpty() || prnLogs.isNotEmpty()) {
                if (scheduledLogs.isNotEmpty()) HorizontalDivider()
                Text(
                    text = stringResource(R.string.log_meds_prn_header),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                for (master in prnMasters) {
                    val existingPrn = prnLogs.firstOrNull { it.masterMedicationId == master.id }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = existingPrn != null) {
                                    if (existingPrn != null) onEditMedLog(existingPrn)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = master.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                )
                                if (existingPrn != null) {
                                    val countTag = if (existingPrn.prnDoseCount > 0) " (${existingPrn.prnDoseCount}x)" else ""
                                    val noteTag = if (existingPrn.timingNote.isNotBlank()) " • ${existingPrn.timingNote}" else ""
                                    Text(
                                        text = "${formatDose(existingPrn.totalDose, existingPrn.unitSnapshot)}$countTag$noteTag",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                } else {
                                    Text(
                                        text = stringResource(
                                            R.string.log_meds_single_dose,
                                            formatDose(master.prnSingleDose ?: 0.0, master.unit),
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = { onAddPrnDose(master) },
                                modifier = Modifier.testTag("add_prn_dose_${master.name}"),
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.log_meds_add_dose))
                            }
                        }
                    }
                }

                val orphanPrns = prnLogs.filter { prn ->
                    prnMasters.none { it.id == prn.masterMedicationId }
                }
                for (orphan in orphanPrns) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditMedLog(orphan) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(orphan.medicationNameSnapshot, style = MaterialTheme.typography.bodyLarge)
                                val countTag = if (orphan.prnDoseCount > 0) " (${orphan.prnDoseCount}x)" else ""
                                val noteTag = if (orphan.timingNote.isNotBlank()) " • ${orphan.timingNote}" else ""
                                Text(
                                    text = "${formatDose(orphan.totalDose, orphan.unitSnapshot)}$countTag$noteTag",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.cd_edit_prn_snapshot),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenAdditionalMedication,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("additional_medication_button"),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.log_meds_additional_btn))
            }
        }
    }
}

@Composable
private fun MedicationDayOverrideDialog(
    log: DailyMedicationLog,
    onDismiss: () -> Unit,
    onSave: (Double, String) -> Unit,
    onRemove: () -> Unit,
) {
    var doseText by rememberSaveable(medKey(log)) {
        mutableStateOf(
            if (log.totalDose % 1.0 == 0.0) log.totalDose.toInt().toString() else log.totalDose.toString(),
        )
    }
    var noteText by rememberSaveable(medKey(log)) { mutableStateOf(log.timingNote) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${log.medicationNameSnapshot} (${if (log.doseType == DoseType.PRN) "PRN" else "Scheduled"})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = doseText,
                    onValueChange = { doseText = it },
                    label = { Text("Dose (${log.unitSnapshot.ifBlank { "units" }})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(stringResource(R.string.log_meds_note_label)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = onRemove) {
                    Text(
                        text = stringResource(
                            if (log.doseType == DoseType.PRN) R.string.log_meds_remove_prn else R.string.log_meds_remove_day,
                        ),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = doseText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: log.totalDose
                    onSave(parsed, noteText)
                },
            ) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun SleepOverrideDialog(
    initialMinutes: Int?,
    onDismiss: () -> Unit,
    onConfirm: (Int?) -> Unit,
) {
    var hoursText by rememberSaveable(initialMinutes) {
        mutableStateOf(initialMinutes?.let { (it / 60).toString() }.orEmpty())
    }
    var minsText by rememberSaveable(initialMinutes) {
        mutableStateOf(initialMinutes?.let { (it % 60).toString() }.orEmpty())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.log_sleep_override_title)) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { hoursText = it.filter(Char::isDigit).take(2) },
                    label = { Text(stringResource(R.string.log_hours_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = minsText,
                    onValueChange = { minsText = it.filter(Char::isDigit).take(2) },
                    label = { Text(stringResource(R.string.log_minutes_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (hoursText.isBlank() && minsText.isBlank()) {
                        onConfirm(null)
                    } else {
                        val h = (hoursText.toIntOrNull() ?: 0).coerceIn(0, 24)
                        val m = (minsText.toIntOrNull() ?: 0).coerceIn(0, 59)
                        onConfirm((h * 60 + m).coerceIn(0, 24 * 60))
                    }
                },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

internal fun formatDose(dose: Double, unit: String): String {
    val num = if (dose % 1.0 == 0.0) {
        dose.toInt().toString()
    } else {
        String.format(Locale.getDefault(), "%.2f", dose).trimEnd('0').trimEnd('.')
    }
    return if (unit.isBlank()) num else "$num $unit"
}

@Composable
private fun ObserverComparisonCard(
    selfMoodMode: MoodLoggingMode,
    selfBaselineMood: Int?,
    selfMorningMood: Int?,
    selfAfternoonMood: Int?,
    selfEveningMood: Int?,
    observerEntry: ObserverLog?,
    onHandOff: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalChartPalette.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("observer_comparison_card"),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.PeopleOutline,
                    contentDescription = null,
                    tint = palette.observerAccent,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = observerEntry?.resolvedLabel ?: stringResource(R.string.observer_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (observerEntry != null) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.observer_delete_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (observerEntry == null) {
                Text(
                    text = stringResource(R.string.observer_card_empty_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val selfMean = MoodPeriodFormatting.computeDailyMean(
                    mode = selfMoodMode,
                    baseline = selfBaselineMood,
                    morning = selfMorningMood,
                    afternoon = selfAfternoonMood,
                    evening = selfEveningMood,
                )
                val obsMean = observerEntry.dailyMoodMean
                val signedGap = MoodPeriodFormatting.computeSelfMinusObserverDiff(
                    selfMode = selfMoodMode,
                    selfBaseline = selfBaselineMood,
                    selfMorning = selfMorningMood,
                    selfAfternoon = selfAfternoonMood,
                    selfEvening = selfEveningMood,
                    obsMode = observerEntry.moodMode,
                    obsBaseline = observerEntry.baselineMood,
                    obsMorning = observerEntry.morningMood,
                    obsAfternoon = observerEntry.afternoonMood,
                    obsEvening = observerEntry.eveningMood,
                )
                val moodGap = signedGap?.let { abs(it).roundToInt() }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    // Self pill
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.observer_compare_self),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = selfMean?.let { MoodPeriodFormatting.formatMeanCompact(it) } ?: "—",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (selfMoodMode == MoodLoggingMode.THREE_PERIOD) {
                                Text(
                                    text = MoodPeriodFormatting.formatThreePeriodSummary(
                                        selfMorningMood,
                                        selfAfternoonMood,
                                        selfEveningMood,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Observer hollow pill
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.5.dp, palette.observerAccent),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                        ) {
                            Text(
                                text = observerEntry.resolvedLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.observerAccent,
                            )
                            Text(
                                text = obsMean?.let { MoodPeriodFormatting.formatMeanCompact(it) } ?: "—",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.observerAccent,
                            )
                            if (observerEntry.moodMode == MoodLoggingMode.THREE_PERIOD) {
                                Text(
                                    text = MoodPeriodFormatting.formatThreePeriodSummary(
                                        observerEntry.morningMood,
                                        observerEntry.afternoonMood,
                                        observerEntry.eveningMood,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.observerAccent,
                                )
                            }
                        }
                    }
                }

                if (moodGap != null && moodGap >= 10) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    ) {
                        Text(
                            text = stringResource(R.string.observer_gap_badge, moodGap),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                if (observerEntry.transientHigh != null || observerEntry.transientLow != null) {
                    Text(
                        text = buildString {
                            append(stringResource(R.string.observer_swings_prefix))
                            append(" ")
                            append(observerEntry.transientLow?.let { "↓$it" } ?: "—")
                            append("  ")
                            append(observerEntry.transientHigh?.let { "↑$it" } ?: "—")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.observerAccent,
                    )
                }

                val upSummary = OrthogonalIndicator.formatDaySummary(
                    observerEntry.indicatorScores,
                    IndicatorPolarity.UPWARD,
                )
                val downSummary = OrthogonalIndicator.formatDaySummary(
                    observerEntry.indicatorScores,
                    IndicatorPolarity.DOWNWARD,
                )
                if (upSummary.isNotBlank()) {
                    Text(
                        text = "↑ $upSummary",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (downSummary.isNotBlank()) {
                    Text(
                        text = "↓ $downSummary",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (observerEntry.unknownIndicatorScores.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            R.string.observer_unrecognized_indicators_count,
                            observerEntry.unknownIndicatorScores.size,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (observerEntry.note.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "\"${observerEntry.note}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = onHandOff,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hand_off_to_observer_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.PeopleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (observerEntry == null) {
                        stringResource(R.string.observer_hand_off_btn)
                    } else {
                        stringResource(R.string.observer_hand_off_update_btn)
                    },
                )
            }
        }
    }
}
