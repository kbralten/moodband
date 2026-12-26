package ca.bralten.moodband.ui.charts

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import ca.bralten.moodband.domain.model.ChartDayPoint
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.IndicatorRowMode
import ca.bralten.moodband.domain.model.IndicatorTrackRow
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.mood.FieveDunnerScale
import ca.bralten.moodband.ui.theme.ChartPalette
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

const val DEFAULT_CHART_LEFT_PAD_DP = 36f
const val HEATMAP_CHART_LEFT_PAD_DP = 82f

private val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d", Locale.getDefault())

private data class PlotMetrics(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
}

/**
 * Computes normalized X positions in `[0f, 1f]` proportional to calendar days between the
 * earliest and latest date in [dates]. Single-date lists center at `0.5f`.
 */
fun computeNormalizedXPositions(dates: List<LocalDate>): List<Float> {
    if (dates.isEmpty()) return emptyList()
    if (dates.size == 1) return listOf(0.5f)
    val first = dates.first()
    val last = dates.last()
    val totalDays = ChronoUnit.DAYS.between(first, last).toFloat()
    if (totalDays <= 0f) {
        val denom = (dates.size - 1).toFloat()
        return dates.indices.map { it / denom }
    }
    return dates.map { date ->
        (ChronoUnit.DAYS.between(first, date).toFloat() / totalDays).coerceIn(0f, 1f)
    }
}

private fun xForNormalized(normX: Float, metrics: PlotMetrics): Float =
    metrics.left + normX * metrics.width

private fun minNormalizedStep(normalizedXs: List<Float>): Float {
    if (normalizedXs.size <= 1) return 1f
    var minStep = 1f
    for (i in 1 until normalizedXs.size) {
        val diff = normalizedXs[i] - normalizedXs[i - 1]
        if (diff > 0f && diff < minStep) {
            minStep = diff
        }
    }
    return minStep
}

