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
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import ca.bralten.moodband.data.exchange.CompanionSyncReminderEvaluator
import ca.bralten.moodband.data.exchange.CompanionSyncReminderState
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.data.repository.MoodLogRepository
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.analytics.AnalyticsCalculator
import ca.bralten.moodband.domain.model.AnalyticsSummary
import ca.bralten.moodband.domain.model.AnalyticsWindow
import ca.bralten.moodband.domain.model.ChartDayPoint
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.IndicatorTrackRow
import ca.bralten.moodband.domain.model.ObserverDivergenceSummary
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.ui.charts.MoodBandTimelineChart
import ca.bralten.moodband.ui.common.formatDurationCompact
import ca.bralten.moodband.ui.exchange.CompanionSyncReminderCard
import ca.bralten.moodband.ui.exchange.RequestCompanionSyncDialog
import ca.bralten.moodband.ui.theme.LocalChartPalette
import java.time.Clock
import java.time.LocalDate
import java.util.Locale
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
import kotlinx.coroutines.launch

data class InsightsUiState(
    val selectedWindow: AnalyticsWindow = AnalyticsWindow.DAYS_30,
    val showSleep: Boolean = true,
    val enabledIndicators: List<OrthogonalIndicator> = emptyList(),
    val indicatorRows: List<IndicatorTrackRow> = emptyList(),
    val chartPoints: List<ChartDayPoint> = emptyList(),
    val summary: AnalyticsSummary = AnalyticsCalculator.summarize(emptyList()),
    val hasAnyObserverData: Boolean = false,
    val showObserverOverlay: Boolean = true,
    val divergenceSummary: ObserverDivergenceSummary = ObserverDivergenceSummary(),
    val hasUnknownObserverIndicators: Boolean = false,
    val localSubjectId: String = "",
    val staleCompanionReminder: CompanionSyncReminderState? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class InsightsViewModel(
    moodLogRepository: MoodLogRepository,
    private val preferencesRepository: UserPreferencesRepository,
    observerLogRepository: ObserverLogRepository? = null,
    private val clock: Clock,
) : ViewModel() {
    private val selectedWindow = MutableStateFlow(AnalyticsWindow.DAYS_30)

    private val observerLogsFlow = preferencesRepository.preferences
        .map { it.localSubjectId }
        .distinctUntilChanged()
        .flatMapLatest { subjectId ->
            if (observerLogRepository == null || subjectId.isBlank()) {
                flowOf(emptyList())
            } else {
                observerLogRepository.observeAllLogsForSubject(subjectId)
            }
        }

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

    val uiState: StateFlow<InsightsUiState> = combine(
        selectedWindow,
        moodLogRepository.observeAllLogs(),
        observerLogsFlow,
        companionStatusesFlow,
        preferencesRepository.preferences,
    ) { window, allLogs, allObserverLogs, companionStatuses, prefs ->
        val today = LocalDate.now(clock)
        val filtered = if (window.daysBack == null) {
            allLogs
        } else {
            val cutoffDate = today.minusDays(window.daysBack - 1)
            allLogs.filter { !it.date.isBefore(cutoffDate) && !it.date.isAfter(today) }
        }
        val filteredObserver = if (window.daysBack == null) {
            allObserverLogs
        } else {
            val cutoffDate = today.minusDays(window.daysBack - 1)
            allObserverLogs.filter { !it.date.isBefore(cutoffDate) && !it.date.isAfter(today) }
        }
        val hasAnyObserver = filteredObserver.isNotEmpty()
        val showObserver = prefs.showObserverOverlayOnCharts && hasAnyObserver
        val summary = AnalyticsCalculator.summarize(filtered)
        val displayedIndicators = OrthogonalIndicator.ordered(
            prefs.enabledIndicators + summary.indicatorIncidences.keys,
        )
        val indicatorRows = AnalyticsCalculator.buildIndicatorTrackRows(
            primaryEnabled = prefs.enabledIndicators,
            primaryLogs = filtered,
            observerLogs = filteredObserver,
            includeObserver = showObserver,
        )
        val divergence = AnalyticsCalculator.summarizeObserverDivergence(
            entries = filtered,
            observerEntries = filteredObserver,
            primaryEnabledIndicators = prefs.enabledIndicators,
            observerEnabledIndicators = prefs.passThePhoneIndicators,
        )
        val hasUnknown = filteredObserver.any { it.hasUnknownIndicators }
        val nowMillis = clock.millis()
        val staleReminder = if (prefs.companionSyncReminderEnabled &&
            nowMillis >= prefs.companionSyncBannerSnoozedUntilEpochMillis
        ) {
            CompanionSyncReminderEvaluator.evaluate(
                statuses = companionStatuses,
                thresholdDays = prefs.companionSyncReminderDays,
                today = today,
                reminderEnabledAtEpochMillis = prefs.companionSyncReminderEnabledAtEpochMillis,
                nowEpochMillis = nowMillis,
            ).takeIf { it.hasStaleCompanions }
        } else {
            null
        }
        InsightsUiState(
            selectedWindow = window,
            showSleep = prefs.sleepTrackingMode != SleepTrackingMode.DISABLED,
            enabledIndicators = displayedIndicators,
            indicatorRows = indicatorRows,
            chartPoints = AnalyticsCalculator.toChartPoints(
                entries = filtered,
                observerEntries = if (showObserver) filteredObserver else emptyList(),
            ),
            summary = summary,
            hasAnyObserverData = hasAnyObserver,
            showObserverOverlay = prefs.showObserverOverlayOnCharts,
            divergenceSummary = divergence,
            hasUnknownObserverIndicators = hasUnknown,
            localSubjectId = prefs.localSubjectId,
            staleCompanionReminder = staleReminder,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    fun selectWindow(window: AnalyticsWindow) {
        selectedWindow.value = window
    }

    fun setShowObserverOverlay(show: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowObserverOverlayOnCharts(show)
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
        private val preferencesRepository: UserPreferencesRepository,
        private val observerLogRepository: ObserverLogRepository? = null,
        private val clock: Clock,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InsightsViewModel(
                moodLogRepository = moodLogRepository,
                preferencesRepository = preferencesRepository,
                observerLogRepository = observerLogRepository,
                clock = clock,
            ) as T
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
    var showRequestSyncDialog by rememberSaveable { mutableStateOf(false) }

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
                if (state.hasAnyObserverData) {
                    FilterChip(
                        selected = state.showObserverOverlay,
                        onClick = { viewModel.setShowObserverOverlay(!state.showObserverOverlay) },
                        label = { Text(stringResource(R.string.insights_show_observer_chip)) },
                    )
                }
            }
        }

        if (state.staleCompanionReminder != null) {
            item(key = "companion_sync_reminder_banner") {
                CompanionSyncReminderCard(
                    reminderState = state.staleCompanionReminder!!,
                    onRequestSync = { showRequestSyncDialog = true },
                    onSnooze = { viewModel.snoozeCompanionSyncReminder() },
                )
            }
        }

        if (state.hasUnknownObserverIndicators) {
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
                        indicatorRows = state.indicatorRows,
                        showObserver = state.showObserverOverlay && state.hasAnyObserverData,
                        expandThreePeriod = state.selectedWindow == AnalyticsWindow.DAYS_7 ||
                            state.selectedWindow == AnalyticsWindow.DAYS_30,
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

                if (state.showObserverOverlay && state.divergenceSummary.observerDays > 0) {
                    ObserverDivergenceSummaryCard(divergence = state.divergenceSummary)
                }
            }
        }

        item(key = "export_cta") {
            Button(
                onClick = onOpenExport,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.FileDownload, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.insights_export_pdf_cta))
            }
        }
    }

    if (showRequestSyncDialog && state.staleCompanionReminder != null) {
        RequestCompanionSyncDialog(
            subjectId = state.localSubjectId,
            staleCompanions = state.staleCompanionReminder!!.staleCompanions,
            thresholdDays = state.staleCompanionReminder!!.thresholdDays,
            onDismiss = { showRequestSyncDialog = false },
            onSnooze = { viewModel.snoozeCompanionSyncReminder() },
        )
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

@Composable
private fun ObserverDivergenceSummaryCard(
    divergence: ObserverDivergenceSummary,
) {
    val palette = LocalChartPalette.current
    val locale = Locale.getDefault()
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Text(
                text = stringResource(R.string.insights_observer_card_title),
                style = MaterialTheme.typography.labelMedium,
                color = palette.observerAccent,
            )
            Text(
                text = stringResource(
                    R.string.insights_observer_days_headline,
                    divergence.observerDays,
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.observerAccent,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.insights_observer_mean_mood),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = divergence.meanObserverBaselineMood?.let { String.format(locale, "%.1f", it) } ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.insights_observer_mean_diff),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val signedText = divergence.meanSignedDiffSelfMinusObserver?.let { diff ->
                        val prefix = if (diff > 0) "+" else ""
                        "$prefix${String.format(locale, "%.1f", diff)}"
                    } ?: "—"
                    Text(
                        text = signedText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            HorizontalDivider()
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.insights_observer_mood_gaps, divergence.notableMoodGapDays),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (divergence.notableMoodGapDays > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.insights_observer_ind_gaps, divergence.notableIndicatorGapDays),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (divergence.notableIndicatorGapDays > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
