package ca.bralten.moodband.data.exchange

import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import java.time.LocalDate
import org.junit.Assert.assertEquals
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
        assertEquals(1, outEnvelope.schemaVersion)
        assertEquals(7, outEnvelope.appVersionCode)
        assertEquals("Partner", outEnvelope.observerLabel)

        val domainLogs = MoodbandFileCodec.toDomainLogs(outEnvelope)
        assertEquals(1, domainLogs.size)
        val out = domainLogs[0]
        assertEquals(LocalDate.of(2026, 12, 20), out.date)
        assertEquals(68, out.baselineMood)
        assertEquals(75, out.transientHigh)
        assertEquals(54, out.transientLow)
        assertEquals(mapOf(OrthogonalIndicator.PRESSURED_SPEECH to 2), out.indicatorScores)
        assertEquals(mapOf("future_ind_v9" to 3), out.unknownIndicatorScores)
        assertEquals(1_000L, out.createdAtEpochMillis)
        assertEquals(2_000L, out.updatedAtEpochMillis)
    }

    @Test
    fun decodesUncompressedJsonAndRejectsFutureSchemaVersion() {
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
        val parsed = MoodbandFileCodec.toDomainLogs((ok as MoodbandDecodeResult.Success).envelope)
        assertEquals(mapOf(OrthogonalIndicator.IRRITABILITY to 1), parsed[0].indicatorScores)

        val futureJson = """{"schemaVersion": 99, "exportedAtEpochMillis": 1, "subjectId": "s", "observerId": "o", "entries": []}"""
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