fun DrawScope.drawMoodBandChart(
    points: List<ChartDayPoint>,
    palette: ChartPalette,
    selectedIndex: Int? = null,
    showDateLabels: Boolean = true,
    showObserver: Boolean = true,
    leftPadDp: Float = DEFAULT_CHART_LEFT_PAD_DP,
) {
    if (palette.background != Color.Transparent) {
        drawRect(color = palette.background)
    }

    val leftPad = leftPadDp * density
    val rightPad = 14f * density
    val topPad = 12f * density
    val bottomPad = if (showDateLabels) 24f * density else 10f * density
    val metrics = PlotMetrics(
        left = leftPad,
        top = topPad,
        right = size.width - rightPad,
        bottom = size.height - bottomPad,
    )

    fun yForScore(score: Int): Float {
        val ratio = score.coerceIn(0, 100) / 100f
        return metrics.bottom - ratio * metrics.height
    }

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.axisText.toArgb()
        textSize = 10.5f * density
        textAlign = Paint.Align.RIGHT
    }

    // Normal Range 45-55 band
    val y55 = yForScore(FieveDunnerScale.NORMAL_RANGE_MAX)
    val y45 = yForScore(FieveDunnerScale.NORMAL_RANGE_MIN)
    drawRect(
        color = palette.normalBandFill,
        topLeft = Offset(metrics.left, y55),
        size = Size(metrics.width, y45 - y55),
    )

    // Horizontal gridlines & Y-axis labels
    val gridScores = listOf(0, 20, 40, 50, 60, 80, 100)
    for (score in gridScores) {
        val y = yForScore(score)
        drawLine(
            color = if (score == 50) palette.normalBandLabel.copy(alpha = 0.45f) else palette.gridLine,
            start = Offset(metrics.left, y),
            end = Offset(metrics.right, y),
            strokeWidth = if (score == 50) 1.4f * density else 1f * density,
            pathEffect = if (score == 50) PathEffect.dashPathEffect(floatArrayOf(6f * density, 4f * density)) else null,
        )
        if (score != 50) {
            drawContext.canvas.nativeCanvas.drawText(
                score.toString(),
                metrics.left - 6f * density,
                y + 3.5f * density,
                textPaint,
            )
        }
    }

    // Normal band label
    val normalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.normalBandLabel.toArgb()
        textSize = 9.5f * density
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    drawContext.canvas.nativeCanvas.drawText(
        "Normal 45–55",
        metrics.right - 4f * density,
        y55 - 3f * density,
        normalPaint,
    )

    if (points.isEmpty()) return

    val normalizedXs = computeNormalizedXPositions(points.map { it.date })
    val minSlotWidth = minNormalizedStep(normalizedXs) * metrics.width

    // Selection highlight band
    if (selectedIndex != null && selectedIndex in points.indices) {
        val sx = xForNormalized(normalizedXs[selectedIndex], metrics)
        drawLine(
            color = palette.selectionHighlight.copy(alpha = 0.7f),
            start = Offset(sx, metrics.top),
            end = Offset(sx, metrics.bottom),
            strokeWidth = 10f * density,
        )
    }

    // Baseline curve connecting logged mood days (dashed across multi-day calendar gaps)
    val loggedIndices = points.indices.filter { points[it].baselineMood != null }
    if (loggedIndices.size >= 2) {
        for (i in 0 until loggedIndices.lastIndex) {
            val idxA = loggedIndices[i]
            val idxB = loggedIndices[i + 1]
            val xA = xForNormalized(normalizedXs[idxA], metrics)
            val yA = yForScore(points[idxA].baselineMood!!)
            val xB = xForNormalized(normalizedXs[idxB], metrics)
            val yB = yForScore(points[idxB].baselineMood!!)
            val hasGap = ChronoUnit.DAYS.between(points[idxA].date, points[idxB].date) > 1L
            drawLine(
                color = if (hasGap) palette.baselineLine.copy(alpha = 0.5f) else palette.baselineLine,
                start = Offset(xA, yA),
                end = Offset(xB, yB),
                strokeWidth = 2.2f * density,
                cap = StrokeCap.Round,
                pathEffect = if (hasGap) PathEffect.dashPathEffect(floatArrayOf(6f * density, 5f * density)) else null,
            )
        }
    }

    // Transient whiskers ("mood bands") + baseline dots
    val capHalfWidth = (5.5f * density).coerceAtMost(max(minSlotWidth * 0.35f, 2f * density))
    for (idx in loggedIndices) {
        val pt = points[idx]
        val base = pt.baselineMood ?: continue
        val x = xForNormalized(normalizedXs[idx], metrics)
        val yBase = yForScore(base)

        if (pt.transientHigh != null) {
            val yHigh = yForScore(pt.transientHigh)
            drawLine(
                color = palette.whiskerHigh,
                start = Offset(x, yBase),
                end = Offset(x, yHigh),
                strokeWidth = 2.2f * density,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = palette.whiskerHigh,
                start = Offset(x - capHalfWidth, yHigh),
                end = Offset(x + capHalfWidth, yHigh),
                strokeWidth = 2.2f * density,
                cap = StrokeCap.Round,
            )
        }

        if (pt.transientLow != null) {
            val yLow = yForScore(pt.transientLow)
            drawLine(
                color = palette.whiskerLow,
                start = Offset(x, yBase),
                end = Offset(x, yLow),
                strokeWidth = 2.2f * density,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = palette.whiskerLow,
                start = Offset(x - capHalfWidth, yLow),
                end = Offset(x + capHalfWidth, yLow),
                strokeWidth = 2.2f * density,
                cap = StrokeCap.Round,
            )
        }

        val isSelected = idx == selectedIndex
        val dotRadius = if (isSelected) 5.5f * density else 3.8f * density
        drawCircle(
            color = palette.baselineDot,
            radius = dotRadius,
            center = Offset(x, yBase),
        )
        drawCircle(
            color = if (palette.background == Color.Transparent) Color.White else palette.background,
            radius = dotRadius * 0.45f,
            center = Offset(x, yBase),
        )
    }

    // Observer overlay: gap connectors (>=10 pts), faint dashed trend line, offset dashed whiskers, hollow rings
    if (showObserver) {
        val observerIndices = points.indices.filter { points[it].observerBaselineMood != null }
        if (observerIndices.isNotEmpty()) {
            // Vertical gap connectors where Self and Observer diverge by >= 10
            val gapDash = PathEffect.dashPathEffect(floatArrayOf(3f * density, 2.5f * density))
            for (idx in observerIndices) {
                val pt = points[idx]
                val selfBase = pt.baselineMood ?: continue
                val obsBase = pt.observerBaselineMood ?: continue
                if (abs(selfBase - obsBase) >= 10) {
                    val x = xForNormalized(normalizedXs[idx], metrics)
                    drawLine(
                        color = palette.observerGapConnector,
                        start = Offset(x, yForScore(selfBase)),
                        end = Offset(x, yForScore(obsBase)),
                        strokeWidth = 1.4f * density,
                        pathEffect = gapDash,
                    )
                }
            }

            // Faint dashed Observer trend line
            if (observerIndices.size >= 2) {
                val trendDash = PathEffect.dashPathEffect(floatArrayOf(5f * density, 4f * density))
                for (i in 0 until observerIndices.lastIndex) {
                    val idxA = observerIndices[i]
                    val idxB = observerIndices[i + 1]
                    drawLine(
                        color = palette.observerLine,
                        start = Offset(xForNormalized(normalizedXs[idxA], metrics), yForScore(points[idxA].observerBaselineMood!!)),
                        end = Offset(xForNormalized(normalizedXs[idxB], metrics), yForScore(points[idxB].observerBaselineMood!!)),
                        strokeWidth = 1.5f * density,
                        cap = StrokeCap.Round,
                        pathEffect = trendDash,
                    )
                }
            }

            val obsWhiskerDash = PathEffect.dashPathEffect(floatArrayOf(3.5f * density, 2.5f * density))
            val obsCapHalf = (4f * density).coerceAtMost(max(minSlotWidth * 0.25f, 1.5f * density))
            val ringCenterFill = if (palette.background == Color.Transparent) Color.White else palette.background
            for (idx in observerIndices) {
                val pt = points[idx]
                val obsBase = pt.observerBaselineMood ?: continue
                val xCenter = xForNormalized(normalizedXs[idx], metrics)
                val xWhisker = if (pt.baselineMood != null) {
                    (xCenter + 3.5f * density).coerceAtMost(metrics.right)
                } else {
                    xCenter
                }
                val yObs = yForScore(obsBase)

                if (pt.observerTransientHigh != null) {
                    val yHigh = yForScore(pt.observerTransientHigh)
                    drawLine(
                        color = palette.observerAccent,
                        start = Offset(xWhisker, yObs),
                        end = Offset(xWhisker, yHigh),
                        strokeWidth = 1.6f * density,
                        cap = StrokeCap.Round,
                        pathEffect = obsWhiskerDash,
                    )
                    drawLine(
                        color = palette.observerAccent,
                        start = Offset(xWhisker - obsCapHalf, yHigh),
                        end = Offset(xWhisker + obsCapHalf, yHigh),
                        strokeWidth = 1.6f * density,
                        cap = StrokeCap.Round,
                    )
                }
                if (pt.observerTransientLow != null) {
                    val yLow = yForScore(pt.observerTransientLow)
                    drawLine(
                        color = palette.observerAccent,
                        start = Offset(xWhisker, yObs),
                        end = Offset(xWhisker, yLow),
                        strokeWidth = 1.6f * density,
                        cap = StrokeCap.Round,
                        pathEffect = obsWhiskerDash,
                    )
                    drawLine(
                        color = palette.observerAccent,
                        start = Offset(xWhisker - obsCapHalf, yLow),
                        end = Offset(xWhisker + obsCapHalf, yLow),
                        strokeWidth = 1.6f * density,
                        cap = StrokeCap.Round,
                    )
                }

                val isSelected = idx == selectedIndex
                val ringRadius = if (isSelected) 5.4f * density else 3.8f * density
                drawCircle(
                    color = ringCenterFill,
                    radius = ringRadius,
                    center = Offset(xCenter, yObs),
                )
                drawCircle(
                    color = palette.observerAccent,
                    radius = ringRadius,
                    center = Offset(xCenter, yObs),
                    style = Stroke(width = 2.0f * density),
                )
            }
        }
    }

    // X-axis date ticks
    if (showDateLabels) {
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.axisText.toArgb()
            textSize = 9.5f * density
            textAlign = Paint.Align.CENTER
        }
        val tickIndices = computeDateTickIndices(normalizedXs)
        for (idx in tickIndices) {
            val x = xForNormalized(normalizedXs[idx], metrics)
            drawContext.canvas.nativeCanvas.drawText(
                points[idx].date.format(shortDateFormatter),
                x,
                size.height - 6f * density,
                labelPaint,
            )
        }
    }
}

