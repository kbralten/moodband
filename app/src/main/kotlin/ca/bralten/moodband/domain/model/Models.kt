package ca.bralten.moodband.domain.model

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

enum class SleepTrackingMode {
  DISABLED,
  MANUAL,
  HEALTH_CONNECT,
}

enum class ManualSleepReminderMode {
  MORNING_REMINDER,
  WITH_MOOD_CHECKIN,
}

enum class SleepSource {
  NONE,
  MANUAL,
  HEALTH_CONNECT,
}

enum class DoseType {
  SCHEDULED,
  PRN,
}

enum class MoodLoggingMode {
  FULL_DAY,
  THREE_PERIOD;

  companion object {
    fun fromKey(raw: String?): MoodLoggingMode {
      val clean = raw?.trim()?.uppercase()
      return when (clean) {
        THREE_PERIOD.name -> THREE_PERIOD
        else -> FULL_DAY
      }
    }

    fun isValidKey(raw: String?): Boolean {
      val clean = raw?.trim()?.uppercase() ?: return false
      return clean == FULL_DAY.name || clean == THREE_PERIOD.name
    }
  }
}

enum class DayPeriod(val shortLabel: String, val displayName: String) {
  FULL_DAY("Day", "Full Day"),
  MORNING("AM", "Morning"),
  AFTERNOON("PM", "Afternoon"),
  EVENING("EVE", "Evening"),
}

enum class ThreePeriodReminderMode {
  EVENING_ONLY,
  ALL_THREE_SLOTS,
}

enum class AnalyticsWindow(val label: String, val daysBack: Long?) {
  DAYS_7("7D", 7L),
  DAYS_30("30D", 30L),
  DAYS_90("90D", 90L),
  YEAR_1("1Y", 365L),
  ALL_TIME("All Time", null),
}

sealed interface PdfExportRange {
  data class Monthly(val yearMonth: YearMonth) : PdfExportRange

  data class Yearly(val year: Int) : PdfExportRange

  data object AllTime : PdfExportRange
}

enum class ExportFormat {
  PDF,
  CSV,
}

enum class AppModality {
  PRIMARY,
  STANDALONE_OBSERVER,
}

enum class IndicatorRowMode {
  PRIMARY_ONLY,
  BOTH,
  OBSERVER_ONLY,
}

data class IndicatorTrackRow(
  val indicator: OrthogonalIndicator,
  val mode: IndicatorRowMode,
)

data class ObserverLog(
  val date: LocalDate,
  val subjectId: String,
  val observerId: String,
  val observerLabel: String = "",
  val baselineMood: Int?,
  val transientHigh: Int?,
  val transientLow: Int?,
  val note: String = "",
  val indicatorScores: Map<OrthogonalIndicator, Int> = emptyMap(),
  val unknownIndicatorScores: Map<String, Int> = emptyMap(),
  val createdAtEpochMillis: Long = 0L,
  val updatedAtEpochMillis: Long = 0L,
  val moodMode: MoodLoggingMode = MoodLoggingMode.FULL_DAY,
  val morningMood: Int? = null,
  val afternoonMood: Int? = null,
  val eveningMood: Int? = null,
) {
  val resolvedLabel: String
    get() = observerLabel.trim().ifBlank { "Observer" }

  val hasUnknownIndicators: Boolean
    get() = unknownIndicatorScores.isNotEmpty()

  val loggedPeriodCount: Int
    get() = if (moodMode == MoodLoggingMode.THREE_PERIOD) {
      listOfNotNull(morningMood, afternoonMood, eveningMood).size
    } else {
      if (baselineMood != null) 1 else 0
    }

  val hasMoodData: Boolean
    get() = dailyMoodMean != null

  val dailyMoodMean: Double?
    get() = ca.bralten.moodband.domain.mood.MoodPeriodFormatting.computeDailyMean(
      mode = moodMode,
      baseline = baselineMood,
      morning = morningMood,
      afternoon = afternoonMood,
      evening = eveningMood,
    )

  val roundedDailyMoodMean: Int?
    get() = dailyMoodMean?.let { kotlin.math.round(it).toInt() }

  val dailyMoodMin: Int?
    get() = ca.bralten.moodband.domain.mood.MoodPeriodFormatting.computeDailyMin(
      mode = moodMode,
      baseline = baselineMood,
      transientLow = transientLow,
      morning = morningMood,
      afternoon = afternoonMood,
      evening = eveningMood,
    )

  val dailyMoodMax: Int?
    get() = ca.bralten.moodband.domain.mood.MoodPeriodFormatting.computeDailyMax(
      mode = moodMode,
      baseline = baselineMood,
      transientHigh = transientHigh,
      morning = morningMood,
      afternoon = afternoonMood,
      evening = eveningMood,
    )
}

