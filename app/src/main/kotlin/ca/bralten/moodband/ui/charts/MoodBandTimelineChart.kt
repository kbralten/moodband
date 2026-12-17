package ca.bralten.moodband.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.ui.common.formatSleepStagesInline
import ca.bralten.moodband.ui.theme.LocalChartPalette
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val tooltipDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodBandTimelineChart(
    points: List<ChartDayPoint>,
    showSleepSubplot: Boolean,
    activeIndicators: List<OrthogonalIndicator> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val palette = LocalChartPalette.current
    val density = LocalDensity.current
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val normalizedXs = remember(points) { computeNormalizedXPositions(points.map { it.date }) }
    val leftPadDp = if (activeIndicators.isNotEmpty()) HEATMAP_CHART_LEFT_PAD_DP else DEFAULT_CHART_LEFT_PAD_DP
    val upwardIndicators = remember(activeIndicators) {
        activeIndicators.filter { it.polarity == IndicatorPolarity.UPWARD }
    }
    val downwardIndicators = remember(activeIndicators) {
        activeIndicators.filter { it.polarity == IndicatorPolarity.DOWNWARD }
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
            val moodCount = points.count { it.baselineMood != null }
            val sleepCount = if (showSleepSubplot) points.count { it.sleepMinutes != null } else 0
            buildString {
                append("Mood band chart spanning ${points.first().date} to ${points.last().date} with $moodCount logged mood day(s)")
                if (showSleepSubplot) append(" and $sleepCount sleep night(s)")
                if (activeIndicators.isNotEmpty()) append(" and ${activeIndicators.size} orthogonal indicator row(s)")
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
                        append(selected.baselineMood ?: "—")
                        if (selected.transientHigh != null || selected.transientLow != null) {
                            append(" (")
                            append(selected.transientLow?.toString() ?: "—")
                            append("–")
                            append(selected.transientHigh?.toString() ?: "—")
                            append(")")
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
                }
            }
        }

        if (upwardIndicators.isNotEmpty()) {
            Text(
                text = "Upward / Activation (0–3)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = leftPadDp.dp, bottom = 2.dp),
            )
            val upwardHeightDp = (upwardIndicators.size * 18 + 8).dp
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
                drawIndicatorHeatmapTrack(
                    points = points,
                    indicators = upwardIndicators,
                    palette = palette,
                    selectedIndex = selectedIndex,
                    showDateLabels = false,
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
                showDateLabels = !showSleepSubplot && downwardIndicators.isEmpty(),
                leftPadDp = leftPadDp,
            )
        }

        if (downwardIndicators.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Downward / Distress (0–3)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = leftPadDp.dp, bottom = 2.dp),
            )
            val heatmapHeightDp = (downwardIndicators.size * 18 + if (!showSleepSubplot) 24 else 8).dp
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
                drawIndicatorHeatmapTrack(
                    points = points,
                    indicators = downwardIndicators,
                    palette = palette,
                    selectedIndex = selectedIndex,
                    showDateLabels = !showSleepSubplot,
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
            if (activeIndicators.isNotEmpty()) {
                LegendDot(color = palette.heatmapLevel0, label = "0")
            }
            if (upwardIndicators.isNotEmpty()) {
                LegendDot(color = palette.upwardHeatmapLevel1, label = "Up 1")
                LegendDot(color = palette.upwardHeatmapLevel2, label = "Up 2")
                LegendDot(color = palette.upwardHeatmapLevel3, label = "Up 3")
            }
            if (downwardIndicators.isNotEmpty()) {
                LegendDot(color = palette.heatmapLevel1, label = "Dis 1")
                LegendDot(color = palette.heatmapLevel2, label = "Dis 2")
                LegendDot(color = palette.heatmapLevel3, label = "Dis 3")
            }
        }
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
