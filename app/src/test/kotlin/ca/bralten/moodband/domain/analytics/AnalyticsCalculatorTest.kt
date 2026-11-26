package ca.bralten.moodband.domain.analytics

import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DailyMedicationLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.SleepSource
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnalyticsCalculatorTest {
    @Test
    fun `summarize handles empty entries cleanly`() {
        val summary = AnalyticsCalculator.summarize(emptyList())
        assertEquals(0, summary.totalLoggedDays)
        assertNull(summary.meanBaselineMood)
        assertNull(summary.averageSleepMinutes)
        assertNull(summary.adherencePercent)
        assertEquals(0, summary.prnTotalEvents)
    }

    @Test
    fun `summarize computes mood extremes, transient amplitude, sleep, adherence, and PRN counts`() {
        val d1 = LocalDate.of(2026, 11, 1)
        val d2 = LocalDate.of(2026, 11, 2)
        val entries = listOf(
            DailyLog(
                date = d1,
                baselineMood = 50,
                transientHigh = 70,
                transientLow = 40,
                dailyNote = "Swings",
                sleepMinutes = 420,
                sleepSource = SleepSource.MANUAL,
                sleepNote = "",
                medicationLogs = listOf(
                    DailyMedicationLog(
                        entryDate = d1,
                        masterMedicationId = 1L,
                        medicationNameSnapshot = "Lithium",
                        unitSnapshot = "mg",
                        doseType = DoseType.SCHEDULED,
                        taken = true,
                        totalDose = 900.0,
                        prnDoseCount = 0,
                        timingNote = "",
                    ),
                    DailyMedicationLog(
                        entryDate = d1,
                        masterMedicationId = 2L,
                        medicationNameSnapshot = "Quetiapine",
                        unitSnapshot = "mg",
                        doseType = DoseType.PRN,
                        taken = true,
                        totalDose = 50.0,
                        prnDoseCount = 2,
                        timingNote = "",
                    ),
                ),
            ),
            DailyLog(
                date = d2,
                baselineMood = 60,
                transientHigh = null,
                transientLow = null,
                dailyNote = "Steady",
                sleepMinutes = 480,
                sleepSource = SleepSource.MANUAL,
                sleepNote = "",
                medicationLogs = listOf(
                    DailyMedicationLog(
                        entryDate = d2,
                        masterMedicationId = 1L,
                        medicationNameSnapshot = "Lithium",
                        unitSnapshot = "mg",
                        doseType = DoseType.SCHEDULED,
                        taken = false,
                        totalDose = 900.0,
                        prnDoseCount = 0,
                        timingNote = "",
                    ),
                ),
            ),
        )

        val summary = AnalyticsCalculator.summarize(entries)
        assertEquals(2, summary.totalLoggedDays)
        assertEquals(2, summary.loggedMoodDays)
        assertEquals(55.0, summary.meanBaselineMood!!, 0.01)
        assertEquals(70, summary.highestMoodScore)
        assertEquals(40, summary.lowestMoodScore)
        assertEquals(1, summary.daysWithTransients)
        assertEquals(50.0, summary.transientFrequencyPercent!!, 0.01)
        assertEquals(30.0, summary.meanTransientAmplitude!!, 0.01)
        assertEquals(450.0, summary.averageSleepMinutes!!, 0.01)
        assertEquals(50.0, summary.adherencePercent!!, 0.01)
        assertEquals(2, summary.prnTotalEvents)
        assertEquals(1, summary.prnDaysCount)
    }
}
