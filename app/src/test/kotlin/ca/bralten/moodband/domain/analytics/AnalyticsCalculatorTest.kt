package ca.bralten.moodband.domain.analytics

import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DailyMedicationLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.OrthogonalIndicator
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

    @Test
    fun `summarize and toChartPoints aggregate orthogonal indicator incidences and filter zero scores`() {
        val d1 = LocalDate.of(2026, 11, 1)
        val d2 = LocalDate.of(2026, 11, 2)
        val d3 = LocalDate.of(2026, 11, 3)
        val entries = listOf(
            DailyLog(
                date = d1,
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                indicatorScores = mapOf(
                    OrthogonalIndicator.TRAPPED_PANICKED to 2,
                    OrthogonalIndicator.SPIRALING_RUMINATION to 1,
                    OrthogonalIndicator.ANXIETY to 0,
                ),
            ),
            DailyLog(
                date = d2,
                baselineMood = 52,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                indicatorScores = mapOf(
                    OrthogonalIndicator.TRAPPED_PANICKED to 3,
                ),
            ),
            DailyLog(
                date = d3,
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                indicatorScores = emptyMap(),
            ),
        )

        val summary = AnalyticsCalculator.summarize(entries)
        assertEquals(2, summary.daysWithAnyIndicator)
        assertEquals(2, summary.indicatorIncidences.size)
        assertNull(summary.indicatorIncidences[OrthogonalIndicator.ANXIETY])

        val trapped = summary.indicatorIncidences[OrthogonalIndicator.TRAPPED_PANICKED]!!
        assertEquals(2, trapped.daysPresent)
        assertEquals(2, trapped.moderateOrSevereDays)
        assertEquals(1, trapped.severeDays)
        assertEquals(3, trapped.maxSeverity)
        assertEquals(2.5, trapped.meanSeverityWhenPresent, 0.01)

        val spiraling = summary.indicatorIncidences[OrthogonalIndicator.SPIRALING_RUMINATION]!!
        assertEquals(1, spiraling.daysPresent)
        assertEquals(0, spiraling.moderateOrSevereDays)
        assertEquals(0, spiraling.severeDays)
        assertEquals(1, spiraling.maxSeverity)
        assertEquals(1.0, spiraling.meanSeverityWhenPresent, 0.01)

        val chartPoints = AnalyticsCalculator.toChartPoints(entries)
        assertEquals(
            mapOf(
                OrthogonalIndicator.TRAPPED_PANICKED to 2,
                OrthogonalIndicator.SPIRALING_RUMINATION to 1,
            ),
            chartPoints[0].indicatorScores,
        )
        assertEquals(mapOf(OrthogonalIndicator.TRAPPED_PANICKED to 3), chartPoints[1].indicatorScores)
        assertEquals(emptyMap<OrthogonalIndicator, Int>(), chartPoints[2].indicatorScores)
    }

    @Test
    fun `summarize tracks upward, downward, and mixed-state indicator days`() {
        val d1 = LocalDate.of(2026, 11, 10)
        val d2 = LocalDate.of(2026, 11, 11)
        val d3 = LocalDate.of(2026, 11, 12)
        val entries = listOf(
            // Pure upward
            DailyLog(
                date = d1,
                baselineMood = 62,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                indicatorScores = mapOf(
                    OrthogonalIndicator.RACING_CROWDED_THOUGHTS to 2,
                    OrthogonalIndicator.DECREASED_NEED_FOR_SLEEP to 2,
                ),
            ),
            // Mixed state (upward >=2 and downward >=2)
            DailyLog(
                date = d2,
                baselineMood = 52,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                indicatorScores = mapOf(
                    OrthogonalIndicator.RACING_CROWDED_THOUGHTS to 2,
                    OrthogonalIndicator.IMPULSIVITY to 2,
                    OrthogonalIndicator.TRAPPED_PANICKED to 3,
                    OrthogonalIndicator.IRRITABILITY to 2,
                ),
            ),
            // Mild upward + severe downward -> not mixed at default minSeverity = 2
            DailyLog(
                date = d3,
                baselineMood = 48,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                indicatorScores = mapOf(
                    OrthogonalIndicator.HYPERFOCUS_TUNNEL_VISION to 1,
                    OrthogonalIndicator.DISTRESS to 3,
                ),
            ),
        )

        val summary = AnalyticsCalculator.summarize(entries)
        assertEquals(3, summary.daysWithAnyIndicator)
        assertEquals(3, summary.daysWithUpwardIndicator)
        assertEquals(2, summary.daysWithDownwardIndicator)
        assertEquals(1, summary.mixedStateIndicatorDays)
    }

    @Test
    fun `summarize and toChartPoints aggregate sleep stage averages across mixed HC and manual days`() {
        val d1 = LocalDate.of(2026, 11, 1)
        val d2 = LocalDate.of(2026, 11, 2)
        val d3 = LocalDate.of(2026, 11, 3)
        val entries = listOf(
            DailyLog(
                date = d1,
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = 420,
                sleepSource = SleepSource.HEALTH_CONNECT,
                sleepNote = "",
                sleepRemMinutes = 90,
                sleepLightMinutes = 240,
                sleepDeepMinutes = 90,
            ),
            DailyLog(
                date = d2,
                baselineMood = 55,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = 360,
                sleepSource = SleepSource.HEALTH_CONNECT,
                sleepNote = "",
                sleepRemMinutes = 60,
                sleepLightMinutes = 300,
                sleepDeepMinutes = 0,
            ),
            DailyLog(
                date = d3,
                baselineMood = 52,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = 480,
                sleepSource = SleepSource.MANUAL,
                sleepNote = "",
            ),
        )

        val summary = AnalyticsCalculator.summarize(entries)
        assertEquals(3, summary.loggedSleepDays)
        assertEquals(420.0, summary.averageSleepMinutes!!, 0.01)
        assertEquals(2, summary.loggedSleepStagesDays)
        assertEquals(75.0, summary.averageSleepRemMinutes!!, 0.01)
        assertEquals(270.0, summary.averageSleepLightMinutes!!, 0.01)
        assertEquals(45.0, summary.averageSleepDeepMinutes!!, 0.01)

        val chartPoints = AnalyticsCalculator.toChartPoints(entries)
        assertEquals(90, chartPoints[0].sleepRemMinutes)
        assertEquals(240, chartPoints[0].sleepLightMinutes)
        assertEquals(90, chartPoints[0].sleepDeepMinutes)
        assertEquals(0, chartPoints[1].sleepDeepMinutes)
        assertNull(chartPoints[2].sleepRemMinutes)
        assertNull(chartPoints[2].sleepLightMinutes)
        assertNull(chartPoints[2].sleepDeepMinutes)
    }

    @Test
    fun `summarize and toChartPoints unify full day and three period swings and daily means`() {
        val d1 = LocalDate.of(2026, 12, 1)
        val d2 = LocalDate.of(2026, 12, 2)
        val entries = listOf(
            DailyLog(
                date = d1,
                baselineMood = 50,
                transientHigh = 65,
                transientLow = 45,
                dailyNote = "Full day with swings",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
            ),
            DailyLog(
                date = d2,
                baselineMood = null,
                transientHigh = null,
                transientLow = null,
                dailyNote = "Three period day",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                moodMode = MoodLoggingMode.THREE_PERIOD,
                morningMood = 40,
                afternoonMood = 50,
                eveningMood = 60,
            ),
        )

        val summary = AnalyticsCalculator.summarize(entries)
        assertEquals(2, summary.loggedMoodDays)
        assertEquals(50.0, summary.meanBaselineMood!!, 0.01)
        assertEquals(65, summary.highestMoodScore)
        assertEquals(40, summary.lowestMoodScore)
        assertEquals(2, summary.daysWithTransients)
        assertEquals(100.0, summary.transientFrequencyPercent!!, 0.01)
        // d1 swing = 20, d2 swing = 60 - 40 = 20
        assertEquals(20.0, summary.meanTransientAmplitude!!, 0.01)

        val points = AnalyticsCalculator.toChartPoints(entries)
        assertEquals(MoodLoggingMode.FULL_DAY, points[0].moodMode)
        assertEquals(50.0, points[0].dailyMoodMean!!, 0.01)
        assertEquals(MoodLoggingMode.THREE_PERIOD, points[1].moodMode)
        assertEquals(50.0, points[1].dailyMoodMean!!, 0.01)
        assertEquals(40, points[1].dailyMoodMin)
        assertEquals(60, points[1].dailyMoodMax)
        assertEquals(40, points[1].morningMood)
        assertEquals(50, points[1].afternoonMood)
        assertEquals(60, points[1].eveningMood)
    }
}
