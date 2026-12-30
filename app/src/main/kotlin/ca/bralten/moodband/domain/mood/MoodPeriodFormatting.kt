package ca.bralten.moodband.domain.mood

import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.ThreePeriodReminderMode
import java.util.Locale

object MoodPeriodFormatting {
    const val EMPTY_SLOT = "—"

    fun formatThreePeriodSummary(
        morning: Int?,
        afternoon: Int?,
        evening: Int?,
        separator: String = " | ",
    ): String {
        val am = morning?.toString() ?: EMPTY_SLOT
        val pm = afternoon?.toString() ?: EMPTY_SLOT
        val eve = evening?.toString() ?: EMPTY_SLOT
        return "AM: $am${separator}PM: $pm${separator}EVE: $eve"
    }

    fun formatMeanCompact(mean: Double?, locale: Locale = Locale.US): String {
        if (mean == null) return EMPTY_SLOT
        return if (mean % 1.0 == 0.0) {
            mean.toInt().toString()
        } else {
            String.format(locale, "%.1f", mean)
        }
    }

    fun formatMeanForCsv(mean: Double?): String {
        if (mean == null) return ""
        return if (mean % 1.0 == 0.0) {
            mean.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", mean).trimEnd('0').trimEnd('.')
        }
    }

    fun computeDailyMean(
        mode: MoodLoggingMode,
        baseline: Int?,
        morning: Int?,
        afternoon: Int?,
        evening: Int?,
    ): Double? = when (mode) {
        MoodLoggingMode.FULL_DAY -> baseline?.toDouble()
        MoodLoggingMode.THREE_PERIOD -> listOfNotNull(morning, afternoon, evening)
            .takeIf { it.isNotEmpty() }
            ?.average()
    }

    fun computeDailyMin(
        mode: MoodLoggingMode,
        baseline: Int?,
        transientLow: Int?,
        morning: Int?,
        afternoon: Int?,
        evening: Int?,
    ): Int? = when (mode) {
        MoodLoggingMode.FULL_DAY -> listOfNotNull(baseline, transientLow).minOrNull()
        MoodLoggingMode.THREE_PERIOD -> listOfNotNull(morning, afternoon, evening).minOrNull()
    }

    fun computeDailyMax(
        mode: MoodLoggingMode,
        baseline: Int?,
        transientHigh: Int?,
        morning: Int?,
        afternoon: Int?,
        evening: Int?,
    ): Int? = when (mode) {
        MoodLoggingMode.FULL_DAY -> listOfNotNull(baseline, transientHigh).maxOrNull()
        MoodLoggingMode.THREE_PERIOD -> listOfNotNull(morning, afternoon, evening).maxOrNull()
    }

    fun computeSelfMinusObserverDiff(
        self: DailyLog,
        obs: ObserverLog,
    ): Double? = computeSelfMinusObserverDiff(
        selfMode = self.moodMode,
        selfBaseline = self.baselineMood,
        selfMorning = self.morningMood,
        selfAfternoon = self.afternoonMood,
        selfEvening = self.eveningMood,
        obsMode = obs.moodMode,
        obsBaseline = obs.baselineMood,
        obsMorning = obs.morningMood,
        obsAfternoon = obs.afternoonMood,
        obsEvening = obs.eveningMood,
    )

    fun computeSelfMinusObserverDiff(
        selfMode: MoodLoggingMode,
        selfBaseline: Int?,
        selfMorning: Int?,
        selfAfternoon: Int?,
        selfEvening: Int?,
        obsMode: MoodLoggingMode,
        obsBaseline: Int?,
        obsMorning: Int?,
        obsAfternoon: Int?,
        obsEvening: Int?,
    ): Double? {
        if (selfMode == MoodLoggingMode.THREE_PERIOD && obsMode == MoodLoggingMode.THREE_PERIOD) {
            val matchedDiffs = buildList {
                if (selfMorning != null && obsMorning != null) add(selfMorning - obsMorning)
                if (selfAfternoon != null && obsAfternoon != null) add(selfAfternoon - obsAfternoon)
                if (selfEvening != null && obsEvening != null) add(selfEvening - obsEvening)
            }
            if (matchedDiffs.isNotEmpty()) {
                return matchedDiffs.average()
            }
        }
        val selfMean = computeDailyMean(selfMode, selfBaseline, selfMorning, selfAfternoon, selfEvening)
        val obsMean = computeDailyMean(obsMode, obsBaseline, obsMorning, obsAfternoon, obsEvening)
        return if (selfMean != null && obsMean != null) selfMean - obsMean else null
    }

    fun isDayMoodComplete(
        mode: MoodLoggingMode,
        baseline: Int?,
        morning: Int?,
        afternoon: Int?,
        evening: Int?,
        threePeriodRule: ThreePeriodReminderMode,
    ): Boolean = when (mode) {
        MoodLoggingMode.FULL_DAY -> baseline != null
        MoodLoggingMode.THREE_PERIOD -> when (threePeriodRule) {
            ThreePeriodReminderMode.EVENING_ONLY -> evening != null
            ThreePeriodReminderMode.ALL_THREE_SLOTS ->
                morning != null && afternoon != null && evening != null
        }
    }
}
