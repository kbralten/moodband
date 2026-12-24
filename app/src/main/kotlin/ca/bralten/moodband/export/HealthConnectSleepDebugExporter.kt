package ca.bralten.moodband.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import ca.bralten.moodband.data.health.HealthConnectSleepRepository
import ca.bralten.moodband.domain.time.EffectiveDateResolver
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class GeneratedDebugSleepExport(
    val file: File,
    val contentUri: Uri,
    val recordCount: Int,
)

class HealthConnectSleepDebugExporter(
    private val context: Context,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    suspend fun exportRawSleepRecords(
        records: List<SleepSessionRecord>,
        preferredSourcePackage: String?,
        labelForPackage: (String) -> String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): GeneratedDebugSleepExport = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outputFile = File(exportDir, "moodband_hc_sleep_debug.json")
        val content = buildDebugJson(
            records = records,
            preferredSourcePackage = preferredSourcePackage,
            labelForPackage = labelForPackage,
            zoneId = zoneId,
            exportedAt = Instant.now(clock),
        )
        outputFile.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outputFile,
        )
        GeneratedDebugSleepExport(
            file = outputFile,
            contentUri = uri,
            recordCount = records.size,
        )
    }

    companion object {
        fun buildDebugJson(
            records: List<SleepSessionRecord>,
            preferredSourcePackage: String?,
            labelForPackage: (String) -> String,
            zoneId: ZoneId,
            exportedAt: Instant,
        ): String {
            val sb = StringBuilder()
            sb.append("{\n")
            appendKeyValue(sb, 1, "exportedAt", jsonString(exportedAt.toString()), trailingComma = true)
            appendKeyValue(sb, 1, "zoneId", jsonString(zoneId.id), trailingComma = true)
            appendKeyValue(sb, 1, "preferredSourcePackage", jsonNullableString(preferredSourcePackage), trailingComma = true)
            appendKeyValue(sb, 1, "totalRecords", records.size.toString(), trailingComma = true)

            // sources
            val sourceCounts = records
                .groupingBy { it.metadata.dataOrigin.packageName }
                .eachCount()
                .entries
                .map { (pkg, count) -> Triple(pkg, labelForPackage(pkg), count) }
                .sortedWith(compareBy<Triple<String, String, Int>> { it.second.lowercase(Locale.US) }.thenBy { it.first })

            indent(sb, 1).append("\"sources\": [")
            if (sourceCounts.isEmpty()) {
                sb.append("],\n")
            } else {
                sb.append('\n')
                sourceCounts.forEachIndexed { index, (pkg, appName, count) ->
                    indent(sb, 2).append("{\n")
                    appendKeyValue(sb, 3, "packageName", jsonString(pkg), trailingComma = true)
                    appendKeyValue(sb, 3, "appName", jsonString(appName), trailingComma = true)
                    appendKeyValue(sb, 3, "recordCount", count.toString(), trailingComma = false)
                    indent(sb, 2).append('}')
                    if (index < sourceCounts.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                indent(sb, 1).append("],\n")
            }

            // aggregatedByWakeDate
            val byWakeDate = records
                .groupBy { record -> EffectiveDateResolver.sleepWakeUpDate(record.endTime.atZone(zoneId)) }
                .toSortedMap()

            indent(sb, 1).append("\"aggregatedByWakeDate\": [")
            if (byWakeDate.isEmpty()) {
                sb.append("],\n")
            } else {
                sb.append('\n')
                val dateEntries = byWakeDate.entries.toList()
                dateEntries.forEachIndexed { index, (wakeDate, dateRecords) ->
                    val aggregated = HealthConnectSleepRepository.aggregateSleepSessions(
                        sessions = dateRecords,
                        preferredSourcePackage = preferredSourcePackage,
                        labelForPackage = labelForPackage,
                    )
                    indent(sb, 2).append("{\n")
                    appendKeyValue(sb, 3, "wakeDate", jsonString(wakeDate.toString()), trailingComma = true)
                    appendKeyValue(sb, 3, "recordCount", dateRecords.size.toString(), trailingComma = true)
                    appendKeyValue(sb, 3, "selectedSourceSummary", jsonNullableString(aggregated?.sourceSummary), trailingComma = true)
                    appendKeyValue(sb, 3, "totalMinutes", aggregated?.totalMinutes?.toString() ?: "null", trailingComma = true)
                    appendKeyValue(sb, 3, "deepMinutes", aggregated?.deepMinutes?.toString() ?: "null", trailingComma = true)
                    appendKeyValue(sb, 3, "remMinutes", aggregated?.remMinutes?.toString() ?: "null", trailingComma = true)
                    appendKeyValue(sb, 3, "lightMinutes", aggregated?.lightMinutes?.toString() ?: "null", trailingComma = false)
                    indent(sb, 2).append('}')
                    if (index < dateEntries.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                indent(sb, 1).append("],\n")
            }

            // records
            val sortedRecords = records.sortedWith(
                compareBy<SleepSessionRecord> { it.startTime }
                    .thenBy { it.endTime }
                    .thenBy { it.metadata.dataOrigin.packageName },
            )
            indent(sb, 1).append("\"records\": [")
            if (sortedRecords.isEmpty()) {
                sb.append("]\n")
            } else {
                sb.append('\n')
                sortedRecords.forEachIndexed { index, record ->
                    val meta = record.metadata
                    val pkg = meta.dataOrigin.packageName
                    val wakeDate = EffectiveDateResolver.sleepWakeUpDate(record.endTime.atZone(zoneId))
                    val sessionDurationMinutes = (Duration.between(record.startTime, record.endTime).seconds / 60L)
                        .toInt()
                        .coerceAtLeast(0)
                    val asleepMinutes = (
                        HealthConnectSleepRepository.mergeSleepIntervalsSeconds(
                            HealthConnectSleepRepository.extractAsleepIntervals(record),
                        ) / 60L
                        ).toInt().coerceAtLeast(0)

                    indent(sb, 2).append("{\n")
                    appendKeyValue(sb, 3, "wakeDate", jsonString(wakeDate.toString()), trailingComma = true)
                    appendKeyValue(sb, 3, "id", jsonString(meta.id), trailingComma = true)
                    appendKeyValue(sb, 3, "clientRecordId", jsonNullableString(meta.clientRecordId), trailingComma = true)
                    appendKeyValue(sb, 3, "clientRecordVersion", meta.clientRecordVersion.toString(), trailingComma = true)
                    appendKeyValue(sb, 3, "dataOriginPackage", jsonString(pkg), trailingComma = true)
                    appendKeyValue(sb, 3, "dataOriginAppName", jsonString(labelForPackage(pkg)), trailingComma = true)
                    appendKeyValue(sb, 3, "recordingMethod", jsonString(recordingMethodName(meta.recordingMethod)), trailingComma = true)
                    appendKeyValue(sb, 3, "lastModifiedTime", jsonString(meta.lastModifiedTime.toString()), trailingComma = true)

                    val device = meta.device
                    if (device == null) {
                        appendKeyValue(sb, 3, "device", "null", trailingComma = true)
                    } else {
                        indent(sb, 3).append("\"device\": {\n")
                        appendKeyValue(sb, 4, "manufacturer", jsonNullableString(device.manufacturer), trailingComma = true)
                        appendKeyValue(sb, 4, "model", jsonNullableString(device.model), trailingComma = true)
                        appendKeyValue(sb, 4, "type", device.type.toString(), trailingComma = false)
                        indent(sb, 3).append("},\n")
                    }

                    appendKeyValue(sb, 3, "startTime", jsonString(record.startTime.toString()), trailingComma = true)
                    appendKeyValue(sb, 3, "startZoneOffset", jsonNullableString(record.startZoneOffset?.toString()), trailingComma = true)
                    appendKeyValue(sb, 3, "endTime", jsonString(record.endTime.toString()), trailingComma = true)
                    appendKeyValue(sb, 3, "endZoneOffset", jsonNullableString(record.endZoneOffset?.toString()), trailingComma = true)
                    appendKeyValue(sb, 3, "sessionDurationMinutes", sessionDurationMinutes.toString(), trailingComma = true)
                    appendKeyValue(sb, 3, "asleepMinutes", asleepMinutes.toString(), trailingComma = true)
                    appendKeyValue(sb, 3, "title", jsonNullableString(record.title), trailingComma = true)
                    appendKeyValue(sb, 3, "notes", jsonNullableString(record.notes), trailingComma = true)
                    appendKeyValue(sb, 3, "stageCount", record.stages.size.toString(), trailingComma = true)

                    indent(sb, 3).append("\"stages\": [")
                    if (record.stages.isEmpty()) {
                        sb.append("]\n")
                    } else {
                        sb.append('\n')
                        record.stages.forEachIndexed { sIdx, stage ->
                            val durationSeconds = Duration.between(stage.startTime, stage.endTime).seconds.coerceAtLeast(0L)
                            indent(sb, 4).append("{\n")
                            appendKeyValue(sb, 5, "stage", jsonString(stageTypeName(stage.stage)), trailingComma = true)
                            appendKeyValue(sb, 5, "stageCode", stage.stage.toString(), trailingComma = true)
                            appendKeyValue(sb, 5, "startTime", jsonString(stage.startTime.toString()), trailingComma = true)
                            appendKeyValue(sb, 5, "endTime", jsonString(stage.endTime.toString()), trailingComma = true)
                            appendKeyValue(sb, 5, "durationSeconds", durationSeconds.toString(), trailingComma = false)
                            indent(sb, 4).append('}')
                            if (sIdx < record.stages.lastIndex) sb.append(',')
                            sb.append('\n')
                        }
                        indent(sb, 3).append("]\n")
                    }

                    indent(sb, 2).append('}')
                    if (index < sortedRecords.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                indent(sb, 1).append("]\n")
            }

            sb.append("}\n")
            return sb.toString()
        }

        private fun recordingMethodName(method: Int): String {
            return when (method) {
                Metadata.RECORDING_METHOD_UNKNOWN -> "UNKNOWN"
                Metadata.RECORDING_METHOD_ACTIVELY_RECORDED -> "ACTIVELY_RECORDED"
                Metadata.RECORDING_METHOD_AUTOMATICALLY_RECORDED -> "AUTOMATICALLY_RECORDED"
                Metadata.RECORDING_METHOD_MANUAL_ENTRY -> "MANUAL_ENTRY"
                else -> "METHOD_$method"
            }
        }

        private fun stageTypeName(stage: Int): String {
            return when (stage) {
                SleepSessionRecord.STAGE_TYPE_UNKNOWN -> "UNKNOWN"
                SleepSessionRecord.STAGE_TYPE_AWAKE -> "AWAKE"
                SleepSessionRecord.STAGE_TYPE_SLEEPING -> "SLEEPING"
                SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> "OUT_OF_BED"
                SleepSessionRecord.STAGE_TYPE_LIGHT -> "LIGHT"
                SleepSessionRecord.STAGE_TYPE_DEEP -> "DEEP"
                SleepSessionRecord.STAGE_TYPE_REM -> "REM"
                SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED -> "AWAKE_IN_BED"
                else -> "STAGE_$stage"
            }
        }

        private fun indent(sb: StringBuilder, level: Int): StringBuilder {
            repeat(level) { sb.append("  ") }
            return sb
        }

        private fun appendKeyValue(
            sb: StringBuilder,
            level: Int,
            key: String,
            rawJsonValue: String,
            trailingComma: Boolean,
        ) {
            indent(sb, level)
                .append(jsonString(key))
                .append(": ")
                .append(rawJsonValue)
            if (trailingComma) sb.append(',')
            sb.append('\n')
        }

        private fun jsonNullableString(value: String?): String =
            if (value == null) "null" else jsonString(value)

        internal fun jsonString(value: String): String {
            val out = StringBuilder(value.length + 2)
            out.append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> out.append("\\\"")
                    '\\' -> out.append("\\\\")
                    '\b' -> out.append("\\b")
                    '\u000C' -> out.append("\\f")
                    '\n' -> out.append("\\n")
                    '\r' -> out.append("\\r")
                    '\t' -> out.append("\\t")
                    else -> {
                        if (ch.code < 0x20) {
                            out.append(String.format(Locale.US, "\\u%04x", ch.code))
                        } else {
                            out.append(ch)
                        }
                    }
                }
            }
            out.append('"')
            return out.toString()
        }
    }
}
