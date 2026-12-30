package ca.bralten.moodband.export

import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DailyMedicationLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.SleepSource
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvReportGeneratorTest {

    @Test
    fun emptyEntriesProduceHeaderOnlyWithSleep() {
        val csv = CsvReportGenerator.buildCsvContent(
            entries = emptyList(),
            includeSleep = true,
            activeIndicators = emptyList(),
        )
        assertEquals(
            "date,mood_mode,mood_daily_mean,baseline_mood,transient_high,transient_low,mood_morning,mood_afternoon,mood_evening,sleep_minutes,sleep_source,sleep_deep_minutes,sleep_rem_minutes,sleep_light_minutes,sleep_note,scheduled_doses_taken,scheduled_doses_total,prn_dose_events,medications,daily_note\r\n",
            csv,
        )
    }

    @Test
    fun emptyEntriesProduceHeaderOnlyWithoutSleep() {
        val csv = CsvReportGenerator.buildCsvContent(
            entries = emptyList(),
            includeSleep = false,
            activeIndicators = emptyList(),
        )
        assertEquals(
            "date,mood_mode,mood_daily_mean,baseline_mood,transient_high,transient_low,mood_morning,mood_afternoon,mood_evening,scheduled_doses_taken,scheduled_doses_total,prn_dose_events,medications,daily_note\r\n",
            csv,
        )
    }

    @Test
    fun entriesAreSortedAscendingByDate() {
        val later = DailyLog(
            date = LocalDate.of(2026, 5, 10),
            baselineMood = 60,
            transientHigh = null,
            transientLow = null,
            dailyNote = "later",
            sleepMinutes = null,
            sleepSource = SleepSource.NONE,
            sleepNote = "",
        )
        val earlier = DailyLog(
            date = LocalDate.of(2026, 5, 2),
            baselineMood = 50,
            transientHigh = null,
            transientLow = null,
            dailyNote = "earlier",
            sleepMinutes = null,
            sleepSource = SleepSource.NONE,
            sleepNote = "",
        )

        val rows = parseCsvRows(
            CsvReportGenerator.buildCsvContent(
                entries = listOf(later, earlier),
                includeSleep = false,
            ),
        )
        assertEquals(3, rows.size)
        assertEquals("2026-05-02", rows[1][0])
        assertEquals("2026-05-10", rows[2][0])
    }

    @Test
    fun fullDayRowIncludesMoodSleepMedsIndicatorsAndMixedState() {
        val date = LocalDate.of(2026, 10, 15)
        val entry = DailyLog(
            date = date,
            baselineMood = 55,
            transientHigh = 72,
            transientLow = 40,
            dailyNote = "Steady morning, busy afternoon",
            sleepMinutes = 435,
            sleepSource = SleepSource.HEALTH_CONNECT,
            sleepNote = "Woke once briefly",
            sleepDeepMinutes = 85,
            sleepRemMinutes = 95,
            sleepLightMinutes = 255,
            medicationLogs = listOf(
                DailyMedicationLog(
                    entryDate = date,
                    masterMedicationId = 1L,
                    medicationNameSnapshot = "Lithium",
                    unitSnapshot = "mg",
                    doseType = DoseType.SCHEDULED,
                    taken = true,
                    totalDose = 900.0,
                    prnDoseCount = 0,
                    timingNote = "BID",
                ),
                DailyMedicationLog(
                    entryDate = date,
                    masterMedicationId = 2L,
                    medicationNameSnapshot = "Lamotrigine",
                    unitSnapshot = "mg",
                    doseType = DoseType.SCHEDULED,
                    taken = false,
                    totalDose = 12.5,
                    prnDoseCount = 0,
                    timingNote = "missed AM",
                ),
                DailyMedicationLog(
                    entryDate = date,
                    masterMedicationId = 3L,
                    medicationNameSnapshot = "Quetiapine",
                    unitSnapshot = "mg",
                    doseType = DoseType.PRN,
                    taken = true,
                    totalDose = 25.0,
                    prnDoseCount = 2,
                    timingNote = "sleep",
                ),
            ),
            indicatorScores = mapOf(
                OrthogonalIndicator.RACING_CROWDED_THOUGHTS to 2, // UPWARD >= 2
                OrthogonalIndicator.ANXIETY to 2, // DOWNWARD >= 2 (historical, not in activeIndicators)
            ),
        )

        val csv = CsvReportGenerator.buildCsvContent(
            entries = listOf(entry),
            includeSleep = true,
            activeIndicators = listOf(
                OrthogonalIndicator.RACING_CROWDED_THOUGHTS,
                OrthogonalIndicator.PHYSICAL_FATIGUE,
            ),
        )
        val rows = parseCsvRows(csv)
        assertEquals(2, rows.size)
        val header = rows[0]
        val values = rows[1]
        assertEquals(header.size, values.size)
        val byCol = header.zip(values).toMap()

        assertEquals("2026-10-15", byCol["date"])
        assertEquals("FULL_DAY", byCol["mood_mode"])
        assertEquals("55", byCol["mood_daily_mean"])
        assertEquals("55", byCol["baseline_mood"])
        assertEquals("72", byCol["transient_high"])
        assertEquals("40", byCol["transient_low"])
        assertEquals("", byCol["mood_morning"])
        assertEquals("", byCol["mood_afternoon"])
        assertEquals("", byCol["mood_evening"])
        assertEquals("435", byCol["sleep_minutes"])
        assertEquals("HEALTH_CONNECT", byCol["sleep_source"])
        assertEquals("85", byCol["sleep_deep_minutes"])
        assertEquals("95", byCol["sleep_rem_minutes"])
        assertEquals("255", byCol["sleep_light_minutes"])
        assertEquals("Woke once briefly", byCol["sleep_note"])
        assertEquals("1", byCol["scheduled_doses_taken"])
        assertEquals("2", byCol["scheduled_doses_total"])
        assertEquals("2", byCol["prn_dose_events"])
        assertEquals(
            "Lithium: 900 mg [BID]; Lamotrigine: Skipped (12.5 mg) [missed AM]; Quetiapine PRN: 25 mg (2x) [sleep]",
            byCol["medications"],
        )
        assertEquals("true", byCol["mixed_state_day"])
        assertEquals("2", byCol["indicator_racing_crowded_thoughts"])
        assertEquals("2", byCol["indicator_anxiety"])
        assertEquals("0", byCol["indicator_physical_fatigue"])
        assertEquals("Steady morning, busy afternoon", byCol["daily_note"])
    }

    @Test
    fun includeSleepFalseOmitsAllSleepColumns() {
        val entry = DailyLog(
            date = LocalDate.of(2026, 6, 1),
            baselineMood = 50,
            transientHigh = null,
            transientLow = null,
            dailyNote = "ok",
            sleepMinutes = 420,
            sleepSource = SleepSource.MANUAL,
            sleepNote = "hidden",
            sleepDeepMinutes = 60,
            sleepRemMinutes = 90,
            sleepLightMinutes = 270,
        )
        val rows = parseCsvRows(
            CsvReportGenerator.buildCsvContent(entries = listOf(entry), includeSleep = false),
        )
        val header = rows[0]
        assertFalse(header.any { it.startsWith("sleep_") })
        assertEquals("ok", rows[1].last())
    }

    @Test
    fun rfc4180EscapingHandlesCommasQuotesAndNewlines() {
        val date = LocalDate.of(2026, 7, 4)
        val entry = DailyLog(
            date = date,
            baselineMood = 48,
            transientHigh = null,
            transientLow = null,
            dailyNote = "Line 1, with \"quotes\"\nLine 2\r\nLine 3",
            sleepMinutes = 400,
            sleepSource = SleepSource.MANUAL,
            sleepNote = "Restless, \"vivid\" dreams\nWoke early",
            medicationLogs = listOf(
                DailyMedicationLog(
                    entryDate = date,
                    masterMedicationId = 1L,
                    medicationNameSnapshot = "Med A",
                    unitSnapshot = "mg",
                    doseType = DoseType.SCHEDULED,
                    taken = true,
                    totalDose = 10.0,
                    prnDoseCount = 0,
                    timingNote = "with food, \"AM\"",
                ),
            ),
        )

        val csv = CsvReportGenerator.buildCsvContent(entries = listOf(entry), includeSleep = true)
        assertTrue(csv.endsWith("\r\n"))

        val rows = parseCsvRows(csv)
        assertEquals(2, rows.size)
        val byCol = rows[0].zip(rows[1]).toMap()
        assertEquals("Line 1, with \"quotes\"\nLine 2\r\nLine 3", byCol["daily_note"])
        assertEquals("Restless, \"vivid\" dreams\nWoke early", byCol["sleep_note"])
        assertEquals("Med A: 10 mg [with food, \"AM\"]", byCol["medications"])
    }

    @Test
    fun includeObserverTrueAddsObserverColumnsAndObserverOnlyRows() {
        val d1 = LocalDate.of(2026, 12, 1)
        val d2 = LocalDate.of(2026, 12, 2) // observer-only
        val primary = listOf(
            DailyLog(
                date = d1,
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                dailyNote = "Felt fine",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
            ),
        )
        val observer = listOf(
            ObserverLog(
                date = d1,
                subjectId = "s1",
                observerId = "o1",
                observerLabel = "Partner",
                baselineMood = 66,
                transientHigh = 74,
                transientLow = null,
                note = "Seemed edgy after lunch",
                indicatorScores = mapOf(OrthogonalIndicator.IRRITABILITY to 2),
                unknownIndicatorScores = mapOf("future_ind" to 3),
            ),
            ObserverLog(
                date = d2,
                subjectId = "s1",
                observerId = "o1",
                observerLabel = "Partner",
                baselineMood = 60,
                transientHigh = null,
                transientLow = null,
                note = "Observer only day",
            ),
        )

        val csvIncluded = CsvReportGenerator.buildCsvContent(
            entries = primary,
            includeSleep = false,
            observerEntries = observer,
            includeObserver = true,
        )
        val rows = parseCsvRows(csvIncluded)
        assertEquals(3, rows.size)
        val header = rows[0]
        val row1 = header.zip(rows[1]).toMap()
        val row2 = header.zip(rows[2]).toMap()

        assertEquals("2026-12-01", row1["date"])
        assertEquals("50", row1["baseline_mood"])
        assertEquals("Partner", row1["observer_label"])
        assertEquals("66", row1["observer_baseline_mood"])
        assertEquals("74", row1["observer_transient_high"])
        assertEquals("2", row1["observer_indicator_irritability"])
        assertEquals("Seemed edgy after lunch", row1["observer_note"])

        assertEquals("2026-12-02", row2["date"])
        assertEquals("", row2["baseline_mood"])
        assertEquals("60", row2["observer_baseline_mood"])
        assertEquals("0", row2["observer_indicator_irritability"])
        assertEquals("Observer only day", row2["observer_note"])

        // When includeObserver = false, output is Primary-only with no observer columns or observer-only rows
        val csvExcluded = CsvReportGenerator.buildCsvContent(
            entries = primary,
            includeSleep = false,
            observerEntries = observer,
            includeObserver = false,
        )
        val excludedRows = parseCsvRows(csvExcluded)
        assertEquals(2, excludedRows.size)
        assertFalse(excludedRows[0].any { it.startsWith("observer_") })
    }

    @Test
    fun threePeriodRowsPopulateMeanAndSlotsWhileLeavingBaselineBlank() {
        val d = LocalDate.of(2026, 12, 20)
        val primary = listOf(
            DailyLog(
                date = d,
                baselineMood = null,
                transientHigh = null,
                transientLow = null,
                dailyNote = "Diurnal shift",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                moodMode = MoodLoggingMode.THREE_PERIOD,
                morningMood = 40,
                afternoonMood = 50,
                eveningMood = 55,
            ),
        )
        val observer = listOf(
            ObserverLog(
                date = d,
                subjectId = "s1",
                observerId = "o1",
                observerLabel = "Partner",
                baselineMood = null,
                transientHigh = null,
                transientLow = null,
                moodMode = MoodLoggingMode.THREE_PERIOD,
                morningMood = 45,
                afternoonMood = null,
                eveningMood = 60,
            ),
        )

        val rows = parseCsvRows(
            CsvReportGenerator.buildCsvContent(
                entries = primary,
                includeSleep = false,
                observerEntries = observer,
                includeObserver = true,
            ),
        )
        val byCol = rows[0].zip(rows[1]).toMap()
        assertEquals("THREE_PERIOD", byCol["mood_mode"])
        assertEquals("48.33", byCol["mood_daily_mean"])
        assertEquals("", byCol["baseline_mood"])
        assertEquals("", byCol["transient_high"])
        assertEquals("", byCol["transient_low"])
        assertEquals("40", byCol["mood_morning"])
        assertEquals("50", byCol["mood_afternoon"])
        assertEquals("55", byCol["mood_evening"])

        assertEquals("THREE_PERIOD", byCol["observer_mood_mode"])
        assertEquals("52.5", byCol["observer_mood_daily_mean"])
        assertEquals("", byCol["observer_baseline_mood"])
        assertEquals("45", byCol["observer_mood_morning"])
        assertEquals("", byCol["observer_mood_afternoon"])
        assertEquals("60", byCol["observer_mood_evening"])
    }

    private fun parseCsvRows(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < csv.length) {
            val ch = csv[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < csv.length && csv[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < csv.length && csv[i + 1] == '\n') {
                            i++
                        }
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }
        return rows
    }
}
