package ca.bralten.moodband.data.exchange

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.ObserverBatchImportCommitResult
import ca.bralten.moodband.domain.model.ObserverLog
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ObserverExportRange {
    SINCE_LAST_EXPORT,
    LAST_30_DAYS,
    ALL_DATA,
}

data class GeneratedMoodbandFile(
    val file: File,
    val contentUri: Uri,
    val exportedAtEpochMillis: Long,
    val entryCount: Int,
)

data class ObserverImportPreview(
    val envelope: MoodbandBatchEnvelopeV1,
    val totalEntries: Int,
    val newCount: Int,
    val updatedCount: Int,
    val skippedCount: Int,
    val earliestDate: LocalDate?,
    val latestDate: LocalDate?,
    val unknownIndicatorIds: Set<String>,
    val isSubjectIdMismatch: Boolean,
)

class ObserverSyncManager(
    private val context: Context,
    private val observerLogRepository: ObserverLogRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    fun getAppVersionCode(): Int = readAppVersionCode(context)

    suspend fun exportBatchFile(
        subjectId: String,
        observerId: String,
        observerLabel: String,
        logs: List<ObserverLog>,
    ): GeneratedMoodbandFile = withContext(Dispatchers.IO) {
        val nowMillis = clock.millis()
        val envelope = MoodbandFileCodec.fromDomainLogs(
            subjectId = subjectId,
            observerId = observerId,
            observerLabel = observerLabel,
            logs = logs,
            appVersionCode = getAppVersionCode(),
            exportedAtEpochMillis = nowMillis,
        )
        val payload = MoodbandFileCodec.encodeGzipped(envelope)
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(nowMillis))
        val outputFile = File(exportDir, "moodband_observer_$stamp.${MoodbandFileCodec.FILE_EXTENSION}")
        outputFile.writeBytes(payload)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outputFile,
        )
        GeneratedMoodbandFile(
            file = outputFile,
            contentUri = uri,
            exportedAtEpochMillis = nowMillis,
            entryCount = logs.size,
        )
    }

    suspend fun analyzeImport(
        envelope: MoodbandBatchEnvelopeV1,
        localSubjectId: String,
    ): ObserverImportPreview = withContext(Dispatchers.IO) {
        val incoming = MoodbandFileCodec.toDomainLogs(envelope, targetSubjectId = localSubjectId)
            .groupBy { it.date }
            .values
            .map { dayLogs -> dayLogs.maxBy { it.updatedAtEpochMillis } }
            .sortedBy { it.date }

        val existingByDate = observerLogRepository
            .getLogsForObserverAndSubject(envelope.observerId, localSubjectId)
            .associateBy { it.date }

        var newCount = 0
        var updatedCount = 0
        var skippedCount = 0
        val unknownIds = LinkedHashSet<String>()

        for (log in incoming) {
            unknownIds.addAll(log.unknownIndicatorScores.keys)
            val existing = existingByDate[log.date]
            when {
                existing == null -> newCount++
                log.updatedAtEpochMillis > existing.updatedAtEpochMillis -> updatedCount++
                else -> skippedCount++
            }
        }

        ObserverImportPreview(
            envelope = envelope,
            totalEntries = incoming.size,
            newCount = newCount,
            updatedCount = updatedCount,
            skippedCount = skippedCount,
            earliestDate = incoming.firstOrNull()?.date,
            latestDate = incoming.lastOrNull()?.date,
            unknownIndicatorIds = unknownIds,
            isSubjectIdMismatch = localSubjectId.isNotBlank() && envelope.subjectId != localSubjectId,
        )
    }

    suspend fun commitImport(
        envelope: MoodbandBatchEnvelopeV1,
        localSubjectId: String,
    ): ObserverBatchImportCommitResult = withContext(Dispatchers.IO) {
        val incoming = MoodbandFileCodec.toDomainLogs(envelope, targetSubjectId = localSubjectId)
        observerLogRepository.importObserverBatch(
            targetSubjectId = localSubjectId,
            observerId = envelope.observerId,
            observerLabel = envelope.observerLabel,
            incomingLogs = incoming,
        )
    }

    companion object {
        fun filterForExport(
            logs: List<ObserverLog>,
            range: ObserverExportRange,
            lastExportedAtEpochMillis: Long,
            today: LocalDate,
        ): List<ObserverLog> {
            return when (range) {
                ObserverExportRange.SINCE_LAST_EXPORT -> {
                    if (lastExportedAtEpochMillis <= 0L) {
                        logs
                    } else {
                        logs.filter { it.updatedAtEpochMillis > lastExportedAtEpochMillis }
                    }
                }
                ObserverExportRange.LAST_30_DAYS -> {
                    val cutoff = today.minusDays(29)
                    logs.filter { !it.date.isBefore(cutoff) }
                }
                ObserverExportRange.ALL_DATA -> logs
            }.sortedBy { it.date }
        }

        fun readAppVersionCode(context: Context): Int = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            PackageInfoCompat.getLongVersionCode(info).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
        }.getOrDefault(1)
    }
}
