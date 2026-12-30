package ca.bralten.moodband.data.exchange

import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoodbandFileCodecTest {

    @Test
    fun roundTripGzippedEnvelopePreservesEntriesAndUnknownIndicators() {
        val log = ObserverLog(
            date = LocalDate.of(2026, 12, 20),
            subjectId = "subj-1",
            observerId = "obs-1",
            observerLabel = "Partner",
            baselineMood = 68,
            transientHigh = 75,
            transientLow = 54,
            note = "Fast talking at dinner",
            indicatorScores = mapOf(OrthogonalIndicator.PRESSURED_SPEECH to 2),
            unknownIndicatorScores = mapOf("future_ind_v9" to 3),
            createdAtEpochMillis = 1_000L,
            updatedAtEpochMillis = 2_000L,
        )

        val envelope = MoodbandFileCodec.fromDomainLogs(
            subjectId = "subj-1",
            observerId = "obs-1",
            observerLabel = "Partner",
            logs = listOf(log),
            appVersionCode = 7,
            exportedAtEpochMillis = 3_000L,
        )

        val gzipped = MoodbandFileCodec.encodeGzipped(envelope)
        assertTrue(MoodbandFileCodec.isGzipped(gzipped))

        val decoded = MoodbandFileCodec.decode(gzipped)
        assertTrue(decoded is MoodbandDecodeResult.Success)
        val outEnvelope = (decoded as MoodbandDecodeResult.Success).envelope
        assertEquals(2, outEnvelope.schemaVersion)
        assertEquals(7, outEnvelope.appVersionCode)
        assertEquals("Partner", outEnvelope.observerLabel)

        val domainLogs = MoodbandFileCodec.toDomainLogs(outEnvelope)
        assertEquals(1, domainLogs.size)
        val out = domainLogs[0]
        assertEquals(LocalDate.of(2026, 12, 20), out.date)
        assertEquals(MoodLoggingMode.FULL_DAY, out.moodMode)
        assertEquals(68, out.baselineMood)
        assertEquals(75, out.transientHigh)
        assertEquals(54, out.transientLow)
        assertNull(out.morningMood)
        assertNull(out.afternoonMood)
        assertNull(out.eveningMood)
        assertEquals(mapOf(OrthogonalIndicator.PRESSURED_SPEECH to 2), out.indicatorScores)
        assertEquals(mapOf("future_ind_v9" to 3), out.unknownIndicatorScores)
        assertEquals(1_000L, out.createdAtEpochMillis)
        assertEquals(2_000L, out.updatedAtEpochMillis)
    }

    @Test
    fun roundTripThreePeriodEntriesEnforcesMutualExclusion() {
        val log = ObserverLog(
            date = LocalDate.of(2026, 12, 22),
            subjectId = "subj-1",
            observerId = "obs-1",
            observerLabel = "Partner",
            baselineMood = 99, // must be stripped in THREE_PERIOD mode
            transientHigh = 100,
            transientLow = 10,
            note = "Morning dip, evening recovery",
            createdAtEpochMillis = 1_000L,
            updatedAtEpochMillis = 2_000L,
            moodMode = MoodLoggingMode.THREE_PERIOD,
            morningMood = 40,
            afternoonMood = null, // Not Observed
            eveningMood = 60,
        )

        val envelope = MoodbandFileCodec.fromDomainLogs(
            subjectId = "subj-1",
            observerId = "obs-1",
            observerLabel = "Partner",
            logs = listOf(log),
            appVersionCode = 8,
            exportedAtEpochMillis = 3_000L,
        )
        val decoded = MoodbandFileCodec.decode(MoodbandFileCodec.encodeGzipped(envelope))
        assertTrue(decoded is MoodbandDecodeResult.Success)
        val out = MoodbandFileCodec.toDomainLogs((decoded as MoodbandDecodeResult.Success).envelope)[0]
        assertEquals(MoodLoggingMode.THREE_PERIOD, out.moodMode)
        assertNull(out.baselineMood)
        assertNull(out.transientHigh)
        assertNull(out.transientLow)
        assertEquals(40, out.morningMood)
        assertNull(out.afternoonMood)
        assertEquals(60, out.eveningMood)
    }

    @Test
    fun decodesLegacyV1PayloadAsFullDayAndRejectsFutureOrInvalidMode() {
        val rawJson = """
            {
              "schemaVersion": 1,
              "appVersionCode": 3,
              "exportedAtEpochMillis": 5000,
              "subjectId": "s1",
              "observerId": "o1",
              "observerLabel": "Sam",
              "entries": [
                {
                  "logDate": "2026-12-21",
                  "baselineMood": 52,
                  "note": "Calm day",
                  "indicators": {"irritability": 1},
                  "createdAtEpochMillis": 4000,
                  "updatedAtEpochMillis": 4500
                }
              ]
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val ok = MoodbandFileCodec.decode(rawJson)
        assertTrue(ok is MoodbandDecodeResult.Success)
        val env = (ok as MoodbandDecodeResult.Success).envelope
        assertEquals(2, env.schemaVersion)
        val parsed = MoodbandFileCodec.toDomainLogs(env)
        assertEquals(MoodLoggingMode.FULL_DAY, parsed[0].moodMode)
        assertEquals(52, parsed[0].baselineMood)
        assertNull(parsed[0].morningMood)
        assertEquals(mapOf(OrthogonalIndicator.IRRITABILITY to 1), parsed[0].indicatorScores)

        val badModeJson = """
            {
              "schemaVersion": 2,
              "exportedAtEpochMillis": 1,
              "subjectId": "s",
              "observerId": "o",
              "entries": [{"logDate": "2026-12-21", "moodMode": "BOGUS", "createdAtEpochMillis": 1, "updatedAtEpochMillis": 1}]
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)
        assertTrue(MoodbandFileCodec.decode(badModeJson) is MoodbandDecodeResult.Error)

        val futureJson = """{"schemaVersion": 3, "exportedAtEpochMillis": 1, "subjectId": "s", "observerId": "o", "entries": []}"""
            .toByteArray(Charsets.UTF_8)
        assertTrue(MoodbandFileCodec.decode(futureJson) is MoodbandDecodeResult.Error)
    }

    @Test
    fun filterForExportSupportsAllThreeRanges() {
        val today = LocalDate.of(2026, 12, 25)
        val old = ObserverLog(
            date = today.minusDays(45),
            subjectId = "s1",
            observerId = "o1",
            baselineMood = 50,
            transientHigh = null,
            transientLow = null,
            updatedAtEpochMillis = 1_000L,
        )
        val recentOldExport = ObserverLog(
            date = today.minusDays(10),
            subjectId = "s1",
            observerId = "o1",
            baselineMood = 55,
            transientHigh = null,
            transientLow = null,
            updatedAtEpochMillis = 2_000L,
        )
        val newest = ObserverLog(
            date = today,
            subjectId = "s1",
            observerId = "o1",
            baselineMood = 62,
            transientHigh = null,
            transientLow = null,
            updatedAtEpochMillis = 5_000L,
        )
        val all = listOf(old, recentOldExport, newest)

        val sinceLast = ObserverSyncManager.filterForExport(all, ObserverExportRange.SINCE_LAST_EXPORT, 2_000L, today)
        assertEquals(listOf(today), sinceLast.map { it.date })

        val neverExported = ObserverSyncManager.filterForExport(all, ObserverExportRange.SINCE_LAST_EXPORT, 0L, today)
        assertEquals(3, neverExported.size)

        val last30 = ObserverSyncManager.filterForExport(all, ObserverExportRange.LAST_30_DAYS, 2_000L, today)
        assertEquals(listOf(today.minusDays(10), today), last30.map { it.date })

        val allData = ObserverSyncManager.filterForExport(all, ObserverExportRange.ALL_DATA, 2_000L, today)
        assertEquals(3, allData.size)
    }
}
