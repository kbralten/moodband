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
    val sourceSummary: String? = null,
)

data class HealthConnectSleepSource(
    val packageName: String,
    val appName: String,
)

sealed interface SleepFetchResult {
    data class Success(val data: HealthConnectSleepData?) : SleepFetchResult
    data object PermissionMissing : SleepFetchResult
    data object Unavailable : SleepFetchResult
    data class Error(val message: String) : SleepFetchResult
}

sealed interface SleepBatchFetchResult {
    data class Success(val byDate: Map<LocalDate, HealthConnectSleepData>) : SleepBatchFetchResult
    data object PermissionMissing : SleepBatchFetchResult
    data object Unavailable : SleepBatchFetchResult
    data class Error(val message: String) : SleepBatchFetchResult
}

sealed interface SleepRawRecordsResult {
    data class Success(val records: List<SleepSessionRecord>) : SleepRawRecordsResult
    data object PermissionMissing : SleepRawRecordsResult
    data object Unavailable : SleepRawRecordsResult
    data class Error(val message: String) : SleepRawRecordsResult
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

    private suspend fun readAllSleepRecords(
        client: HealthConnectClient,
        timeRangeFilter: TimeRangeFilter,
    ): List<SleepSessionRecord> {
        val records = mutableListOf<SleepSessionRecord>()
        var pageToken: String? = null
        do {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = SleepSessionRecord::class,
                    timeRangeFilter = timeRangeFilter,
                    pageToken = pageToken,
                ),
            )
            records.addAll(response.records)
            pageToken = response.pageToken
        } while (!pageToken.isNullOrEmpty())
        return records
    }

    /**
     * Fetches all available historical [SleepSessionRecord]s from Health Connect with full
     * pagination for diagnostic/debug export.
     */
    suspend fun fetchAllRawSleepRecords(): SleepRawRecordsResult {
        val client = clientOrNull() ?: return SleepRawRecordsResult.Unavailable
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            if (!granted.containsAll(requiredPermissions)) {
                return SleepRawRecordsResult.PermissionMissing
            }
            val records = readAllSleepRecords(
                client = client,
                timeRangeFilter = TimeRangeFilter.before(Instant.now().plus(Duration.ofDays(1))),
            )
            SleepRawRecordsResult.Success(records)
        } catch (_: SecurityException) {
            SleepRawRecordsResult.PermissionMissing
        } catch (t: Throwable) {
            SleepRawRecordsResult.Error(t.message ?: "Unable to read Health Connect sleep data.")
        }
    }

    /**
     * Fetches sleep sessions attributed forward to [wakeDate] (sessions whose local endTime falls
     * on [wakeDate]). Resolves overlapping sessions from multiple apps by selecting a single
     * winning source per overlap cluster (preferring [preferredSourcePackage] when present) and
     * computes mutually-exclusive stage durations (REM, Light, Deep) so neither total sleep nor
     * individual stages are double-counted.
     */
    suspend fun fetchSleepForWakeDate(
        wakeDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
        preferredSourcePackage: String? = null,
    ): SleepFetchResult {
        val client = clientOrNull() ?: return SleepFetchResult.Unavailable
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            if (!granted.containsAll(requiredPermissions)) {
                return SleepFetchResult.PermissionMissing
            }

            val windowStart = wakeDate.minusDays(1).atTime(12, 0).atZone(zoneId).toInstant()
            val windowEnd = wakeDate.plusDays(1).atStartOfDay(zoneId).toInstant()

            val records = readAllSleepRecords(
                client = client,
                timeRangeFilter = TimeRangeFilter.between(windowStart, windowEnd),
            )

            val matchingSessions = records.filter { record ->
                EffectiveDateResolver.sleepWakeUpDate(record.endTime.atZone(zoneId)) == wakeDate
            }

            SleepFetchResult.Success(
                aggregateSleepSessions(
                    sessions = matchingSessions,
                    preferredSourcePackage = preferredSourcePackage,
                    labelForPackage = ::resolveAppLabel,
                ),
            )
        } catch (_: SecurityException) {
            SleepFetchResult.PermissionMissing
        } catch (t: Throwable) {
            SleepFetchResult.Error(t.message ?: "Unable to read Health Connect sleep data.")
        }
    }

    /**
     * Fetches sleep sessions across a set of [wakeDates] in a single paginated Health Connect
     * query, returning aggregated per-date sleep summaries using [preferredSourcePackage] when
     * present and falling back to the best available source otherwise.
     */
    suspend fun fetchSleepForWakeDates(
        wakeDates: Set<LocalDate>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        preferredSourcePackage: String? = null,
    ): SleepBatchFetchResult {
        if (wakeDates.isEmpty()) {
            return SleepBatchFetchResult.Success(emptyMap())
        }
        val client = clientOrNull() ?: return SleepBatchFetchResult.Unavailable
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            if (!granted.containsAll(requiredPermissions)) {
                return SleepBatchFetchResult.PermissionMissing
            }

            val minDate = wakeDates.minOrNull() ?: return SleepBatchFetchResult.Success(emptyMap())
            val maxDate = wakeDates.maxOrNull() ?: return SleepBatchFetchResult.Success(emptyMap())
            val windowStart = minDate.minusDays(1).atTime(12, 0).atZone(zoneId).toInstant()
            val windowEnd = maxDate.plusDays(1).atStartOfDay(zoneId).toInstant()

            val records = readAllSleepRecords(
                client = client,
                timeRangeFilter = TimeRangeFilter.between(windowStart, windowEnd),
            )

            val grouped = records
                .groupBy { record -> EffectiveDateResolver.sleepWakeUpDate(record.endTime.atZone(zoneId)) }
                .filterKeys { it in wakeDates }

            val byDate = buildMap {
                for ((date, dateSessions) in grouped) {
                    val aggregated = aggregateSleepSessions(
                        sessions = dateSessions,
                        preferredSourcePackage = preferredSourcePackage,
                    )
                    if (aggregated != null) {
                        put(date, aggregated)
                    }
                }
            }

            SleepBatchFetchResult.Success(byDate)
        } catch (_: SecurityException) {
            SleepBatchFetchResult.PermissionMissing
        } catch (t: Throwable) {
            SleepBatchFetchResult.Error(t.message ?: "Unable to read Health Connect sleep data.")
        }
    }

    /**
     * Discovers distinct Health Connect source apps that have written sleep records in the last
     * [lookbackDays] days, resolved to user-friendly labels where available.
     */
    suspend fun discoverSleepSources(
        lookbackDays: Long = 90L,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<HealthConnectSleepSource> {
        val client = clientOrNull() ?: return emptyList()
        return runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            if (!granted.containsAll(requiredPermissions)) {
                return@runCatching emptyList()
            }
            val now = Instant.now()
            val windowStart = now.minus(Duration.ofDays(lookbackDays))
            val records = readAllSleepRecords(
                client = client,
                timeRangeFilter = TimeRangeFilter.between(windowStart, now),
            )
            records
                .map { it.metadata.dataOrigin.packageName }
                .filter { it.isNotBlank() }
                .distinct()
                .map { pkg ->
                    HealthConnectSleepSource(
                        packageName = pkg,
                        appName = resolveAppLabel(pkg),
                    )
                }
                .sortedWith(
                    compareBy<HealthConnectSleepSource> { it.appName.lowercase() }
                        .thenBy { it.packageName },
                )
        }.getOrDefault(emptyList())
    }

    fun resolveAppLabel(packageName: String): String {
        val pmLabel = runCatching {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(appInfo).toString().takeIf { it.isNotBlank() }
        }.getOrNull()
        return pmLabel ?: KNOWN_SLEEP_APP_LABELS[packageName] ?: packageName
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
        private const val PARTIAL_CAPTURE_MIN_GAP_SECONDS = 60L * 60L // 60 minutes
        private const val INCOMPLETE_STAGE_MIN_MISSING_SECONDS = 60L * 60L // 60 minutes
        private const val INCOMPLETE_STAGE_MAX_COVERAGE = 0.85
        private const val COMPLETE_STAGE_MIN_COVERAGE = 0.90

        private val KNOWN_SLEEP_APP_LABELS = mapOf(
            "com.fitbit.FitbitMobile" to "Fitbit",
            "com.withings.wiscale2" to "Withings",
            "com.sec.android.app.shealth" to "Samsung Health",
            "com.garmin.android.apps.connectmobile" to "Garmin Connect",
            "com.ouraring.oura" to "Oura",
            "com.google.android.apps.fitness" to "Google Fit",
        )

        private val AWAKE_STAGE_TYPES = setOf(
            SleepSessionRecord.STAGE_TYPE_AWAKE,
            SleepSessionRecord.STAGE_TYPE_OUT_OF_BED,
            SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
        )

        private val DETAILED_STAGE_TYPES = setOf(
            SleepSessionRecord.STAGE_TYPE_DEEP,
            SleepSessionRecord.STAGE_TYPE_REM,
            SleepSessionRecord.STAGE_TYPE_LIGHT,
        )

        private fun stageCoverageStats(sessions: List<SleepSessionRecord>): Pair<Double, Long> {
            val sessionSpanSeconds = mergeSleepIntervalsSeconds(sessions.map { it.startTime to it.endTime })
            val coveredStageSeconds = mergeSleepIntervalsSeconds(
                sessions.flatMap { it.stages }
                    .filter { it.endTime.isAfter(it.startTime) }
                    .map { it.startTime to it.endTime },
            )
            val missingStageSeconds = (sessionSpanSeconds - coveredStageSeconds).coerceAtLeast(0L)
            val coverageRatio = if (sessionSpanSeconds > 0L) {
                (coveredStageSeconds.toDouble() / sessionSpanSeconds.toDouble()).coerceIn(0.0, 1.0)
            } else {
                0.0
            }
            return coverageRatio to missingStageSeconds
        }

        private fun hasDetailedStages(sessions: List<SleepSessionRecord>): Boolean {
            return sessions.any { session ->
                session.stages.any { stage ->
                    stage.stage in DETAILED_STAGE_TYPES && stage.endTime.isAfter(stage.startTime)
                }
            }
        }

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

        private fun pickBestSourcePackage(
            bySource: Map<String, List<SleepSessionRecord>>,
        ): String {
            return bySource.entries
                .sortedWith { a, b ->
                    val aHasStages = hasDetailedStages(a.value)
                    val bHasStages = hasDetailedStages(b.value)
                    if (aHasStages != bHasStages) {
                        return@sortedWith if (aHasStages) -1 else 1
                    }
                    val aAsleep = mergeSleepIntervalsSeconds(a.value.flatMap { extractAsleepIntervals(it) })
                    val bAsleep = mergeSleepIntervalsSeconds(b.value.flatMap { extractAsleepIntervals(it) })
                    if (aAsleep != bAsleep) {
                        return@sortedWith bAsleep.compareTo(aAsleep)
                    }
                    val aModified = a.value.maxOf { it.metadata.lastModifiedTime }
                    val bModified = b.value.maxOf { it.metadata.lastModifiedTime }
                    if (aModified != bModified) {
                        return@sortedWith bModified.compareTo(aModified)
                    }
                    a.key.compareTo(b.key)
                }
                .first()
                .key
        }

        private fun formatDurationCompact(totalMinutes: Int): String {
            val clamped = totalMinutes.coerceAtLeast(0)
            val hours = clamped / 60
            val minutes = clamped % 60
            return when {
                hours == 0 -> "${minutes}m"
                minutes == 0 -> "${hours}h"
                else -> "${hours}h ${minutes}m"
            }
        }

        internal fun buildSourceSummary(
            allSessions: List<SleepSessionRecord>,
            selectedSessions: List<SleepSessionRecord>,
            labelForPackage: (String) -> String,
        ): String? {
            if (selectedSessions.isEmpty()) return null
            val selectedLabels = selectedSessions
                .map { it.metadata.dataOrigin.packageName }
                .distinct()
                .map { pkg -> pkg to labelForPackage(pkg) }
                .sortedBy { it.second.lowercase() }
                .map { it.second }

            val allBySource = allSessions
                .filter { it.endTime.isAfter(it.startTime) }
                .groupBy { it.metadata.dataOrigin.packageName }
            if (allBySource.size <= 1) {
                return selectedLabels.joinToString(", ")
            }

            val allBreakdown = allBySource.entries
                .map { (pkg, sessions) ->
                    val minutes = (mergeSleepIntervalsSeconds(sessions.flatMap { extractAsleepIntervals(it) }) / 60L)
                        .toInt()
                        .coerceAtLeast(0)
                    labelForPackage(pkg) to minutes
                }
                .sortedBy { it.first.lowercase() }
                .joinToString(", ") { (label, mins) -> "$label ${formatDurationCompact(mins)}" }

            return "${selectedLabels.joinToString(", ")} (in Health Connect: $allBreakdown)"
        }

        /**
         * Partitions [sessions] into connected overlap clusters and selects a single winning
         * source package per cluster so overlapping nights from multiple apps are never merged
         * together, while non-overlapping sessions (e.g. a separate nap) are preserved.
         * If the preferred source is severely incomplete compared to another source in the same
         * cluster (< 50% as long and at least 60 min shorter), falls back to the better source.
         */
        internal fun selectSessionsBySourcePriority(
            sessions: List<SleepSessionRecord>,
            preferredSourcePackage: String? = null,
        ): List<SleepSessionRecord> {
            val valid = sessions
                .filter { it.endTime.isAfter(it.startTime) }
                .sortedWith(compareBy<SleepSessionRecord> { it.startTime }.thenBy { it.endTime })
            if (valid.isEmpty()) return emptyList()

            val clusters = mutableListOf<MutableList<SleepSessionRecord>>()
            var currentCluster = mutableListOf(valid[0])
            var clusterMaxEnd = valid[0].endTime

            for (i in 1 until valid.size) {
                val session = valid[i]
                if (session.startTime.isBefore(clusterMaxEnd)) {
                    currentCluster.add(session)
                    if (session.endTime.isAfter(clusterMaxEnd)) {
                        clusterMaxEnd = session.endTime
                    }
                } else {
                    clusters.add(currentCluster)
                    currentCluster = mutableListOf(session)
                    clusterMaxEnd = session.endTime
                }
            }
            clusters.add(currentCluster)

            val preferredClean = preferredSourcePackage?.takeIf { it.isNotBlank() }
            val selected = mutableListOf<SleepSessionRecord>()

            for (cluster in clusters) {
                val bySource = cluster.groupBy { it.metadata.dataOrigin.packageName }
                if (bySource.size <= 1) {
                    selected.addAll(cluster)
                    continue
                }

                val winningPackage = if (preferredClean != null && bySource.containsKey(preferredClean)) {
                    val preferredSessions = bySource.getValue(preferredClean)
                    val preferredAsleepSeconds = mergeSleepIntervalsSeconds(
                        preferredSessions.flatMap { extractAsleepIntervals(it) },
                    )
                    val bestOtherPackage = pickBestSourcePackage(bySource.filterKeys { it != preferredClean })
                    val bestOtherSessions = bySource.getValue(bestOtherPackage)
                    val bestOtherAsleepSeconds = mergeSleepIntervalsSeconds(
                        bestOtherSessions.flatMap { extractAsleepIntervals(it) },
                    )
                    val (preferredCoverage, preferredMissingStageSeconds) = stageCoverageStats(preferredSessions)
                    val (bestOtherCoverage, _) = stageCoverageStats(bestOtherSessions)

                    val isSeverelyIncomplete =
                        (bestOtherAsleepSeconds - preferredAsleepSeconds >= PARTIAL_CAPTURE_MIN_GAP_SECONDS) &&
                            (preferredAsleepSeconds * 2L < bestOtherAsleepSeconds)

                    val bestOtherHasCompleteStages =
                        hasDetailedStages(bestOtherSessions) &&
                            bestOtherCoverage >= COMPLETE_STAGE_MIN_COVERAGE &&
                            bestOtherAsleepSeconds * 2L >= preferredAsleepSeconds

                    val preferredMissingDetailedStages =
                        !hasDetailedStages(preferredSessions) && bestOtherHasCompleteStages

                    val preferredHasIncompleteStageCoverage =
                        preferredMissingStageSeconds >= INCOMPLETE_STAGE_MIN_MISSING_SECONDS &&
                            preferredCoverage < INCOMPLETE_STAGE_MAX_COVERAGE &&
                            bestOtherHasCompleteStages

                    val shouldFallback = isSeverelyIncomplete ||
                        preferredMissingDetailedStages ||
                        preferredHasIncompleteStageCoverage

                    if (shouldFallback) bestOtherPackage else preferredClean
                } else {
                    pickBestSourcePackage(bySource)
                }
                selected.addAll(bySource.getValue(winningPackage))
            }

            return selected
        }

        /**
         * Performs a mutually-exclusive sweep-line over detailed stages (Deep, REM, Light) in
         * [sessions] so overlapping stage spans are attributed to at most one category using
         * priority Deep > REM > Light. Returns Triple(remSeconds, lightSeconds, deepSeconds), or
         * null when no detailed stages are present.
         */
        private fun computeStageSeconds(sessions: List<SleepSessionRecord>): Triple<Long, Long, Long>? {
            val detailedStages = sessions
                .flatMap { it.stages }
                .filter { it.stage in DETAILED_STAGE_TYPES && it.endTime.isAfter(it.startTime) }
            if (detailedStages.isEmpty()) return null

            val boundaries = detailedStages
                .flatMap { listOf(it.startTime, it.endTime) }
                .distinct()
                .sorted()

            var remSeconds = 0L
            var lightSeconds = 0L
            var deepSeconds = 0L

            for (i in 0 until boundaries.lastIndex) {
                val t0 = boundaries[i]
                val t1 = boundaries[i + 1]
                if (!t1.isAfter(t0)) continue

                var hasDeep = false
                var hasRem = false
                var hasLight = false
                for (stage in detailedStages) {
                    if (!stage.startTime.isAfter(t0) && !stage.endTime.isBefore(t1)) {
                        when (stage.stage) {
                            SleepSessionRecord.STAGE_TYPE_DEEP -> hasDeep = true
                            SleepSessionRecord.STAGE_TYPE_REM -> hasRem = true
                            SleepSessionRecord.STAGE_TYPE_LIGHT -> hasLight = true
                        }
                    }
                }
                val spanSeconds = Duration.between(t0, t1).seconds.coerceAtLeast(0L)
                when {
                    hasDeep -> deepSeconds += spanSeconds
                    hasRem -> remSeconds += spanSeconds
                    hasLight -> lightSeconds += spanSeconds
                }
            }

            return Triple(remSeconds, lightSeconds, deepSeconds)
        }

        /**
         * Aggregates total asleep duration and, when stage-level data is present, total REM,
         * Light, and Deep sleep minutes across [sessions], selecting a single source per overlap
         * cluster (honoring [preferredSourcePackage] when present) and keeping stage buckets
         * mutually exclusive.
         */
        fun aggregateSleepSessions(
            sessions: List<SleepSessionRecord>,
            preferredSourcePackage: String? = null,
            labelForPackage: ((String) -> String)? = null,
        ): HealthConnectSleepData? {
            val selected = selectSessionsBySourcePriority(
                sessions = sessions,
                preferredSourcePackage = preferredSourcePackage,
            )
            if (selected.isEmpty()) return null

            val asleepIntervals = selected.flatMap { extractAsleepIntervals(it) }
            val totalSeconds = mergeSleepIntervalsSeconds(asleepIntervals)
            val totalMinutes = (totalSeconds / 60L).toInt().coerceAtLeast(0)

            val stageSeconds = computeStageSeconds(selected)
            val sourceSummary = labelForPackage?.let { labeler ->
                buildSourceSummary(
                    allSessions = sessions,
                    selectedSessions = selected,
                    labelForPackage = labeler,
                )
            }

            return HealthConnectSleepData(
                totalMinutes = totalMinutes,
                remMinutes = stageSeconds?.let { (it.first / 60L).toInt().coerceAtLeast(0) },
                lightMinutes = stageSeconds?.let { (it.second / 60L).toInt().coerceAtLeast(0) },
                deepMinutes = stageSeconds?.let { (it.third / 60L).toInt().coerceAtLeast(0) },
                sourceSummary = sourceSummary,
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
