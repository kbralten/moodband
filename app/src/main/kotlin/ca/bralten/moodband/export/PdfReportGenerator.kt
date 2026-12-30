package ca.bralten.moodband.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import androidx.core.content.FileProvider
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withTranslation
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.analytics.AnalyticsCalculator
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.PdfExportRange
import ca.bralten.moodband.domain.mood.MoodPeriodFormatting
import ca.bralten.moodband.ui.charts.renderMoodbandChartsBitmap
import ca.bralten.moodband.ui.common.formatSleepStagesInline
import java.io.File
import java.io.FileOutputStream
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class GeneratedPdfResult(
    val file: File,
    val contentUri: Uri,
    val pageCount: Int,
)

class PdfReportGenerator(
    private val context: Context,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    companion object {
        private const val PAGE_WIDTH = 612
        private const val PAGE_HEIGHT = 792
        private const val MARGIN = 34f
        private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN
        private const val FOOTER_Y = PAGE_HEIGHT - 22f
        private const val TABLE_BOTTOM_LIMIT = PAGE_HEIGHT - 40f

        private fun dateFormatter(): DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd (EEE)", Locale.getDefault())

        private fun generatedFormatter(): DateTimeFormatter =
            DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

        private fun monthTitleFormatter(): DateTimeFormatter =
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
    }

    suspend fun generateReport(
        range: PdfExportRange,
        entries: List<DailyLog>,
        includeSleep: Boolean,
        activeIndicators: List<OrthogonalIndicator> = emptyList(),
        observerEntries: List<ObserverLog> = emptyList(),
        includeObserver: Boolean = true,
    ): GeneratedPdfResult = withContext(Dispatchers.IO) {
        val sortedEntries = entries.sortedBy { it.date }
        val primaryByDate = sortedEntries.associateBy { it.date }
        val observerByDate = if (includeObserver) {
            ObserverLogRepository.selectLatestPerDate(observerEntries)
        } else {
            emptyMap()
        }
        val effectiveObserverList = observerByDate.values.toList()
        val allDates = (primaryByDate.keys + observerByDate.keys).sorted()
        val summary = AnalyticsCalculator.summarize(sortedEntries)
        val divergence = AnalyticsCalculator.summarizeObserverDivergence(
            entries = sortedEntries,
            observerEntries = effectiveObserverList,
            primaryEnabledIndicators = activeIndicators.toSet(),
        )
        val chartPoints = AnalyticsCalculator.toChartPoints(
            entries = sortedEntries,
            observerEntries = effectiveObserverList,
        )
        // Strictly KNOWN indicators only — unrecognized indicators are omitted from clinician PDFs.
        val indicatorRows = AnalyticsCalculator.buildIndicatorTrackRows(
            primaryEnabled = activeIndicators.toSet(),
            primaryLogs = sortedEntries,
            observerLogs = effectiveObserverList,
            includeObserver = includeObserver && effectiveObserverList.isNotEmpty(),
        )
        val reportIndicators = indicatorRows.map { it.indicator }

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val slug = when (range) {
            is PdfExportRange.Monthly -> range.yearMonth.toString()
            is PdfExportRange.Yearly -> range.year.toString()
            PdfExportRange.AllTime -> "all_time"
        }
        val outputFile = File(exportDir, "moodband_report_$slug.pdf")

        val document = PdfDocument()
        try {
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#184E59".toColorInt()
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#4A5559".toColorInt()
                textSize = 10f
            }
            val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#181C1E".toColorInt()
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#202426".toColorInt()
                textSize = 8.5f
            }
            val headerCellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#CBD5D8".toColorInt()
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#1F5E6B".toColorInt()
                style = Paint.Style.FILL
            }
            val altRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#F4F8F9".toColorInt()
                style = Paint.Style.FILL
            }
            val indicatorRowBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#FBF4F0".toColorInt()
                style = Paint.Style.FILL
            }
            val summaryBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#F0F6F7".toColorInt()
                style = Paint.Style.FILL
            }

            val locale = Locale.getDefault()
            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas

            val rangeLabel = when (range) {
                is PdfExportRange.Monthly -> range.yearMonth.format(monthTitleFormatter())
                is PdfExportRange.Yearly -> "Year ${range.year}"
                PdfExportRange.AllTime -> "All Time (Forever)"
            }
            var cursorY = MARGIN + 14f
            canvas.drawText("Moodband Clinical Report", MARGIN, cursorY, titlePaint)
            cursorY += 16f
            canvas.drawText(
                "Period: $rangeLabel   •   Logged Days: ${summary.totalLoggedDays}   •   Generated: ${LocalDate.now(clock).format(generatedFormatter())}",
                MARGIN,
                cursorY,
                subtitlePaint,
            )
            cursorY += 14f

            val statPaint = TextPaint(bodyPaint).apply { textSize = 9.5f }
            val indicatorSummaryLayout = if (reportIndicators.isNotEmpty()) {
                val upwardReport = reportIndicators.filter { it.polarity == IndicatorPolarity.UPWARD }
                val downwardReport = reportIndicators.filter { it.polarity == IndicatorPolarity.DOWNWARD }
                val lines = buildList {
                    if (summary.mixedStateIndicatorDays > 0) {
                        add("Mixed-State Days (Upward ≥2 & Distress ≥2): ${summary.mixedStateIndicatorDays}d")
                    }
                    if (upwardReport.isNotEmpty()) {
                        val parts = upwardReport.mapNotNull { ind ->
                            val inc = summary.indicatorIncidences[ind] ?: return@mapNotNull null
                            if (inc.moderateOrSevereDays > 0) {
                                "${ind.shortLabel} ${inc.daysPresent}d (${inc.moderateOrSevereDays}≥2)"
                            } else {
                                "${ind.shortLabel} ${inc.daysPresent}d"
                            }
                        }
                        val detail = if (parts.isEmpty()) "None recorded" else parts.joinToString(", ")
                        add("Upward (≥1, ${summary.daysWithUpwardIndicator}d): $detail")
                    }
                    if (downwardReport.isNotEmpty()) {
                        val parts = downwardReport.mapNotNull { ind ->
                            val inc = summary.indicatorIncidences[ind] ?: return@mapNotNull null
                            if (inc.moderateOrSevereDays > 0) {
                                "${ind.shortLabel} ${inc.daysPresent}d (${inc.moderateOrSevereDays}≥2)"
                            } else {
                                "${ind.shortLabel} ${inc.daysPresent}d"
                            }
                        }
                        val detail = if (parts.isEmpty()) "None recorded" else parts.joinToString(", ")
                        add("Distress (≥1, ${summary.daysWithDownwardIndicator}d): $detail")
                    }
                }
                val indicatorSummaryText = lines.joinToString("\n")
                StaticLayout.Builder.obtain(
                    indicatorSummaryText,
                    0,
                    indicatorSummaryText.length,
                    statPaint,
                    (CONTENT_WIDTH - 20f).toInt().coerceAtLeast(100),
                )
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.15f)
                    .build()
            } else {
                null
            }

            val hasSleepStagesSummary = includeSleep && summary.loggedSleepStagesDays > 0
            val hasObserverSummary = effectiveObserverList.isNotEmpty()
            val boxTop = cursorY
            val baseBoxHeight = when {
                hasSleepStagesSummary -> 84f
                includeSleep -> 68f
                else -> 52f
            } + if (hasObserverSummary) 16f else 0f
            val boxHeight = if (indicatorSummaryLayout != null) {
                baseBoxHeight + indicatorSummaryLayout.height + 6f
            } else {
                baseBoxHeight
            }
            canvas.drawRoundRect(
                RectF(MARGIN, boxTop, MARGIN + CONTENT_WIDTH, boxTop + boxHeight),
                6f,
                6f,
                summaryBoxPaint,
            )
            canvas.drawRoundRect(
                RectF(MARGIN, boxTop, MARGIN + CONTENT_WIDTH, boxTop + boxHeight),
                6f,
                6f,
                borderPaint,
            )

            val meanMoodText = summary.meanBaselineMood?.let { String.format(locale, "%.1f", it) } ?: "—"
            val extremesText = if (summary.highestMoodScore != null && summary.lowestMoodScore != null) {
                "${summary.lowestMoodScore} – ${summary.highestMoodScore}"
            } else {
                "—"
            }
            val transientText = summary.transientFrequencyPercent?.let {
                val amp = summary.meanTransientAmplitude?.let { a -> String.format(locale, "%.1f", a) } ?: "—"
                "${summary.daysWithTransients}d (${it.toInt()}%, avg swing $amp)"
            } ?: "—"
            val adherenceText = summary.adherencePercent?.let {
                "${it.toInt()}% (${summary.scheduledDosesTaken}/${summary.scheduledDosesTotal})"
            } ?: "—"

            canvas.drawText("Mean Baseline Mood: $meanMoodText", MARGIN + 10f, boxTop + 18f, statPaint)
            canvas.drawText("Mood Extremes (Low–High): $extremesText", MARGIN + 260f, boxTop + 18f, statPaint)
            canvas.drawText("Transients: $transientText", MARGIN + 10f, boxTop + 36f, statPaint)
            canvas.drawText(
                "Med Adherence: $adherenceText   •   PRN Doses: ${summary.prnTotalEvents}",
                MARGIN + 260f,
                boxTop + 36f,
                statPaint,
            )
            if (includeSleep) {
                val sleepAvg = summary.averageSleepMinutes?.let { avg ->
                    val mins = avg.toInt()
                    "${mins / 60}h ${mins % 60}m (${summary.loggedSleepDays}d)"
                } ?: "—"
                canvas.drawText("Average Sleep (Wake-Up Attribution): $sleepAvg", MARGIN + 10f, boxTop + 54f, statPaint)
                if (hasSleepStagesSummary) {
                    val stagesAvgText = formatSleepStagesInline(
                        deepMinutes = summary.averageSleepDeepMinutes?.roundToInt(),
                        remMinutes = summary.averageSleepRemMinutes?.roundToInt(),
                        lightMinutes = summary.averageSleepLightMinutes?.roundToInt(),
                    )
                    canvas.drawText(
                        "Avg Stages (${summary.loggedSleepStagesDays}d): $stagesAvgText",
                        MARGIN + 10f,
                        boxTop + 70f,
                        statPaint,
                    )
                }
            }
            if (hasObserverSummary) {
                val obsY = boxTop + when {
                    hasSleepStagesSummary -> 86f
                    includeSleep -> 70f
                    else -> 54f
                }
                val obsMean = divergence.meanObserverBaselineMood?.let { String.format(locale, "%.1f", it) } ?: "—"
                canvas.drawText(
                    "Observer Days: ${divergence.observerDays}   •   Mean Observer Mood: $obsMean   •   Gaps ≥10: ${divergence.notableMoodGapDays}d",
                    MARGIN + 10f,
                    obsY,
                    statPaint,
                )
            }
            if (indicatorSummaryLayout != null) {
                val indicatorTopY = boxTop + when {
                    hasSleepStagesSummary -> 80f
                    includeSleep -> 64f
                    else -> 48f
                } + if (hasObserverSummary) 16f else 0f
                canvas.withTranslation(x = MARGIN + 10f, y = indicatorTopY) {
                    indicatorSummaryLayout.draw(this)
                }
            }

            cursorY = boxTop + boxHeight + 16f

            canvas.drawText("Mood Band & Trend Chart", MARGIN, cursorY, sectionPaint)
            cursorY += 8f

            val baseChartHeightPt = if (includeSleep) 270f else 195f
            val extraIndicatorChartPt = (reportIndicators.size * 15f).coerceAtMost(195f)
            val maxAvailableChartPt = (FOOTER_Y - 12f - cursorY).coerceAtLeast(160f)
            val chartHeightPt = (baseChartHeightPt + extraIndicatorChartPt).coerceAtMost(maxAvailableChartPt)
            val chartBitmap = renderMoodbandChartsBitmap(
                widthPx = (CONTENT_WIDTH * 2.5f).toInt(),
                heightPx = (chartHeightPt * 2.5f).toInt(),
                densityScale = 2.5f,
                points = chartPoints,
                includeSleep = includeSleep,
                indicators = reportIndicators,
                indicatorRows = indicatorRows,
                showObserver = hasObserverSummary,
                expandThreePeriod = range is PdfExportRange.Monthly,
            )
            canvas.drawBitmap(
                chartBitmap,
                null,
                RectF(MARGIN, cursorY, MARGIN + CONTENT_WIDTH, cursorY + chartHeightPt),
                null,
            )
            chartBitmap.recycle()

            drawFooter(canvas, pageNumber, subtitlePaint)
            document.finishPage(page)

            // Page 2+: Chronological Table
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            canvas = page.canvas
            cursorY = MARGIN + 12f
            canvas.drawText("Chronological Log ($rangeLabel)", MARGIN, cursorY, sectionPaint)
            cursorY += 12f

            val columns = buildColumns(includeSleep)
            cursorY = drawTableHeader(canvas, cursorY, columns, headerBgPaint, headerCellPaint)

            if (allDates.isEmpty()) {
                canvas.drawText("No entries recorded for this period.", MARGIN + 6f, cursorY + 18f, bodyPaint)
            } else {
                val rowDateFormatter = dateFormatter()
                for ((rowIndex, date) in allDates.withIndex()) {
                    val entry = primaryByDate[date]
                    val observer = observerByDate[date]
                    val rowTexts = buildRowTexts(date, entry, observer, includeSleep, rowDateFormatter, locale)
                    val layouts = columns.mapIndexed { colIdx, col ->
                        StaticLayout.Builder.obtain(
                            rowTexts[colIdx],
                            0,
                            rowTexts[colIdx].length,
                            bodyPaint,
                            (col.width - 8f).toInt().coerceAtLeast(16),
                        )
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(0f, 1.15f)
                            .build()
                    }
                    val rowHeight = (layouts.maxOf { it.height } + 10f).coerceAtLeast(22f)

                    val upwardDaySummary = entry?.let {
                        OrthogonalIndicator.formatDaySummary(it.indicatorScores, IndicatorPolarity.UPWARD)
                    }.orEmpty()
                    val downwardDaySummary = entry?.let {
                        OrthogonalIndicator.formatDaySummary(it.indicatorScores, IndicatorPolarity.DOWNWARD)
                    }.orEmpty()
                    val isMixedDay = entry?.let { OrthogonalIndicator.isMixedStateDay(it.indicatorScores) } ?: false
                    // Only known indicators are rendered in clinician PDFs.
                    val observerIndSummary = observer?.let {
                        OrthogonalIndicator.formatDaySummary(it.indicatorScores)
                    }.orEmpty()
                    val subLayout = if (
                        upwardDaySummary.isNotBlank() ||
                        downwardDaySummary.isNotBlank() ||
                        observerIndSummary.isNotBlank()
                    ) {
                        val spannable = SpannableStringBuilder().apply {
                            if (isMixedDay) {
                                val mixedTag = "[Mixed] "
                                val start = length
                                append(mixedTag)
                                setSpan(StyleSpan(Typeface.BOLD), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                            if (upwardDaySummary.isNotBlank()) {
                                val upPrefix = "Upward: "
                                val start = length
                                append(upPrefix)
                                setSpan(StyleSpan(Typeface.BOLD), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                append(upwardDaySummary)
                            }
                            if (upwardDaySummary.isNotBlank() && downwardDaySummary.isNotBlank()) {
                                append("   •   ")
                            }
                            if (downwardDaySummary.isNotBlank()) {
                                val downPrefix = "Distress: "
                                val start = length
                                append(downPrefix)
                                setSpan(StyleSpan(Typeface.BOLD), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                append(downwardDaySummary)
                            }
                            if (observerIndSummary.isNotBlank() && observer != null) {
                                if (isNotEmpty()) append("   •   ")
                                val obsPrefix = "${observer.resolvedLabel}: "
                                val start = length
                                append(obsPrefix)
                                setSpan(StyleSpan(Typeface.BOLD), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                append(observerIndSummary)
                            }
                        }
                        StaticLayout.Builder.obtain(
                            spannable,
                            0,
                            spannable.length,
                            bodyPaint,
                            (CONTENT_WIDTH - 10f).toInt().coerceAtLeast(40),
                        )
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(0f, 1.15f)
                            .build()
                    } else {
                        null
                    }
                    val subRowHeight = if (subLayout != null) (subLayout.height + 8f).coerceAtLeast(16f) else 0f

                    if (cursorY + rowHeight + subRowHeight > TABLE_BOTTOM_LIMIT) {
                        drawFooter(canvas, pageNumber, subtitlePaint)
                        document.finishPage(page)

                        pageNumber++
                        page = document.startPage(
                            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create(),
                        )
                        canvas = page.canvas
                        cursorY = MARGIN
                        cursorY = drawTableHeader(canvas, cursorY, columns, headerBgPaint, headerCellPaint)
                    }

                    if (rowIndex % 2 == 1) {
                        canvas.drawRect(MARGIN, cursorY, MARGIN + CONTENT_WIDTH, cursorY + rowHeight, altRowPaint)
                    }

                    var x = MARGIN
                    columns.forEachIndexed { colIdx, col ->
                        canvas.withTranslation(x = x + 4f, y = cursorY + 5f) {
                            layouts[colIdx].draw(this)
                        }
                        canvas.drawRect(x, cursorY, x + col.width, cursorY + rowHeight, borderPaint)
                        x += col.width
                    }
                    cursorY += rowHeight

                    if (subLayout != null) {
                        canvas.drawRect(MARGIN, cursorY, MARGIN + CONTENT_WIDTH, cursorY + subRowHeight, indicatorRowBgPaint)
                        canvas.withTranslation(x = MARGIN + 5f, y = cursorY + 4f) {
                            subLayout.draw(this)
                        }
                        canvas.drawRect(MARGIN, cursorY, MARGIN + CONTENT_WIDTH, cursorY + subRowHeight, borderPaint)
                        cursorY += subRowHeight
                    }
                }
            }

            drawFooter(canvas, pageNumber, subtitlePaint)
            document.finishPage(page)

            FileOutputStream(outputFile).use { out ->
                document.writeTo(out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outputFile,
            )
            GeneratedPdfResult(
                file = outputFile,
                contentUri = uri,
                pageCount = pageNumber,
            )
        } finally {
            document.close()
        }
    }

    private data class TableColumn(val title: String, val width: Float)

    private fun buildColumns(includeSleep: Boolean): List<TableColumn> {
        return if (includeSleep) {
            listOf(
                TableColumn("Date", 78f),
                TableColumn("Mood / Periods", 102f),
                TableColumn("Sleep & Note", 98f),
                TableColumn("Medications", 136f),
                TableColumn("Daily Note", CONTENT_WIDTH - 78f - 102f - 98f - 136f),
            )
        } else {
            listOf(
                TableColumn("Date", 82f),
                TableColumn("Mood / Periods", 110f),
                TableColumn("Medications", 174f),
                TableColumn("Daily Note", CONTENT_WIDTH - 82f - 110f - 174f),
            )
        }
    }

    private fun buildRowTexts(
        date: LocalDate,
        entry: DailyLog?,
        observer: ObserverLog?,
        includeSleep: Boolean,
        rowDateFormatter: DateTimeFormatter,
        locale: Locale,
    ): List<CharSequence> {
        val dateText = date.format(rowDateFormatter)
        val moodText = buildString {
            if (entry == null) {
                append("—")
            } else if (entry.moodMode == MoodLoggingMode.THREE_PERIOD) {
                append(
                    MoodPeriodFormatting.formatThreePeriodSummary(
                        entry.morningMood,
                        entry.afternoonMood,
                        entry.eveningMood,
                    ),
                )
                if (entry.loggedPeriodCount >= 2 && entry.dailyMoodMean != null) {
                    append("\nAvg: ${MoodPeriodFormatting.formatMeanCompact(entry.dailyMoodMean, locale)}")
                }
            } else {
                append(entry.baselineMood?.toString() ?: "—")
                if (entry.transientHigh != null || entry.transientLow != null) {
                    append("\nHi: ${entry.transientHigh ?: "—"} / Lo: ${entry.transientLow ?: "—"}")
                }
            }
            if (observer != null) {
                val gap = entry?.let { MoodPeriodFormatting.computeSelfMinusObserverDiff(it, observer) }
                val gapTag = if (gap != null && abs(gap) >= 10.0) {
                    " (Δ ${abs(gap).roundToInt()})"
                } else {
                    ""
                }
                if (observer.moodMode == MoodLoggingMode.THREE_PERIOD) {
                    append(
                        "\nObs (${observer.resolvedLabel}): ${
                            MoodPeriodFormatting.formatThreePeriodSummary(
                                observer.morningMood,
                                observer.afternoonMood,
                                observer.eveningMood,
                            )
                        }$gapTag",
                    )
                } else {
                    append("\n${observer.resolvedLabel}: ${observer.baselineMood?.toString() ?: "—"}$gapTag")
                    if (observer.transientHigh != null || observer.transientLow != null) {
                        append("\n  Hi: ${observer.transientHigh ?: "—"} / Lo: ${observer.transientLow ?: "—"}")
                    }
                }
            }
        }
        val medsText = if (entry == null || entry.medicationLogs.isEmpty()) {
            "—"
        } else {
            entry.medicationLogs.joinToString("\n") { med ->
                val doseStr = formatDose(med.totalDose, med.unitSnapshot, locale)
                when (med.doseType) {
                    DoseType.SCHEDULED -> {
                        val status = if (med.taken) doseStr else "Skipped ($doseStr)"
                        val notePart = if (med.timingNote.isNotBlank()) " [${med.timingNote}]" else ""
                        "${med.medicationNameSnapshot}: $status$notePart"
                    }
                    DoseType.PRN -> {
                        val countTag = if (med.prnDoseCount > 1) " (${med.prnDoseCount}x)" else ""
                        val notePart = if (med.timingNote.isNotBlank()) " [${med.timingNote}]" else ""
                        "${med.medicationNameSnapshot} PRN: $doseStr$countTag$notePart"
                    }
                }
            }
        }
        val dailyNote: CharSequence = buildDailyNoteCell(entry, observer)

        return if (includeSleep) {
            val sleepText = if (entry == null) {
                "—"
            } else {
                buildString {
                    append(entry.sleepMinutes?.let { "${it / 60}h ${it % 60}m" } ?: "—")
                    if (entry.hasSleepStages) {
                        append(
                            "\n${
                                formatSleepStagesInline(
                                    deepMinutes = entry.sleepDeepMinutes,
                                    remMinutes = entry.sleepRemMinutes,
                                    lightMinutes = entry.sleepLightMinutes,
                                )
                            }",
                        )
                    }
                    if (entry.sleepNote.isNotBlank()) {
                        append("\n${entry.sleepNote}")
                    }
                }
            }
            listOf(dateText, moodText, sleepText, medsText, dailyNote)
        } else {
            listOf(dateText, moodText, medsText, dailyNote)
        }
    }

    private fun buildDailyNoteCell(
        entry: DailyLog?,
        observer: ObserverLog?,
    ): CharSequence {
        val primaryNote = entry?.dailyNote?.trim().orEmpty()
        val obsNote = observer?.note?.trim().orEmpty()
        if (obsNote.isEmpty()) {
            return primaryNote.ifBlank { "—" }
        }
        return SpannableStringBuilder().apply {
            if (primaryNote.isNotEmpty()) {
                append(primaryNote)
                append("\n")
            }
            val prefix = "${observer!!.resolvedLabel}: "
            val start = length
            append(prefix)
            setSpan(StyleSpan(Typeface.BOLD), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            append("\"$obsNote\"")
        }
    }

    private fun drawTableHeader(
        canvas: android.graphics.Canvas,
        topY: Float,
        columns: List<TableColumn>,
        bgPaint: Paint,
        textPaint: TextPaint,
    ): Float {
        val headerHeight = 22f
        canvas.drawRect(MARGIN, topY, MARGIN + CONTENT_WIDTH, topY + headerHeight, bgPaint)
        var x = MARGIN
        for (col in columns) {
            canvas.drawText(col.title, x + 4f, topY + 14.5f, textPaint)
            x += col.width
        }
        return topY + headerHeight
    }

    private fun drawFooter(canvas: android.graphics.Canvas, pageNumber: Int, paint: TextPaint) {
        canvas.drawText("Moodband • Privacy-First On-Device Report", MARGIN, FOOTER_Y, paint)
        val rightPaint = Paint(paint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("Page $pageNumber", MARGIN + CONTENT_WIDTH, FOOTER_Y, rightPaint)
    }

    private fun formatDose(dose: Double, unit: String, locale: Locale): String {
        val num = if (dose % 1.0 == 0.0) dose.toInt().toString() else String.format(locale, "%.2f", dose).trimEnd('0').trimEnd('.')
        return if (unit.isBlank()) num else "$num $unit"
    }
}
