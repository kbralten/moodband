package ca.bralten.moodband.data.exchange

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

data class SyncRequestPayload(
    val schemaVersion: Int,
    val subjectId: String,
    val recommendedRange: ObserverExportRange = ObserverExportRange.SINCE_LAST_EXPORT,
    val requestedWindowDays: Int? = null,
)

sealed interface SyncRequestParseResult {
    data class Success(val payload: SyncRequestPayload) : SyncRequestParseResult
    data class Error(val message: String) : SyncRequestParseResult
}

/**
 * Pure-JVM codec for Primary -> Companion sync request deep links:
 * `moodband://sync?v=1&s=<subjectId>&r=<since_last|last_30|all>[&n=<windowDays>]`
 */
object SyncRequestCodec {
    const val SCHEME = "moodband"
    const val HOST_SYNC = "sync"
    const val CURRENT_VERSION = 1

    private const val RANGE_SINCE_LAST = "since_last"
    private const val RANGE_LAST_30 = "last_30"
    private const val RANGE_ALL = "all"

    fun encode(
        subjectId: String,
        recommendedRange: ObserverExportRange = ObserverExportRange.SINCE_LAST_EXPORT,
        requestedWindowDays: Int? = null,
    ): String {
        val cleanSubject = subjectId.trim()
        require(cleanSubject.isNotEmpty()) { "subjectId must not be blank" }
        val encodedSubject = URLEncoder.encode(cleanSubject, Charsets.UTF_8.name())
        val rangeSlug = when (recommendedRange) {
            ObserverExportRange.SINCE_LAST_EXPORT -> RANGE_SINCE_LAST
            ObserverExportRange.LAST_30_DAYS -> RANGE_LAST_30
            ObserverExportRange.ALL_DATA -> RANGE_ALL
        }
        return buildString {
            append("$SCHEME://$HOST_SYNC?v=$CURRENT_VERSION")
            append("&s=$encodedSubject")
            append("&r=$rangeSlug")
            if (requestedWindowDays != null) {
                append("&n=${requestedWindowDays.coerceIn(1, 365)}")
            }
        }
    }

    fun buildShareMessage(
        subjectId: String,
        windowDays: Int? = null,
        recommendedRange: ObserverExportRange = ObserverExportRange.SINCE_LAST_EXPORT,
    ): String {
        val link = encode(
            subjectId = subjectId,
            recommendedRange = recommendedRange,
            requestedWindowDays = windowDays,
        )
        return "Could you share your latest Moodband observer entries? Open this link to go straight to Export & Sync:\n$link"
    }

    fun parse(rawUri: String): SyncRequestParseResult {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) {
            return SyncRequestParseResult.Error("Sync request link is empty.")
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return SyncRequestParseResult.Error("Sync request link is malformed.")

        if (!SCHEME.equals(uri.scheme, ignoreCase = true) ||
            !HOST_SYNC.equals(uri.host, ignoreCase = true)
        ) {
            return SyncRequestParseResult.Error("Not a valid Moodband sync request link (expected moodband://sync).")
        }

        val params = parseQueryParams(uri.rawQuery)
        val versionStr = params["v"]
            ?: return SyncRequestParseResult.Error("Sync request link is missing schema version.")
        val version = versionStr.toIntOrNull()
            ?: return SyncRequestParseResult.Error("Sync request link has an invalid schema version.")
        if (version < 1) {
            return SyncRequestParseResult.Error("Sync request link has an unsupported version ($version).")
        }
        if (version > CURRENT_VERSION) {
            return SyncRequestParseResult.Error(
                "Update Moodband to open this newer sync request link (format v$version).",
            )
        }

        val subjectId = params["s"]?.trim().orEmpty()
        if (subjectId.isEmpty()) {
            return SyncRequestParseResult.Error("Sync request link is missing the tracker ID.")
        }

        val range = when (params["r"]?.trim()?.lowercase()) {
            RANGE_LAST_30 -> ObserverExportRange.LAST_30_DAYS
            RANGE_ALL -> ObserverExportRange.ALL_DATA
            else -> ObserverExportRange.SINCE_LAST_EXPORT
        }

        val windowDays = params["n"]?.toIntOrNull()?.coerceIn(1, 365)

        return SyncRequestParseResult.Success(
            SyncRequestPayload(
                schemaVersion = version,
                subjectId = subjectId,
                recommendedRange = range,
                requestedWindowDays = windowDays,
            ),
        )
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
}