data class ObserverDivergenceSummary(
  val observerDays: Int = 0,
  val pairedMoodDays: Int = 0,
  val observerOnlyDays: Int = 0,
  val meanObserverBaselineMood: Double? = null,
  val meanSignedDiffSelfMinusObserver: Double? = null,
  val meanAbsoluteDiff: Double? = null,
  val notableMoodGapDays: Int = 0,
  val notableIndicatorGapDays: Int = 0,
)

data class ObserverBatchImportCommitResult(
  val newCount: Int = 0,
  val updatedCount: Int = 0,
  val skippedCount: Int = 0,
)

data class CompanionSyncStatus(
  val observerId: String,
  val displayLabel: String,
  val latestLogDate: LocalDate?,
  val latestUpdatedAtEpochMillis: Long?,
) {
  val resolvedLabel: String
    get() = displayLabel.trim().ifBlank { "Observer" }
}

data class MedicationMaster(
  val id: Long = 0L,
  val name: String,
  val unit: String,
  val isScheduled: Boolean,
  val scheduledDefaultDose: Double?,
  val scheduledDefaultNote: String,
  val isPrn: Boolean,
  val prnSingleDose: Double?,
  val sortOrder: Int = 0,
  val isArchived: Boolean = false,
)

data class PreviouslyLoggedMedication(
  val name: String,
  val unit: String,
)

data class DailyMedicationLog(
  val id: Long = 0L,
  val entryDate: LocalDate,
  val masterMedicationId: Long?,
  val medicationNameSnapshot: String,
  val unitSnapshot: String,
  val doseType: DoseType,
  val taken: Boolean,
  val totalDose: Double,
  val prnDoseCount: Int,
  val timingNote: String,
)

data class DailyLog(
  val date: LocalDate,
  val baselineMood: Int?,
  val transientHigh: Int?,
  val transientLow: Int?,
  val dailyNote: String,
  val sleepMinutes: Int?,
  val sleepSource: SleepSource,
  val sleepNote: String,
  val sleepRemMinutes: Int? = null,
  val sleepLightMinutes: Int? = null,
  val sleepDeepMinutes: Int? = null,
  val medicationLogs: List<DailyMedicationLog> = emptyList(),
  val indicatorScores: Map<OrthogonalIndicator, Int> = emptyMap(),
  val createdAtEpochMillis: Long = 0L,
  val updatedAtEpochMillis: Long = 0L,
  val moodMode: MoodLoggingMode = MoodLoggingMode.FULL_DAY,
  val morningMood: Int? = null,
  val afternoonMood: Int? = null,
  val eveningMood: Int? = null,
) {
  val hasSleepStages: Boolean
    get() = sleepRemMinutes != null || sleepLightMinutes != null || sleepDeepMinutes != null

  val loggedPeriodCount: Int
    get() = if (moodMode == MoodLoggingMode.THREE_PERIOD) {
      listOfNotNull(morningMood, afternoonMood, eveningMood).size
    } else {
      if (baselineMood != null) 1 else 0
    }

  val hasMoodData: Boolean
    get() = dailyMoodMean != null

  val dailyMoodMean: Double?
    get() = ca.bralten.moodband.domain.mood.MoodPeriodFormatting.computeDailyMean(
      mode = moodMode,
      baseline = baselineMood,
      morning = morningMood,
      afternoon = afternoonMood,
      evening = eveningMood,
    )

  val roundedDailyMoodMean: Int?
    get() = dailyMoodMean?.let { kotlin.math.round(it).toInt() }

  val dailyMoodMin: Int?
    get() = ca.bralten.moodband.domain.mood.MoodPeriodFormatting.computeDailyMin(
      mode = moodMode,
      baseline = baselineMood,
      transientLow = transientLow,
      morning = morningMood,
      afternoon = afternoonMood,
      evening = eveningMood,
    )

  val dailyMoodMax: Int?
    get() = ca.bralten.moodband.domain.mood.MoodPeriodFormatting.computeDailyMax(
      mode = moodMode,
      baseline = baselineMood,
      transientHigh = transientHigh,
      morning = morningMood,
      afternoon = afternoonMood,
      evening = eveningMood,
    )
}

