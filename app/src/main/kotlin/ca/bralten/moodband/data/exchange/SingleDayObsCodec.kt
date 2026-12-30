package ca.bralten.moodband.data.exchange

import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLDecoder
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class SingleDayObsPayloadV1(
    val schemaVersion: Int = SingleDayObsCodec.CURRENT_VERSION,
    val appVersionCode: Int = 1,
    val subjectId: String,
    val observerId: String,
    val observerLabel: String = "",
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

sealed interface SingleDayObsParseResult {
    data class Success(val payload: SingleDayObsPayloadV1) : SingleDayObsParseResult
    data class Error(val message: String) : SingleDayObsParseResult
}

/**
 * Pure-JVM codec for single-day Observer -> Primary quick-override links:
 * `moodband://obs?v=2&d=<YYYYMMDD>&p=<base64url_payload>`
 * Reads both v1 (legacy FULL_DAY) and v2 payloads; always emits v2.
 */
object SingleDayObsCodec {
    const val SCHEME = "moodband"
    const val HOST_OBS = "obs"
    const val CURRENT_VERSION = 2

    private const val MAX_DECOMPRESSED_BYTES = 256 * 1024 // 256 KB safety cap
    private val compactDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun encode(
        log: ObserverLog,
        appVersionCode: Int = 1,
    ): String {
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
        val payload = SingleDayObsPayloadV1(
            schemaVersion = CURRENT_VERSION,
            appVersionCode = appVersionCode.coerceAtLeast(1),
            subjectId = log.subjectId,
            observerId = log.observerId,
            observerLabel = log.observerLabel.trim(),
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
        val rawJsonBytes = json.encodeToString(SingleDayObsPayloadV1.serializer(), payload)
            .toByteArray(Charsets.UTF_8)
        val gzippedBytes = ByteArrayOutputStream().use { out ->
            GZIPOutputStream(out).use { it.write(rawJsonBytes) }
            out.toByteArray()
        }
        val compactBytes = if (gzippedBytes.size < rawJsonBytes.size) gzippedBytes else rawJsonBytes
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(compactBytes)
        val compactDate = log.date.format(compactDateFormatter)
        return "$SCHEME://$HOST_OBS?v=$CURRENT_VERSION&d=$compactDate&p=$encoded"
    }

    fun parse(rawUri: String): SingleDayObsParseResult {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) {
            return SingleDayObsParseResult.Error("Observer link is empty.")
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return SingleDayObsParseResult.Error("Observer link is malformed.")

        if (!SCHEME.equals(uri.scheme, ignoreCase = true) ||
            !HOST_OBS.equals(uri.host, ignoreCase = true)
        ) {
            return SingleDayObsParseResult.Error("Not a valid Moodband observer link (expected moodband://obs).")
        }

        val params = parseQueryParams(uri.rawQuery)
        val versionStr = params["v"]
            ?: return SingleDayObsParseResult.Error("Observer link is missing schema version.")
        val version = versionStr.toIntOrNull()
            ?: return SingleDayObsParseResult.Error("Observer link has an invalid schema version.")
        if (version < 1) {
            return SingleDayObsParseResult.Error("Observer link has an unsupported version ($version).")
        }
        if (version > CURRENT_VERSION) {
            return SingleDayObsParseResult.Error(
                "Update Moodband to open this newer observer link (format v$version).",
            )
        }

        val rawPayload = params["p"]?.trim().orEmpty()
        if (rawPayload.isEmpty()) {
            return SingleDayObsParseResult.Error("Observer link is missing payload data.")
        }

        val decodedBytes = try {
            Base64.getUrlDecoder().decode(rawPayload)
        } catch (_: IllegalArgumentException) {
            return SingleDayObsParseResult.Error("Observer link payload is corrupt (invalid base64).")
        }

        val jsonBytes = try {
            if (MoodbandFileCodec.isGzipped(decodedBytes)) {
                decompressWithLimit(decodedBytes)
            } else {
                if (decodedBytes.size > MAX_DECOMPRESSED_BYTES) {
                    return SingleDayObsParseResult.Error("Observer link payload exceeds the safety limit.")
                }
                decodedBytes
            }
        } catch (t: Throwable) {
            return SingleDayObsParseResult.Error(
                "Could not decompress observer link: ${t.message ?: "corrupt data"}",
            )
        }

        val rootObject = try {
            json.parseToJsonElement(jsonBytes.toString(Charsets.UTF_8)).jsonObject
        } catch (_: Throwable) {
            return SingleDayObsParseResult.Error("Observer link contains unreadable JSON.")
        }

        val payloadSchemaVersion = rootObject["schemaVersion"]?.jsonPrimitive?.intOrNull ?: version
        if (payloadSchemaVersion < 1) {
            return SingleDayObsParseResult.Error("Observer payload has an unsupported schema version.")
        }
        if (payloadSchemaVersion > CURRENT_VERSION) {
            return SingleDayObsParseResult.Error(
                "Update Moodband to open this newer observer link (format v$payloadSchemaVersion).",
            )
        }

        val migrated = migrateToLatest(rootObject, payloadSchemaVersion)
        val rawPayloadObj = try {
            json.decodeFromJsonElement<SingleDayObsPayloadV1>(migrated)
        } catch (t: Throwable) {
            return SingleDayObsParseResult.Error("Invalid observer payload: ${t.message ?: "schema mismatch"}")
        }
        val payload = rawPayloadObj.copy(schemaVersion = payloadSchemaVersion)

        if (!MoodLoggingMode.isValidKey(payload.moodMode)) {
            return SingleDayObsParseResult.Error("Observer link has an unsupported moodMode '${payload.moodMode}'.")
        }

        if (payload.subjectId.isBlank()) {
            return SingleDayObsParseResult.Error("Observer link is missing subjectId.")
        }
        if (payload.observerId.isBlank()) {
            return SingleDayObsParseResult.Error("Observer link is missing observerId.")
        }
        val parsedLogDate = runCatching { LocalDate.parse(payload.logDate) }.getOrNull()
            ?: return SingleDayObsParseResult.Error("Observer link has an invalid date '${payload.logDate}'.")

        val dParam = params["d"]?.trim().orEmpty()
        if (dParam.isNotEmpty()) {
            val parsedParamDate = runCatching { LocalDate.parse(dParam, compactDateFormatter) }.getOrNull()
                ?: return SingleDayObsParseResult.Error("Observer link has an invalid date parameter '$dParam'.")
            if (parsedParamDate != parsedLogDate) {
                return SingleDayObsParseResult.Error("Observer link date mismatch between parameter and payload.")
            }
        }

        return SingleDayObsParseResult.Success(payload)
    }

    /**
     * Wraps a single-day override into a 1-entry [MoodbandBatchEnvelopeV1] so Primary reuses
     * the exact same preview, mismatch confirmation, and idempotent commit pipeline.
     */
    fun toBatchEnvelope(payload: SingleDayObsPayloadV1): MoodbandBatchEnvelopeV1 {
        return MoodbandBatchEnvelopeV1(
            schemaVersion = MoodbandFileCodec.CURRENT_SCHEMA_VERSION,
            appVersionCode = payload.appVersionCode,
            exportedAtEpochMillis = payload.updatedAtEpochMillis,
            subjectId = payload.subjectId,
            observerId = payload.observerId,
            observerLabel = payload.observerLabel,
            entries = listOf(
                ObserverEntryDto(
                    logDate = payload.logDate,
                    baselineMood = payload.baselineMood,
                    transientHigh = payload.transientHigh,
                    transientLow = payload.transientLow,
                    note = payload.note,
                    indicators = payload.indicators,
                    createdAtEpochMillis = payload.createdAtEpochMillis,
                    updatedAtEpochMillis = payload.updatedAtEpochMillis,
                    moodMode = payload.moodMode,
                    morningMood = payload.morningMood,
                    afternoonMood = payload.afternoonMood,
                    eveningMood = payload.eveningMood,
                ),
            ),
        )
    }

    private fun migrateToLatest(root: JsonObject, fromVersion: Int): JsonObject {
        var current = root
        var version = fromVersion
        while (version < CURRENT_VERSION) {
            current = when (version) {
                else -> current
            }
            version++
        }
        return current
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split("&")) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val rawValue = if (idx >= 0) pair.substring(idx + 1) else ""
            val decodedKey = runCatching { URLDecoder.decode(key, Charsets.UTF_8.name()) }.getOrDefault(key)
            val decodedValue = runCatching { URLDecoder.decode(rawValue, Charsets.UTF_8.name()) }.getOrDefault(rawValue)
            result[decodedKey] = decodedValue
        }
        return result
    }

    private fun decompressWithLimit(gzipped: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var total = 0
        GZIPInputStream(ByteArrayInputStream(gzipped)).use { gzip ->
            while (true) {
                val read = gzip.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_DECOMPRESSED_BYTES) {
                    throw IllegalStateException("Payload exceeds 256 KB safety limit.")
                }
                output.write(buffer, 0, read)
            }
        }
        return output.toByteArray()
    }
}
