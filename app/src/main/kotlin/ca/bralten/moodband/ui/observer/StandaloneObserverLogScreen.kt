package ca.bralten.moodband.ui.observer

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.NightlightRound
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.bralten.moodband.R
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.DayPeriod
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.UserPreferences
import ca.bralten.moodband.domain.mood.FieveDunnerScale
import ca.bralten.moodband.domain.mood.MoodPeriodFormatting
import ca.bralten.moodband.domain.time.EffectiveDateResolver
import ca.bralten.moodband.ui.common.formatLocalTime
import ca.bralten.moodband.ui.exchange.SingleDayObsShareDialog
import ca.bralten.moodband.ui.log.MoodPickerMode
import ca.bralten.moodband.ui.log.MoodScorePickerSheet
import ca.bralten.moodband.ui.log.OrthogonalIndicatorsCard
import ca.bralten.moodband.ui.theme.LocalChartPalette
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StandaloneObserverLogUiState(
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
    val note: String = "",
    val indicatorScores: Map<OrthogonalIndicator, Int> = emptyMap(),
    val unknownIndicatorScores: Map<String, Int> = emptyMap(),
    val savedEntry: ObserverLog? = null,
    val isDirty: Boolean = false,
    val isSaving: Boolean = false,
) {
    val visibleIndicators: List<OrthogonalIndicator>
        get() = OrthogonalIndicator.ordered(preferences.standaloneIndicators + indicatorScores.keys)

    val canSave: Boolean
        get() = isDirty || (!hasExistingEntry && (
            baselineMood != null ||
                morningMood != null ||
                afternoonMood != null ||
                eveningMood != null ||
                note.isNotBlank() ||
                indicatorScores.values.any { it > 0 } ||
                unknownIndicatorScores.isNotEmpty()
            ))
}

