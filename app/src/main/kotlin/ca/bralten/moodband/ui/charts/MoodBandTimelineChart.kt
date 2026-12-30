package ca.bralten.moodband.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.bralten.moodband.domain.model.ChartDayPoint
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.IndicatorRowMode
import ca.bralten.moodband.domain.model.IndicatorTrackRow
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.mood.MoodPeriodFormatting
import ca.bralten.moodband.ui.common.formatSleepStagesInline
import ca.bralten.moodband.ui.theme.LocalChartPalette
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val tooltipDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodBandTimelineChart(
    points: List<ChartDayPoint>,
    showSleepSubplot: Boolean,
    activeIndicators: List<OrthogonalIndicator> = emptyList(),
    indicatorRows: List<IndicatorTrackRow>? = null,
    showObserver: Boolean = true,
    expandThreePeriod: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = LocalChartPalette.current
    val density = LocalDensity.current
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val normalizedXs = remember(points) { computeNormalizedXPositions(points.map { it.date }) }
    val effectiveRows = remember(activeIndicators, indicatorRows, showObserver) {
        (indicatorRows ?: activeIndicators.map { IndicatorTrackRow(it, IndicatorRowMode.PRIMARY_ONLY) })
            .filter { showObserver || it.mode != IndicatorRowMode.OBSERVER_ONLY }
    }
    val leftPadDp = if (effectiveRows.isNotEmpty()) HEATMAP_CHART_LEFT_PAD_DP else DEFAULT_CHART_LEFT_PAD_DP
    val upwardRows = remember(effectiveRows) {
        effectiveRows.filter { it.indicator.polarity == IndicatorPolarity.UPWARD }
    }
    val downwardRows = remember(effectiveRows) {
        effectiveRows.filter { it.indicator.polarity == IndicatorPolarity.DOWNWARD }
    }
    val hasObserverDataInPoints = remember(points, showObserver) {
        showObserver && points.any { it.hasObserverData }
    }

    fun resolveTappedIndex(tapX: Float, widthPx: Float): Int? {
        if (points.isEmpty() || normalizedXs.isEmpty()) return null
        val leftPad = with(density) { leftPadDp.dp.toPx() }
        val rightPad = with(density) { 14.dp.toPx() }
        val plotWidth = (widthPx - leftPad - rightPad).coerceAtLeast(1f)
        if (points.size == 1) return 0
        val norm = ((tapX - leftPad) / plotWidth).coerceIn(0f, 1f)
        return normalizedXs.indices.minByOrNull { abs(normalizedXs[it] - norm) }
    }

    val chartAccessibilitySummary = remember(points, showSleepSubplot, activeIndicators) {
        if (points.isEmpty()) {
            "Mood trend chart with no entries."
        } else {
            val moodCount = points.count { it.hasPrimaryMood }
            val sleepCount = if (showSleepSubplot) points.count { it.sleepMinutes != null } else 0
            buildString {
                append("Mood band chart spanning ${points.first().date} to ${points.last().date} with $moodCount logged mood day(s)")
                if (showSleepSubplot) append(" and $sleepCount sleep night(s)")
                if (effectiveRows.isNotEmpty()) append(" and ${effectiveRows.size} orthogonal indicator row(s)")
                append(".")
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = chartAccessibilitySummary },
    ) {
        if (points.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Log at least one day to view mood trends.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return
        }

        // Selected day readout card
        val selected = selectedIndex?.let { points.getOrNull(it) }
        if (selected != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                ),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        text = selected.date.format(tooltipDateFormatter),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val moodText = buildString {
                        append("Mood: ")
                        if (selected.moodMode == MoodLoggingMode.THREE_PERIOD) {
                            append(
                                MoodPeriodFormatting.formatThreePeriodSummary(
                                    selected.morningMood,
                                    selected.afternoonMood,
                                    selected.eveningMood,
                                ),
                            )
                            val count = listOfNotNull(selected.morningMood, selected.afternoonMood, selected.eveningMood).size
                            if (count >= 2 && selected.dailyMoodMean != null) {
                                append(" (Avg ${MoodPeriodFormatting.formatMeanCompact(selected.dailyMoodMean)})")
                            }
                        } else {
                            append(selected.baselineMood ?: "—")
                            if (selected.transientHigh != null || selected.transientLow != null) {
                                append(" (")
                                append(selected.transientLow?.toString() ?: "—")
                                append("–")
                                append(selected.transientHigh?.toString() ?: "—")
                                append(")")
                            }
                        }
                        if (showSleepSubplot) {
                            append("  •  Sleep: ")
                            append(selected.sleepMinutes?.let { "${it / 60}h ${it % 60}m" } ?: "—")
                        }
                        if (selected.scheduledTotal > 0 || selected.prnDoseEvents > 0) {
                            append("  •  Meds: ${selected.scheduledTaken}/${selected.scheduledTotal}")
                            if (selected.prnDoseEvents > 0) {
                                append(" + ${selected.prnDoseEvents} PRN")
                            }
                        }
                    }
                    Text(
                        text = moodText,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (showSleepSubplot && selected.hasSleepStages) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Sleep stages: ${
                                formatSleepStagesInline(
                                    deepMinutes = selected.sleepDeepMinutes,
                                    remMinutes = selected.sleepRemMinutes,
                                    lightMinutes = selected.sleepLightMinutes,
                                )
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    val upwardSummary = OrthogonalIndicator.formatDaySummary(
                        selected.indicatorScores,
                        IndicatorPolarity.UPWARD,
                    )
                    val downwardSummary = OrthogonalIndicator.formatDaySummary(
                        selected.indicatorScores,
                        IndicatorPolarity.DOWNWARD,
                    )
                    if (OrthogonalIndicator.isMixedStateDay(selected.indicatorScores)) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Mixed state pattern (upward ≥2 + distress ≥2)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (upwardSummary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Upward: $upwardSummary",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    if (downwardSummary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Distress: $downwardSummary",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    if (showObserver && selected.hasObserverData) {
                        val obsLabel = selected.observerLabel ?: "Observer"
                        Spacer(modifier = Modifier.height(3.dp))
                        val obsText = buildString {
                            append("$obsLabel: ")
                            if (selected.observerMoodMode == MoodLoggingMode.THREE_PERIOD) {
                                append(
                                    MoodPeriodFormatting.formatThreePeriodSummary(
                                        selected.observerMorningMood,
                                        selected.observerAfternoonMood,
                                        selected.observerEveningMood,
                                    ),
                                )
                                val count = listOfNotNull(
                                    selected.observerMorningMood,
                                    selected.observerAfternoonMood,
                                    selected.observerEveningMood,
                                ).size
                                if (count >= 2 && selected.observerDailyMoodMean != null) {
                                    append(" (Avg ${MoodPeriodFormatting.formatMeanCompact(selected.observerDailyMoodMean)})")
                                }
                            } else {
                                append(selected.observerBaselineMood ?: "—")
                                if (selected.observerTransientHigh != null || selected.observerTransientLow != null) {
                                    append(" (")
                                    append(selected.observerTransientLow?.toString() ?: "—")
                                    append("–")
                                    append(selected.observerTransientHigh?.toString() ?: "—")
                                    append(")")
                                }
                            }
                            val diff = MoodPeriodFormatting.computeSelfMinusObserverDiff(
                                selfMode = selected.moodMode,
                                selfBaseline = selected.baselineMood,
                                selfMorning = selected.morningMood,
                                selfAfternoon = selected.afternoonMood,
                                selfEvening = selected.eveningMood,
                                obsMode = selected.observerMoodMode,
                                obsBaseline = selected.observerBaselineMood,
                                obsMorning = selected.observerMorningMood,
                                obsAfternoon = selected.observerAfternoonMood,
                                obsEvening = selected.observerEveningMood,
                            )
                            if (diff != null) {
                                val gap = abs(diff)
                                if (gap >= 10.0) append("  •  Gap: ${gap.roundToInt()} pts")
                            } else if (!selected.hasPrimaryMood) {
                                append("  •  Observer only")
                            }
                        }
                        Text(
                            text = obsText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = palette.observerAccent,
                        )
                        val obsIndSummary = OrthogonalIndicator.formatDaySummary(selected.observerIndicatorScores)
                        if (obsIndSummary.isNotBlank()) {
                            Text(
                                text = "$obsLabel indicators: $obsIndSummary",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.observerAccent,
                            )
                        }
                    }
                }
            }
        }

        if (upwardRows.isNotEmpty()) {
            Text(
                text = "Upward / Activation (0–3)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = leftPadDp.dp, bottom = 2.dp),
            )
            val upwardHeightDp = (upwardRows.size * 20 + 8).dp
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(upwardHeightDp)
                    .pointerInput(points, leftPadDp) {
                        detectTapGestures { offset ->
                            val idx = resolveTappedIndex(offset.x, size.width.toFloat())
                            selectedIndex = if (selectedIndex == idx) null else idx
                        }
                    },
            ) {
                drawIndicatorHeatmapTrackRows(
                    points = points,
                    rows = upwardRows,
                    palette = palette,
                    selectedIndex = selectedIndex,
                    showDateLabels = false,
                    showObserver = showObserver,
                    leftPadDp = leftPadDp,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .pointerInput(points, leftPadDp) {
                    detectTapGestures { offset ->
                        val idx = resolveTappedIndex(offset.x, size.width.toFloat())
                        selectedIndex = if (selectedIndex == idx) null else idx
                    }
                },
        ) {
            drawMoodBandChart(
                points = points,
                palette = palette,
                selectedIndex = selectedIndex,
                showDateLabels = !showSleepSubplot && downwardRows.isEmpty(),
                showObserver = showObserver,
                expandThreePeriod = expandThreePeriod,
                leftPadDp = leftPadDp,
            )
        }

        if (downwardRows.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Downward / Distress (0–3)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = leftPadDp.dp, bottom = 2.dp),
            )
            val heatmapHeightDp = (downwardRows.size * 20 + if (!showSleepSubplot) 24 else 8).dp
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heatmapHeightDp)
                    .pointerInput(points, leftPadDp) {
                        detectTapGestures { offset ->
                            val idx = resolveTappedIndex(offset.x, size.width.toFloat())
                            selectedIndex = if (selectedIndex == idx) null else idx
                        }
                    },
            ) {
                drawIndicatorHeatmapTrackRows(
                    points = points,
                    rows = downwardRows,
                    palette = palette,
                    selectedIndex = selectedIndex,
                    showDateLabels = !showSleepSubplot,
                    showObserver = showObserver,
                    leftPadDp = leftPadDp,
                )
            }
        }

        if (showSleepSubplot) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Sleep Duration (Wake-Up Day)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = leftPadDp.dp, bottom = 2.dp),
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(105.dp)
                    .pointerInput(points, leftPadDp) {
                        detectTapGestures { offset ->
                            val idx = resolveTappedIndex(offset.x, size.width.toFloat())
                            selectedIndex = if (selectedIndex == idx) null else idx
                        }
                    },
            ) {
                drawSleepChart(
                    points = points,
                    palette = palette,
                    selectedIndex = selectedIndex,
                    showDateLabels = true,
                    leftPadDp = leftPadDp,
                )
            }
        }

        if (points.any { it.scheduledTotal > 0 || it.prnDoseEvents > 0 }) {
            Spacer(modifier = Modifier.height(4.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .pointerInput(points, leftPadDp) {
                        detectTapGestures { offset ->
                            val idx = resolveTappedIndex(offset.x, size.width.toFloat())
                            selectedIndex = if (selectedIndex == idx) null else idx
                        }
                    },
            ) {
                drawMedicationTrack(
                    points = points,
                    palette = palette,
                    selectedIndex = selectedIndex,
                    leftPadDp = leftPadDp,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LegendDot(color = palette.baselineDot, label = "Baseline")
            LegendDot(color = palette.whiskerHigh, label = "High Swing")
            LegendDot(color = palette.whiskerLow, label = "Low Swing")
            if (hasObserverDataInPoints) {
                LegendRing(color = palette.observerAccent, label = "Observer")
                LegendDot(color = palette.observerDivergenceStroke, label = "Gap ≥10")
            }
            if (showSleepSubplot) {
                val hasStagePoints = points.any { it.hasSleepStages }
                val hasUnstagedSleep = points.any { it.sleepMinutes != null && !it.hasSleepStages }
                if (hasStagePoints) {
                    LegendDot(color = palette.sleepDeep, label = "Deep")
                    LegendDot(color = palette.sleepRem, label = "REM")
                    LegendDot(color = palette.sleepLight, label = "Light")
                    if (hasUnstagedSleep) {
                        LegendDot(color = palette.sleepBar, label = "Sleep")
                    }
                } else {
                    LegendDot(color = palette.sleepBar, label = "Sleep")
                }
            }
            LegendDot(color = palette.medPrnMarker, label = "PRN")
            if (effectiveRows.isNotEmpty()) {
                LegendDot(color = palette.heatmapLevel0, label = "0")
            }
            if (upwardRows.isNotEmpty()) {
                LegendDot(color = palette.upwardHeatmapLevel1, label = "Up 1")
                LegendDot(color = palette.upwardHeatmapLevel2, label = "Up 2")
                LegendDot(color = palette.upwardHeatmapLevel3, label = "Up 3")
            }
            if (downwardRows.isNotEmpty()) {
                LegendDot(color = palette.heatmapLevel1, label = "Dis 1")
                LegendDot(color = palette.heatmapLevel2, label = "Dis 2")
                LegendDot(color = palette.heatmapLevel3, label = "Dis 3")
            }
        }
    }
}

@Composable
private fun LegendRing(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .border(width = 1.6.dp, color = color, shape = CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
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
}
