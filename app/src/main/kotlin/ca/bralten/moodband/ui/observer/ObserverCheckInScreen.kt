package ca.bralten.moodband.ui.observer

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.bralten.moodband.R
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.DayPeriod
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.mood.FieveDunnerScale
import ca.bralten.moodband.domain.mood.MoodPeriodFormatting
import ca.bralten.moodband.ui.log.MoodPickerMode
import ca.bralten.moodband.ui.log.MoodScorePickerSheet
import ca.bralten.moodband.ui.log.OrthogonalIndicatorsCard
import ca.bralten.moodband.ui.theme.LocalChartPalette
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ObserverCheckInUiState(
    val date: LocalDate,
    val subjectId: String = "",
    val observerId: String = "",
    val observerLabel: String = "Observer",
    val configuredIndicators: Set<OrthogonalIndicator> = emptySet(),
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
    val isLoaded: Boolean = false,
    val isDirty: Boolean = false,
    val isSaving: Boolean = false,
    val isSavedConfirmation: Boolean = false,
) {
    val visibleIndicators: List<OrthogonalIndicator>
        get() = OrthogonalIndicator.ordered(configuredIndicators + indicatorScores.keys)

    val canSave: Boolean
        get() = isLoaded && !isSaving && (
            hasExistingEntry ||
                baselineMood != null ||
                morningMood != null ||
                afternoonMood != null ||
                eveningMood != null ||
                note.isNotBlank() ||
                indicatorScores.values.any { it > 0 } ||
                unknownIndicatorScores.isNotEmpty()
            )
}

/**
 * Strictly blind ViewModel for Pass-the-Phone Observer Check-in.
 * Deliberately never depends on or reads MoodLogRepository (Primary user data).
 */
class ObserverCheckInViewModel(
    private val date: LocalDate,
    private val observerLogRepository: ObserverLogRepository,
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ObserverCheckInUiState(date = date))
    val uiState: StateFlow<ObserverCheckInUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.getCurrent()
            val subjectId = prefs.localSubjectId
            val observerId = prefs.localPassThePhoneObserverId
            val existing = if (subjectId.isNotBlank() && observerId.isNotBlank()) {
                observerLogRepository.getLog(date, subjectId, observerId)
            } else {
                null
            }
            val effectiveMode = existing?.moodMode ?: prefs.passThePhoneDefaultMoodMode
            _uiState.update {
                it.copy(
                    subjectId = subjectId,
                    observerId = observerId,
                    observerLabel = prefs.passThePhoneObserverLabel,
                    configuredIndicators = prefs.passThePhoneIndicators,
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
                    isLoaded = true,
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
                if (clean == 0) {
                    remove(indicator)
                } else {
                    put(indicator, clean)
                }
            }
            state.copy(indicatorScores = updated, isDirty = true)
        }
    }

    fun saveObserverRating() {
        val state = _uiState.value
        if (!state.canSave || state.subjectId.isBlank() || state.observerId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            observerLogRepository.saveObserverLog(
                log = ObserverLog(
                    date = state.date,
                    subjectId = state.subjectId,
                    observerId = state.observerId,
                    observerLabel = state.observerLabel,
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
                isLocalPassThePhone = true,
            )
            _uiState.update {
                it.copy(
                    hasExistingEntry = true,
                    isDirty = false,
                    isSaving = false,
                    isSavedConfirmation = true,
                )
            }
        }
    }

    class Factory(
        private val date: LocalDate,
        private val observerLogRepository: ObserverLogRepository,
        private val preferencesRepository: UserPreferencesRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ObserverCheckInViewModel(
                date = date,
                observerLogRepository = observerLogRepository,
                preferencesRepository = preferencesRepository,
            ) as T
        }
    }
}

