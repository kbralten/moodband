package ca.bralten.moodband.data.exchange

import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
data class MoodbandBatchEnvelopeV1(
    val schemaVersion: Int = MoodbandFileCodec.CURRENT_SCHEMA_VERSION,
    val appVersionCode: Int = 1,
    val exportedAtEpochMillis: Long,
    val subjectId: String,
    val observerId: String,
    val observerLabel: String = "",
    val entries: List<ObserverEntryDto> = emptyList(),
)

@Serializable
data class ObserverEntryDto(
    val logDate: String,
    val baselineMood: Int? = null,
    val transientHigh: Int? = null,
    val transientLow: Int? = null,
    val note: String = "",
    val indicators: Map<String, Int> = emptyMap(),
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val moodMode: String = MoodLoggingMode.FULL_DAY.name,
    val morningMood: Int? = null,
    val afternoonMood: Int? = null,
    val eveningMood: Int? = null,
)

sealed interface MoodbandDecodeResult {
    data class Success(val envelope: MoodbandBatchEnvelopeV1) : MoodbandDecodeResult
    data class Error(val message: String) : MoodbandDecodeResult
}

object MoodbandFileCodec {
    const val CURRENT_SCHEMA_VERSION = 2
    const val FILE_EXTENSION = "moodband"
    const val MIME_TYPE = "application/vnd.moodband+json"
    private const val MAX_DECOMPRESSED_BYTES = 16 * 1024 * 1024 // 16 MB safety cap

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeGzipped(envelope: MoodbandBatchEnvelopeV1): ByteArray {
        val jsonText = json.encodeToString(MoodbandBatchEnvelopeV1.serializer(), envelope)
        val jsonBytes = jsonText.toByteArray(Charsets.UTF_8)
        val output = ByteArrayOutputStream()
        GZIPOutputStream(output).use { gzip ->
            gzip.write(jsonBytes)
        }
        return output.toByteArray()
    }

    fun decode(rawBytes: ByteArray): MoodbandDecodeResult {
        if (rawBytes.isEmpty()) {
            return MoodbandDecodeResult.Error("The selected .moodband file is empty.")
        }

        val jsonBytes = try {
            if (isGzipped(rawBytes)) {
                decompressWithLimit(rawBytes)
            } else {
                if (rawBytes.size > MAX_DECOMPRESSED_BYTES) {
                    return MoodbandDecodeResult.Error("The selected file exceeds the 16 MB safety limit.")
                }
                rawBytes
            }
        } catch (t: Throwable) {
            return MoodbandDecodeResult.Error("Could not decompress .moodband file: ${t.message ?: "corrupt data"}")
        }

        val jsonText = jsonBytes.toString(Charsets.UTF_8)
        val rootObject = try {
            json.parseToJsonElement(jsonText).jsonObject
        } catch (t: Throwable) {
            return MoodbandDecodeResult.Error("Invalid .moodband file: unreadable JSON content.")
        }

        val schemaVersion = rootObject["schemaVersion"]?.jsonPrimitive?.intOrNull
            ?: return MoodbandDecodeResult.Error("Invalid .moodband file: missing schemaVersion.")

        if (schemaVersion < 1) {
            return MoodbandDecodeResult.Error("Invalid .moodband file: unsupported schemaVersion ($schemaVersion).")
        }
        if (schemaVersion > CURRENT_SCHEMA_VERSION) {
            return MoodbandDecodeResult.Error(
                "This .moodband file uses a newer format (v$schemaVersion). Please update Moodband to import it.",
            )
        }

        val migrated = migrateToLatest(rootObject, schemaVersion)
        val envelope = try {
            json.decodeFromJsonElement<MoodbandBatchEnvelopeV1>(migrated)
        } catch (t: Throwable) {
            return MoodbandDecodeResult.Error("Invalid .moodband payload: ${t.message ?: "schema mismatch"}")
        }

        if (envelope.subjectId.isBlank()) {
            return MoodbandDecodeResult.Error("Invalid .moodband file: missing subjectId.")
        }
        if (envelope.observerId.isBlank()) {
            return MoodbandDecodeResult.Error("Invalid .moodband file: missing observerId.")
        }
        for (entry in envelope.entries) {
            val validDate = runCatching { LocalDate.parse(entry.logDate) }.isSuccess
            if (!validDate) {
                return MoodbandDecodeResult.Error("Invalid .moodband file: bad date '${entry.logDate}'.")
            }
            if (!MoodLoggingMode.isValidKey(entry.moodMode)) {
                return MoodbandDecodeResult.Error("Invalid .moodband file: unsupported moodMode '${entry.moodMode}'.")
            }
        }

        return MoodbandDecodeResult.Success(envelope)
    }