class StandaloneObserverLogViewModel(
    private val observerLogRepository: ObserverLogRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StandaloneObserverLogUiState())
    val uiState: StateFlow<StandaloneObserverLogUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val now = ZonedDateTime.now(clock)
            val defaultDate = EffectiveDateResolver.effectiveLogDate(now, prefs.standaloneOvernightCutoffTime)
            val isOvernight = EffectiveDateResolver.isBeforeOvernightCutoff(now, prefs.standaloneOvernightCutoffTime)
            _uiState.update {
                it.copy(
                    selectedDate = defaultDate,
                    effectiveDefaultDate = defaultDate,
                    isOvernightCutoffAttribution = isOvernight,
                    preferences = prefs,
                )
            }
            loadDate(defaultDate)
        }

        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                val oldSubject = _uiState.value.preferences.pairedSubjectId
                val now = ZonedDateTime.now(clock)
                val effective = EffectiveDateResolver.effectiveLogDate(now, prefs.standaloneOvernightCutoffTime)
                val isOvernight = EffectiveDateResolver.isBeforeOvernightCutoff(now, prefs.standaloneOvernightCutoffTime)
                _uiState.update {
                    it.copy(
                        preferences = prefs,
                        effectiveDefaultDate = effective,
                        isOvernightCutoffAttribution = isOvernight,
                    )
                }
                if (oldSubject != null && oldSubject != prefs.pairedSubjectId) {
                    loadDate(_uiState.value.selectedDate)
                }
            }
        }
    }

    fun selectDate(date: LocalDate) {
        loadDate(date)
    }

    fun openEffectiveToday() {
        viewModelScope.launch {
            val prefs = preferencesRepository.getCurrent()
            val defaultDate = EffectiveDateResolver.effectiveLogDate(
                ZonedDateTime.now(clock),
                prefs.standaloneOvernightCutoffTime,
            )
            loadDate(defaultDate)
        }
    }

    fun onResumeRefreshClock() {
        val current = _uiState.value
        val now = ZonedDateTime.now(clock)
        val newEffective = EffectiveDateResolver.effectiveLogDate(now, current.preferences.standaloneOvernightCutoffTime)
        val newIsOvernight = EffectiveDateResolver.isBeforeOvernightCutoff(now, current.preferences.standaloneOvernightCutoffTime)
        val rolledOver = newEffective != current.effectiveDefaultDate
        val wasOnDefault = current.selectedDate == current.effectiveDefaultDate
        _uiState.update {
            it.copy(
                effectiveDefaultDate = newEffective,
                isOvernightCutoffAttribution = newIsOvernight,
            )
        }
        if (rolledOver && wasOnDefault && !current.isDirty) {
            loadDate(newEffective)
        }
    }

    private fun loadDate(date: LocalDate) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val prefs = preferencesRepository.getCurrent()
            val subjectId = prefs.pairedSubjectId.orEmpty()
            val observerId = prefs.standaloneObserverId
            val existing = if (subjectId.isNotBlank() && observerId.isNotBlank()) {
                observerLogRepository.getLog(date, subjectId, observerId)
            } else {
                null
            }
            val effectiveMode = existing?.moodMode ?: prefs.standaloneDefaultMoodMode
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
                    note = existing?.note.orEmpty(),
                    indicatorScores = existing?.indicatorScores.orEmpty(),
                    unknownIndicatorScores = existing?.unknownIndicatorScores.orEmpty(),
                    savedEntry = existing,
                    isDirty = false,
                )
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
            when (period) {
                DayPeriod.MORNING -> state.copy(morningMood = clamped, isDirty = true)
                DayPeriod.AFTERNOON -> state.copy(afternoonMood = clamped, isDirty = true)
                DayPeriod.EVENING -> state.copy(eveningMood = clamped, isDirty = true)
                DayPeriod.FULL_DAY -> state
            }
        }
    }

    fun switchToThreePeriodMode() {
        _uiState.update { state ->
            state.copy(
                moodMode = MoodLoggingMode.THREE_PERIOD,
                baselineMood = null,
                transientHigh = null,
                transientLow = null,
                morningMood = null,
                afternoonMood = null,
                eveningMood = null,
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
            state.copy(
                moodMode = MoodLoggingMode.FULL_DAY,
                baselineMood = prefill,
                transientHigh = null,
                transientLow = null,
                morningMood = null,
                afternoonMood = null,
                eveningMood = null,
                isDirty = true,
            )
        }
    }

    fun setNote(note: String) {
        _uiState.update { it.copy(note = note, isDirty = true) }
    }

    fun setIndicatorSeverity(indicator: OrthogonalIndicator, severity: Int) {
        val clean = severity.coerceIn(OrthogonalIndicator.MIN_SEVERITY, OrthogonalIndicator.MAX_SEVERITY)
        _uiState.update { state ->
            val current = state.indicatorScores[indicator] ?: 0
            if (current == clean) return@update state
            val updated = state.indicatorScores.toMutableMap().apply {
                if (clean == 0) remove(indicator) else put(indicator, clean)
            }
            state.copy(indicatorScores = updated, isDirty = true)
        }
    }

    fun saveCurrentEntry(onSaved: () -> Unit = {}) {
        val state = _uiState.value
        val subjectId = state.preferences.pairedSubjectId.orEmpty()
        val observerId = state.preferences.standaloneObserverId
        if (state.isSaving || subjectId.isBlank() || observerId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            observerLogRepository.saveObserverLog(
                log = ObserverLog(
                    date = state.selectedDate,
                    subjectId = subjectId,
                    observerId = observerId,
                    observerLabel = state.preferences.standaloneObserverLabel,
                    baselineMood = state.baselineMood,
                    transientHigh = state.transientHigh,
                    transientLow = state.transientLow,
                    note = state.note,
                    indicatorScores = state.indicatorScores,
                    unknownIndicatorScores = state.unknownIndicatorScores,
                    moodMode = state.moodMode,
                    morningMood = state.morningMood,
                    afternoonMood = state.afternoonMood,
                    eveningMood = state.eveningMood,
                ),
                isLocalPassThePhone = false,
            )
            val saved = observerLogRepository.getLog(state.selectedDate, subjectId, observerId)
            _uiState.update {
                it.copy(
                    hasExistingEntry = true,
                    savedEntry = saved,
                    isDirty = false,
                    isSaving = false,
                )
            }
            _events.tryEmit("Observer rating saved for ${state.selectedDate}")
            onSaved()
        }
    }

    fun deleteCurrentEntry() {
        val state = _uiState.value
        val subjectId = state.preferences.pairedSubjectId.orEmpty()
        val observerId = state.preferences.standaloneObserverId
        if (!state.hasExistingEntry || subjectId.isBlank() || observerId.isBlank()) return
        viewModelScope.launch {
            observerLogRepository.deleteObserverLog(state.selectedDate, subjectId, observerId)
            _events.tryEmit("Observer rating deleted for ${state.selectedDate}")
            loadDate(state.selectedDate)
        }
    }

    fun discardUnsavedChanges() {
        loadDate(_uiState.value.selectedDate)
    }

    class Factory(
        private val observerLogRepository: ObserverLogRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val clock: Clock,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StandaloneObserverLogViewModel(
                observerLogRepository = observerLogRepository,
                preferencesRepository = preferencesRepository,
                clock = clock,
            ) as T
        }
    }
}