fun DrawScope.drawSleepChart(
    points: List<ChartDayPoint>,
    palette: ChartPalette,
    selectedIndex: Int? = null,
    showDateLabels: Boolean = true,
    showStageLegend: Boolean = false,
    leftPadDp: Float = DEFAULT_CHART_LEFT_PAD_DP,
) {
    if (palette.background != Color.Transparent) {
        drawRect(color = palette.background)
    }

    val hasStageBars = points.any { it.hasSleepStages }
    val leftPad = leftPadDp * density
    val rightPad = 14f * density
    val topPad = if (showStageLegend && hasStageBars) 16f * density else 10f * density
    val bottomPad = if (showDateLabels) 22f * density else 8f * density
    val metrics = PlotMetrics(
        left = leftPad,
        top = topPad,
        right = size.width - rightPad,
        bottom = size.height - bottomPad,
    )

    val maxSleepMinutes = points.mapNotNull { pt ->
        pt.sleepMinutes?.let { total ->
            val stageSum = (pt.sleepDeepMinutes ?: 0) + (pt.sleepRemMinutes ?: 0) + (pt.sleepLightMinutes ?: 0)
            max(total, stageSum)
        }
    }.maxOrNull() ?: 480
    val maxHours = max(
        10f,
        ceil(maxSleepMinutes / 60f),
    )

    fun yForHours(hours: Float): Float {
        val ratio = (hours / maxHours).coerceIn(0f, 1f)
        return metrics.bottom - ratio * metrics.height
    }

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.axisText.toArgb()
        textSize = 10f * density
        textAlign = Paint.Align.RIGHT
    }

    val guideHours = listOf(0f, 4f, 8f, maxHours).distinct()
    for (h in guideHours) {
        val y = yForHours(h)
        drawLine(
            color = if (h == 8f) palette.sleepGuideLine else palette.gridLine,
            start = Offset(metrics.left, y),
            end = Offset(metrics.right, y),
            strokeWidth = 1f * density,
            pathEffect = if (h == 8f) PathEffect.dashPathEffect(floatArrayOf(5f * density, 4f * density)) else null,
        )
        drawContext.canvas.nativeCanvas.drawText(
            "${h.roundToInt()}h",
            metrics.left - 6f * density,
            y + 3.5f * density,
            textPaint,
        )
    }

    if (showStageLegend && hasStageBars) {
        val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.axisText.toArgb()
            textSize = 8.5f * density
            textAlign = Paint.Align.LEFT
        }
        val legendItems = listOf(
            "Deep" to palette.sleepDeep,
            "REM" to palette.sleepRem,
            "Light" to palette.sleepLight,
        )
        val dotRadius = 3f * density
        val itemGap = 8f * density
        val textGap = 3f * density
        val totalLegendWidth = legendItems.sumOf { (label, _) ->
            (dotRadius * 2f + textGap + legendPaint.measureText(label)).toDouble()
        }.toFloat() + itemGap * (legendItems.size - 1)
        var cursorX = (metrics.right - totalLegendWidth).coerceAtLeast(metrics.left)
        val legendCenterY = 8f * density
        for ((label, color) in legendItems) {
            drawCircle(
                color = color,
                radius = dotRadius,
                center = Offset(cursorX + dotRadius, legendCenterY),
            )
            cursorX += dotRadius * 2f + textGap
            drawContext.canvas.nativeCanvas.drawText(
                label,
                cursorX,
                legendCenterY + legendPaint.textSize * 0.35f,
                legendPaint,
            )
            cursorX += legendPaint.measureText(label) + itemGap
        }
    }

    if (points.isEmpty()) return

    val normalizedXs = computeNormalizedXPositions(points.map { it.date })
    val minSlotWidth = minNormalizedStep(normalizedXs) * metrics.width
    val barWidth = if (points.size <= 1) {
        18f * density
    } else {
        (minSlotWidth * 0.56f).coerceIn(3f * density, 18f * density)
    }

    for (idx in points.indices) {
        val pt = points[idx]
        val mins = pt.sleepMinutes ?: continue
        val x = xForNormalized(normalizedXs[idx], metrics)
        val left = x - barWidth / 2f
        val right = x + barWidth / 2f
        val alpha = if (idx == selectedIndex) 1f else 0.88f

        if (!pt.hasSleepStages) {
            val hours = mins / 60f
            val yTop = yForHours(hours)
            val barColor = if (idx == selectedIndex) palette.sleepBar else palette.sleepBar.copy(alpha = 0.82f)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, yTop),
                size = Size(barWidth, (metrics.bottom - yTop).coerceAtLeast(1.5f * density)),
                cornerRadius = CornerRadius(2.5f * density, 2.5f * density),
            )
        } else {
            val deep = (pt.sleepDeepMinutes ?: 0).coerceAtLeast(0)
            val rem = (pt.sleepRemMinutes ?: 0).coerceAtLeast(0)
            val light = (pt.sleepLightMinutes ?: 0).coerceAtLeast(0)
            val stageSum = deep + rem + light
            val total = mins.coerceAtLeast(stageSum)
            val other = (total - stageSum).coerceAtLeast(0)
            val yTop = yForHours(total / 60f).coerceAtMost(metrics.bottom - 1.5f * density)

            val barPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = left,
                        top = yTop,
                        right = right,
                        bottom = metrics.bottom,
                        cornerRadius = CornerRadius(2.5f * density, 2.5f * density),
                    ),
                )
            }

            if (total == 0) {
                drawPath(path = barPath, color = palette.sleepBar.copy(alpha = alpha))
            } else {
                clipPath(barPath) {
                    var cumulativeMinutes = 0
                    val segments = listOf(
                        deep to palette.sleepDeep,
                        rem to palette.sleepRem,
                        light to palette.sleepLight,
                        other to palette.sleepBar,
                    )
                    for ((segMinutes, segColor) in segments) {
                        if (segMinutes <= 0) continue
                        val segBottom = yForHours(cumulativeMinutes / 60f)
                        cumulativeMinutes += segMinutes
                        val segTop = if (cumulativeMinutes >= total) yTop else yForHours(cumulativeMinutes / 60f)
                        drawRect(
                            color = segColor.copy(alpha = alpha),
                            topLeft = Offset(left, segTop),
                            size = Size(barWidth, (segBottom - segTop).coerceAtLeast(0.5f)),
                        )
                    }
                }
            }
        }
    }

    if (showDateLabels) {
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.axisText.toArgb()
            textSize = 9.5f * density
            textAlign = Paint.Align.CENTER
        }
        val tickIndices = computeDateTickIndices(normalizedXs)
        for (idx in tickIndices) {
            val x = xForNormalized(normalizedXs[idx], metrics)
            drawContext.canvas.nativeCanvas.drawText(
                points[idx].date.format(shortDateFormatter),
                x,
                size.height - 5f * density,
                labelPaint,
            )
        }
    }
}

