package ca.bralten.moodband.data.exchange

import ca.bralten.moodband.domain.model.CompanionSyncStatus
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class StaleCompanionInfo(
    val observerId: String?,
    val label: String,
    val latestLogDate: LocalDate?,
    val daysSinceLastData: Long?,
)

data class CompanionSyncReminderState(
    val staleCompanions: List<StaleCompanionInfo> = emptyList(),
    val thresholdDays: Int = CompanionSyncReminderEvaluator.DEFAULT_THRESHOLD_DAYS,
) {
    val hasStaleCompanions: Boolean
        get() = staleCompanions.isNotEmpty()
}

object CompanionSyncReminderEvaluator {
    const val DEFAULT_THRESHOLD_DAYS = 21
    const val MIN_THRESHOLD_DAYS = 1
    const val MAX_THRESHOLD_DAYS = 90
    const val DEFAULT_COOLDOWN_HOURS = 72L
    const val SNOOZE_DAYS = 7L

    private const val MILLIS_PER_HOUR = 3_600_000L
    private const val MILLIS_PER_DAY = 86_400_000L

    fun evaluate(
        statuses: List<CompanionSyncStatus>,
        thresholdDays: Int,
        today: LocalDate,
        reminderEnabledAtEpochMillis: Long = 0L,
        nowEpochMillis: Long = 0L,
    ): CompanionSyncReminderState {
        val cleanDays = thresholdDays.coerceIn(MIN_THRESHOLD_DAYS, MAX_THRESHOLD_DAYS)
        val cutoffDate = today.minusDays(cleanDays.toLong())

        if (statuses.isNotEmpty()) {
            val stale = statuses.mapNotNull { status ->
                val latest = status.latestLogDate
                when {
                    latest == null -> StaleCompanionInfo(
                        observerId = status.observerId,
                        label = status.resolvedLabel,
                        latestLogDate = null,
                        daysSinceLastData = null,
                    )
                    !latest.isAfter(cutoffDate) -> StaleCompanionInfo(
                        observerId = status.observerId,
                        label = status.resolvedLabel,
                        latestLogDate = latest,
                        daysSinceLastData = ChronoUnit.DAYS.between(latest, today).coerceAtLeast(0L),
                    )
                    else -> null
                }
            }
            return CompanionSyncReminderState(
                staleCompanions = stale,
                thresholdDays = cleanDays,
            )
        }

        // Zero companions have synced yet: gently remind once threshold days have passed since enabling.
        if (reminderEnabledAtEpochMillis > 0L && nowEpochMillis > reminderEnabledAtEpochMillis) {
            val elapsedDays = (nowEpochMillis - reminderEnabledAtEpochMillis) / MILLIS_PER_DAY
            if (elapsedDays >= cleanDays.toLong()) {
                return CompanionSyncReminderState(
                    staleCompanions = listOf(
                        StaleCompanionInfo(
                            observerId = null,
                            label = "Observer",
                            latestLogDate = null,
                            daysSinceLastData = elapsedDays,
                        ),
                    ),
                    thresholdDays = cleanDays,
                )
            }
        }

        return CompanionSyncReminderState(
            staleCompanions = emptyList(),
            thresholdDays = cleanDays,
        )
    }

    fun shouldPostNotification(
        reminderState: CompanionSyncReminderState,
        lastNotifiedAtEpochMillis: Long,
        nowEpochMillis: Long,
        cooldownHours: Long = DEFAULT_COOLDOWN_HOURS,
    ): Boolean {
        if (!reminderState.hasStaleCompanions) return false
        if (lastNotifiedAtEpochMillis <= 0L) return true
        return (nowEpochMillis - lastNotifiedAtEpochMillis) >= cooldownHours * MILLIS_PER_HOUR
    }
}
