package ca.bralten.moodband.data.exchange

import ca.bralten.moodband.domain.model.CompanionSyncStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionSyncReminderEvaluatorTest {

    private val today = LocalDate.of(2026, 12, 31)

    @Test
    fun flagsOnlyStaleAndNeverSyncedCompanionsAtExactThreshold() {
        val statuses = listOf(
            CompanionSyncStatus(
                observerId = "fresh",
                displayLabel = "Alex",
                latestLogDate = today.minusDays(20),
                latestUpdatedAtEpochMillis = 100L,
            ),
            CompanionSyncStatus(
                observerId = "boundary",
                displayLabel = "Sam",
                latestLogDate = today.minusDays(21),
                latestUpdatedAtEpochMillis = 100L,
            ),
            CompanionSyncStatus(
                observerId = "overdue",
                displayLabel = "Jordan",
                latestLogDate = today.minusDays(26),
                latestUpdatedAtEpochMillis = 100L,
            ),
            CompanionSyncStatus(
                observerId = "never",
                displayLabel = "",
                latestLogDate = null,
                latestUpdatedAtEpochMillis = null,
            ),
        )

        val state = CompanionSyncReminderEvaluator.evaluate(
            statuses = statuses,
            thresholdDays = 21,
            today = today,
        )

        assertTrue(state.hasStaleCompanions)
        assertEquals(3, state.staleCompanions.size)
        assertEquals(listOf("boundary", "overdue", "never"), state.staleCompanions.map { it.observerId })
        assertEquals(21L, state.staleCompanions[0].daysSinceLastData)
        assertEquals(26L, state.staleCompanions[1].daysSinceLastData)
        assertNull(state.staleCompanions[2].daysSinceLastData)
        assertEquals("Observer", state.staleCompanions[2].label)
    }

    @Test
    fun zeroCompanionsOnlyTriggersAfterThresholdDaysSinceEnabling() {
        val dayMillis = 86_400_000L
        val enabledAt = 1_000_000L

        val tooSoon = CompanionSyncReminderEvaluator.evaluate(
            statuses = emptyList(),
            thresholdDays = 21,
            today = today,
            reminderEnabledAtEpochMillis = enabledAt,
            nowEpochMillis = enabledAt + 20 * dayMillis,
        )
        assertFalse(tooSoon.hasStaleCompanions)

        val due = CompanionSyncReminderEvaluator.evaluate(
            statuses = emptyList(),
            thresholdDays = 21,
            today = today,
            reminderEnabledAtEpochMillis = enabledAt,
            nowEpochMillis = enabledAt + 21 * dayMillis,
        )
        assertTrue(due.hasStaleCompanions)
        assertEquals(1, due.staleCompanions.size)
        assertNull(due.staleCompanions[0].observerId)
        assertEquals(21L, due.staleCompanions[0].daysSinceLastData)
    }

    @Test
    fun notificationCooldownSuppressesWithinWindowAndAllowsAfter() {
        val hourMillis = 3_600_000L
        val stale = CompanionSyncReminderState(
            staleCompanions = listOf(
                StaleCompanionInfo("o1", "Partner", today.minusDays(25), 25L),
            ),
            thresholdDays = 21,
        )
        val notStale = CompanionSyncReminderState(emptyList(), 21)

        assertFalse(CompanionSyncReminderEvaluator.shouldPostNotification(notStale, 0L, 100 * hourMillis))
        assertTrue(CompanionSyncReminderEvaluator.shouldPostNotification(stale, 0L, 100 * hourMillis))
        assertFalse(CompanionSyncReminderEvaluator.shouldPostNotification(stale, 100 * hourMillis, 171 * hourMillis))
        assertTrue(CompanionSyncReminderEvaluator.shouldPostNotification(stale, 100 * hourMillis, 172 * hourMillis))
    }
}