private enum class ObserverPickerKind { BASELINE, HIGH, LOW, MORNING, AFTERNOON, EVENING }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ObserverCheckInScreen(
    viewModel: ObserverCheckInViewModel,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalChartPalette.current
    val locale = Locale.getDefault()
    val fullDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", locale)
    val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d", locale)

    var activePickerKind by rememberSaveable { mutableStateOf<String?>(null) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showSwitchToThreeDialog by rememberSaveable { mutableStateOf(false) }
    var showSwitchToFullDialog by rememberSaveable { mutableStateOf(false) }
    var transientsExpanded by rememberSaveable(state.date.toString()) { mutableStateOf(false) }

    val effectiveTransientsExpanded = transientsExpanded ||
        state.transientHigh != null ||
        state.transientLow != null

    fun handleClose() {
        when {
            state.isSavedConfirmation -> onFinished()
            state.isDirty -> showDiscardDialog = true
            else -> onFinished()
        }
    }

    BackHandler {
        handleClose()
    }

    if (state.isSavedConfirmation) {
        ObserverSavedConfirmationView(
            dateLabel = state.date.format(shortDateFormatter),
            onDone = onFinished,
            modifier = modifier,
        )
        return
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.observer_checkin_title))
                        Text(
                            text = state.date.format(fullDateFormatter),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { handleClose() }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_close),
                        )
                    }
                },
            )
        },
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
                    OutlinedButton(
                        onClick = { handleClose() },
                        enabled = !state.isSaving,
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = { viewModel.saveObserverRating() },
                        enabled = state.canSave,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_observer_entry_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.isSaving) {
                                stringResource(R.string.action_saving)
                            } else {
                                stringResource(R.string.observer_save_rating)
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
                bottom = innerPadding.calculateBottomPadding() + 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("observer_checkin_list"),
        ) {
            item(key = "blind_banner") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = palette.observerAccent.copy(alpha = 0.12f),
                    ),
                    border = BorderStroke(1.dp, palette.observerAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VisibilityOff,
                            contentDescription = null,
                            tint = palette.observerAccent,
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.observer_blind_banner_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.observer_blind_banner_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item(key = "observer_mood_card") {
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
                                    .clickable { activePickerKind = ObserverPickerKind.BASELINE.name }
                                    .testTag("observer_pick_baseline"),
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
                                        val anchorText = state.baselineMood?.let { score ->
                                            FieveDunnerScale.describeScore(score)
                                        } ?: stringResource(R.string.log_tap_choose_anchor)
                                        Text(
                                            text = anchorText,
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

                            // Collapsed/optional intraday transients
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
                                            onClick = { activePickerKind = ObserverPickerKind.HIGH.name },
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
                                            onClick = { activePickerKind = ObserverPickerKind.LOW.name },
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
                                modifier = Modifier.testTag("observer_switch_to_three_period_btn"),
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
                                                DayPeriod.MORNING -> ObserverPickerKind.MORNING.name
                                                DayPeriod.AFTERNOON -> ObserverPickerKind.AFTERNOON.name
                                                DayPeriod.EVENING -> ObserverPickerKind.EVENING.name
                                                DayPeriod.FULL_DAY -> ObserverPickerKind.BASELINE.name
                                            }
                                        }
                                        .testTag("observer_period_slot_${period.name}"),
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
                                modifier = Modifier.testTag("observer_switch_to_full_day_btn"),
                            ) {
                                Text(stringResource(R.string.period_switch_to_full))
                            }
                        }
                    }
                }
            }

            if (state.visibleIndicators.isNotEmpty()) {
                item(key = "observer_indicators_card") {
                    OrthogonalIndicatorsCard(
                        indicators = state.visibleIndicators,
                        enabledIndicators = state.configuredIndicators,
                        scores = state.indicatorScores,
                        onScoreChange = { indicator, severity ->
                            viewModel.setIndicatorSeverity(indicator, severity)
                        },
                        showManageAction = false,
                    )
                }
            }

            item(key = "observer_note_card") {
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("observer_note_field"),
                        )
                    }
                }
            }
        }
    }

    val activeMoodPicker = when (activePickerKind) {
        ObserverPickerKind.BASELINE.name -> MoodPickerMode.Baseline
        ObserverPickerKind.MORNING.name -> MoodPickerMode.Period(DayPeriod.MORNING)
        ObserverPickerKind.AFTERNOON.name -> MoodPickerMode.Period(DayPeriod.AFTERNOON)
        ObserverPickerKind.EVENING.name -> MoodPickerMode.Period(DayPeriod.EVENING)
        ObserverPickerKind.HIGH.name -> state.baselineMood?.let { MoodPickerMode.TransientHigh(it) }
        ObserverPickerKind.LOW.name -> state.baselineMood?.let { MoodPickerMode.TransientLow(it) }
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

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.dialog_unsaved_title)) },
            text = { Text(stringResource(R.string.observer_discard_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDialog = false
                        onFinished()
                    },
                ) {
                    Text(stringResource(R.string.action_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ObserverSavedConfirmationView(
    dateLabel: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalChartPalette.current
    Scaffold(modifier = modifier) { innerPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 32.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = palette.observerAccent,
                modifier = Modifier.size(64.dp),
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.observer_saved_confirmation_title, dateLabel),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.observer_saved_confirmation_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(28.dp))
            Button(
                onClick = onDone,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("observer_confirmation_done_button"),
            ) {
                Text(stringResource(R.string.action_done))
            }
        }
    }
}
