package ca.bralten.moodband.domain.analytics

import ca.bralten.moodband.domain.model.AnalyticsSummary
import ca.bralten.moodband.domain.model.ChartDayPoint
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DoseType

object AnalyticsCalculator {
  fun summarize(entries: List<DailyLog>): AnalyticsSummary {
    val moodEntries = entries.filter { it.baselineMood != null }
    val baselineScores = moodEntries.mapNotNull { it.baselineMood }

    val meanBaseline = if (baselineScores.isNotEmpty()) {
      baselineScores.average()
    } else {
      null
    }

    val highest = moodEntries
      .flatMap { listOfNotNull(it.baselineMood, it.transientHigh) }
      .maxOrNull()

    val lowest = moodEntries
      .flatMap { listOfNotNull(it.baselineMood, it.transientLow) }
      .minOrNull()

    val transientAmplitudes = moodEntries.mapNotNull { entry ->
      val base = entry.baselineMood ?: return@mapNotNull null
      if (entry.transientHigh == null && entry.transientLow == null) return@mapNotNull null
      val upper = entry.transientHigh ?: base
      val lower = entry.transientLow ?: base
      (upper - lower).coerceAtLeast(0)
    }

    val daysWithTransients = transientAmplitudes.size
    val transientFreqPct = if (moodEntries.isNotEmpty()) {
      (daysWithTransients * 100.0) / moodEntries.size
    } else {
      null
    }
    val meanAmplitude = if (transientAmplitudes.isNotEmpty()) {
      transientAmplitudes.average()
    } else {
      null
    }
    val maxAmplitude = transientAmplitudes.maxOrNull()

    val sleepValues = entries.mapNotNull { it.sleepMinutes }
    val avgSleep = if (sleepValues.isNotEmpty()) sleepValues.average() else null

    val scheduledLogs = entries.flatMap { it.medicationLogs }.filter { it.doseType == DoseType.SCHEDULED }
    val scheduledTotal = scheduledLogs.size
    val scheduledTaken = scheduledLogs.count { it.taken }
    val adherencePct = if (scheduledTotal > 0) {
      (scheduledTaken * 100.0) / scheduledTotal
    } else {
      null
    }

    val prnLogsPerDay = entries.map { entry ->
      entry.medicationLogs
        .filter { it.doseType == DoseType.PRN && it.taken && it.totalDose > 0.0 }
        .sumOf { it.prnDoseCount.coerceAtLeast(1) }
    }
    val prnTotalEvents = prnLogsPerDay.sum()
    val prnDaysCount = prnLogsPerDay.count { it > 0 }

    return AnalyticsSummary(
      totalLoggedDays = entries.size,
      loggedMoodDays = moodEntries.size,
      meanBaselineMood = meanBaseline,
      highestMoodScore = highest,
      lowestMoodScore = lowest,
      daysWithTransients = daysWithTransients,
      transientFrequencyPercent = transientFreqPct,
      meanTransientAmplitude = meanAmplitude,
      maxTransientAmplitude = maxAmplitude,
      loggedSleepDays = sleepValues.size,
      averageSleepMinutes = avgSleep,
      scheduledDosesTotal = scheduledTotal,
      scheduledDosesTaken = scheduledTaken,
      adherencePercent = adherencePct,
      prnTotalEvents = prnTotalEvents,
      prnDaysCount = prnDaysCount,
    )
  }

  fun toChartPoints(entries: List<DailyLog>): List<ChartDayPoint> {
    return entries
      .sortedBy { it.date }
      .map { entry ->
        val scheduled = entry.medicationLogs.filter { it.doseType == DoseType.SCHEDULED }
        val prnEvents = entry.medicationLogs
          .filter { it.doseType == DoseType.PRN && it.taken && it.totalDose > 0.0 }
          .sumOf { it.prnDoseCount.coerceAtLeast(1) }
        ChartDayPoint(
          date = entry.date,
          baselineMood = entry.baselineMood,
          transientHigh = entry.transientHigh,
          transientLow = entry.transientLow,
          sleepMinutes = entry.sleepMinutes,
          scheduledTotal = scheduled.size,
          scheduledTaken = scheduled.count { it.taken },
          prnDoseEvents = prnEvents,
        )
      }
  }
}
