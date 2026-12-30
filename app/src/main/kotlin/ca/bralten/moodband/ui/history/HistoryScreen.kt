package ca.bralten.moodband.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.bralten.moodband.R
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.data.repository.MoodLogRepository
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.domain.mood.MoodPeriodFormatting
import ca.bralten.moodband.ui.common.formatSleepStagesInline
import ca.bralten.moodband.ui.log.formatDose
import ca.bralten.moodband.ui.theme.LocalChartPalette
import ca.bralten.moodband.ui.theme.moodScoreColor
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class HistoryDayItem(
    val date: LocalDate,
    val primaryLog: DailyLog? = null,
    val observerLog: ObserverLog? = null,
)

data class HistoryUiState(
    val currentMonth: YearMonth = YearMonth.now(),
    val today: LocalDate = LocalDate.now(),
    val items: List<HistoryDayItem> = emptyList(),
    val showSleep: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val moodLogRepository: MoodLogRepository,
    preferencesRepository: UserPreferencesRepository,
    private val observerLogRepository: ObserverLogRepository? = null,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    private val selectedMonth = MutableStateFlow(YearMonth.now(clock))

    private val observerLogsForMonth = combine(
        selectedMonth,
        preferencesRepository.preferences.map { it.localSubjectId }.distinctUntilChanged(),
    ) { month, subjectId -> month to subjectId }
        .flatMapLatest { (month, subjectId) ->
            if (observerLogRepository == null || subjectId.isBlank()) {
                flowOf(emptyList())
            } else {
                observerLogRepository.observeLogsForSubjectInRange(
                    subjectId = subjectId,
                    start = month.atDay(1),
                    end = month.atEndOfMonth(),
                )
            }
        }

    val uiState: StateFlow<HistoryUiState> = combine(
        selectedMonth,
        selectedMonth.flatMapLatest { month ->
            moodLogRepository.observeLogsInRange(month.atDay(1), month.atEndOfMonth())
        },
        observerLogsForMonth,
        preferencesRepository.preferences,
    ) { month, primaryEntries, observerEntries, prefs ->
        val primaryByDate = primaryEntries.associateBy { it.date }
        val observerByDate = ObserverLogRepository.selectLatestPerDate(observerEntries)
        val allDates = (primaryByDate.keys + observerByDate.keys).sortedDescending()
        val combined = allDates.map { date ->
            HistoryDayItem(
                date = date,
                primaryLog = primaryByDate[date],
                observerLog = observerByDate[date],
            )
        }
        HistoryUiState(
            currentMonth = month,
            today = LocalDate.now(clock),
            items = combined,
            showSleep = prefs.sleepTrackingMode != SleepTrackingMode.DISABLED,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        HistoryUiState(currentMonth = YearMonth.now(clock), today = LocalDate.now(clock)),
    )

    fun previousMonth() {
        selectedMonth.value = selectedMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        selectedMonth.value = selectedMonth.value.plusMonths(1)
    }

    class Factory(
        private val moodLogRepository: MoodLogRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val observerLogRepository: ObserverLogRepository? = null,
        private val clock: Clock,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryViewModel(
                moodLogRepository = moodLogRepository,
                preferencesRepository = preferencesRepository,
                observerLogRepository = observerLogRepository,
                clock = clock,
            ) as T
        }
    }
}

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onOpenDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val itemsByDate = state.items.associateBy { it.date }
    val locale = Locale.getDefault()
    val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    val listDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", locale)
    val accessibilityDateFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy", locale)
    val monthLabel = state.currentMonth.format(monthYearFormatter)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "calendar_card") {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        IconButton(onClick = { viewModel.previousMonth() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.cd_previous_month),
                            )
                        }
                        Text(
                            text = monthLabel,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { viewModel.nextMonth() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.cd_next_month),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val daysOfWeek = listOf(
                        DayOfWeek.SUNDAY,
                        DayOfWeek.MONDAY,
                        DayOfWeek.TUESDAY,
                        DayOfWeek.WEDNESDAY,
                        DayOfWeek.THURSDAY,
                        DayOfWeek.FRIDAY,
                        DayOfWeek.SATURDAY,
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (dow in daysOfWeek) {
                            Text(
                                text = dow.getDisplayName(TextStyle.SHORT, locale).take(2),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val firstOfMonth = state.currentMonth.atDay(1)
                    val leadingEmpty = firstOfMonth.dayOfWeek.value % 7
                    val totalDays = state.currentMonth.lengthOfMonth()
                    val totalCells = ((leadingEmpty + totalDays + 6) / 7) * 7

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (rowStart in 0 until totalCells step 7) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                for (offset in 0 until 7) {
                                    val cellIndex = rowStart + offset
                                    val dayNumber = cellIndex - leadingEmpty + 1
                                    if (dayNumber in 1..totalDays) {
                                        val cellDate = state.currentMonth.atDay(dayNumber)
                                        val item = itemsByDate[cellDate]
                                        val entry = item?.primaryLog
                                        val obs = item?.observerLog
                                        val a11yDescription = buildString {
                                            append(cellDate.format(accessibilityDateFormatter))
                                            if (entry != null && entry.moodMode == MoodLoggingMode.THREE_PERIOD && entry.hasMoodData) {
                                                append(", ")
                                                append(
                                                    MoodPeriodFormatting.formatThreePeriodSummary(
                                                        entry.morningMood,
                                                        entry.afternoonMood,
                                                        entry.eveningMood,
                                                    ),
                                                )
                                            } else if (entry?.baselineMood != null) {
                                                append(", baseline mood ${entry.baselineMood}")
                                            } else if (entry != null) {
                                                append(", entry logged")
                                            }
                                            if (obs != null) {
                                                append(", ${obs.resolvedLabel}")
                                                if (obs.moodMode == MoodLoggingMode.THREE_PERIOD && obs.hasMoodData) {
                                                    append(" ")
                                                    append(
                                                        MoodPeriodFormatting.formatThreePeriodSummary(
                                                            obs.morningMood,
                                                            obs.afternoonMood,
                                                            obs.eveningMood,
                                                        ),
                                                    )
                                                } else {
                                                    obs.baselineMood?.let { append(" mood $it") }
                                                }
                                            }
                                            if (entry == null && obs == null) {
                                                append(", no entry")
                                            }
                                        }
                                        CalendarDayCell(
                                            dayNumber = dayNumber,
                                            entry = entry,
                                            observerEntry = obs,
                                            isToday = cellDate == state.today,
                                            accessibilityDescription = a11yDescription,
                                            onClick = { onOpenDate(cellDate) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "list_header") {
            Text(
                text = stringResource(R.string.history_entries_count, monthLabel, state.items.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (state.items.isEmpty()) {
            item(key = "empty_history") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = stringResource(R.string.history_empty_title, monthLabel),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.history_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(state.items, key = { it.date.toString() }) { item ->
                HistoryEntryCard(
                    item = item,
                    showSleep = state.showSleep,
                    dateFormatter = listDateFormatter,
                    onClick = { onOpenDate(item.date) },
                )
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    entry: DailyLog?,
    observerEntry: ObserverLog?,
    isToday: Boolean,
    accessibilityDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalChartPalette.current
    val entryRoundedMean = entry?.roundedDailyMoodMean
    val obsRoundedMean = observerEntry?.roundedDailyMoodMean
    val moodColor = entryRoundedMean?.let { moodScoreColor(it) }
    val border = if (isToday) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        null
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = when {
            moodColor != null -> moodColor.copy(alpha = 0.16f)
            observerEntry != null -> palette.observerAccent.copy(alpha = 0.08f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        },
        border = border,
        modifier = modifier
            .aspectRatio(0.95f)
            .clip(RoundedCornerShape(8.dp))
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityDescription
            }
            .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.padding(2.dp)) {
            if (observerEntry != null && entry != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(1.dp)
                        .size(7.dp)
                        .border(width = 1.5.dp, color = palette.observerAccent, shape = CircleShape),
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Text(
                    text = dayNumber.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isToday || entry != null || observerEntry != null) FontWeight.Bold else FontWeight.Normal,
                )
                when {
                    entryRoundedMean != null -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(width = 24.dp, height = 16.dp)
                                .clip(CircleShape)
                                .background(moodColor ?: MaterialTheme.colorScheme.primary),
                        ) {
                            Text(
                                text = entryRoundedMean.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (entry.moodMode == MoodLoggingMode.THREE_PERIOD) {
                            ThreePeriodMicroDots(
                                morningSet = entry.morningMood != null,
                                afternoonSet = entry.afternoonMood != null,
                                eveningSet = entry.eveningMood != null,
                                activeColor = moodColor ?: MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    entry != null -> {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                    obsRoundedMean != null -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(width = 24.dp, height = 16.dp)
                                .border(width = 1.4.dp, color = palette.observerAccent, shape = CircleShape),
                        ) {
                            Text(
                                text = obsRoundedMean.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.observerAccent,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (observerEntry.moodMode == MoodLoggingMode.THREE_PERIOD) {
                            ThreePeriodMicroDots(
                                morningSet = observerEntry.morningMood != null,
                                afternoonSet = observerEntry.afternoonMood != null,
                                eveningSet = observerEntry.eveningMood != null,
                                activeColor = palette.observerAccent,
                            )
                        }
                    }
                    observerEntry != null -> {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(7.dp)
                                .border(width = 1.5.dp, color = palette.observerAccent, shape = CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreePeriodMicroDots(
    morningSet: Boolean,
    afternoonSet: Boolean,
    eveningSet: Boolean,
    activeColor: Color,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.padding(top = 1.5.dp),
    ) {
        val flags = listOf(morningSet, afternoonSet, eveningSet)
        for (filled in flags) {
            Box(
                modifier = Modifier
                    .size(3.5.dp)
                    .clip(CircleShape)
                    .background(if (filled) activeColor else activeColor.copy(alpha = 0.25f)),
            )
        }
    }
}

@Composable
private fun HistoryEntryCard(
    item: HistoryDayItem,
    showSleep: Boolean,
    dateFormatter: DateTimeFormatter,
    onClick: () -> Unit,
) {
    val palette = LocalChartPalette.current
    val entry = item.primaryLog
    val observer = item.observerLog
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp),
        ) {
            if (entry != null) {
                val entryBadgeScore = entry.roundedDailyMoodMean
                val scoreColor = entryBadgeScore?.let { moodScoreColor(it) }
                    ?: MaterialTheme.colorScheme.surfaceVariant
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scoreColor),
                ) {
                    Text(
                        text = entryBadgeScore?.toString() ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (entryBadgeScore != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                // Observer-only day: hollow outlined badge
                val obsBadgeScore = observer?.roundedDailyMoodMean
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .border(width = 1.8.dp, color = palette.observerAccent, shape = RoundedCornerShape(12.dp)),
                ) {
                    Text(
                        text = obsBadgeScore?.toString() ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.observerAccent,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.date.format(dateFormatter),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (entry == null && observer != null) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = palette.observerAccent.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "${observer.resolvedLabel} only",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.observerAccent,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                if (entry != null) {
                    val summaryLine = buildString {
                        if (entry.moodMode == MoodLoggingMode.THREE_PERIOD) {
                            append(
                                MoodPeriodFormatting.formatThreePeriodSummary(
                                    entry.morningMood,
                                    entry.afternoonMood,
                                    entry.eveningMood,
                                ),
                            )
                        } else if (entry.transientHigh != null || entry.transientLow != null) {
                            append("Swings: ")
                            append(entry.transientLow?.let { "↓$it" } ?: "")
                            if (entry.transientLow != null && entry.transientHigh != null) append(" ")
                            append(entry.transientHigh?.let { "↑$it" } ?: "")
                        }
                        if (showSleep && entry.sleepMinutes != null) {
                            if (isNotEmpty()) append(" • ")
                            append("Sleep ${entry.sleepMinutes / 60}h ${entry.sleepMinutes % 60}m")
                        }
                        val prnCount = entry.medicationLogs
                            .filter { it.doseType == DoseType.PRN && it.taken }
                            .sumOf { it.prnDoseCount.coerceAtLeast(1) }
                        val schedTaken = entry.medicationLogs.count { it.doseType == DoseType.SCHEDULED && it.taken }
                        val schedTotal = entry.medicationLogs.count { it.doseType == DoseType.SCHEDULED }
                        if (schedTotal > 0 || prnCount > 0) {
                            if (isNotEmpty()) append(" • ")
                            if (schedTotal > 0) append("Meds $schedTaken/$schedTotal")
                            if (prnCount > 0) {
                                if (schedTotal > 0) append(", ")
                                append("${prnCount}x PRN")
                            }
                        }
                    }
                    if (summaryLine.isNotEmpty()) {
                        Text(
                            text = summaryLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (showSleep && entry.hasSleepStages) {
                        Text(
                            text = formatSleepStagesInline(
                                deepMinutes = entry.sleepDeepMinutes,
                                remMinutes = entry.sleepRemMinutes,
                                lightMinutes = entry.sleepLightMinutes,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val upwardSummary = OrthogonalIndicator.formatDaySummary(
                        entry.indicatorScores,
                        IndicatorPolarity.UPWARD,
                    )
                    val downwardSummary = OrthogonalIndicator.formatDaySummary(
                        entry.indicatorScores,
                        IndicatorPolarity.DOWNWARD,
                    )
                    val isMixed = OrthogonalIndicator.isMixedStateDay(entry.indicatorScores)
                    if (isMixed || upwardSummary.isNotBlank() || downwardSummary.isNotBlank()) {
                        val indicatorLine = buildString {
                            if (isMixed) append("Mixed state • ")
                            if (upwardSummary.isNotBlank()) append("↑ $upwardSummary")
                            if (upwardSummary.isNotBlank() && downwardSummary.isNotBlank()) append("  ")
                            if (downwardSummary.isNotBlank()) append("↓ $downwardSummary")
                        }
                        Text(
                            text = indicatorLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMixed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (entry.dailyNote.isNotBlank()) {
                        Text(
                            text = entry.dailyNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (entry.medicationLogs.any { it.taken }) {
                        val medNames = entry.medicationLogs
                            .filter { it.taken }
                            .joinToString(", ") { "${it.medicationNameSnapshot} ${formatDose(it.totalDose, it.unitSnapshot)}" }
                        Text(
                            text = medNames,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (observer != null) {
                    val obsSummary = buildString {
                        append(observer.resolvedLabel)
                        append(": ")
                        if (observer.moodMode == MoodLoggingMode.THREE_PERIOD) {
                            append(
                                MoodPeriodFormatting.formatThreePeriodSummary(
                                    observer.morningMood,
                                    observer.afternoonMood,
                                    observer.eveningMood,
                                ),
                            )
                        } else {
                            append(observer.baselineMood?.toString() ?: "—")
                        }
                        val diff = entry?.let { MoodPeriodFormatting.computeSelfMinusObserverDiff(it, observer) }
                        if (diff != null && abs(diff) >= 10.0) {
                            append("  •  Δ ${abs(diff).roundToInt()}")
                        }
                        val obsInd = OrthogonalIndicator.formatDaySummary(observer.indicatorScores)
                        if (obsInd.isNotBlank()) append("  •  $obsInd")
                    }
                    Text(
                        text = obsSummary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = palette.observerAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (observer.note.isNotBlank()) {
                        Text(
                            text = "${observer.resolvedLabel}: \"${observer.note}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
