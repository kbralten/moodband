package ca.bralten.moodband.data.health

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.bralten.moodband.MoodbandApplication
import ca.bralten.moodband.R
import ca.bralten.moodband.domain.model.UserPreferences
import ca.bralten.moodband.domain.time.EffectiveDateResolver
import ca.bralten.moodband.ui.theme.MoodbandTheme
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class HealthConnectAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE,
}

data class HealthConnectSleepData(
    val totalMinutes: Int,
    val remMinutes: Int? = null,
    val lightMinutes: Int? = null,
    val deepMinutes: Int? = null,
)

sealed interface SleepFetchResult {
    data class Success(val data: HealthConnectSleepData?) : SleepFetchResult
    data object PermissionMissing : SleepFetchResult
    data object Unavailable : SleepFetchResult
    data class Error(val message: String) : SleepFetchResult
}

class HealthConnectSleepRepository(
    private val context: Context,
) {
    val readSleepPermission: String =
        HealthPermission.getReadPermission(SleepSessionRecord::class)

    val requiredPermissions: Set<String> = setOf(readSleepPermission)

    fun getAvailability(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                HealthConnectAvailability.UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNAVAILABLE
        }
    }

    private fun clientOrNull(): HealthConnectClient? {
        return if (getAvailability() == HealthConnectAvailability.AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }
    }

    suspend fun hasSleepPermission(): Boolean {
        val client = clientOrNull() ?: return false
        return runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(requiredPermissions)
        }.getOrDefault(false)
    }

    /**
     * Fetches sleep sessions attributed forward to [wakeDate] (sessions whose local endTime falls
     * on [wakeDate]). Merges overlapping asleep intervals across records so multiple sources
     * never double-count total sleep or individual sleep stages (REM, Light, Deep).
     */
    suspend fun fetchSleepForWakeDate(
        wakeDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): SleepFetchResult {
        val client = clientOrNull() ?: return SleepFetchResult.Unavailable
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            if (!granted.containsAll(requiredPermissions)) {
                return SleepFetchResult.PermissionMissing
            }

            val windowStart = wakeDate.minusDays(1).atTime(12, 0).atZone(zoneId).toInstant()
            val windowEnd = wakeDate.plusDays(1).atStartOfDay(zoneId).toInstant()

            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = SleepSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(windowStart, windowEnd),
                ),
            )

            val matchingSessions = response.records.filter { record ->
                EffectiveDateResolver.sleepWakeUpDate(record.endTime.atZone(zoneId)) == wakeDate
            }

            SleepFetchResult.Success(aggregateSleepSessions(matchingSessions))
        } catch (_: SecurityException) {
            SleepFetchResult.PermissionMissing
        } catch (t: Throwable) {
            SleepFetchResult.Error(t.message ?: "Unable to read Health Connect sleep data.")
        }
    }

    fun buildHealthConnectInstallOrSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
        } else {
            Intent(
                Intent.ACTION_VIEW,
                "market://details?id=com.google.android.apps.healthdata".toUri(),
            ).apply {
                setPackage("com.android.vending")
            }
        }
    }

    companion object {
        private val AWAKE_STAGE_TYPES = setOf(
            SleepSessionRecord.STAGE_TYPE_AWAKE,
            SleepSessionRecord.STAGE_TYPE_OUT_OF_BED,
            SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
        )

        internal fun extractAsleepIntervals(session: SleepSessionRecord): List<Pair<Instant, Instant>> {
            if (session.stages.isEmpty()) {
                return listOf(session.startTime to session.endTime)
            }
            val asleepStages = session.stages
                .filterNot { it.stage in AWAKE_STAGE_TYPES }
                .map { it.startTime to it.endTime }
                .filter { (s, e) -> e.isAfter(s) }

            return asleepStages.ifEmpty { listOf(session.startTime to session.endTime) }
        }

        /**
         * Aggregates total asleep duration and, when stage-level data is present, total REM,
         * Light, and Deep sleep minutes across [sessions], merging overlapping intervals per
         * category so duplicate sources are never double-counted.
         */
        fun aggregateSleepSessions(sessions: List<SleepSessionRecord>): HealthConnectSleepData? {
            if (sessions.isEmpty()) return null

            val asleepIntervals = sessions.flatMap { extractAsleepIntervals(it) }
            val totalSeconds = mergeSleepIntervalsSeconds(asleepIntervals)
            val totalMinutes = (totalSeconds / 60L).toInt().coerceAtLeast(0)

            val allStages = sessions.flatMap { it.stages }
            val remIntervals = allStages
                .filter { it.stage == SleepSessionRecord.STAGE_TYPE_REM && it.endTime.isAfter(it.startTime) }
                .map { it.startTime to it.endTime }
            val lightIntervals = allStages
                .filter { it.stage == SleepSessionRecord.STAGE_TYPE_LIGHT && it.endTime.isAfter(it.startTime) }
                .map { it.startTime to it.endTime }
            val deepIntervals = allStages
                .filter { it.stage == SleepSessionRecord.STAGE_TYPE_DEEP && it.endTime.isAfter(it.startTime) }
                .map { it.startTime to it.endTime }

            val hasDetailedStages = remIntervals.isNotEmpty() || lightIntervals.isNotEmpty() || deepIntervals.isNotEmpty()

            return HealthConnectSleepData(
                totalMinutes = totalMinutes,
                remMinutes = if (hasDetailedStages) (mergeSleepIntervalsSeconds(remIntervals) / 60L).toInt().coerceAtLeast(0) else null,
                lightMinutes = if (hasDetailedStages) (mergeSleepIntervalsSeconds(lightIntervals) / 60L).toInt().coerceAtLeast(0) else null,
                deepMinutes = if (hasDetailedStages) (mergeSleepIntervalsSeconds(deepIntervals) / 60L).toInt().coerceAtLeast(0) else null,
            )
        }

        /**
         * Sorts and merges overlapping [Instant] intervals, returning total non-overlapping seconds.
         */
        fun mergeSleepIntervalsSeconds(intervals: List<Pair<Instant, Instant>>): Long {
            val valid = intervals
                .filter { (start, end) -> end.isAfter(start) }
                .sortedBy { it.first }
            if (valid.isEmpty()) return 0L

            var totalSeconds = 0L
            var currentStart = valid[0].first
            var currentEnd = valid[0].second

            for (i in 1 until valid.size) {
                val (nextStart, nextEnd) = valid[i]
                if (!nextStart.isAfter(currentEnd)) {
                    if (nextEnd.isAfter(currentEnd)) {
                        currentEnd = nextEnd
                    }
                } else {
                    totalSeconds += Duration.between(currentStart, currentEnd).seconds.coerceAtLeast(0L)
                    currentStart = nextStart
                    currentEnd = nextEnd
                }
            }
            totalSeconds += Duration.between(currentStart, currentEnd).seconds.coerceAtLeast(0L)
            return totalSeconds
        }
    }
}

class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefsRepo = (application as? MoodbandApplication)?.container?.preferencesRepository
        setContent {
            val prefs by (prefsRepo?.preferences ?: kotlinx.coroutines.flow.flowOf(UserPreferences()))
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            MoodbandTheme(dynamicColor = prefs.dynamicColorEnabled) {
                Scaffold { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = stringResource(R.string.hc_rationale_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.hc_rationale_body_primary),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.hc_rationale_body_privacy),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                Button(
                                    onClick = { finish() },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.action_close))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
