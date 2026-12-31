package ca.bralten.moodband.ui.log

import androidx.lifecycle.SAVED_STATE_REGISTRY_OWNER_KEY
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.VIEW_MODEL_STORE_OWNER_KEY
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import ca.bralten.moodband.data.exchange.CompanionSyncReminderEvaluator
import ca.bralten.moodband.data.exchange.CompanionSyncReminderState
import ca.bralten.moodband.data.health.HealthConnectAvailability
import ca.bralten.moodband.data.health.HealthConnectSleepRepository
import ca.bralten.moodband.data.health.SleepFetchResult
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.data.repository.MedicationRepository
import ca.bralten.moodband.data.repository.MoodLogRepository
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DailyMedicationLog
import ca.bralten.moodband.domain.model.DayPeriod
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.MedicationMaster
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.PreviouslyLoggedMedication
import ca.bralten.moodband.domain.model.SleepSource
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.domain.model.UserPreferences
import ca.bralten.moodband.domain.mood.FieveDunnerScale
import ca.bralten.moodband.domain.time.EffectiveDateResolver
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DailyLogUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val effectiveDefaultDate: LocalDate = LocalDate.now(),
    val isOvernightCutoffAttribution: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val hasExistingEntry: Boolean = false,
    val moodMode: MoodLoggingMode = MoodLoggingMode.FULL_DAY,
    val baselineMood: Int? = null,
    val transientHigh: Int? = null,
    val transientLow: Int? = null,
    val morningMood: Int? = null,
    val afternoonMood: Int? = null,
    val eveningMood: Int? = null,
    val hasManuallyEditedMeds: Boolean = false,
    val dailyNote: String = "",
    val sleepMinutes: Int? = null,
    val sleepSource: SleepSource = SleepSource.NONE,
    val sleepNote: String = "",
    val sleepRemMinutes: Int? = null,
    val sleepLightMinutes: Int? = null,
    val sleepDeepMinutes: Int? = null,
    val medicationLogs: List<DailyMedicationLog> = emptyList(),
    val indicatorScores: Map<OrthogonalIndicator, Int> = emptyMap(),
    val activeMedMasters: List<MedicationMaster> = emptyList(),
    val previousMedications: List<PreviouslyLoggedMedication> = emptyList(),
    val healthConnectAvailability: HealthConnectAvailability = HealthConnectAvailability.UNAVAILABLE,
    val hasHealthConnectPermission: Boolean = false,
    val isFetchingHealthConnect: Boolean = false,
    val healthConnectStatusMessage: String? = null,
    val isDirty: Boolean = false,
    val isSaving: Boolean = false,
    val scrollToSleepTrigger: Int = 0,
    val sleepSyncVersion: Int = 0,
    val observerEntry: ObserverLog? = null,
    val hasAnyUnknownObserverIndicators: Boolean = false,
    val staleCompanionReminder: CompanionSyncReminderState? = null,
) {
    val isScheduledMedsDeferred: Boolean
        get() = moodMode == MoodLoggingMode.THREE_PERIOD &&
            !hasManuallyEditedMeds &&
            medicationLogs.none { it.doseType == DoseType.SCHEDULED } &&
            eveningMood == null &&
            activeMedMasters.any { it.isScheduled }

    val canSave: Boolean
        get() = isDirty || (!hasExistingEntry && (
            baselineMood != null ||
                morningMood != null ||
                afternoonMood != null ||
                eveningMood != null ||
                dailyNote.isNotBlank() ||
                sleepMinutes != null ||
                sleepNote.isNotBlank() ||
                medicationLogs.isNotEmpty() ||
                indicatorScores.values.any { it > 0 }
            ))
}

