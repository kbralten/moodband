package ca.bralten.moodband.data.exchange

import ca.bralten.moodband.domain.model.OrthogonalIndicator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeedConfigCodecTest {

    @Test
    fun roundTripEncodeAndParsePreservesAllFields() {
        val uri = SeedConfigCodec.encode(
            subjectId = "550e8400-e29b-41d4-a716-446655440000",
            indicators = setOf(OrthogonalIndicator.IRRITABILITY, OrthogonalIndicator.PRESSURED_SPEECH),
            overnightCutoffMinutes = 5 * 60 + 30,
            appVersionCode = 12,
        )

        val result = SeedConfigCodec.parse(uri)
        assertTrue(result is SeedConfigParseResult.Success)
        val payload = (result as SeedConfigParseResult.Success).payload
        assertEquals(1, payload.schemaVersion)
        assertEquals(12, payload.appVersionCode)
        assertEquals("550e8400-e29b-41d4-a716-446655440000", payload.subjectId)
        assertEquals(
            setOf(OrthogonalIndicator.IRRITABILITY, OrthogonalIndicator.PRESSURED_SPEECH),
            payload.indicators,
        )
        assertTrue(payload.unknownIndicatorIds.isEmpty())
        assertEquals(330, payload.overnightCutoffMinutes)
    }

    @Test
    fun unknownAndLowercaseIndicatorIdsAreHandledGracefully() {
        val uri = "moodband://config?v=1&s=subj-123&i=irritability,future_indicator_v9,PRESSURED_SPEECH&c=360"
        val result = SeedConfigCodec.parse(uri)
        assertTrue(result is SeedConfigParseResult.Success)
        val payload = (result as SeedConfigParseResult.Success).payload
        assertEquals(
            setOf(OrthogonalIndicator.IRRITABILITY, OrthogonalIndicator.PRESSURED_SPEECH),
            payload.indicators,
        )
        assertEquals(setOf("future_indicator_v9"), payload.unknownIndicatorIds)
    }

    @Test
    fun rejectsMalformedMissingSubjectAndFutureSchemaVersion() {
        assertTrue(SeedConfigCodec.parse("") is SeedConfigParseResult.Error)
        assertTrue(SeedConfigCodec.parse("https://example.com") is SeedConfigParseResult.Error)
        assertTrue(SeedConfigCodec.parse("moodband://config?v=1") is SeedConfigParseResult.Error)
        assertTrue(SeedConfigCodec.parse("moodband://config?v=99&s=subj-1") is SeedConfigParseResult.Error)
    }
}