data class UserPreferences(
  val overnightCutoffMinutes: Int = 6 * 60,
  val sleepTrackingMode: SleepTrackingMode = SleepTrackingMode.MANUAL,
  val manualSleepReminderMode: ManualSleepReminderMode = ManualSleepReminderMode.WITH_MOOD_CHECKIN,
  val preferredHealthConnectSleepSource: String? = null,
  val moodReminderEnabled: Boolean = false,
  val moodReminderTimeMinutes: Int = 20 * 60,
  val sleepReminderTimeMinutes: Int = 8 * 60,
  val dynamicColorEnabled: Boolean = true,
  val enabledIndicators: Set<OrthogonalIndicator> = emptySet(),
  val appModality: AppModality = AppModality.PRIMARY,
  val hasCompletedModalityChoice: Boolean = false,
  val localSubjectId: String = "",
  val localPassThePhoneObserverId: String = "",
  val passThePhoneObserverEnabled: Boolean = false,
  val passThePhoneObserverLabel: String = "",
  val passThePhoneIndicators: Set<OrthogonalIndicator> = emptySet(),
  val hasInitializedPassThePhoneIndicators: Boolean = false,
  val showObserverOverlayOnCharts: Boolean = true,
  val standaloneObserverId: String = "",
  val pairedSubjectId: String? = null,
  val standaloneObserverLabel: String = "",
  val standaloneIndicators: Set<OrthogonalIndicator> = emptySet(),
  val standaloneOvernightCutoffMinutes: Int = 6 * 60,
  val observerReminderEnabled: Boolean = false,
  val observerReminderTimeMinutes: Int = 20 * 60,
  val lastExportedAtEpochMillis: Long = 0L,
  val companionSyncReminderEnabled: Boolean = false,
  val companionSyncReminderDays: Int = 21,
  val companionSyncReminderEnabledAtEpochMillis: Long = 0L,
  val lastCompanionSyncNotifiedAtEpochMillis: Long = 0L,
  val companionSyncBannerSnoozedUntilEpochMillis: Long = 0L,
  val defaultMoodLoggingMode: MoodLoggingMode = MoodLoggingMode.FULL_DAY,
  val threePeriodReminderMode: ThreePeriodReminderMode = ThreePeriodReminderMode.EVENING_ONLY,
  val passThePhoneDefaultMoodMode: MoodLoggingMode = MoodLoggingMode.FULL_DAY,
  val standaloneDefaultMoodMode: MoodLoggingMode = MoodLoggingMode.FULL_DAY,
  val standaloneThreePeriodReminderMode: ThreePeriodReminderMode = ThreePeriodReminderMode.EVENING_ONLY,
) {
  val overnightCutoffTime: LocalTime
    get() = LocalTime.of(overnightCutoffMinutes / 60, overnightCutoffMinutes % 60)

  val standaloneOvernightCutoffTime: LocalTime
    get() = LocalTime.of(standaloneOvernightCutoffMinutes / 60, standaloneOvernightCutoffMinutes % 60)

  val moodReminderTime: LocalTime
    get() = LocalTime.of(moodReminderTimeMinutes / 60, moodReminderTimeMinutes % 60)

  val sleepReminderTime: LocalTime
    get() = LocalTime.of(sleepReminderTimeMinutes / 60, sleepReminderTimeMinutes % 60)

  val observerReminderTime: LocalTime
    get() = LocalTime.of(observerReminderTimeMinutes / 60, observerReminderTimeMinutes % 60)

  val enabledIndicatorsOrdered: List<OrthogonalIndicator>
    get() = OrthogonalIndicator.ordered(enabledIndicators)

  val passThePhoneIndicatorsOrdered: List<OrthogonalIndicator>
    get() = OrthogonalIndicator.ordered(passThePhoneIndicators)

  val standaloneIndicatorsOrdered: List<OrthogonalIndicator>
    get() = OrthogonalIndicator.ordered(standaloneIndicators)

  val resolvedPassThePhoneObserverLabel: String
    get() = passThePhoneObserverLabel.trim().ifBlank { "Observer" }

  val resolvedStandaloneObserverLabel: String
    get() = standaloneObserverLabel.trim().ifBlank { "Observer" }

  val isStandalonePaired: Boolean
    get() = !pairedSubjectId.isNullOrBlank()
}