@OptIn(ExperimentalCoroutinesApi::class)
class DailyLogViewModel(
    private val moodLogRepository: MoodLogRepository,
    private val observerLogRepository: ObserverLogRepository? = null,
    private val medicationRepository: MedicationRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val healthConnectRepository: HealthConnectSleepRepository,
    private val clock: Clock,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(DailyLogUiState())
    val uiState: StateFlow<DailyLogUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val now = ZonedDateTime.now(clock)
            val defaultDate = EffectiveDateResolver.effectiveLogDate(now, prefs.overnightCutoffTime)
            val isOvernight = EffectiveDateResolver.isBeforeOvernightCutoff(now, prefs.overnightCutoffTime)
            val restoredDate = savedStateHandle.get<String>(KEY_SELECTED_DATE)
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: defaultDate
            _uiState.update {
                it.copy(
                    selectedDate = restoredDate,
                    effectiveDefaultDate = defaultDate,
                    isOvernightCutoffAttribution = isOvernight,
                    preferences = prefs,
                )
            }
            loadDate(restoredDate)
        }

        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                val now = ZonedDateTime.now(clock)
                val effective = EffectiveDateResolver.effectiveLogDate(now, prefs.overnightCutoffTime)
                val isOvernight = EffectiveDateResolver.isBeforeOvernightCutoff(now, prefs.overnightCutoffTime)
                val oldMode = _uiState.value.preferences.sleepTrackingMode
                val oldPreferred = _uiState.value.preferences.preferredHealthConnectSleepSource
                _uiState.update {
                    it.copy(
                        preferences = prefs,
                        effectiveDefaultDate = effective,
                        isOvernightCutoffAttribution = isOvernight,
                    )
                }
                if (oldMode != SleepTrackingMode.HEALTH_CONNECT &&
                    prefs.sleepTrackingMode == SleepTrackingMode.HEALTH_CONNECT
                ) {
                    refreshHealthConnectSleep(autoOnly = true)
                } else if (
                    prefs.sleepTrackingMode == SleepTrackingMode.HEALTH_CONNECT &&
                    oldPreferred != prefs.preferredHealthConnectSleepSource &&
                    !_uiState.value.hasExistingEntry &&
                    !_uiState.value.isDirty
                ) {
                    refreshHealthConnectSleep(autoOnly = true)
                }
            }
        }

        viewModelScope.launch {
            combine(
                medicationRepository.observeActiveMedications(),
                moodLogRepository.observeLoggedMedicationHistory(),
            ) { activeMeds, history ->
                val activeKeys = activeMeds.map {
                    it.name.trim().lowercase() to it.unit.trim().lowercase()
                }.toSet()
                val nonMasterHistory = history.filterNot {
                    (it.name.trim().lowercase() to it.unit.trim().lowercase()) in activeKeys
                }
                activeMeds to nonMasterHistory
            }.collect { (activeMeds, previousMeds) ->
                _uiState.update { state ->
                    if (!state.hasExistingEntry && !state.isDirty) {
                        state.copy(
                            activeMedMasters = activeMeds,
                            previousMedications = previousMeds,
                            medicationLogs = MoodLogRepository.buildInitialDraftMedLogs(
                                date = state.selectedDate,
                                existingLog = null,
                                activeMasters = activeMeds,
                                moodMode = state.moodMode,
                            ),
                        )
                    } else {
                        state.copy(
                            activeMedMasters = activeMeds,
                            previousMedications = previousMeds,
                        )
                    }
                }
            }
        }

        if (observerLogRepository != null) {
            viewModelScope.launch {
                combine(
                    _uiState.map { it.selectedDate }.distinctUntilChanged(),
                    preferencesRepository.preferences.map { it.localSubjectId }.distinctUntilChanged(),
                ) { date, subjectId -> date to subjectId }
                    .flatMapLatest { (date, subjectId) ->
                        if (subjectId.isBlank()) {
                            flowOf(emptyList())
                        } else {
                            observerLogRepository.observeLogsForSubjectOnDate(subjectId, date)
                        }
                    }
                    .collect { observerLogs ->
                        val latest = ObserverLogRepository.selectLatestPerDate(observerLogs)[_uiState.value.selectedDate]
                        _uiState.update { it.copy(observerEntry = latest) }
                    }
            }

            viewModelScope.launch {
                preferencesRepository.preferences
                    .map { it.localSubjectId }
                    .distinctUntilChanged()
                    .flatMapLatest { subjectId ->
                        if (subjectId.isBlank()) {
                            flowOf(false)
                        } else {
                            observerLogRepository.observeHasUnknownIndicators(subjectId)
                        }
                    }
                    .collect { hasUnknown ->
                        _uiState.update { it.copy(hasAnyUnknownObserverIndicators = hasUnknown) }
                    }
            }

            viewModelScope.launch {
                combine(
                    preferencesRepository.preferences
                        .map { it.localSubjectId }
                        .distinctUntilChanged()
                        .flatMapLatest { subjectId ->
                            if (subjectId.isBlank()) {
                                flowOf(emptyList())
                            } else {
                                observerLogRepository.observeCompanionSyncStatuses(subjectId)
                            }
                        },
                    preferencesRepository.preferences,
                ) { statuses, prefs ->
                    val nowMillis = clock.millis()
                    if (prefs.companionSyncReminderEnabled &&
                        nowMillis >= prefs.companionSyncBannerSnoozedUntilEpochMillis
                    ) {
                        CompanionSyncReminderEvaluator.evaluate(
                            statuses = statuses,
                            thresholdDays = prefs.companionSyncReminderDays,
                            today = LocalDate.now(clock),
                            reminderEnabledAtEpochMillis = prefs.companionSyncReminderEnabledAtEpochMillis,
                            nowEpochMillis = nowMillis,
                        ).takeIf { it.hasStaleCompanions }
                    } else {
                        null
                    }
                }.collect { stale ->
                    _uiState.update { it.copy(staleCompanionReminder = stale) }
                }
            }
        }
    }

    fun selectDate(date: LocalDate) {
        loadDate(date)
    }

    fun onResumeRefreshClock() {
        val currentState = _uiState.value
        val now = ZonedDateTime.now(clock)
        val newEffective = EffectiveDateResolver.effectiveLogDate(now, currentState.preferences.overnightCutoffTime)
        val newIsOvernight = EffectiveDateResolver.isBeforeOvernightCutoff(now, currentState.preferences.overnightCutoffTime)
        val rolledOver = newEffective != currentState.effectiveDefaultDate
        val wasOnPreviousDefault = currentState.selectedDate == currentState.effectiveDefaultDate

        _uiState.update {
            it.copy(
                effectiveDefaultDate = newEffective,
                isOvernightCutoffAttribution = newIsOvernight,
            )
        }
        if (rolledOver && wasOnPreviousDefault && !currentState.isDirty) {
            loadDate(newEffective)
        } else if (!rolledOver && !currentState.isDirty) {
            val targetDate = currentState.selectedDate
            viewModelScope.launch {
                val stored = moodLogRepository.getLogForDate(targetDate) ?: return@launch
                _uiState.update { state ->
                    if (state.selectedDate != targetDate || state.isDirty) return@update state
                    val sleepChanged = stored.sleepMinutes != state.sleepMinutes ||
                        stored.sleepSource != state.sleepSource ||
                        stored.sleepRemMinutes != state.sleepRemMinutes ||
                        stored.sleepLightMinutes != state.sleepLightMinutes ||
                        stored.sleepDeepMinutes != state.sleepDeepMinutes
                    if (!sleepChanged) return@update state
                    state.copy(
                        hasExistingEntry = true,
                        sleepMinutes = stored.sleepMinutes,
                        sleepSource = stored.sleepSource,
                        sleepRemMinutes = stored.sleepRemMinutes,
                        sleepLightMinutes = stored.sleepLightMinutes,
                        sleepDeepMinutes = stored.sleepDeepMinutes,
                        sleepSyncVersion = state.sleepSyncVersion + 1,
                    )
                }
            }
        }
    }

    fun openFromDeepLink(target: String) {
        viewModelScope.launch {
            val prefs = preferencesRepository.getCurrent()
            val now = ZonedDateTime.now(clock)
            if (target == "sleep") {
                val wakeDate = EffectiveDateResolver.sleepWakeUpDate(now)
                loadDate(wakeDate)
                _uiState.update { it.copy(scrollToSleepTrigger = it.scrollToSleepTrigger + 1) }
            } else {
                val effectiveDate = EffectiveDateResolver.effectiveLogDate(now, prefs.overnightCutoffTime)
                loadDate(effectiveDate)
            }
        }
    }

    fun loadDate(date: LocalDate) {
        savedStateHandle[KEY_SELECTED_DATE] = date.toString()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val existing = moodLogRepository.getLogForDate(date)
            val activeMeds = medicationRepository.getActiveMedications()
            val prefs = preferencesRepository.getCurrent()
            val hcAvailability = healthConnectRepository.getAvailability()
            val hcPermission = if (prefs.sleepTrackingMode == SleepTrackingMode.HEALTH_CONNECT) {
                healthConnectRepository.hasSleepPermission()
            } else {
                false
            }
            val effectiveMode = existing?.moodMode ?: prefs.defaultMoodLoggingMode
            val draftMedLogs = MoodLogRepository.buildInitialDraftMedLogs(
                date = date,
                existingLog = existing,
                activeMasters = activeMeds,
                moodMode = effectiveMode,
            )

            _uiState.update {
                it.copy(
                    selectedDate = date,
                    preferences = prefs,
                    hasExistingEntry = existing != null,
                    moodMode = effectiveMode,
                    baselineMood = existing?.baselineMood,
                    transientHigh = existing?.transientHigh,
                    transientLow = existing?.transientLow,
                    morningMood = existing?.morningMood,
                    afternoonMood = existing?.afternoonMood,
                    eveningMood = existing?.eveningMood,
                    hasManuallyEditedMeds = existing?.medicationLogs?.isNotEmpty() == true,
                    dailyNote = existing?.dailyNote.orEmpty(),
                    sleepMinutes = existing?.sleepMinutes,
                    sleepSource = existing?.sleepSource ?: SleepSource.NONE,
                    sleepNote = existing?.sleepNote.orEmpty(),
                    sleepRemMinutes = existing?.sleepRemMinutes,
                    sleepLightMinutes = existing?.sleepLightMinutes,
                    sleepDeepMinutes = existing?.sleepDeepMinutes,
                    medicationLogs = draftMedLogs,
                    indicatorScores = existing?.indicatorScores.orEmpty(),
                    activeMedMasters = activeMeds,
                    healthConnectAvailability = hcAvailability,
                    hasHealthConnectPermission = hcPermission,
                    healthConnectStatusMessage = null,
                    isDirty = false,
                    sleepSyncVersion = it.sleepSyncVersion + 1,
                )
            }

            if (prefs.sleepTrackingMode == SleepTrackingMode.HEALTH_CONNECT &&
                (existing == null || (existing.sleepMinutes == null && existing.sleepSource == SleepSource.NONE))
            ) {
                refreshHealthConnectSleep(autoOnly = true)
            }
        }
    }

    fun setBaselineMood(score: Int?) {
        _uiState.update { state ->
            val (validHigh, validLow) = FieveDunnerScale.reconcileTransients(
                baseline = score,
                transientHigh = state.transientHigh,
                transientLow = state.transientLow,
            )
            state.copy(
                baselineMood = score,
                transientHigh = validHigh,
                transientLow = validLow,
                isDirty = true,
            )
        }
    }

    fun setTransientHigh(score: Int?) {
        _uiState.update { state ->
            val base = state.baselineMood ?: return@update state
            val valid = score?.takeIf { FieveDunnerScale.isValidTransientHigh(base, it) }
            state.copy(transientHigh = valid, isDirty = true)
        }
    }

    fun setTransientLow(score: Int?) {
        _uiState.update { state ->
            val base = state.baselineMood ?: return@update state
            val valid = score?.takeIf { FieveDunnerScale.isValidTransientLow(base, it) }
            state.copy(transientLow = valid, isDirty = true)
        }
    }

    fun setPeriodMood(period: DayPeriod, score: Int?) {
        _uiState.update { state ->
            val clamped = score?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
            val updatedMeds = if (
                period == DayPeriod.EVENING &&
                clamped != null &&
                !state.hasManuallyEditedMeds &&
                state.medicationLogs.none { it.doseType == DoseType.SCHEDULED }
            ) {
                state.medicationLogs + MoodLogRepository.buildDefaultScheduledMedLogs(
                    date = state.selectedDate,
                    activeMasters = state.activeMedMasters,
                )
            } else {
                state.medicationLogs
            }
            when (period) {
                DayPeriod.MORNING -> state.copy(morningMood = clamped, medicationLogs = updatedMeds, isDirty = true)
                DayPeriod.AFTERNOON -> state.copy(afternoonMood = clamped, medicationLogs = updatedMeds, isDirty = true)
                DayPeriod.EVENING -> state.copy(eveningMood = clamped, medicationLogs = updatedMeds, isDirty = true)
                DayPeriod.FULL_DAY -> state
            }
        }
    }

    fun switchToThreePeriodMode() {
        _uiState.update { state ->
            val clearedMeds = if (!state.hasExistingEntry && !state.hasManuallyEditedMeds) {
                state.medicationLogs.filterNot { it.doseType == DoseType.SCHEDULED }
            } else {
                state.medicationLogs
            }
            state.copy(
                moodMode = MoodLoggingMode.THREE_PERIOD,
                baselineMood = null,
                transientHigh = null,
                transientLow = null,
                morningMood = null,
                afternoonMood = null,
                eveningMood = null,
                medicationLogs = clearedMeds,
                isDirty = true,
            )
        }
    }

    fun switchToFullDayMode() {
        _uiState.update { state ->
            val prefill = listOfNotNull(state.morningMood, state.afternoonMood, state.eveningMood)
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?.roundToInt()
            val updatedMeds = if (
                !state.hasManuallyEditedMeds &&
                state.medicationLogs.none { it.doseType == DoseType.SCHEDULED }
            ) {
                state.medicationLogs + MoodLogRepository.buildDefaultScheduledMedLogs(
                    date = state.selectedDate,
                    activeMasters = state.activeMedMasters,
                )
            } else {
                state.medicationLogs
            }
            state.copy(
                moodMode = MoodLoggingMode.FULL_DAY,
                baselineMood = prefill,
                transientHigh = null,
                transientLow = null,
                morningMood = null,
                afternoonMood = null,
                eveningMood = null,
                medicationLogs = updatedMeds,
                isDirty = true,
            )
        }
    }

    fun populateDeferredScheduledMedsNow() {
        _uiState.update { state ->
            if (state.medicationLogs.any { it.doseType == DoseType.SCHEDULED }) return@update state
            val defaults = MoodLogRepository.buildDefaultScheduledMedLogs(
                date = state.selectedDate,
                activeMasters = state.activeMedMasters,
            )
            state.copy(
                medicationLogs = state.medicationLogs + defaults,
                hasManuallyEditedMeds = true,
                isDirty = true,
            )
        }
    }

    fun setDailyNote(note: String) {
        _uiState.update { it.copy(dailyNote = note, isDirty = true) }
    }

    fun setIndicatorSeverity(indicator: OrthogonalIndicator, severity: Int) {
        val clean = severity.coerceIn(OrthogonalIndicator.MIN_SEVERITY, OrthogonalIndicator.MAX_SEVERITY)
        _uiState.update { state ->
            val current = state.indicatorScores[indicator] ?: 0
            if (current == clean) return@update state
            val updated = state.indicatorScores.toMutableMap().apply {
                if (clean == 0) {
                    remove(indicator)
                } else {
                    put(indicator, clean)
                }
            }
            state.copy(indicatorScores = updated, isDirty = true)
        }
    }

    fun setManualSleepMinutes(minutes: Int?, fromExternalDialog: Boolean = false) {
        _uiState.update { state ->
            val clean = minutes?.coerceIn(0, 24 * 60)
            state.copy(
                sleepMinutes = clean,
                sleepSource = if (clean == null) SleepSource.NONE else SleepSource.MANUAL,
                sleepRemMinutes = null,
                sleepLightMinutes = null,
                sleepDeepMinutes = null,
                isDirty = true,
                sleepSyncVersion = if (fromExternalDialog) state.sleepSyncVersion + 1 else state.sleepSyncVersion,
            )
        }
    }

    fun setSleepNote(note: String) {
        _uiState.update { it.copy(sleepNote = note, isDirty = true) }
    }

    fun refreshHealthConnectSleep(autoOnly: Boolean = false) {
        val currentState = _uiState.value
        val targetDate = currentState.selectedDate
        viewModelScope.launch {
            val availability = healthConnectRepository.getAvailability()
            val hasPerm = healthConnectRepository.hasSleepPermission()
            _uiState.update {
                it.copy(
                    healthConnectAvailability = availability,
                    hasHealthConnectPermission = hasPerm,
                    isFetchingHealthConnect = true,
                    healthConnectStatusMessage = null,
                )
            }

            if (availability != HealthConnectAvailability.AVAILABLE) {
                _uiState.update {
                    it.copy(
                        isFetchingHealthConnect = false,
                        healthConnectStatusMessage = if (!autoOnly) "Health Connect is not available on this device." else null,
                    )
                }
                return@launch
            }

            val preferredSource = preferencesRepository.getCurrent().preferredHealthConnectSleepSource
            when (
                val result = healthConnectRepository.fetchSleepForWakeDate(
                    wakeDate = targetDate,
                    preferredSourcePackage = preferredSource,
                )
            ) {
                is SleepFetchResult.Success -> {
                    _uiState.update { state ->
                        if (state.selectedDate != targetDate) return@update state
                        val sleepData = result.data
                        if (sleepData != null) {
                            val changed = sleepData.totalMinutes != state.sleepMinutes ||
                                sleepData.remMinutes != state.sleepRemMinutes ||
                                sleepData.lightMinutes != state.sleepLightMinutes ||
                                sleepData.deepMinutes != state.sleepDeepMinutes ||
                                state.sleepSource != SleepSource.HEALTH_CONNECT
                            state.copy(
                                sleepMinutes = sleepData.totalMinutes,
                                sleepSource = SleepSource.HEALTH_CONNECT,
                                sleepRemMinutes = sleepData.remMinutes,
                                sleepLightMinutes = sleepData.lightMinutes,
                                sleepDeepMinutes = sleepData.deepMinutes,
                                isFetchingHealthConnect = false,
                                healthConnectStatusMessage = if (!autoOnly) {
                                    sleepData.sourceSummary?.let { "Synced via $it." } ?: "Synced from Health Connect."
                                } else {
                                    null
                                },
                                isDirty = state.isDirty || !autoOnly || changed,
                                sleepSyncVersion = state.sleepSyncVersion + 1,
                            )
                        } else {
                            state.copy(
                                isFetchingHealthConnect = false,
                                healthConnectStatusMessage = if (!autoOnly) "No Health Connect sleep sessions found for this wake-up date." else null,
                            )
                        }
                    }
                }
                SleepFetchResult.PermissionMissing -> {
                    _uiState.update {
                        it.copy(
                            hasHealthConnectPermission = false,
                            isFetchingHealthConnect = false,
                            healthConnectStatusMessage = if (!autoOnly) "Grant Health Connect sleep read permission to sync." else null,
                        )
                    }
                }
                SleepFetchResult.Unavailable -> {
                    _uiState.update {
                        it.copy(
                            isFetchingHealthConnect = false,
                            healthConnectStatusMessage = if (!autoOnly) "Health Connect is unavailable." else null,
                        )
                    }
                }
                is SleepFetchResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isFetchingHealthConnect = false,
                            healthConnectStatusMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun toggleScheduledMedication(log: DailyMedicationLog) {
        _uiState.update { state ->
            val updated = state.medicationLogs.map { item ->
                if (item.doseType == DoseType.SCHEDULED &&
                    item.masterMedicationId == log.masterMedicationId &&
                    item.medicationNameSnapshot == log.medicationNameSnapshot
                ) {
                    item.copy(taken = !item.taken)
                } else {
                    item
                }
            }
            state.copy(medicationLogs = updated, hasManuallyEditedMeds = true, isDirty = true)
        }
    }

    fun updateMedicationOverride(
        target: DailyMedicationLog,
        newDose: Double,
        newNote: String,
    ) {
        _uiState.update { state ->
            val updated = state.medicationLogs.map { item ->
                if (item.doseType == target.doseType &&
                    item.masterMedicationId == target.masterMedicationId &&
                    item.medicationNameSnapshot == target.medicationNameSnapshot
                ) {
                    item.copy(
                        totalDose = newDose.coerceAtLeast(0.0),
                        timingNote = newNote,
                    )
                } else {
                    item
                }
            }
            state.copy(medicationLogs = updated, hasManuallyEditedMeds = true, isDirty = true)
        }
    }

    fun addPrnDose(master: MedicationMaster) {
        _uiState.update { state ->
            val updated = MoodLogRepository.addPrnDose(
                currentLogs = state.medicationLogs,
                master = master,
                date = state.selectedDate,
            )
            state.copy(medicationLogs = updated, hasManuallyEditedMeds = true, isDirty = true)
        }
    }

    fun removePrnLog(target: DailyMedicationLog) {
        removeMedicationLog(target)
    }

    fun removeMedicationLog(target: DailyMedicationLog) {
        _uiState.update { state ->
            val updated = state.medicationLogs.filterNot {
                it.doseType == target.doseType &&
                    it.masterMedicationId == target.masterMedicationId &&
                    it.medicationNameSnapshot.equals(target.medicationNameSnapshot, ignoreCase = true) &&
                    it.unitSnapshot.equals(target.unitSnapshot, ignoreCase = true)
            }
            state.copy(medicationLogs = updated, hasManuallyEditedMeds = true, isDirty = true)
        }
    }

    fun addAdditionalMedication(
        masterMedicationId: Long?,
        name: String,
        unit: String,
        doseType: DoseType,
        dose: Double,
        timingNote: String,
    ) {
        _uiState.update { state ->
            val updated = MoodLogRepository.addAdditionalMedicationLog(
                currentLogs = state.medicationLogs,
                date = state.selectedDate,
                masterMedicationId = masterMedicationId,
                name = name,
                unit = unit,
                doseType = doseType,
                dose = dose,
                timingNote = timingNote,
            )
            state.copy(medicationLogs = updated, hasManuallyEditedMeds = true, isDirty = true)
        }
    }

    fun saveCurrentEntry(onSaved: () -> Unit = {}) {
        val state = _uiState.value
        if (state.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val log = DailyLog(
                date = state.selectedDate,
                baselineMood = state.baselineMood,
                transientHigh = state.transientHigh,
                transientLow = state.transientLow,
                dailyNote = state.dailyNote,
                sleepMinutes = state.sleepMinutes,
                sleepSource = state.sleepSource,
                sleepNote = state.sleepNote,
                sleepRemMinutes = state.sleepRemMinutes,
                sleepLightMinutes = state.sleepLightMinutes,
                sleepDeepMinutes = state.sleepDeepMinutes,
                medicationLogs = state.medicationLogs,
                indicatorScores = state.indicatorScores,
                moodMode = state.moodMode,
                morningMood = state.morningMood,
                afternoonMood = state.afternoonMood,
                eveningMood = state.eveningMood,
            )
            moodLogRepository.saveDailyLog(log)
            val reloaded = moodLogRepository.getLogForDate(state.selectedDate)
            _uiState.update {
                it.copy(
                    hasExistingEntry = true,
                    moodMode = reloaded?.moodMode ?: it.moodMode,
                    baselineMood = reloaded?.baselineMood,
                    transientHigh = reloaded?.transientHigh,
                    transientLow = reloaded?.transientLow,
                    morningMood = reloaded?.morningMood,
                    afternoonMood = reloaded?.afternoonMood,
                    eveningMood = reloaded?.eveningMood,
                    hasManuallyEditedMeds = reloaded?.medicationLogs?.isNotEmpty() == true,
                    sleepSource = reloaded?.sleepSource ?: it.sleepSource,
                    sleepRemMinutes = reloaded?.sleepRemMinutes,
                    sleepLightMinutes = reloaded?.sleepLightMinutes,
                    sleepDeepMinutes = reloaded?.sleepDeepMinutes,
                    medicationLogs = reloaded?.medicationLogs ?: it.medicationLogs,
                    indicatorScores = reloaded?.indicatorScores ?: it.indicatorScores,
                    isDirty = false,
                    isSaving = false,
                )
            }
            _events.tryEmit("Entry saved for ${state.selectedDate}")
            onSaved()
        }
    }

    fun discardUnsavedChanges() {
        loadDate(_uiState.value.selectedDate)
    }

    fun deleteObserverEntry(entry: ObserverLog) {
        val repo = observerLogRepository ?: return
        viewModelScope.launch {
            repo.deleteObserverLog(
                date = entry.date,
                subjectId = entry.subjectId,
                observerId = entry.observerId,
            )
            _events.tryEmit("Observer rating deleted for ${entry.date}")
        }
    }

    fun snoozeCompanionSyncReminder() {
        viewModelScope.launch {
            val snoozeUntil = clock.millis() + CompanionSyncReminderEvaluator.SNOOZE_DAYS * 86_400_000L
            preferencesRepository.setCompanionSyncBannerSnoozedUntilEpochMillis(snoozeUntil)
        }
    }

    class Factory(
        private val moodLogRepository: MoodLogRepository,
        private val observerLogRepository: ObserverLogRepository? = null,
        private val medicationRepository: MedicationRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val healthConnectRepository: HealthConnectSleepRepository,
        private val clock: Clock,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
            val handle = if (
                extras[SAVED_STATE_REGISTRY_OWNER_KEY] != null &&
                extras[VIEW_MODEL_STORE_OWNER_KEY] != null
            ) {
                extras.createSavedStateHandle()
            } else {
                SavedStateHandle()
            }
            return DailyLogViewModel(
                moodLogRepository = moodLogRepository,
                observerLogRepository = observerLogRepository,
                medicationRepository = medicationRepository,
                preferencesRepository = preferencesRepository,
                healthConnectRepository = healthConnectRepository,
                clock = clock,
                savedStateHandle = handle,
            ) as T
        }
    }

    companion object {
        private const val KEY_SELECTED_DATE = "selected_date"
    }
}