fun DrawScope.drawMedicationTrack(
    points: List<ChartDayPoint>,
    palette: ChartPalette,
    selectedIndex: Int? = null,
    leftPadDp: Float = DEFAULT_CHART_LEFT_PAD_DP,
) {
    if (palette.background != Color.Transparent) {
        drawRect(color = palette.background)
    }

    val leftPad = leftPadDp * density
    val rightPad = 14f * density
    val metrics = PlotMetrics(
        left = leftPad,
        top = 4f * density,
        right = size.width - rightPad,
        bottom = size.height - 4f * density,
    )

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.axisText.toArgb()
        textSize = 9f * density
        textAlign = Paint.Align.RIGHT
    }

    val scheduledY = metrics.top + metrics.height * 0.32f
    val prnY = metrics.top + metrics.height * 0.74f

    drawContext.canvas.nativeCanvas.drawText("Med", metrics.left - 6f * density, scheduledY + 3f * density, labelPaint)
    drawContext.canvas.nativeCanvas.drawText("PRN", metrics.left - 6f * density, prnY + 3f * density, labelPaint)

    if (points.isEmpty()) return

    val normalizedXs = computeNormalizedXPositions(points.map { it.date })
    val minSlotWidth = minNormalizedStep(normalizedXs) * metrics.width
    val dotRadius = (3.6f * density).coerceAtMost(max(minSlotWidth * 0.35f, 1.8f * density))

    for (idx in points.indices) {
        val pt = points[idx]
        val x = xForNormalized(normalizedXs[idx], metrics)

        if (idx == selectedIndex) {
            drawLine(
                color = palette.selectionHighlight,
                start = Offset(x, metrics.top),
                end = Offset(x, metrics.bottom),
                strokeWidth = 8f * density,
            )
        }

        if (pt.scheduledTotal > 0) {
            val dotColor = when {
                pt.scheduledTaken >= pt.scheduledTotal -> palette.medFull
                pt.scheduledTaken > 0 -> palette.medPartial
                else -> palette.medMissed
            }
            drawCircle(
                color = dotColor,
                radius = dotRadius,
                center = Offset(x, scheduledY),
            )
        }

        if (pt.prnDoseEvents > 0) {
            val r = dotRadius * 1.15f
            val diamond = Path().apply {
                moveTo(x, prnY - r)
                lineTo(x + r, prnY)
                lineTo(x, prnY + r)
                lineTo(x - r, prnY)
                close()
            }
            drawPath(path = diamond, color = palette.medPrnMarker)
        }
    }
}

