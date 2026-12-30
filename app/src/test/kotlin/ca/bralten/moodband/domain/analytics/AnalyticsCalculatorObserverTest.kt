package ca.bralten.moodband.domain.analytics

import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.IndicatorRowMode
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.SleepSource
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsCalculatorObserverTest {

    @Test
    fun selectLatestPerDatePicksNewestUpdatedAtAcrossObserverIds() {
        val date = LocalDate.of(2026, 12, 10)
        val older = ObserverLog(
            date = date,
            subjectId = "s1",
            observerId = "obs-pass",
            observerLabel = "Pass",
            baselineMood = 50,
            transientHigh = null,
            transientLow = null,
            updatedAtEpochMillis = 1_000L,
        )
        val newer = ObserverLog(
            date = date,
            subjectId = "s1",
            observerId = "obs-standalone",
            observerLabel = "Standalone",
            baselineMood = 68,
            transientHigh = null,
            transientLow = null,
            updatedAtEpochMillis = 2_000L,
        )

        val selected = ObserverLogRepository.selectLatestPerDate(listOf(older, newer))
        assertEquals(1, selected.size)
        assertEquals("obs-standalone", selected[date]?.observerId)
        assertEquals(68, selected[date]?.baselineMood)
    }

    @Test
    fun toChartPointsUnionsPrimaryAndObserverOnlyDays() {
        val day1 = LocalDate.of(2026, 12, 1)
        val day2 = LocalDate.of(2026, 12, 2)
        val primary = listOf(
            DailyLog(
                date = day1,
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = 420,
                sleepSource = SleepSource.MANUAL,
                sleepNote = "",
            ),
        )
        val observer = listOf(
            ObserverLog(
                date = day2,
                subjectId = "s1",
                observerId = "o1",
                observerLabel = "Partner",
                baselineMood = 64,
                transientHigh = 72,
                transientLow = null,
                indicatorScores = mapOf(OrthogonalIndicator.PRESSURED_SPEECH to 2),
                updatedAtEpochMillis = 100L,
            ),
        )

        val points = AnalyticsCalculator.toChartPoints(primary, observer)
        assertEquals(2, points.size)
        assertEquals(day1, points[0].date)
        assertEquals(50, points[0].baselineMood)
        assertNull(points[0].observerBaselineMood)

        assertEquals(day2, points[1].date)
        assertNull(points[1].baselineMood)
        assertEquals(64, points[1].observerBaselineMood)
        assertEquals(72, points[1].observerTransientHigh)
        assertEquals("Partner", points[1].observerLabel)
        assertEquals(mapOf(OrthogonalIndicator.PRESSURED_SPEECH to 2), points[1].observerIndicatorScores)
    }

    @Test
    fun buildIndicatorTrackRowsClassifiesPrimaryBothAndObserverOnly() {
        val d = LocalDate.of(2026, 12, 5)
        val primaryLogs = listOf(
            DailyLog(
                date = d,
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                indicatorScores = mapOf(
                    OrthogonalIndicator.ANXIETY to 2,
                    OrthogonalIndicator.IRRITABILITY to 1,
                ),
            ),
        )
        val observerLogs = listOf(
            ObserverLog(
                date = d,
                subjectId = "s1",
                observerId = "o1",
                baselineMood = 60,
                transientHigh = null,
                transientLow = null,
                indicatorScores = mapOf(
                    OrthogonalIndicator.IRRITABILITY to 3,
                    OrthogonalIndicator.PRESSURED_SPEECH to 2,
                ),
            ),
        )

        val rows = AnalyticsCalculator.buildIndicatorTrackRows(
            primaryEnabled = emptySet(),
            primaryLogs = primaryLogs,
            observerLogs = observerLogs,
            includeObserver = true,
        ).associate { it.indicator to it.mode }

        assertEquals(IndicatorRowMode.PRIMARY_ONLY, rows[OrthogonalIndicator.ANXIETY])
        assertEquals(IndicatorRowMode.BOTH, rows[OrthogonalIndicator.IRRITABILITY])
        assertEquals(IndicatorRowMode.OBSERVER_ONLY, rows[OrthogonalIndicator.PRESSURED_SPEECH])
    }

    @Test
    fun summarizeObserverDivergenceCountsMoodAndIndicatorGaps() {
        val d1 = LocalDate.of(2026, 12, 1)
        val d2 = LocalDate.of(2026, 12, 2)
        val d3 = LocalDate.of(2026, 12, 3) // Observer-only

        val primary = listOf(
            DailyLog(
                date = d1,
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                indicatorScores = mapOf(OrthogonalIndicator.IRRITABILITY to 0),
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
            ),
        )
        val observer = listOf(
            ObserverLog(
                date = d1,
                subjectId = "s1",
                observerId = "o1",
                baselineMood = 65, // gap = 15 (>= 10)
                transientHigh = null,
                transientLow = null,
                indicatorScores = mapOf(OrthogonalIndicator.IRRITABILITY to 2), // gap = 2 (>= 2)
            ),
            ObserverLog(
                date = d2,
                subjectId = "s1",
                observerId = "o1",
                baselineMood = 56, // gap = 4 (< 10)
                transientHigh = null,
                transientLow = null,
                // PRESSURED_SPEECH is NOT enabled by Primary -> should NOT be coerced to 0 gap!
                indicatorScores = mapOf(OrthogonalIndicator.PRESSURED_SPEECH to 3),
            ),
            ObserverLog(
                date = d3,
                subjectId = "s1",
                observerId = "o1",
                baselineMood = 70,
                transientHigh = null,
                transientLow = null,
            ),
        )

        val summary = AnalyticsCalculator.summarizeObserverDivergence(
            entries = primary,
            observerEntries = observer,
            primaryEnabledIndicators = setOf(OrthogonalIndicator.IRRITABILITY),
            observerEnabledIndicators = setOf(OrthogonalIndicator.IRRITABILITY, OrthogonalIndicator.PRESSURED_SPEECH),
        )

        assertEquals(3, summary.observerDays)
        assertEquals(2, summary.pairedMoodDays)
        assertEquals(1, summary.observerOnlyDays)
        assertEquals(1, summary.notableMoodGapDays)
        assertEquals(1, summary.notableIndicatorGapDays)
        assertEquals((-15 + -4) / 2.0, summary.meanSignedDiffSelfMinusObserver!!, 0.001)
    }

    @Test
    fun fromKeyResolvesCaseInsensitivelyAndRejectsUnknown() {
        assertEquals(OrthogonalIndicator.IRRITABILITY, OrthogonalIndicator.fromKey("irritability"))
        assertEquals(OrthogonalIndicator.PRESSURED_SPEECH, OrthogonalIndicator.fromKey(" PRESSURED_SPEECH "))
        assertNull(OrthogonalIndicator.fromKey("future_indicator_v99"))
        assertTrue(OrthogonalIndicator.defaultObserverPreset.contains(OrthogonalIndicator.IRRITABILITY))
    }

    @Test
    fun summarizeObserverDivergenceMatchesPeriodsWhenBothThreePeriodAndFallsBackWhenMixed() {
        val d1 = LocalDate.of(2026, 12, 10) // Both THREE_PERIOD, PM unobserved
        val d2 = LocalDate.of(2026, 12, 11) // Self THREE_PERIOD, Obs FULL_DAY -> fallback to means

        val primary = listOf(
            DailyLog(
                date = d1,
                baselineMood = null,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                moodMode = MoodLoggingMode.THREE_PERIOD,
                morningMood = 40,
                afternoonMood = 50,
                eveningMood = 60,
            ),
            DailyLog(
                date = d2,
                baselineMood = null,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                moodMode = MoodLoggingMode.THREE_PERIOD,
                morningMood = 50,
                afternoonMood = null,
                eveningMood = 70, // mean = 60
            ),
        )
        val observer = listOf(
            ObserverLog(
                date = d1,
                subjectId = "s1",
                observerId = "o1",
                baselineMood = null,
                transientHigh = null,
                transientLow = null,
                moodMode = MoodLoggingMode.THREE_PERIOD,
                morningMood = 55, // diff = -15
                afternoonMood = null, // Not Observed
                eveningMood = 70, // diff = -10  => matched avg = -12.5 (>=10 gap)
            ),
            ObserverLog(
                date = d2,
                subjectId = "s1",
                observerId = "o1",
                baselineMood = 64, // mean fallback diff = 60 - 64 = -4 (<10 gap)
                transientHigh = null,
                transientLow = null,
            ),
        )

        val summary = AnalyticsCalculator.summarizeObserverDivergence(primary, observer)
        assertEquals(2, summary.observerDays)
        assertEquals(2, summary.pairedMoodDays)
        assertEquals(1, summary.notableMoodGapDays)
        assertEquals((-12.5 + -4.0) / 2.0, summary.meanSignedDiffSelfMinusObserver!!, 0.001)
    }
}