    /**
     * Sequential migration seam for envelope versions (e.g. v1 -> v2).
     */
    private fun migrateToLatest(root: JsonObject, fromVersion: Int): JsonObject {
        var current = root
        var version = fromVersion
        while (version < CURRENT_SCHEMA_VERSION) {
            current = when (version) {
                1 -> buildJsonObject {
                    for ((k, v) in current) {
                        if (k == "schemaVersion") {
                            put(k, JsonPrimitive(2))
                        } else {
                            put(k, v)
                        }
                    }
                }
                else -> current
            }
            version++
        }
        return current
    }

    fun toDomainLogs(
        envelope: MoodbandBatchEnvelopeV1,
        targetSubjectId: String = envelope.subjectId,
    ): List<ObserverLog> {
        return envelope.entries.map { dto ->
            val knownScores = LinkedHashMap<OrthogonalIndicator, Int>()
            val unknownScores = LinkedHashMap<String, Int>()
            for ((rawKey, severity) in dto.indicators) {
                if (severity !in 1..OrthogonalIndicator.MAX_SEVERITY) continue
                val cleanKey = rawKey.trim()
                if (cleanKey.isEmpty()) continue
                val resolved = OrthogonalIndicator.fromKey(cleanKey)
                if (resolved != null) {
                    knownScores[resolved] = severity
                } else {
                    unknownScores[cleanKey] = severity
                }
            }
            val mode = MoodLoggingMode.fromKey(dto.moodMode)
            val isThreePeriod = mode == MoodLoggingMode.THREE_PERIOD
            ObserverLog(
                date = LocalDate.parse(dto.logDate),
                subjectId = targetSubjectId,
                observerId = envelope.observerId,
                observerLabel = envelope.observerLabel,
                baselineMood = if (isThreePeriod) null else dto.baselineMood,
                transientHigh = if (isThreePeriod) null else dto.transientHigh,
                transientLow = if (isThreePeriod) null else dto.transientLow,
                note = dto.note,
                indicatorScores = knownScores,
                unknownIndicatorScores = unknownScores,
                createdAtEpochMillis = dto.createdAtEpochMillis,
                updatedAtEpochMillis = dto.updatedAtEpochMillis,
                moodMode = mode,
                morningMood = if (isThreePeriod) dto.morningMood else null,
                afternoonMood = if (isThreePeriod) dto.afternoonMood else null,
                eveningMood = if (isThreePeriod) dto.eveningMood else null,
            )
        }
    }

    fun fromDomainLogs(
        subjectId: String,
        observerId: String,
        observerLabel: String,
        logs: List<ObserverLog>,
        appVersionCode: Int,
        exportedAtEpochMillis: Long,
    ): MoodbandBatchEnvelopeV1 {
        val dtos = logs.sortedBy { it.date }.map { log ->
            val mergedIndicators = LinkedHashMap<String, Int>()
            for ((ind, sev) in log.indicatorScores) {
                if (sev in 1..OrthogonalIndicator.MAX_SEVERITY) {
                    mergedIndicators[ind.name] = sev
                }
            }
            for ((rawId, sev) in log.unknownIndicatorScores) {
                if (sev in 1..OrthogonalIndicator.MAX_SEVERITY) {
                    mergedIndicators[rawId] = sev
                }
            }
            val isThreePeriod = log.moodMode == MoodLoggingMode.THREE_PERIOD
            ObserverEntryDto(
                logDate = log.date.toString(),
                baselineMood = if (isThreePeriod) null else log.baselineMood,
                transientHigh = if (isThreePeriod) null else log.transientHigh,
                transientLow = if (isThreePeriod) null else log.transientLow,
                note = log.note,
                indicators = mergedIndicators,
                createdAtEpochMillis = log.createdAtEpochMillis,
                updatedAtEpochMillis = log.updatedAtEpochMillis,
                moodMode = log.moodMode.name,
                morningMood = if (isThreePeriod) log.morningMood else null,
                afternoonMood = if (isThreePeriod) log.afternoonMood else null,
                eveningMood = if (isThreePeriod) log.eveningMood else null,
            )
        }
        return MoodbandBatchEnvelopeV1(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            appVersionCode = appVersionCode.coerceAtLeast(1),
            exportedAtEpochMillis = exportedAtEpochMillis,
            subjectId = subjectId,
            observerId = observerId,
            observerLabel = observerLabel.trim(),
            entries = dtos,
        )
    }

    fun isGzipped(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()

    private fun decompressWithLimit(gzipped: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        GZIPInputStream(ByteArrayInputStream(gzipped)).use { gzip ->
            while (true) {
                val read = gzip.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_DECOMPRESSED_BYTES) {
                    throw IllegalStateException("File exceeds 16 MB safety limit.")
                }
                output.write(buffer, 0, read)
            }
        }
        return output.toByteArray()
    }
}
