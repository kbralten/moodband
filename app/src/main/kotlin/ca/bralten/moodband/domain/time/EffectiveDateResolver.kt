package ca.bralten.moodband.domain.time

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

object EffectiveDateResolver {
  /**
   * Resolves the default log date for mood check-ins and app launch.
   * Before [cutoff] (default 6:00 AM), logs attribute to yesterday.
   */
  fun effectiveLogDate(now: ZonedDateTime, cutoff: LocalTime): LocalDate {
    val localDate = now.toLocalDate()
    return if (now.toLocalTime() < cutoff) localDate.minusDays(1) else localDate
  }

  /**
   * Returns true when [now] falls prior to the configured overnight [cutoff].
   */
  fun isBeforeOvernightCutoff(now: ZonedDateTime, cutoff: LocalTime): Boolean {
    return now.toLocalTime() < cutoff
  }

  /**
   * Forward attribution for sleep sessions: attributed to the local date the user wakes up.
   */
  fun sleepWakeUpDate(sessionEnd: ZonedDateTime): LocalDate {
    return sessionEnd.toLocalDate()
  }
}
