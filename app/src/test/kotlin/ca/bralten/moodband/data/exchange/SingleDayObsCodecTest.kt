package ca.bralten.moodband.data.exchange

import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import java.time.LocalDate
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SingleDayObsCodecTest {

    @Test
    fun roundTripEncodeParseAndWrapToBatchEnvelope() {
        val log = ObserverLog(
            date = LocalDate.of(2026, 12, 25),
            subjectId = "550e8400-e29b-41d4-a716-446655440000",
            observerId = "660e8400-e29b-41d4-a716-446655440001",
            observerLabel = "Partner",
            baselineMood = 66,
            transientHigh = 75,
            transientLow = 52,
            note = "Seemed energized and snappy after lunch. Worth flagging before the appointment.",
            indicatorScores = mapOf(
                OrthogonalIndicator.IRRITABILITY to 2,
                OrthogonalIndicator.PRESSURED_SPEECH to 2,
            ),
            unknownIndicatorScores = mapOf("future_ind_v10" to 3),
            createdAtEpochMillis = 10_000L,
            updatedAtEpochMillis = 20_000L,
        )

        val uri = SingleDayObsCodec.encode(log, appVersionCode = 14)
        assertTrue(uri.startsWith("moodband://obs?v=1&d=20261225&p="))
        // Should remain comfortably compact for QR scanning
        assertTrue("Encoded URI length ${uri.length} should be compact", uri.length < 900)

        val parsed = SingleDayObsCodec.parse(uri)
        assertTrue(parsed is SingleDayObsParseResult.Success)
        val payload = (parsed as SingleDayObsParseResult.Success).payload
        assertEquals(1, payload.schemaVersion)
        assertEquals(14, payload.appVersionCode)
        assertEquals("2026-12-25", payload.logDate)
        assertEquals(66, payload.baselineMood)
        assertEquals(75, payload.transientHigh)
        assertEquals(52, payload.transientLow)
        assertEquals(log.note, payload.note)
        assertEquals(20_000L, payload.updatedAtEpochMillis)

        val envelope = SingleDayObsCodec.toBatchEnvelope(payload)
        val domain = MoodbandFileCodec.toDomainLogs(envelope)
        assertEquals(1, domain.size)
        assertEquals(
            mapOf(
                OrthogonalIndicator.IRRITABILITY to 2,
                OrthogonalIndicator.PRESSURED_SPEECH to 2,
            ),
            domain[0].indicatorScores,
        )
        assertEquals(mapOf("future_ind_v10" to 3), domain[0].unknownIndicatorScores)
    }

    @Test
    fun parsesUncompressedBase64UrlJsonPayload() {
        val rawJson = """
            {"schemaVersion":1,"subjectId":"s1","observerId":"o1","observerLabel":"Alex","logDate":"2026-12-24","baselineMood":58,"indicators":{"irritability":1},"createdAtEpochMillis":100,"updatedAtEpochMillis":200}
        """.trimIndent()
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(rawJson.toByteArray(Charsets.UTF_8))
        val uri = "moodband://obs?v=1&d=20261224&p=$encoded"

        val parsed = SingleDayObsCodec.parse(uri)
        assertTrue(parsed is SingleDayObsParseResult.Success)
        val payload = (parsed as SingleDayObsParseResult.Success).payload
        assertEquals("Alex", payload.observerLabel)
        assertEquals(58, payload.baselineMood)
    }

    @Test
    fun rejectsMalformedMismatchedDateAndFutureVersion() {
        assertTrue(SingleDayObsCodec.parse("") is SingleDayObsParseResult.Error)
        assertTrue(SingleDayObsCodec.parse("moodband://config?v=1&s=a") is SingleDayObsParseResult.Error)
        assertTrue(SingleDayObsCodec.parse("moodband://obs?v=99&d=20261225&p=abc") is SingleDayObsParseResult.Error)
        assertTrue(SingleDayObsCodec.parse("moodband://obs?v=1&d=20261225&p=!!!notbase64!!!") is SingleDayObsParseResult.Error)

        val valid = SingleDayObsCodec.encode(
            ObserverLog(
                date = LocalDate.of(2026, 12, 25),
                subjectId = "s1",
                observerId = "o1",
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                createdAtEpochMillis = 1L,
                updatedAtEpochMillis = 2L,
            ),
        )
        val wrongDate = valid.replace("d=20261225", "d=20261224")
        assertTrue(SingleDayObsCodec.parse(wrongDate) is SingleDayObsParseResult.Error)
    }
}