data class IndicatorIncidence(
  val indicator: OrthogonalIndicator,
  val daysPresent: Int,
  val moderateOrSevereDays: Int,
  val severeDays: Int,
  val maxSeverity: Int,
  val meanSeverityWhenPresent: Double,
)

data class AnalyticsSummary(
  val totalLoggedDays: Int,
  val loggedMoodDays: Int,
  val meanBaselineMood: Double?,
  val highestMoodScore: Int?,
  val lowestMoodScore: Int?,
  val daysWithTransients: Int,
  val transientFrequencyPercent: Double?,
  val meanTransientAmplitude: Double?,
  val maxTransientAmplitude: Int?,
  val loggedSleepDays: Int,
  val averageSleepMinutes: Double?,
  val loggedSleepStagesDays: Int = 0,
  val averageSleepRemMinutes: Double? = null,
  val averageSleepLightMinutes: Double? = null,
  val averageSleepDeepMinutes: Double? = null,
  val scheduledDosesTotal: Int,
  val scheduledDosesTaken: Int,
  val adherencePercent: Double?,
  val prnTotalEvents: Int,
  val prnDaysCount: Int,
  val daysWithAnyIndicator: Int = 0,
  val daysWithUpwardIndicator: Int = 0,
  val daysWithDownwardIndicator: Int = 0,
  val mixedStateIndicatorDays: Int = 0,
  val indicatorIncidences: Map<OrthogonalIndicator, IndicatorIncidence> = emptyMap(),
)

data class ChartDayPoint(
  val date: LocalDate,
  val baselineMood: Int?,
  val transientHigh: Int?,
  val transientLow: Int?,
  val sleepMinutes: Int?,
  val sleepRemMinutes: Int? = null,
  val sleepLightMinutes: Int? = null,
  val sleepDeepMinutes: Int? = null,
  val scheduledTotal: Int,
  val scheduledTaken: Int,
  val prnDoseEvents: Int,
  val indicatorScores: Map<OrthogonalIndicator, Int> = emptyMap(),
  val observerBaselineMood: Int? = null,
  val observerTransientHigh: Int? = null,
  val observerTransientLow: Int? = null,
  val observerLabel: String? = null,
  val observerIndicatorScores: Map<OrthogonalIndicator, Int> = emptyMap(),
  val moodMode: MoodLoggingMode = MoodLoggingMode.FULL_DAY,
  val morningMood: Int? = null,
  val afternoonMood: Int? = null,
  val eveningMood: Int? = null,
  val dailyMoodMean: Double? = baselineMood?.toDouble(),
  val dailyMoodMin: Int? = transientLow ?: baselineMood,
  val dailyMoodMax: Int? = transientHigh ?: baselineMood,
  val observerMoodMode: MoodLoggingMode = MoodLoggingMode.FULL_DAY,
  val observerMorningMood: Int? = null,
  val observerAfternoonMood: Int? = null,
  val observerEveningMood: Int? = null,
  val observerDailyMoodMean: Double? = observerBaselineMood?.toDouble(),
  val observerDailyMoodMin: Int? = observerTransientLow ?: observerBaselineMood,
  val observerDailyMoodMax: Int? = observerTransientHigh ?: observerBaselineMood,
) {
  val hasSleepStages: Boolean
    get() = sleepRemMinutes != null || sleepLightMinutes != null || sleepDeepMinutes != null

  val hasPrimaryMood: Boolean
    get() = dailyMoodMean != null

  val hasObserverData: Boolean
    get() = observerDailyMoodMean != null || observerIndicatorScores.isNotEmpty()
}
