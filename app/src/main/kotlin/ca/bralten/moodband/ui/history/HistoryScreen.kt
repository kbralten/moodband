package ca.bralten.moodband.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.ui.common.formatSleepStagesInline
import ca.bralten.moodband.ui.log.formatDose
import ca.bralten.moodband.ui.theme.moodScoreColor
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class HistoryUiState(
    val currentMonth: YearMonth = YearMonth.now(),
    val today: LocalDate = LocalDate.now(),
    val entries: List<DailyLog> = emptyList(),
    val showSleep: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val moodLogRepository: MoodLogRepository,
    preferencesRepository: UserPreferencesRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    private val selectedMonth = MutableStateFlow(YearMonth.now(clock))

    val uiState: StateFlow<HistoryUiState> = combine(
        selectedMonth,
        selectedMonth.flatMapLatest { month ->
            moodLogRepository.observeLogsInRange(month.atDay(1), month.atEndOfMonth())
        },
        preferencesRepository.preferences,
    ) { month, entries, prefs ->
        HistoryUiState(
            currentMonth = month,
            today = LocalDate.now(clock),
            entries = entries.sortedByDescending { it.date },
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
        private val clock: Clock,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryViewModel(moodLogRepository, preferencesRepository, clock) as T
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
    val entriesByDate = state.entries.associateBy { it.date }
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
                                        val entry = entriesByDate[cellDate]
                                        val a11yDescription = buildString {
                                            append(cellDate.format(accessibilityDateFormatter))
                                            if (entry?.baselineMood != null) {
                                                append(", baseline mood ${entry.baselineMood}")
                                            } else if (entry != null) {
                                                append(", entry logged")
                                            } else {
                                                append(", no entry")
                                            }
                                        }
                                        CalendarDayCell(
                                            dayNumber = dayNumber,
                                            entry = entry,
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
                text = stringResource(R.string.history_entries_count, monthLabel, state.entries.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (state.entries.isEmpty()) {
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
            items(state.entries, key = { it.date.toString() }) { entry ->
                HistoryEntryCard(
                    entry = entry,
                    showSleep = state.showSleep,
                    dateFormatter = listDateFormatter,
                    onClick = { onOpenDate(entry.date) },
                )
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    entry: DailyLog?,
    isToday: Boolean,
    accessibilityDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val moodColor = entry?.baselineMood?.let { moodScoreColor(it) }
    val border = if (isToday) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        null
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = moodColor?.copy(alpha = 0.16f) ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = border,
        modifier = modifier
            .aspectRatio(0.95f)
            .clip(RoundedCornerShape(8.dp))
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityDescription
            }
            .clickable(onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(2.dp),
        ) {
            Text(
                text = dayNumber.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isToday || entry != null) FontWeight.Bold else FontWeight.Normal,
            )
            if (entry?.baselineMood != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(width = 24.dp, height = 16.dp)
                        .clip(CircleShape)
                        .background(moodColor ?: MaterialTheme.colorScheme.primary),
                ) {
                    Text(
                        text = entry.baselineMood.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else if (entry != null) {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

@Composable
private fun HistoryEntryCard(
    entry: DailyLog,
    showSleep: Boolean,
    dateFormatter: DateTimeFormatter,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp),
        ) {
            val scoreColor = entry.baselineMood?.let { moodScoreColor(it) }
                ?: MaterialTheme.colorScheme.surfaceVariant
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scoreColor),
            ) {
                Text(
                    text = entry.baselineMood?.toString() ?: "—",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (entry.baselineMood != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = entry.date.format(dateFormatter),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val summaryLine = buildString {
                    if (entry.transientHigh != null || entry.transientLow != null) {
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
        }
    }
}