private enum class StandalonePickerKind { BASELINE, HIGH, LOW, MORNING, AFTERNOON, EVENING }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StandaloneObserverLogScreen(
    viewModel: StandaloneObserverLogViewModel,
    onNavigateToIndicators: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalChartPalette.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val dateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())

    var activePickerKind by rememberSaveable { mutableStateOf<String?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var pendingDateChangeIso by rememberSaveable { mutableStateOf<String?>(null) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showShareDialog by rememberSaveable { mutableStateOf(false) }
    var showSwitchToThreeDialog by rememberSaveable { mutableStateOf(false) }
    var showSwitchToFullDialog by rememberSaveable { mutableStateOf(false) }
    var transientsExpanded by rememberSaveable(state.selectedDate.toString()) { mutableStateOf(false) }

    val effectiveTransientsExpanded = transientsExpanded ||
        state.transientHigh != null ||
        state.transientLow != null

    LifecycleResumeEffect(Unit) {
        viewModel.onResumeRefreshClock()
        onPauseOrDispose {}
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun requestDateSwitch(targetDate: LocalDate) {
        if (state.isDirty) {
            pendingDateChangeIso = targetDate.toString()
        } else {
            viewModel.selectDate(targetDate)
        }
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
                            .testTag("standalone_save_observer_button"),
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            when {
                                state.isSaving -> stringResource(R.string.action_saving)
                                state.hasExistingEntry -> stringResource(R.string.action_save_changes)
                                else -> stringResource(R.string.observer_save_rating)
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            item(key = "header") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            IconButton(onClick = { requestDateSwitch(state.selectedDate.minusDays(1)) }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.cd_previous_day),
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showDatePicker = true },
                            ) {
                                Text(
                                    text = state.selectedDate.format(dateFormatter),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(R.string.standalone_mode_badge, state.preferences.resolvedStandaloneObserverLabel),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.observerAccent,
                                )
                            }
                            if (state.savedEntry != null && !state.isDirty) {
                                IconButton(onClick = { showShareDialog = true }) {
                                    Icon(
                                        Icons.Outlined.QrCode2,
                                        contentDescription = stringResource(R.string.single_obs_share_cd),
                                        tint = palette.observerAccent,
                                    )
                                }
                            }
                            if (state.hasExistingEntry) {
                                IconButton(onClick = { showDeleteDialog = true }) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = stringResource(R.string.observer_delete_cd),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(onClick = { showDatePicker = true }) {
                                Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                            }
                            IconButton(onClick = { requestDateSwitch(state.selectedDate.plusDays(1)) }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.cd_next_day),
                                )
                            }
                        }
                        if (state.selectedDate != state.effectiveDefaultDate) {
                            AssistChip(
                                onClick = { requestDateSwitch(state.effectiveDefaultDate) },
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.log_jump_active_day,
                                            state.effectiveDefaultDate.toString(),
                                        ),
                                    )
                                },
                            )
                        } else if (state.isOvernightCutoffAttribution) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.NightlightRound,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.log_overnight_banner,
                                            formatLocalTime(context, state.preferences.standaloneOvernightCutoffTime),
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "mood_card") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.observer_mood_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.observer_mood_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.moodMode == MoodLoggingMode.FULL_DAY) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.5.dp,
                                    if (state.baselineMood != null) palette.observerAccent else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { activePickerKind = StandalonePickerKind.BASELINE.name },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(14.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (state.baselineMood != null) {
                                                    palette.observerAccent.copy(alpha = 0.14f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                                },
                                            ),
                                    ) {
                                        Text(
                                            text = state.baselineMood?.toString() ?: "—",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (state.baselineMood != null) {
                                                palette.observerAccent
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.observer_baseline_label),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = state.baselineMood?.let { FieveDunnerScale.describeScore(it) }
                                                ?: stringResource(R.string.log_tap_choose_anchor),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (state.baselineMood != null) {
                                        TextButton(onClick = { viewModel.setBaselineMood(null) }) {
                                            Text(stringResource(R.string.action_clear))
                                        }
                                    }
                                }
                            }

                            if (state.baselineMood != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { transientsExpanded = !effectiveTransientsExpanded }
                                        .padding(vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.observer_transients_toggle),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = if (effectiveTransientsExpanded) {
                                            Icons.Outlined.ExpandLess
                                        } else {
                                            Icons.Outlined.ExpandMore
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                AnimatedVisibility(visible = effectiveTransientsExpanded) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        InputChip(
                                            selected = state.transientHigh != null,
                                            onClick = { activePickerKind = StandalonePickerKind.HIGH.name },
                                            label = {
                                                Text(
                                                    state.transientHigh?.let { "High: $it" }
                                                        ?: stringResource(R.string.log_add_high),
                                                )
                                            },
                                            trailingIcon = if (state.transientHigh != null) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Close,
                                                        contentDescription = stringResource(R.string.cd_clear_transient_high),
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clickable { viewModel.setTransientHigh(null) },
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                        )
                                        InputChip(
                                            selected = state.transientLow != null,
                                            onClick = { activePickerKind = StandalonePickerKind.LOW.name },
                                            label = {
                                                Text(
                                                    state.transientLow?.let { "Low: $it" }
                                                        ?: stringResource(R.string.log_add_low),
                                                )
                                            },
                                            trailingIcon = if (state.transientLow != null) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Close,
                                                        contentDescription = stringResource(R.string.cd_clear_transient_low),
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clickable { viewModel.setTransientLow(null) },
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                        )
                                    }
                                }
                            }

                            TextButton(
                                onClick = {
                                    if (state.transientHigh != null || state.transientLow != null) {
                                        showSwitchToThreeDialog = true
                                    } else {
                                        viewModel.switchToThreePeriodMode()
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.period_switch_to_three))
                            }
                        } else {
                            val obsMean = MoodPeriodFormatting.computeDailyMean(
                                mode = MoodLoggingMode.THREE_PERIOD,
                                baseline = null,
                                morning = state.morningMood,
                                afternoon = state.afternoonMood,
                                evening = state.eveningMood,
                            )
                            if (obsMean != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = palette.observerAccent.copy(alpha = 0.14f),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.period_daily_mean,
                                            MoodPeriodFormatting.formatMeanCompact(obsMean),
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.observerAccent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            val slots = listOf(
                                Triple(DayPeriod.MORNING, stringResource(R.string.period_morning_title), state.morningMood),
                                Triple(DayPeriod.AFTERNOON, stringResource(R.string.period_afternoon_title), state.afternoonMood),
                                Triple(DayPeriod.EVENING, stringResource(R.string.period_evening_title), state.eveningMood),
                            )
                            for ((period, label, score) in slots) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        1.5.dp,
                                        if (score != null) palette.observerAccent else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            activePickerKind = when (period) {
                                                DayPeriod.MORNING -> StandalonePickerKind.MORNING.name
                                                DayPeriod.AFTERNOON -> StandalonePickerKind.AFTERNOON.name
                                                DayPeriod.EVENING -> StandalonePickerKind.EVENING.name
                                                DayPeriod.FULL_DAY -> StandalonePickerKind.BASELINE.name
                                            }
                                        },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(12.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (score != null) {
                                                        palette.observerAccent.copy(alpha = 0.14f)
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                                    },
                                                ),
                                        ) {
                                            Text(
                                                text = score?.toString() ?: "—",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (score != null) {
                                                    palette.observerAccent
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = score?.let { FieveDunnerScale.describeScore(it) }
                                                    ?: stringResource(R.string.period_not_observed),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (score != null) {
                                            TextButton(onClick = { viewModel.setPeriodMood(period, null) }) {
                                                Text(stringResource(R.string.period_not_observed))
                                            }
                                        }
                                    }
                                }
                            }
                            TextButton(
                                onClick = {
                                    val filled = listOfNotNull(
                                        state.morningMood,
                                        state.afternoonMood,
                                        state.eveningMood,
                                    ).size
                                    if (filled >= 2) {
                                        showSwitchToFullDialog = true
                                    } else {
                                        viewModel.switchToFullDayMode()
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.period_switch_to_full))
                            }
                        }
                    }
                }
            }

            if (state.visibleIndicators.isNotEmpty()) {
                item(key = "indicators_card") {
                    OrthogonalIndicatorsCard(
                        indicators = state.visibleIndicators,
                        enabledIndicators = state.preferences.standaloneIndicators,
                        scores = state.indicatorScores,
                        onScoreChange = { indicator, severity ->
                            viewModel.setIndicatorSeverity(indicator, severity)
                        },
                        onManageIndicators = onNavigateToIndicators,
                    )
                }
            } else {
                item(key = "indicators_empty_cta") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.standalone_no_indicators_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onNavigateToIndicators) {
                                Text(stringResource(R.string.action_manage))
                            }
                        }
                    }
                }
            }

            item(key = "note_card") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.observer_note_label),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        OutlinedTextField(
                            value = state.note,
                            onValueChange = { viewModel.setNote(it) },
                            placeholder = { Text(stringResource(R.string.observer_note_placeholder)) },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    val activePicker = when (activePickerKind) {
        StandalonePickerKind.BASELINE.name -> MoodPickerMode.Baseline
        StandalonePickerKind.MORNING.name -> MoodPickerMode.Period(DayPeriod.MORNING)
        StandalonePickerKind.AFTERNOON.name -> MoodPickerMode.Period(DayPeriod.AFTERNOON)
        StandalonePickerKind.EVENING.name -> MoodPickerMode.Period(DayPeriod.EVENING)
        StandalonePickerKind.HIGH.name -> state.baselineMood?.let { MoodPickerMode.TransientHigh(it) }
        StandalonePickerKind.LOW.name -> state.baselineMood?.let { MoodPickerMode.TransientLow(it) }
        else -> null
    }
    activePicker?.let { mode ->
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
                            requestDateSwitch(
                                Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate(),
                            )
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
                        viewModel.saveCurrentEntry { viewModel.selectDate(target) }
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

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.observer_delete_dialog_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.observer_delete_dialog_body,
                        state.preferences.resolvedStandaloneObserverLabel,
                        state.selectedDate.toString(),
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteCurrentEntry()
                    },
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showShareDialog) {
        val entry = state.savedEntry
        if (entry != null) {
            SingleDayObsShareDialog(
                log = entry,
                onDismiss = { showShareDialog = false },
            )
        } else {
            showShareDialog = false
        }
    }
}
