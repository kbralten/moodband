package ca.bralten.moodband.data.exchange

import ca.bralten.moodband.domain.model.OrthogonalIndicator
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

data class SeedConfigPayload(
    val schemaVersion: Int,
    val appVersionCode: Int,
    val subjectId: String,
    val indicators: Set<OrthogonalIndicator>,
    val unknownIndicatorIds: Set<String> = emptySet(),
    val overnightCutoffMinutes: Int? = null,
)

sealed interface SeedConfigParseResult {
    data class Success(val payload: SeedConfigPayload) : SeedConfigParseResult
    data class Error(val message: String) : SeedConfigParseResult
}

/**
 * Pure-JVM codec for one-time Primary -> Standalone Observer pairing links:
 * `moodband://config?v=1&av=<appVersionCode>&s=<subjectId>&i=<ids>&c=<cutoffMinutes>`
 */
object SeedConfigCodec {
    const val SCHEME = "moodband"
    const val HOST_CONFIG = "config"
    const val CURRENT_VERSION = 1

    fun encode(
        subjectId: String,
        indicators: Collection<OrthogonalIndicator>,
        overnightCutoffMinutes: Int,
        appVersionCode: Int = 1,
    ): String {
        val cleanSubject = subjectId.trim()
        require(cleanSubject.isNotEmpty()) { "subjectId must not be blank" }
        val encodedSubject = URLEncoder.encode(cleanSubject, Charsets.UTF_8.name())
        val orderedIds = OrthogonalIndicator.ordered(indicators).joinToString(",") { it.name }
        val clampedCutoff = overnightCutoffMinutes.coerceIn(0, 23 * 60 + 59)
        return buildString {
            append("$SCHEME://$HOST_CONFIG?v=$CURRENT_VERSION")
            append("&av=${appVersionCode.coerceAtLeast(1)}")
            append("&s=$encodedSubject")
            if (orderedIds.isNotEmpty()) {
                append("&i=${URLEncoder.encode(orderedIds, Charsets.UTF_8.name())}")
            }
            append("&c=$clampedCutoff")
        }
    }

    fun parse(rawUri: String): SeedConfigParseResult {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) {
            return SeedConfigParseResult.Error("Setup link is empty.")
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return SeedConfigParseResult.Error("Setup link is malformed.")

        if (!SCHEME.equals(uri.scheme, ignoreCase = true) ||
            !HOST_CONFIG.equals(uri.host, ignoreCase = true)
        ) {
            return SeedConfigParseResult.Error("Not a valid Moodband setup link (expected moodband://config).")
        }

        val params = parseQueryParams(uri.rawQuery)
        val versionStr = params["v"]
            ?: return SeedConfigParseResult.Error("Setup link is missing schema version.")
        val version = versionStr.toIntOrNull()
            ?: return SeedConfigParseResult.Error("Setup link has an invalid schema version.")
        if (version < 1) {
            return SeedConfigParseResult.Error("Setup link has an unsupported version ($version).")
        }
        if (version > CURRENT_VERSION) {
            return SeedConfigParseResult.Error(
                "Update Moodband to open this newer setup link (format v$version).",
            )
        }

        val subjectId = params["s"]?.trim().orEmpty()
        if (subjectId.isEmpty()) {
            return SeedConfigParseResult.Error("Setup link is missing the tracker ID.")
        }

        val appVersionCode = params["av"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1

        val knownIndicators = LinkedHashSet<OrthogonalIndicator>()
        val unknownIds = LinkedHashSet<String>()
        val rawIndicators = params["i"].orEmpty()
        if (rawIndicators.isNotBlank()) {
            for (token in rawIndicators.split(",")) {
                val clean = token.trim()
                if (clean.isEmpty()) continue
                val resolved = OrthogonalIndicator.fromKey(clean)
                if (resolved != null) {
                    knownIndicators.add(resolved)
                } else {
                    unknownIds.add(clean)
                }
            }
        }

        val cutoffMinutes = params["c"]?.toIntOrNull()?.coerceIn(0, 23 * 60 + 59)

        return SeedConfigParseResult.Success(
            SeedConfigPayload(
                schemaVersion = version,
                appVersionCode = appVersionCode,
                subjectId = subjectId,
                indicators = knownIndicators,
                unknownIndicatorIds = unknownIds,
                overnightCutoffMinutes = cutoffMinutes,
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
