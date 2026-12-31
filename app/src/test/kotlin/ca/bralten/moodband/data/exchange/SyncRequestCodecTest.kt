package ca.bralten.moodband.data.exchange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncRequestCodecTest {

    @Test
    fun roundTripEncodeAndParsePreservesAllFields() {
        val uri = SyncRequestCodec.encode(
            subjectId = "550e8400-e29b-41d4-a716-446655440000",
            recommendedRange = ObserverExportRange.LAST_30_DAYS,
            requestedWindowDays = 21,
        )

        val result = SyncRequestCodec.parse(uri)
        assertTrue(result is SyncRequestParseResult.Success)
        val payload = (result as SyncRequestParseResult.Success).payload
        assertEquals(1, payload.schemaVersion)
        assertEquals("550e8400-e29b-41d4-a716-446655440000", payload.subjectId)
        assertEquals(ObserverExportRange.LAST_30_DAYS, payload.recommendedRange)
        assertEquals(21, payload.requestedWindowDays)
    }

    @Test
    fun shareMessageContainsValidSyncLink() {
        val message = SyncRequestCodec.buildShareMessage(
            subjectId = "subj-abc",
            windowDays = 14,
            recommendedRange = ObserverExportRange.SINCE_LAST_EXPORT,
        )
        val linkLine = message.lines().last()
        val parsed = SyncRequestCodec.parse(linkLine)
        assertTrue(parsed is SyncRequestParseResult.Success)
        val payload = (parsed as SyncRequestParseResult.Success).payload
        assertEquals("subj-abc", payload.subjectId)
        assertEquals(ObserverExportRange.SINCE_LAST_EXPORT, payload.recommendedRange)
        assertEquals(14, payload.requestedWindowDays)
    }

    @Test
    fun rejectsMalformedMissingSubjectAndFutureVersion() {
        assertTrue(SyncRequestCodec.parse("") is SyncRequestParseResult.Error)
        assertTrue(SyncRequestCodec.parse("moodband://config?v=1&s=a") is SyncRequestParseResult.Error)
        assertTrue(SyncRequestCodec.parse("moodband://sync?v=1") is SyncRequestParseResult.Error)
        assertTrue(SyncRequestCodec.parse("moodband://sync?v=99&s=subj-1") is SyncRequestParseResult.Error)
    }
}
