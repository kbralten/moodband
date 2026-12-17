package ca.bralten.moodband.domain.analytics

import ca.bralten.moodband.domain.model.AnalyticsSummary
import ca.bralten.moodband.domain.model.ChartDayPoint
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.IndicatorIncidence
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.OrthogonalIndicator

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
    val stageEntries = entries.filter { it.hasSleepStages }
    val avgSleepRem = stageEntries.mapNotNull { it.sleepRemMinutes }.takeIf { it.isNotEmpty() }?.average()
    val avgSleepLight = stageEntries.mapNotNull { it.sleepLightMinutes }.takeIf { it.isNotEmpty() }?.average()
    val avgSleepDeep = stageEntries.mapNotNull { it.sleepDeepMinutes }.takeIf { it.isNotEmpty() }?.average()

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

    val daysWithAnyIndicator = entries.count { entry ->
      entry.indicatorScores.values.any { it in 1..OrthogonalIndicator.MAX_SEVERITY }
    }
    val daysWithUpwardIndicator = entries.count { entry ->
      entry.indicatorScores.any { (ind, sev) ->
        ind.polarity == IndicatorPolarity.UPWARD && sev in 1..OrthogonalIndicator.MAX_SEVERITY
      }
    }
    val daysWithDownwardIndicator = entries.count { entry ->
      entry.indicatorScores.any { (ind, sev) ->
        ind.polarity == IndicatorPolarity.DOWNWARD && sev in 1..OrthogonalIndicator.MAX_SEVERITY
      }
    }
    val mixedStateIndicatorDays = entries.count { entry ->
      OrthogonalIndicator.isMixedStateDay(entry.indicatorScores)
    }
    val indicatorIncidences = LinkedHashMap<OrthogonalIndicator, IndicatorIncidence>()
    for (indicator in OrthogonalIndicator.entries) {
      val presentScores = entries.mapNotNull { entry ->
        entry.indicatorScores[indicator]?.takeIf { it in 1..OrthogonalIndicator.MAX_SEVERITY }
      }
      if (presentScores.isNotEmpty()) {
        indicatorIncidences[indicator] = IndicatorIncidence(
          indicator = indicator,
          daysPresent = presentScores.size,
          moderateOrSevereDays = presentScores.count { it >= 2 },
          severeDays = presentScores.count { it == 3 },
          maxSeverity = presentScores.max(),
          meanSeverityWhenPresent = presentScores.average(),
        )
      }
    }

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
      loggedSleepStagesDays = stageEntries.size,
      averageSleepRemMinutes = avgSleepRem,
      averageSleepLightMinutes = avgSleepLight,
      averageSleepDeepMinutes = avgSleepDeep,
      scheduledDosesTotal = scheduledTotal,
      scheduledDosesTaken = scheduledTaken,
      adherencePercent = adherencePct,
      prnTotalEvents = prnTotalEvents,
      prnDaysCount = prnDaysCount,
      daysWithAnyIndicator = daysWithAnyIndicator,
      daysWithUpwardIndicator = daysWithUpwardIndicator,
      daysWithDownwardIndicator = daysWithDownwardIndicator,
      mixedStateIndicatorDays = mixedStateIndicatorDays,
      indicatorIncidences = indicatorIncidences,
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
          sleepRemMinutes = entry.sleepRemMinutes,
          sleepLightMinutes = entry.sleepLightMinutes,
          sleepDeepMinutes = entry.sleepDeepMinutes,
          scheduledTotal = scheduled.size,
          scheduledTaken = scheduled.count { it.taken },
          prnDoseEvents = prnEvents,
          indicatorScores = entry.indicatorScores.filterValues { it in 1..OrthogonalIndicator.MAX_SEVERITY },
        )
      }
  }
}
