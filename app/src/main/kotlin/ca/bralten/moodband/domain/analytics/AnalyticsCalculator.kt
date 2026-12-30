package ca.bralten.moodband.domain.analytics

import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.AnalyticsSummary
import ca.bralten.moodband.domain.model.ChartDayPoint
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.IndicatorIncidence
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.IndicatorRowMode
import ca.bralten.moodband.domain.model.IndicatorTrackRow
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverDivergenceSummary
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.mood.MoodPeriodFormatting
import kotlin.math.abs

object AnalyticsCalculator {
  fun summarize(entries: List<DailyLog>): AnalyticsSummary {
    val moodEntries = entries.filter { it.hasMoodData }
    val baselineScores = moodEntries.mapNotNull { it.dailyMoodMean }

    val meanBaseline = if (baselineScores.isNotEmpty()) {
      baselineScores.average()
    } else {
      null
    }

    val highest = moodEntries
      .mapNotNull { it.dailyMoodMax }
      .maxOrNull()

    val lowest = moodEntries
      .mapNotNull { it.dailyMoodMin }
      .minOrNull()

    val transientAmplitudes = moodEntries.mapNotNull { entry ->
      if (entry.moodMode == MoodLoggingMode.THREE_PERIOD) {
        val minScore = entry.dailyMoodMin ?: return@mapNotNull null
        val maxScore = entry.dailyMoodMax ?: return@mapNotNull null
        if (maxScore > minScore) maxScore - minScore else null
      } else {
        val base = entry.baselineMood ?: return@mapNotNull null
        if (entry.transientHigh == null && entry.transientLow == null) return@mapNotNull null
        val upper = entry.transientHigh ?: base
        val lower = entry.transientLow ?: base
        (upper - lower).coerceAtLeast(0)
      }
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

  fun toChartPoints(
    entries: List<DailyLog>,
    observerEntries: List<ObserverLog> = emptyList(),
  ): List<ChartDayPoint> {
    val primaryByDate = entries.associateBy { it.date }
    val observerByDate = ObserverLogRepository.selectLatestPerDate(observerEntries)
    val allDates = (primaryByDate.keys + observerByDate.keys).sorted()
    return allDates.map { date ->
      val entry = primaryByDate[date]
      val obs = observerByDate[date]
      val scheduled = entry?.medicationLogs?.filter { it.doseType == DoseType.SCHEDULED }.orEmpty()
      val prnEvents = entry?.medicationLogs
        ?.filter { it.doseType == DoseType.PRN && it.taken && it.totalDose > 0.0 }
        ?.sumOf { it.prnDoseCount.coerceAtLeast(1) } ?: 0
      ChartDayPoint(
        date = date,
        baselineMood = entry?.baselineMood,
        transientHigh = entry?.transientHigh,
        transientLow = entry?.transientLow,
        sleepMinutes = entry?.sleepMinutes,
        sleepRemMinutes = entry?.sleepRemMinutes,
        sleepLightMinutes = entry?.sleepLightMinutes,
        sleepDeepMinutes = entry?.sleepDeepMinutes,
        scheduledTotal = scheduled.size,
        scheduledTaken = scheduled.count { it.taken },
        prnDoseEvents = prnEvents,
        indicatorScores = entry?.indicatorScores?.filterValues { it in 1..OrthogonalIndicator.MAX_SEVERITY }.orEmpty(),
        observerBaselineMood = obs?.baselineMood,
        observerTransientHigh = obs?.transientHigh,
        observerTransientLow = obs?.transientLow,
        observerLabel = obs?.resolvedLabel,
        observerIndicatorScores = obs?.indicatorScores?.filterValues { it in 1..OrthogonalIndicator.MAX_SEVERITY }.orEmpty(),
        moodMode = entry?.moodMode ?: MoodLoggingMode.FULL_DAY,
        morningMood = entry?.morningMood,
        afternoonMood = entry?.afternoonMood,
        eveningMood = entry?.eveningMood,
        dailyMoodMean = entry?.dailyMoodMean,
        dailyMoodMin = entry?.dailyMoodMin,
        dailyMoodMax = entry?.dailyMoodMax,
        observerMoodMode = obs?.moodMode ?: MoodLoggingMode.FULL_DAY,
        observerMorningMood = obs?.morningMood,
        observerAfternoonMood = obs?.afternoonMood,
        observerEveningMood = obs?.eveningMood,
        observerDailyMoodMean = obs?.dailyMoodMean,
        observerDailyMoodMin = obs?.dailyMoodMin,
        observerDailyMoodMax = obs?.dailyMoodMax,
      )
    }
  }

  fun buildIndicatorTrackRows(
    primaryEnabled: Set<OrthogonalIndicator>,
    primaryLogs: List<DailyLog>,
    observerLogs: List<ObserverLog>,
    includeObserver: Boolean,
  ): List<IndicatorTrackRow> {
    val primarySet = primaryEnabled + primaryLogs.flatMap { log ->
      log.indicatorScores.filterValues { it in 1..OrthogonalIndicator.MAX_SEVERITY }.keys
    }
    val observerSet = if (includeObserver) {
      observerLogs.flatMap { log ->
        log.indicatorScores.filterValues { it in 1..OrthogonalIndicator.MAX_SEVERITY }.keys
      }.toSet()
    } else {
      emptySet()
    }
    return OrthogonalIndicator.ordered(primarySet + observerSet).map { indicator ->
      val mode = when {
        indicator in primarySet && indicator in observerSet -> IndicatorRowMode.BOTH
        indicator in observerSet -> IndicatorRowMode.OBSERVER_ONLY
        else -> IndicatorRowMode.PRIMARY_ONLY
      }
      IndicatorTrackRow(indicator = indicator, mode = mode)
    }
  }

  /**
   * Computes Self-vs-Observer divergence statistics using the latest Observer entry per date.
   * For indicator gaps, only compares indicators that appear on at least one side of a paired day
   * where Primary actually tracks/logged that indicator (missing untracked indicators are never coerced to 0).
   */
  fun summarizeObserverDivergence(
    entries: List<DailyLog>,
    observerEntries: List<ObserverLog>,
    primaryEnabledIndicators: Set<OrthogonalIndicator> = emptySet(),
    observerEnabledIndicators: Set<OrthogonalIndicator> = emptySet(),
  ): ObserverDivergenceSummary {
    val primaryByDate = entries.associateBy { it.date }
    val observerByDate = ObserverLogRepository.selectLatestPerDate(observerEntries)
    if (observerByDate.isEmpty()) return ObserverDivergenceSummary()

    val observerBaselines = observerByDate.values.mapNotNull { it.dailyMoodMean }
    val observerOnlyDays = observerByDate.keys.count { it !in primaryByDate }

    val signedDiffs = mutableListOf<Double>()
    var notableMoodGapDays = 0
    var notableIndicatorGapDays = 0

    for ((date, obs) in observerByDate) {
      val self = primaryByDate[date] ?: continue
      val diff = MoodPeriodFormatting.computeSelfMinusObserverDiff(self, obs)
      if (diff != null) {
        signedDiffs.add(diff)
        if (abs(diff) >= 10.0) notableMoodGapDays++
      }

      val primaryPresent = self.indicatorScores.filterValues { it in 1..OrthogonalIndicator.MAX_SEVERITY }.keys
      val observerPresent = obs.indicatorScores.filterValues { it in 1..OrthogonalIndicator.MAX_SEVERITY }.keys
      val comparableIndicators = (primaryPresent + observerPresent).filter { ind ->
        val primaryTracked = ind in primaryPresent || ind in primaryEnabledIndicators
        val observerTracked = ind in observerPresent || ind in observerEnabledIndicators
        primaryTracked && observerTracked
      }
      val hasIndicatorGap = comparableIndicators.any { ind ->
        val selfSev = self.indicatorScores[ind] ?: 0
        val obsSev = obs.indicatorScores[ind] ?: 0
        abs(selfSev - obsSev) >= 2
      }
      if (hasIndicatorGap) notableIndicatorGapDays++
    }

    return ObserverDivergenceSummary(
      observerDays = observerByDate.size,
      pairedMoodDays = signedDiffs.size,
      observerOnlyDays = observerOnlyDays,
      meanObserverBaselineMood = observerBaselines.takeIf { it.isNotEmpty() }?.average(),
      meanSignedDiffSelfMinusObserver = signedDiffs.takeIf { it.isNotEmpty() }?.average(),
      meanAbsoluteDiff = signedDiffs.takeIf { it.isNotEmpty() }?.map { abs(it) }?.average(),
      notableMoodGapDays = notableMoodGapDays,
      notableIndicatorGapDays = notableIndicatorGapDays,
    )
  }
}
