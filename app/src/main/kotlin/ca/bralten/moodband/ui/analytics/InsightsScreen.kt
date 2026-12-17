package ca.bralten.moodband.ui.analytics

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.bralten.moodband.R
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.data.repository.MoodLogRepository
import ca.bralten.moodband.domain.analytics.AnalyticsCalculator
import ca.bralten.moodband.domain.model.AnalyticsSummary
import ca.bralten.moodband.domain.model.AnalyticsWindow
import ca.bralten.moodband.domain.model.ChartDayPoint
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.ui.charts.MoodBandTimelineChart
import ca.bralten.moodband.ui.common.formatDurationCompact
import ca.bralten.moodband.ui.theme.LocalChartPalette
import java.time.Clock
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class InsightsUiState(
    val selectedWindow: AnalyticsWindow = AnalyticsWindow.DAYS_30,
    val showSleep: Boolean = true,
    val enabledIndicators: List<OrthogonalIndicator> = emptyList(),
    val chartPoints: List<ChartDayPoint> = emptyList(),
    val summary: AnalyticsSummary = AnalyticsCalculator.summarize(emptyList()),
)

class InsightsViewModel(
    moodLogRepository: MoodLogRepository,
    preferencesRepository: UserPreferencesRepository,
    private val clock: Clock,
) : ViewModel() {
    private val selectedWindow = MutableStateFlow(AnalyticsWindow.DAYS_30)

    val uiState: StateFlow<InsightsUiState> = combine(
        selectedWindow,
        moodLogRepository.observeAllLogs(),
        preferencesRepository.preferences,
    ) { window, allLogs, prefs ->
        val today = LocalDate.now(clock)
        val filtered = if (window.daysBack == null) {
            allLogs
        } else {
            val cutoffDate = today.minusDays(window.daysBack - 1)
            allLogs.filter { !it.date.isBefore(cutoffDate) && !it.date.isAfter(today) }
        }
        val summary = AnalyticsCalculator.summarize(filtered)
        val displayedIndicators = OrthogonalIndicator.ordered(
            prefs.enabledIndicators + summary.indicatorIncidences.keys,
        )
        InsightsUiState(
            selectedWindow = window,
            showSleep = prefs.sleepTrackingMode != SleepTrackingMode.DISABLED,
            enabledIndicators = displayedIndicators,
            chartPoints = AnalyticsCalculator.toChartPoints(filtered),
            summary = summary,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    fun selectWindow(window: AnalyticsWindow) {
        selectedWindow.value = window
    }

    class Factory(
        private val moodLogRepository: MoodLogRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val clock: Clock,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InsightsViewModel(moodLogRepository, preferencesRepository, clock) as T
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(
    viewModel: InsightsViewModel,
    onOpenExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val summary = state.summary
    val locale = Locale.getDefault()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "window_selector") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                for (window in AnalyticsWindow.entries) {
                    FilterChip(
                        selected = state.selectedWindow == window,
                        onClick = { viewModel.selectWindow(window) },
                        label = { Text(window.label) },
                    )
                }
            }
        }

        item(key = "chart_card") {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.insights_chart_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.insights_chart_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MoodBandTimelineChart(
                        points = state.chartPoints,
                        showSleepSubplot = state.showSleep,
                        activeIndicators = state.enabledIndicators,
                    )
                }
            }
        }

        item(key = "stats_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.insights_stats_header, state.selectedWindow.label),
                    style = MaterialTheme.typography.titleMedium,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatCard(
                        title = stringResource(R.string.insights_stat_mean_baseline),
                        value = summary.meanBaselineMood?.let { String.format(locale, "%.1f", it) } ?: "—",
                        subtitle = "${summary.loggedMoodDays} mood days",
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        title = stringResource(R.string.insights_stat_range),
                        value = if (summary.lowestMoodScore != null && summary.highestMoodScore != null) {
                            "${summary.lowestMoodScore} – ${summary.highestMoodScore}"
                        } else {
                            "—"
                        },
                        subtitle = stringResource(R.string.insights_stat_includes_transients),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatCard(
                        title = stringResource(R.string.insights_stat_transients),
                        value = summary.transientFrequencyPercent?.let { "${it.toInt()}%" } ?: "—",
                        subtitle = summary.meanTransientAmplitude?.let {
                            "Avg swing ${String.format(locale, "%.1f", it)} pts"
                        } ?: stringResource(R.string.insights_stat_no_swings),
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        title = stringResource(R.string.insights_stat_med_adherence),
                        value = summary.adherencePercent?.let { "${it.toInt()}%" } ?: "—",
                        subtitle = "${summary.scheduledDosesTaken}/${summary.scheduledDosesTotal} sched • ${summary.prnTotalEvents} PRN",
                        modifier = Modifier.weight(1f),
                    )
                }

                if (state.showSleep) {
                    if (summary.loggedSleepStagesDays > 0) {
                        SleepSummaryCard(summary = summary)
                    } else {
                        StatCard(
                            title = stringResource(R.string.insights_stat_avg_sleep),
                            value = summary.averageSleepMinutes?.let { avg ->
                                val m = avg.toInt()
                                "${m / 60}h ${m % 60}m"
                            } ?: "—",
                            subtitle = "${summary.loggedSleepDays} nights (wake-up attribution)",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (state.enabledIndicators.isNotEmpty()) {
                    OrthogonalIndicatorsSummaryCard(
                        indicators = state.enabledIndicators,
                        summary = summary,
                    )
                }
            }
        }

        item(key = "export_cta") {
            Button(
                onClick = onOpenExport,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.insights_export_pdf_cta))
            }
        }
    }
}