fun DrawScope.drawIndicatorHeatmapTrack(
    points: List<ChartDayPoint>,
    indicators: List<OrthogonalIndicator>,
    palette: ChartPalette,
    selectedIndex: Int? = null,
    showDateLabels: Boolean = false,
    leftPadDp: Float = HEATMAP_CHART_LEFT_PAD_DP,
) {
    drawIndicatorHeatmapTrackRows(
        points = points,
        rows = indicators.map { IndicatorTrackRow(it, IndicatorRowMode.PRIMARY_ONLY) },
        palette = palette,
        selectedIndex = selectedIndex,
        showDateLabels = showDateLabels,
        showObserver = false,
        leftPadDp = leftPadDp,
    )
}

fun DrawScope.drawIndicatorHeatmapTrackRows(
    points: List<ChartDayPoint>,
    rows: List<IndicatorTrackRow>,
    palette: ChartPalette,
    selectedIndex: Int? = null,
    showDateLabels: Boolean = false,
    showObserver: Boolean = true,
    leftPadDp: Float = HEATMAP_CHART_LEFT_PAD_DP,
) {
    if (rows.isEmpty()) return
    if (palette.background != Color.Transparent) {
        drawRect(color = palette.background)
    }

    val leftPad = leftPadDp * density
    val rightPad = 14f * density
    val topPad = 4f * density
    val bottomPad = if (showDateLabels) 20f * density else 4f * density
    val metrics = PlotMetrics(
        left = leftPad,
        top = topPad,
        right = size.width - rightPad,
        bottom = size.height - bottomPad,
    )

    val rowHeight = metrics.height / rows.size.toFloat()
    val tileHeight = (rowHeight * 0.76f).coerceIn(6f * density, 14.5f * density)
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.axisText.toArgb()
        textSize = (8.5f * density).coerceAtMost((rowHeight * 0.68f).coerceAtLeast(6.5f * density))
        textAlign = Paint.Align.RIGHT
    }

    val normalizedXs = if (points.isNotEmpty()) computeNormalizedXPositions(points.map { it.date }) else emptyList()
    val minSlotWidth = minNormalizedStep(normalizedXs) * metrics.width
    val tileWidth = if (points.size <= 1) {
        16f * density
    } else {
        (minSlotWidth * 0.74f).coerceIn(3f * density, 16f * density)
    }

    if (selectedIndex != null && selectedIndex in points.indices) {
        val sx = xForNormalized(normalizedXs[selectedIndex], metrics)
        drawLine(
            color = palette.selectionHighlight.copy(alpha = 0.7f),
            start = Offset(sx, metrics.top),
            end = Offset(sx, metrics.bottom),
            strokeWidth = (tileWidth + 4f * density).coerceAtLeast(8f * density),
        )
    }

    fun observerTileColor(severity: Int): Color = when {
        severity <= 0 -> palette.heatmapLevel0
        severity == 1 -> palette.observerAccent.copy(alpha = 0.28f)
        severity == 2 -> palette.observerAccent.copy(alpha = 0.58f)
        else -> palette.observerAccent.copy(alpha = 0.90f)
    }

    rows.forEachIndexed { rowIdx, row ->
        val indicator = row.indicator
        val effectiveMode = if (!showObserver && row.mode == IndicatorRowMode.BOTH) {
            IndicatorRowMode.PRIMARY_ONLY
        } else {
            row.mode
        }
        val rowCenterY = metrics.top + (rowIdx + 0.5f) * rowHeight
        val labelText = if (effectiveMode == IndicatorRowMode.OBSERVER_ONLY) {
            "${indicator.shortLabel} (Obs)"
        } else {
            indicator.shortLabel
        }
        drawContext.canvas.nativeCanvas.drawText(
            labelText,
            metrics.left - 6f * density,
            rowCenterY + labelPaint.textSize * 0.35f,
            labelPaint,
        )

        drawRoundRect(
            color = palette.gridLine.copy(alpha = 0.25f),
            topLeft = Offset(metrics.left, rowCenterY - tileHeight / 2f),
            size = Size(metrics.width, tileHeight),
            cornerRadius = CornerRadius(2f * density, 2f * density),
        )

        for (idx in points.indices) {
            val pt = points[idx]
            val x = xForNormalized(normalizedXs[idx], metrics)
            val selfSeverity = (pt.indicatorScores[indicator] ?: 0).coerceIn(
                OrthogonalIndicator.MIN_SEVERITY,
                OrthogonalIndicator.MAX_SEVERITY,
            )
            val obsSeverity = (pt.observerIndicatorScores[indicator] ?: 0).coerceIn(
                OrthogonalIndicator.MIN_SEVERITY,
                OrthogonalIndicator.MAX_SEVERITY,
            )

            when (effectiveMode) {
                IndicatorRowMode.PRIMARY_ONLY -> {
                    drawRoundRect(
                        color = palette.heatmapColor(selfSeverity, indicator.polarity),
                        topLeft = Offset(x - tileWidth / 2f, rowCenterY - tileHeight / 2f),
                        size = Size(tileWidth, tileHeight),
                        cornerRadius = CornerRadius(2f * density, 2f * density),
                    )
                }
                IndicatorRowMode.OBSERVER_ONLY -> {
                    val topLeft = Offset(x - tileWidth / 2f, rowCenterY - tileHeight / 2f)
                    val tileSize = Size(tileWidth, tileHeight)
                    drawRoundRect(
                        color = observerTileColor(obsSeverity),
                        topLeft = topLeft,
                        size = tileSize,
                        cornerRadius = CornerRadius(2f * density, 2f * density),
                    )
                    if (obsSeverity >= 1) {
                        drawRoundRect(
                            color = palette.observerAccent,
                            topLeft = topLeft,
                            size = tileSize,
                            cornerRadius = CornerRadius(2f * density, 2f * density),
                            style = Stroke(width = 0.9f * density),
                        )
                    }
                }
                IndicatorRowMode.BOTH -> {
                    val gap = 1.2f * density
                    val halfHeight = ((tileHeight - gap) / 2f).coerceAtLeast(2f * density)
                    val topY = rowCenterY - tileHeight / 2f
                    val botY = topY + halfHeight + gap
                    val leftX = x - tileWidth / 2f

                    // Top half: Primary
                    drawRoundRect(
                        color = palette.heatmapColor(selfSeverity, indicator.polarity),
                        topLeft = Offset(leftX, topY),
                        size = Size(tileWidth, halfHeight),
                        cornerRadius = CornerRadius(1.5f * density, 1.5f * density),
                    )

                    // Bottom half: Observer
                    val obsBg = if (pt.hasObserverData) observerTileColor(obsSeverity) else palette.gridLine.copy(alpha = 0.25f)
                    drawRoundRect(
                        color = obsBg,
                        topLeft = Offset(leftX, botY),
                        size = Size(tileWidth, halfHeight),
                        cornerRadius = CornerRadius(1.5f * density, 1.5f * density),
                    )
                    if (pt.hasObserverData && obsSeverity >= 1) {
                        drawRoundRect(
                            color = palette.observerAccent,
                            topLeft = Offset(leftX, botY),
                            size = Size(tileWidth, halfHeight),
                            cornerRadius = CornerRadius(1.5f * density, 1.5f * density),
                            style = Stroke(width = 0.8f * density),
                        )
                    }

                    // Divergence highlight border when severity differs by >= 2
                    if (pt.hasObserverData && abs(selfSeverity - obsSeverity) >= 2) {
                        drawRoundRect(
                            color = palette.observerDivergenceStroke,
                            topLeft = Offset(leftX - 0.6f * density, topY - 0.6f * density),
                            size = Size(tileWidth + 1.2f * density, tileHeight + 1.2f * density),
                            cornerRadius = CornerRadius(2.2f * density, 2.2f * density),
                            style = Stroke(width = 1.2f * density),
                        )
                    }
                }
            }
        }
    }

    if (showDateLabels && points.isNotEmpty()) {
        val labelPaintDate = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.axisText.toArgb()
            textSize = 9.5f * density
            textAlign = Paint.Align.CENTER
        }
        val tickIndices = computeDateTickIndices(normalizedXs)
        for (idx in tickIndices) {
            val x = xForNormalized(normalizedXs[idx], metrics)
            drawContext.canvas.nativeCanvas.drawText(
                points[idx].date.format(shortDateFormatter),
                x,
                size.height - 4f * density,
                labelPaintDate,
            )
        }
    }
}

