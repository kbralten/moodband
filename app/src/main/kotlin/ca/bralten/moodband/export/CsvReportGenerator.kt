package ca.bralten.moodband.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.PdfExportRange
import ca.bralten.moodband.domain.model.SleepSource
import ca.bralten.moodband.domain.mood.MoodPeriodFormatting
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class GeneratedCsvResult(
    val file: File,
    val contentUri: Uri,
    val rowCount: Int,
)

class CsvReportGenerator(
    private val context: Context,
) {
    suspend fun generateCsv(
        range: PdfExportRange,
        entries: List<DailyLog>,
        includeSleep: Boolean,
        activeIndicators: List<OrthogonalIndicator> = emptyList(),
        observerEntries: List<ObserverLog> = emptyList(),
        includeObserver: Boolean = true,
    ): GeneratedCsvResult = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val slug = when (range) {
            is PdfExportRange.Monthly -> range.yearMonth.toString()
            is PdfExportRange.Yearly -> range.year.toString()
            PdfExportRange.AllTime -> "all_time"
        }
        val outputFile = File(exportDir, "moodband_data_$slug.csv")
        val content = buildCsvContent(
            entries = entries,
            includeSleep = includeSleep,
            activeIndicators = activeIndicators,
            observerEntries = observerEntries,
            includeObserver = includeObserver,
        )
        outputFile.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outputFile,
        )
        val rowCount = if (includeObserver && observerEntries.isNotEmpty()) {
            (entries.map { it.date } + observerEntries.map { it.date }).toSet().size
        } else {
            entries.size
        }
        GeneratedCsvResult(
            file = outputFile,
            contentUri = uri,
            rowCount = rowCount,
        )
    }

    companion object {
        fun buildCsvContent(
            entries: List<DailyLog>,
            includeSleep: Boolean,
            activeIndicators: List<OrthogonalIndicator> = emptyList(),
            observerEntries: List<ObserverLog> = emptyList(),
            includeObserver: Boolean = true,
        ): String {
            val primaryByDate = entries.associateBy { it.date }
            val observerByDate = if (includeObserver) {
                ObserverLogRepository.selectLatestPerDate(observerEntries)
            } else {
                emptyMap()
            }
            val hasObserver = observerByDate.isNotEmpty()
            val allDates = (primaryByDate.keys + observerByDate.keys).sorted()
            val reportIndicators = OrthogonalIndicator.ordered(
                activeIndicators + entries.flatMap { entry ->
                    entry.indicatorScores.filterValues { it >= 1 }.keys
                },
            )
            val observerIndicators = if (hasObserver) {
                OrthogonalIndicator.ordered(
                    observerByDate.values.flatMap { obs ->
                        obs.indicatorScores.filterValues { it >= 1 }.keys
                    },
                )
            } else {
                emptyList()
            }

            val headers = buildList {
                add("date")
                add("mood_mode")
                add("mood_daily_mean")
                add("baseline_mood")
                add("transient_high")
                add("transient_low")
                add("mood_morning")
                add("mood_afternoon")
                add("mood_evening")
                if (includeSleep) {
                    add("sleep_minutes")
                    add("sleep_source")
                    add("sleep_deep_minutes")
                    add("sleep_rem_minutes")
                    add("sleep_light_minutes")
                    add("sleep_note")
                }
                add("scheduled_doses_taken")
                add("scheduled_doses_total")
                add("prn_dose_events")
                add("medications")
                if (reportIndicators.isNotEmpty()) {
                    add("mixed_state_day")
                    for (indicator in reportIndicators) {
                        add("indicator_${indicator.name.lowercase(Locale.US)}")
                    }
                }
                add("daily_note")
                if (hasObserver) {
                    add("observer_label")
                    add("observer_mood_mode")
                    add("observer_mood_daily_mean")
                    add("observer_baseline_mood")
                    add("observer_transient_high")
                    add("observer_transient_low")
                    add("observer_mood_morning")
                    add("observer_mood_afternoon")
                    add("observer_mood_evening")
                    for (indicator in observerIndicators) {
                        add("observer_indicator_${indicator.name.lowercase(Locale.US)}")
                    }
                    add("observer_note")
                }
            }

            val builder = StringBuilder()
            builder.append(headers.joinToString(",") { escapeCsvField(it) }).append("\r\n")

            for (date in allDates) {
                val entry = primaryByDate[date]
                val observer = observerByDate[date]
                val scheduledLogs = entry?.medicationLogs?.filter { it.doseType == DoseType.SCHEDULED }.orEmpty()
                val scheduledTaken = scheduledLogs.count { it.taken }
                val scheduledTotal = scheduledLogs.size
                val prnEvents = entry?.medicationLogs
                    ?.filter { it.doseType == DoseType.PRN }
                    ?.sumOf { it.prnDoseCount } ?: 0
                val medicationsSnapshot = entry?.medicationLogs?.joinToString("; ") { med ->
                    val doseStr = formatDose(med.totalDose, med.unitSnapshot)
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
                }.orEmpty()

                val entryIsThreePeriod = entry?.moodMode == MoodLoggingMode.THREE_PERIOD
                val obsIsThreePeriod = observer?.moodMode == MoodLoggingMode.THREE_PERIOD
                val row = buildList {
                    add(date.toString())
                    add(entry?.moodMode?.name.orEmpty())
                    add(MoodPeriodFormatting.formatMeanForCsv(entry?.dailyMoodMean))
                    add(if (entry != null && !entryIsThreePeriod) entry.baselineMood?.toString() ?: "" else "")
                    add(if (entry != null && !entryIsThreePeriod) entry.transientHigh?.toString() ?: "" else "")
                    add(if (entry != null && !entryIsThreePeriod) entry.transientLow?.toString() ?: "" else "")
                    add(if (entry != null && entryIsThreePeriod) entry.morningMood?.toString() ?: "" else "")
                    add(if (entry != null && entryIsThreePeriod) entry.afternoonMood?.toString() ?: "" else "")
                    add(if (entry != null && entryIsThreePeriod) entry.eveningMood?.toString() ?: "" else "")
                    if (includeSleep) {
                        add(entry?.sleepMinutes?.toString() ?: "")
                        add(
                            if (entry != null && (entry.sleepMinutes != null || entry.sleepSource != SleepSource.NONE)) {
                                entry.sleepSource.name
                            } else {
                                ""
                            },
                        )
                        add(entry?.sleepDeepMinutes?.toString() ?: "")
                        add(entry?.sleepRemMinutes?.toString() ?: "")
                        add(entry?.sleepLightMinutes?.toString() ?: "")
                        add(entry?.sleepNote.orEmpty())
                    }
                    add(if (entry != null) scheduledTaken.toString() else "")
                    add(if (entry != null) scheduledTotal.toString() else "")
                    add(if (entry != null) prnEvents.toString() else "")
                    add(medicationsSnapshot)
                    if (reportIndicators.isNotEmpty()) {
                        add(
                            if (entry != null) {
                                OrthogonalIndicator.isMixedStateDay(entry.indicatorScores).toString()
                            } else {
                                ""
                            },
                        )
                        for (indicator in reportIndicators) {
                            add(
                                if (entry != null) {
                                    (entry.indicatorScores[indicator] ?: 0).toString()
                                } else {
                                    ""
                                },
                            )
                        }
                    }
                    add(entry?.dailyNote.orEmpty())
                    if (hasObserver) {
                        add(observer?.resolvedLabel.orEmpty())
                        add(observer?.moodMode?.name.orEmpty())
                        add(MoodPeriodFormatting.formatMeanForCsv(observer?.dailyMoodMean))
                        add(if (observer != null && !obsIsThreePeriod) observer.baselineMood?.toString() ?: "" else "")
                        add(if (observer != null && !obsIsThreePeriod) observer.transientHigh?.toString() ?: "" else "")
                        add(if (observer != null && !obsIsThreePeriod) observer.transientLow?.toString() ?: "" else "")
                        add(if (observer != null && obsIsThreePeriod) observer.morningMood?.toString() ?: "" else "")
                        add(if (observer != null && obsIsThreePeriod) observer.afternoonMood?.toString() ?: "" else "")
                        add(if (observer != null && obsIsThreePeriod) observer.eveningMood?.toString() ?: "" else "")
                        for (indicator in observerIndicators) {
                            add(
                                if (observer != null) {
                                    (observer.indicatorScores[indicator] ?: 0).toString()
                                } else {
                                    ""
                                },
                            )
                        }
                        add(observer?.note.orEmpty())
                    }
                }

                builder.append(row.joinToString(",") { escapeCsvField(it) }).append("\r\n")
            }

            return builder.toString()
        }

        internal fun escapeCsvField(value: String): String {
            return if (value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')) {
                "\"${value.replace("\"", "\"\"")}\""
            } else {
                value
            }
        }

        private fun formatDose(dose: Double, unit: String): String {
            val num = if (dose % 1.0 == 0.0) {
                dose.toInt().toString()
            } else {
                String.format(Locale.US, "%.2f", dose).trimEnd('0').trimEnd('.')
            }
            return if (unit.isBlank()) num else "$num $unit"
        }
    }
}
