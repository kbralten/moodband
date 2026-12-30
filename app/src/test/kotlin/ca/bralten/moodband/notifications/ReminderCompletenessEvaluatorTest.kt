package ca.bralten.moodband.notifications

import ca.bralten.moodband.domain.model.AppModality
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.SleepSource
import ca.bralten.moodband.domain.model.ThreePeriodReminderMode
import ca.bralten.moodband.domain.model.UserPreferences
import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderCompletenessEvaluatorTest {
    private val date = LocalDate.of(2026, 12, 30)

    private fun primaryPrefs(rule: ThreePeriodReminderMode = ThreePeriodReminderMode.EVENING_ONLY) =
        UserPreferences(
            appModality = AppModality.PRIMARY,
            moodReminderEnabled = true,
            threePeriodReminderMode = rule,
        )

    private fun observerPrefs(rule: ThreePeriodReminderMode = ThreePeriodReminderMode.EVENING_ONLY) =
        UserPreferences(
            appModality = AppModality.STANDALONE_OBSERVER,
            observerReminderEnabled = true,
            standaloneThreePeriodReminderMode = rule,
        )

    @Test
    fun primaryFullDayAndEmptyDayBehavior() {
        assertTrue(ReminderCompletenessEvaluator.shouldPostPrimaryMoodReminder(primaryPrefs(), null))

        val sleepOnly = DailyLog(
            date = date,
            baselineMood = null,
            transientHigh = null,
            transientLow = null,
            dailyNote = "",
            sleepMinutes = 420,
            sleepSource = SleepSource.MANUAL,
            sleepNote = "",
        )
        assertTrue(ReminderCompletenessEvaluator.shouldPostPrimaryMoodReminder(primaryPrefs(), sleepOnly))

        val complete = sleepOnly.copy(baselineMood = 50)
        assertFalse(ReminderCompletenessEvaluator.shouldPostPrimaryMoodReminder(primaryPrefs(), complete))
    }

    @Test
    fun primaryThreePeriodEveningOnlyVsAllThreeRules() {
        val amPmOnly = DailyLog(
            date = date,
            baselineMood = null,
            transientHigh = null,
            transientLow = null,
            dailyNote = "",
            sleepMinutes = null,
            sleepSource = SleepSource.NONE,
            sleepNote = "",
            moodMode = MoodLoggingMode.THREE_PERIOD,
            morningMood = 45,
            afternoonMood = 50,
            eveningMood = null,
        )
        val eveOnly = amPmOnly.copy(morningMood = null, afternoonMood = null, eveningMood = 55)
        val allThree = amPmOnly.copy(eveningMood = 55)

        assertTrue(
            ReminderCompletenessEvaluator.shouldPostPrimaryMoodReminder(
                primaryPrefs(ThreePeriodReminderMode.EVENING_ONLY),
                amPmOnly,
            ),
        )
        assertFalse(
            ReminderCompletenessEvaluator.shouldPostPrimaryMoodReminder(
                primaryPrefs(ThreePeriodReminderMode.EVENING_ONLY),
                eveOnly,
            ),
        )
        assertTrue(
            ReminderCompletenessEvaluator.shouldPostPrimaryMoodReminder(
                primaryPrefs(ThreePeriodReminderMode.ALL_THREE_SLOTS),
                eveOnly,
            ),
        )
        assertFalse(
            ReminderCompletenessEvaluator.shouldPostPrimaryMoodReminder(
                primaryPrefs(ThreePeriodReminderMode.ALL_THREE_SLOTS),
                allThree,
            ),
        )
    }

    @Test
    fun standaloneObserverSuppressesOnlyWhenRuleSatisfied() {
        assertTrue(ReminderCompletenessEvaluator.shouldPostStandaloneObserverReminder(observerPrefs(), null))

        val obsAmOnly = ObserverLog(
            date = date,
            subjectId = "s1",
            observerId = "o1",
            baselineMood = null,
            transientHigh = null,
            transientLow = null,
            moodMode = MoodLoggingMode.THREE_PERIOD,
            morningMood = 48,
            afternoonMood = null,
            eveningMood = null,
        )
        val obsEve = obsAmOnly.copy(eveningMood = 52)
        val obsAll = obsEve.copy(afternoonMood = 50)

        assertTrue(
            ReminderCompletenessEvaluator.shouldPostStandaloneObserverReminder(
                observerPrefs(ThreePeriodReminderMode.EVENING_ONLY),
                obsAmOnly,
            ),
        )
        assertFalse(
            ReminderCompletenessEvaluator.shouldPostStandaloneObserverReminder(
                observerPrefs(ThreePeriodReminderMode.EVENING_ONLY),
                obsEve,
            ),
        )
        assertTrue(
            ReminderCompletenessEvaluator.shouldPostStandaloneObserverReminder(
                observerPrefs(ThreePeriodReminderMode.ALL_THREE_SLOTS),
                obsEve,
            ),
        )
        assertFalse(
            ReminderCompletenessEvaluator.shouldPostStandaloneObserverReminder(
                observerPrefs(ThreePeriodReminderMode.ALL_THREE_SLOTS),
                obsAll,
            ),
        )
    }
}