private fun computeDateTickIndices(normalizedXs: List<Float>): List<Int> {
    if (normalizedXs.isEmpty()) return emptyList()
    if (normalizedXs.size == 1) return listOf(0)
    val selected = mutableListOf(0)
    var lastNorm = normalizedXs.first()
    for (i in 1 until normalizedXs.lastIndex) {
        val norm = normalizedXs[i]
        if (norm - lastNorm >= 0.18f && normalizedXs.last() - norm >= 0.14f) {
            selected.add(i)
            lastNorm = norm
        }
    }
    if (normalizedXs.last() - lastNorm >= 0.08f) {
        selected.add(normalizedXs.lastIndex)
    }
    return selected
}

/**
 * Renders the combined Moodband chart stack (optional Upward heatmap above Mood Band + Mood Band +
 * optional Downward heatmap below Mood Band + optional Sleep subplot + Medication track) onto an
 * off-screen [Bitmap] using the exact same [DrawScope] renderers used in the live UI.
 */
fun renderMoodbandChartsBitmap(
    widthPx: Int,
    heightPx: Int,
    densityScale: Float,
    points: List<ChartDayPoint>,
    includeSleep: Boolean,
    indicators: List<OrthogonalIndicator> = emptyList(),
    indicatorRows: List<IndicatorTrackRow>? = null,
    showObserver: Boolean = true,
    palette: ChartPalette = ChartPalette.print(),
): Bitmap {
    val safeWidth = widthPx.coerceAtLeast(1)
    val safeHeight = heightPx.coerceAtLeast(1)
    val bitmap = createBitmap(safeWidth, safeHeight)
    val androidCanvas = android.graphics.Canvas(bitmap)
    androidCanvas.drawColor(android.graphics.Color.WHITE)

    val composeCanvas = Canvas(androidCanvas)
    val drawScope = CanvasDrawScope()
    val density = Density(density = densityScale, fontScale = 1f)

    val effectiveRows = (indicatorRows ?: indicators.map { IndicatorTrackRow(it, IndicatorRowMode.PRIMARY_ONLY) })
        .filter { showObserver || it.mode != IndicatorRowMode.OBSERVER_ONLY }
    val upwardRows = effectiveRows.filter { it.indicator.polarity == IndicatorPolarity.UPWARD }
    val downwardRows = effectiveRows.filter { it.indicator.polarity == IndicatorPolarity.DOWNWARD }
    val hasIndicators = effectiveRows.isNotEmpty()
    val hasAnyMeds = points.any { it.scheduledTotal > 0 || it.prnDoseEvents > 0 }
    val hasSplitRows = showObserver && effectiveRows.any { it.mode == IndicatorRowMode.BOTH }
    val rowUnitPt = if (hasSplitRows) 16f else 14f
    val leftPadDp = if (hasIndicators) HEATMAP_CHART_LEFT_PAD_DP else DEFAULT_CHART_LEFT_PAD_DP

    val totalHeight = safeHeight.toFloat()
    val moodHeight: Float
    val upwardHeight: Float
    val downwardHeight: Float
    val sleepHeight: Float
    val medHeight: Float

    if (!hasIndicators) {
        val moodFraction = when {
            includeSleep && hasAnyMeds -> 0.58f
            includeSleep -> 0.68f
            hasAnyMeds -> 0.82f
            else -> 1f
        }
        val sleepFraction = if (includeSleep) if (hasAnyMeds) 0.28f else 0.32f else 0f
        val medFraction = if (hasAnyMeds) 1f - moodFraction - sleepFraction else 0f
        moodHeight = totalHeight * moodFraction
        upwardHeight = 0f
        downwardHeight = 0f
        sleepHeight = totalHeight * sleepFraction
        medHeight = totalHeight * medFraction
    } else {
        val desiredUpward = if (upwardRows.isNotEmpty()) {
            (upwardRows.size * rowUnitPt + 8f) * densityScale
        } else {
            0f
        }
        val desiredDownward = if (downwardRows.isNotEmpty()) {
            (downwardRows.size * rowUnitPt + if (!includeSleep) 20f else 8f) * densityScale
        } else {
            0f
        }
        val maxHeatmapBudget = totalHeight * 0.48f
        val totalDesiredHeatmap = desiredUpward + desiredDownward
        if (totalDesiredHeatmap > maxHeatmapBudget && totalDesiredHeatmap > 0f) {
            val scale = maxHeatmapBudget / totalDesiredHeatmap
            upwardHeight = desiredUpward * scale
            downwardHeight = desiredDownward * scale
        } else {
            upwardHeight = desiredUpward
            downwardHeight = desiredDownward
        }

        medHeight = if (hasAnyMeds) (30f * densityScale).coerceAtMost(totalHeight * 0.14f) else 0f
        val remaining = (totalHeight - upwardHeight - downwardHeight - medHeight).coerceAtLeast(1f)
        if (includeSleep) {
            moodHeight = remaining * 0.68f
            sleepHeight = remaining * 0.32f
        } else {
            moodHeight = remaining
            sleepHeight = 0f
        }
    }

    var currentTop = 0f
    if (upwardRows.isNotEmpty() && upwardHeight > 1f) {
        drawScope.draw(
            density = density,
            layoutDirection = LayoutDirection.Ltr,
            canvas = composeCanvas,
            size = Size(safeWidth.toFloat(), upwardHeight),
        ) {
            drawIndicatorHeatmapTrackRows(
                points = points,
                rows = upwardRows,
                palette = palette,
                selectedIndex = null,
                showDateLabels = false,
                showObserver = showObserver,
                leftPadDp = leftPadDp,
            )
        }
        currentTop += upwardHeight
    }

    androidCanvas.withTranslation(y = currentTop) {
        drawScope.draw(
            density = density,
            layoutDirection = LayoutDirection.Ltr,
            canvas = composeCanvas,
            size = Size(safeWidth.toFloat(), moodHeight),
        ) {
            drawMoodBandChart(
                points = points,
                palette = palette,
                selectedIndex = null,
                showDateLabels = !includeSleep && downwardRows.isEmpty(),
                showObserver = showObserver,
                leftPadDp = leftPadDp,
            )
        }
    }
    currentTop += moodHeight

    if (downwardRows.isNotEmpty() && downwardHeight > 1f) {
        androidCanvas.withTranslation(y = currentTop) {
            drawScope.draw(
                density = density,
                layoutDirection = LayoutDirection.Ltr,
                canvas = composeCanvas,
                size = Size(safeWidth.toFloat(), downwardHeight),
            ) {
                drawIndicatorHeatmapTrackRows(
                    points = points,
                    rows = downwardRows,
                    palette = palette,
                    selectedIndex = null,
                    showDateLabels = !includeSleep,
                    showObserver = showObserver,
                    leftPadDp = leftPadDp,
                )
            }
        }
        currentTop += downwardHeight
    }

    if (includeSleep && sleepHeight > 1f) {
        androidCanvas.withTranslation(y = currentTop) {
            drawScope.draw(
                density = density,
                layoutDirection = LayoutDirection.Ltr,
                canvas = composeCanvas,
                size = Size(safeWidth.toFloat(), sleepHeight),
            ) {
                drawSleepChart(
                    points = points,
                    palette = palette,
                    selectedIndex = null,
                    showDateLabels = true,
                    showStageLegend = points.any { it.hasSleepStages },
                    leftPadDp = leftPadDp,
                )
            }
        }
        currentTop += sleepHeight
    }

    if (hasAnyMeds && medHeight > 1f) {
        androidCanvas.withTranslation(y = currentTop) {
            drawScope.draw(
                density = density,
                layoutDirection = LayoutDirection.Ltr,
                canvas = composeCanvas,
                size = Size(safeWidth.toFloat(), medHeight),
            ) {
                drawMedicationTrack(
                    points = points,
                    palette = palette,
                    selectedIndex = null,
                    leftPadDp = leftPadDp,
                )
            }
        }
    }

    return bitmap
}
