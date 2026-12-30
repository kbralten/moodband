package ca.bralten.moodband.ui.observer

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
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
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
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.mood.MoodPeriodFormatting
import ca.bralten.moodband.ui.exchange.SingleDayObsShareDialog
import ca.bralten.moodband.ui.theme.LocalChartPalette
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class StandaloneObserverHistoryUiState(
    val currentMonth: YearMonth = YearMonth.now(),
    val today: LocalDate = LocalDate.now(),
    val entries: List<ObserverLog> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class StandaloneObserverHistoryViewModel(
    private val observerLogRepository: ObserverLogRepository,
    preferencesRepository: UserPreferencesRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    private val selectedMonth = MutableStateFlow(YearMonth.now(clock))

    private val entriesForMonth = combine(
        selectedMonth,
        preferencesRepository.preferences
            .map { it.standaloneObserverId to it.pairedSubjectId.orEmpty() }
            .distinctUntilChanged(),
    ) { month, (obsId, subjId) -> Triple(month, obsId, subjId) }
        .flatMapLatest { (month, obsId, subjId) ->
            if (obsId.isBlank() || subjId.isBlank()) {
                flowOf(emptyList())
            } else {
                observerLogRepository.observeLogsForObserverAndSubjectInRange(
                    observerId = obsId,
                    subjectId = subjId,
                    start = month.atDay(1),
                    end = month.atEndOfMonth(),
                )
            }
        }

    val uiState: StateFlow<StandaloneObserverHistoryUiState> = combine(
        selectedMonth,
        entriesForMonth,
    ) { month, entries ->
        StandaloneObserverHistoryUiState(
            currentMonth = month,
            today = LocalDate.now(clock),
            entries = entries.sortedByDescending { it.date },
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        StandaloneObserverHistoryUiState(currentMonth = YearMonth.now(clock), today = LocalDate.now(clock)),
    )

    fun previousMonth() {
        selectedMonth.value = selectedMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        selectedMonth.value = selectedMonth.value.plusMonths(1)
    }

    class Factory(
        private val observerLogRepository: ObserverLogRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val clock: Clock,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StandaloneObserverHistoryViewModel(
                observerLogRepository = observerLogRepository,
                preferencesRepository = preferencesRepository,
                clock = clock,
            ) as T
        }
    }
}

@Composable
fun StandaloneObserverHistoryScreen(
    viewModel: StandaloneObserverHistoryViewModel,
    onOpenDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalChartPalette.current
    var sharingEntry by remember { mutableStateOf<ObserverLog?>(null) }
    val byDate = state.entries.associateBy { it.date }
    val locale = Locale.getDefault()
    val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    val listDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", locale)
    val monthLabel = state.currentMonth.format(monthFormatter)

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
                                    val dayNumber = rowStart + offset - leadingEmpty + 1
                                    if (dayNumber in 1..totalDays) {
                                        val cellDate = state.currentMonth.atDay(dayNumber)
                                        val entry = byDate[cellDate]
                                        val isToday = cellDate == state.today
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (entry != null) {
                                                palette.observerAccent.copy(alpha = 0.12f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                            },
                                            border = if (isToday) {
                                                BorderStroke(1.5.dp, palette.observerAccent)
                                            } else {
                                                null
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(0.95f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onOpenDate(cellDate) },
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
                                                val cellScore = entry?.roundedDailyMoodMean
                                                if (cellScore != null) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .padding(top = 2.dp)
                                                            .size(width = 24.dp, height = 16.dp)
                                                            .border(
                                                                width = 1.4.dp,
                                                                color = palette.observerAccent,
                                                                shape = CircleShape,
                                                            ),
                                                    ) {
                                                        Text(
                                                            text = cellScore.toString(),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = palette.observerAccent,
                                                            fontWeight = FontWeight.Bold,
                                                        )
                                                    }
                                                    if (entry.moodMode == MoodLoggingMode.THREE_PERIOD) {
                                                        Row(
                                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                            modifier = Modifier.padding(top = 1.5.dp),
                                                        ) {
                                                            for (filled in listOf(
                                                                entry.morningMood != null,
                                                                entry.afternoonMood != null,
                                                                entry.eveningMood != null,
                                                            )) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(3.5.dp)
                                                                        .clip(CircleShape)
                                                                        .background(
                                                                            if (filled) {
                                                                                palette.observerAccent
                                                                            } else {
                                                                                palette.observerAccent.copy(alpha = 0.25f)
                                                                            },
                                                                        ),
                                                                )
                                                            }
                                                        }
                                                    }
                                                } else if (entry != null) {
                                                    Box(
                                                        modifier = Modifier
                                                            .padding(top = 4.dp)
                                                            .size(7.dp)
                                                            .border(
                                                                width = 1.5.dp,
                                                                color = palette.observerAccent,
                                                                shape = CircleShape,
                                                            ),
                                                    )
                                                }
                                            }
                                        }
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

        item(key = "header") {
            Text(
                text = stringResource(R.string.history_entries_count, monthLabel, state.entries.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (state.entries.isEmpty()) {
            item(key = "empty") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = stringResource(R.string.history_empty_title, monthLabel),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.standalone_history_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(state.entries, key = { it.date.toString() }) { entry ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDate(entry.date) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .border(
                                    width = 1.8.dp,
                                    color = palette.observerAccent,
                                    shape = RoundedCornerShape(12.dp),
                                ),
                        ) {
                            Text(
                                text = entry.roundedDailyMoodMean?.toString() ?: "—",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.observerAccent,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = entry.date.format(listDateFormatter),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (entry.moodMode == MoodLoggingMode.THREE_PERIOD) {
                                Text(
                                    text = MoodPeriodFormatting.formatThreePeriodSummary(
                                        entry.morningMood,
                                        entry.afternoonMood,
                                        entry.eveningMood,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.observerAccent,
                                )
                            } else if (entry.transientHigh != null || entry.transientLow != null) {
                                Text(
                                    text = buildString {
                                        append("Swings: ")
                                        append(entry.transientLow?.let { "↓$it" } ?: "")
                                        if (entry.transientLow != null && entry.transientHigh != null) append(" ")
                                        append(entry.transientHigh?.let { "↑$it" } ?: "")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.observerAccent,
                                )
                            }
                            val indSummary = OrthogonalIndicator.formatDaySummary(entry.indicatorScores)
                            if (indSummary.isNotBlank()) {
                                Text(
                                    text = indSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (entry.note.isNotBlank()) {
                                Text(
                                    text = entry.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = { sharingEntry = entry }) {
                            Icon(
                                imageVector = Icons.Outlined.QrCode2,
                                contentDescription = stringResource(R.string.single_obs_share_cd),
                                tint = palette.observerAccent,
                            )
                        }
                    }
                }
            }
        }
    }

    sharingEntry?.let { entry ->
        SingleDayObsShareDialog(
            log = entry,
            onDismiss = { sharingEntry = null },
        )
    }
}
