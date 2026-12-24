package ca.bralten.moodband.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.PdfExportRange
import ca.bralten.moodband.domain.model.SleepSource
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
        )
        outputFile.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outputFile,
        )
        GeneratedCsvResult(
            file = outputFile,
            contentUri = uri,
            rowCount = entries.size,
        )
    }

    companion object {
        fun buildCsvContent(
            entries: List<DailyLog>,
            includeSleep: Boolean,
            activeIndicators: List<OrthogonalIndicator> = emptyList(),
        ): String {
            val sortedEntries = entries.sortedBy { it.date }
            val reportIndicators = OrthogonalIndicator.ordered(
                activeIndicators + sortedEntries.flatMap { entry ->
                    entry.indicatorScores.filterValues { it >= 1 }.keys
                },
            )

            val headers = buildList {
                add("date")
                add("baseline_mood")
                add("transient_high")
                add("transient_low")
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
            }

            val builder = StringBuilder()
            builder.append(headers.joinToString(",") { escapeCsvField(it) }).append("\r\n")

            for (entry in sortedEntries) {
                val scheduledLogs = entry.medicationLogs.filter { it.doseType == DoseType.SCHEDULED }
                val scheduledTaken = scheduledLogs.count { it.taken }
                val scheduledTotal = scheduledLogs.size
                val prnEvents = entry.medicationLogs
                    .filter { it.doseType == DoseType.PRN }
                    .sumOf { it.prnDoseCount }
                val medicationsSnapshot = entry.medicationLogs.joinToString("; ") { med ->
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
                }

                val row = buildList {
                    add(entry.date.toString())
                    add(entry.baselineMood?.toString() ?: "")
                    add(entry.transientHigh?.toString() ?: "")
                    add(entry.transientLow?.toString() ?: "")
                    if (includeSleep) {
                        add(entry.sleepMinutes?.toString() ?: "")
                        add(
                            if (entry.sleepMinutes != null || entry.sleepSource != SleepSource.NONE) {
                                entry.sleepSource.name
                            } else {
                                ""
                            },
                        )
                        add(entry.sleepDeepMinutes?.toString() ?: "")
                        add(entry.sleepRemMinutes?.toString() ?: "")
                        add(entry.sleepLightMinutes?.toString() ?: "")
                        add(entry.sleepNote)
                    }
                    add(scheduledTaken.toString())
                    add(scheduledTotal.toString())
                    add(prnEvents.toString())
                    add(medicationsSnapshot)
                    if (reportIndicators.isNotEmpty()) {
                        add(OrthogonalIndicator.isMixedStateDay(entry.indicatorScores).toString())
                        for (indicator in reportIndicators) {
                            add((entry.indicatorScores[indicator] ?: 0).toString())
                        }
                    }
                    add(entry.dailyNote)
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