@Composable
private fun SleepSummaryCard(
    summary: AnalyticsSummary,
) {
    val palette = LocalChartPalette.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Text(
                text = stringResource(R.string.insights_stat_avg_sleep),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = summary.averageSleepMinutes?.let { avg ->
                    val m = avg.toInt()
                    "${m / 60}h ${m % 60}m"
                } ?: "—",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "${summary.loggedSleepDays} nights (wake-up attribution)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider()
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SleepStageAverageMetric(
                    color = palette.sleepDeep,
                    label = "Avg ${stringResource(R.string.sleep_stage_deep)}",
                    averageMinutes = summary.averageSleepDeepMinutes,
                    modifier = Modifier.weight(1f),
                )
                SleepStageAverageMetric(
                    color = palette.sleepRem,
                    label = "Avg ${stringResource(R.string.sleep_stage_rem)}",
                    averageMinutes = summary.averageSleepRemMinutes,
                    modifier = Modifier.weight(1f),
                )
                SleepStageAverageMetric(
                    color = palette.sleepLight,
                    label = "Avg ${stringResource(R.string.sleep_stage_light)}",
                    averageMinutes = summary.averageSleepLightMinutes,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = stringResource(R.string.insights_stat_sleep_stages_note, summary.loggedSleepStagesDays),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SleepStageAverageMetric(
    color: Color,
    label: String,
    averageMinutes: Double?,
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
            text = averageMinutes?.let { formatDurationCompact(it.roundToInt()) } ?: "—",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OrthogonalIndicatorsSummaryCard(
    indicators: List<OrthogonalIndicator>,
    summary: AnalyticsSummary,
) {
    val upward = indicators.filter { it.polarity == IndicatorPolarity.UPWARD }
    val downward = indicators.filter { it.polarity == IndicatorPolarity.DOWNWARD }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Text(
                text = stringResource(R.string.insights_stat_indicators_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${summary.daysWithAnyIndicator} day(s) with ≥1 indicator",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            if (summary.mixedStateIndicatorDays > 0) {
                Text(
                    text = "${summary.mixedStateIndicatorDays} mixed-state day(s) (upward ≥2 & distress ≥2)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (upward.isNotEmpty()) {
                Text(
                    text = IndicatorPolarity.UPWARD.title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.secondary,
                )
                for (indicator in upward) {
                    IndicatorIncidenceSummaryRow(indicator, summary)
                }
            }
            if (downward.isNotEmpty()) {
                Text(
                    text = IndicatorPolarity.DOWNWARD.title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                for (indicator in downward) {
                    IndicatorIncidenceSummaryRow(indicator, summary)
                }
            }
        }
    }
}

@Composable
private fun IndicatorIncidenceSummaryRow(
    indicator: OrthogonalIndicator,
    summary: AnalyticsSummary,
) {
    val incidence = summary.indicatorIncidences[indicator]
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = indicator.displayName,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        val detail = if (incidence == null) {
            "0d"
        } else if (incidence.moderateOrSevereDays > 0) {
            "${incidence.daysPresent}d (${incidence.moderateOrSevereDays} mod/sev)"
        } else {
            "${incidence.daysPresent}d (mild)"
        }
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = when {
                incidence == null || incidence.moderateOrSevereDays == 0 ->
                    MaterialTheme.colorScheme.onSurfaceVariant
                indicator.polarity == IndicatorPolarity.UPWARD ->
                    MaterialTheme.colorScheme.secondary
                else ->
                    MaterialTheme.colorScheme.error
            },
        )
    }
}
