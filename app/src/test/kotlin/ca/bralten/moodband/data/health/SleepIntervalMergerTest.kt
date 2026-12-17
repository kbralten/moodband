package ca.bralten.moodband.data.health

import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SleepIntervalMergerTest {
    @Test
    fun `merges overlapping intervals without double-counting`() {
        val t1 = Instant.parse("2026-11-26T00:00:00Z")
        val t2 = Instant.parse("2026-11-26T06:00:00Z") // 6h
        val t3 = Instant.parse("2026-11-26T02:00:00Z")
        val t4 = Instant.parse("2026-11-26T07:00:00Z") // extends to 7h
        val t5 = Instant.parse("2026-11-26T03:00:00Z")
        val t6 = Instant.parse("2026-11-26T04:00:00Z") // fully contained

        val seconds = HealthConnectSleepRepository.mergeSleepIntervalsSeconds(
            listOf(t3 to t4, t1 to t2, t5 to t6),
        )
        assertEquals(7L * 3600L, seconds)
    }

    @Test
    fun `sums disjoint intervals and ignores zero or negative spans`() {
        val nightStart = Instant.parse("2026-11-26T00:00:00Z")
        val nightEnd = Instant.parse("2026-11-26T06:00:00Z") // 6h
        val napStart = Instant.parse("2026-11-26T14:00:00Z")
        val napEnd = Instant.parse("2026-11-26T15:30:00Z") // 1.5h

        val seconds = HealthConnectSleepRepository.mergeSleepIntervalsSeconds(
            listOf(nightStart to nightEnd, napStart to napEnd, napEnd to napStart),
        )
        assertEquals((7 * 3600 + 1800).toLong(), seconds)
        assertEquals(0L, HealthConnectSleepRepository.mergeSleepIntervalsSeconds(emptyList()))
    }

    @Test
    fun `aggregateSleepSessions excludes awake stages and sums REM Light and Deep`() {
        val t0 = Instant.parse("2026-11-26T00:00:00Z")
        val t1 = Instant.parse("2026-11-26T03:00:00Z") // 180m Light
        val t2 = Instant.parse("2026-11-26T03:20:00Z") // 20m Awake
        val t3 = Instant.parse("2026-11-26T04:50:00Z") // 90m Deep
        val t4 = Instant.parse("2026-11-26T05:00:00Z") // 10m Awake in bed
        val t5 = Instant.parse("2026-11-26T06:30:00Z") // 90m REM
        val t6 = Instant.parse("2026-11-26T06:45:00Z") // 15m Out of bed
        val t7 = Instant.parse("2026-11-26T07:15:00Z") // 30m Light

        val session = SleepSessionRecord(
            startTime = t0,
            startZoneOffset = ZoneOffset.UTC,
            endTime = t7,
            endZoneOffset = ZoneOffset.UTC,
            metadata = Metadata.unknownRecordingMethod(),
            stages = listOf(
                SleepSessionRecord.Stage(t0, t1, SleepSessionRecord.STAGE_TYPE_LIGHT),
                SleepSessionRecord.Stage(t1, t2, SleepSessionRecord.STAGE_TYPE_AWAKE),
                SleepSessionRecord.Stage(t2, t3, SleepSessionRecord.STAGE_TYPE_DEEP),
                SleepSessionRecord.Stage(t3, t4, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED),
                SleepSessionRecord.Stage(t4, t5, SleepSessionRecord.STAGE_TYPE_REM),
                SleepSessionRecord.Stage(t5, t6, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED),
                SleepSessionRecord.Stage(t6, t7, SleepSessionRecord.STAGE_TYPE_LIGHT),
            ),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(listOf(session))
        assertNotNull(result)
        assertEquals(390, result!!.totalMinutes)
        assertEquals(90, result.remMinutes)
        assertEquals(210, result.lightMinutes)
        assertEquals(90, result.deepMinutes)
    }

    @Test
    fun `aggregateSleepSessions records zero for missing stage when other stages exist`() {
        val t0 = Instant.parse("2026-11-26T00:00:00Z")
        val t1 = Instant.parse("2026-11-26T04:00:00Z") // 240m Light
        val t2 = Instant.parse("2026-11-26T05:00:00Z") // 60m REM

        val session = SleepSessionRecord(
            startTime = t0,
            startZoneOffset = ZoneOffset.UTC,
            endTime = t2,
            endZoneOffset = ZoneOffset.UTC,
            metadata = Metadata.unknownRecordingMethod(),
            stages = listOf(
                SleepSessionRecord.Stage(t0, t1, SleepSessionRecord.STAGE_TYPE_LIGHT),
                SleepSessionRecord.Stage(t1, t2, SleepSessionRecord.STAGE_TYPE_REM),
            ),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(listOf(session))
        assertNotNull(result)
        assertEquals(300, result!!.totalMinutes)
        assertEquals(60, result.remMinutes)
        assertEquals(240, result.lightMinutes)
        assertEquals(0, result.deepMinutes)
    }

    @Test
    fun `aggregateSleepSessions returns null stages when only generic or empty stages exist`() {
        val t0 = Instant.parse("2026-11-26T00:00:00Z")
        val t1 = Instant.parse("2026-11-26T06:00:00Z") // 360m
        val napStart = Instant.parse("2026-11-26T14:00:00Z")
        val napEnd = Instant.parse("2026-11-26T15:00:00Z") // 60m

        val emptyStageSession = SleepSessionRecord(
            startTime = t0,
            startZoneOffset = ZoneOffset.UTC,
            endTime = t1,
            endZoneOffset = ZoneOffset.UTC,
            metadata = Metadata.unknownRecordingMethod(),
            stages = emptyList(),
        )
        val genericStageSession = SleepSessionRecord(
            startTime = napStart,
            startZoneOffset = ZoneOffset.UTC,
            endTime = napEnd,
            endZoneOffset = ZoneOffset.UTC,
            metadata = Metadata.unknownRecordingMethod(),
            stages = listOf(
                SleepSessionRecord.Stage(napStart, napEnd, SleepSessionRecord.STAGE_TYPE_SLEEPING),
            ),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            listOf(emptyStageSession, genericStageSession),
        )
        assertNotNull(result)
        assertEquals(420, result!!.totalMinutes)
        assertNull(result.remMinutes)
        assertNull(result.lightMinutes)
        assertNull(result.deepMinutes)
    }

    @Test
    fun `aggregateSleepSessions merges multi-session and overlapping duplicate stage intervals`() {
        val t0 = Instant.parse("2026-11-26T00:00:00Z")
        val t1 = Instant.parse("2026-11-26T02:00:00Z") // 120m Deep
        val t2 = Instant.parse("2026-11-26T03:00:00Z") // 60m REM
        val t3 = Instant.parse("2026-11-26T06:00:00Z") // 180m Light
        val napStart = Instant.parse("2026-11-26T14:00:00Z")
        val napMid = Instant.parse("2026-11-26T14:30:00Z")
        val napEnd = Instant.parse("2026-11-26T15:00:00Z")

        val sourceA = SleepSessionRecord(
            startTime = t0,
            startZoneOffset = ZoneOffset.UTC,
            endTime = t3,
            endZoneOffset = ZoneOffset.UTC,
            metadata = Metadata.unknownRecordingMethod(),
            stages = listOf(
                SleepSessionRecord.Stage(t0, t1, SleepSessionRecord.STAGE_TYPE_DEEP),
                SleepSessionRecord.Stage(t1, t2, SleepSessionRecord.STAGE_TYPE_REM),
                SleepSessionRecord.Stage(t2, t3, SleepSessionRecord.STAGE_TYPE_LIGHT),
            ),
        )
        // Duplicate overlapping source covering same Deep + half of REM
        val sourceB = SleepSessionRecord(
            startTime = t0,
            startZoneOffset = ZoneOffset.UTC,
            endTime = t2,
            endZoneOffset = ZoneOffset.UTC,
            metadata = Metadata.unknownRecordingMethod(),
            stages = listOf(
                SleepSessionRecord.Stage(t0, t1, SleepSessionRecord.STAGE_TYPE_DEEP),
                SleepSessionRecord.Stage(t1, t2, SleepSessionRecord.STAGE_TYPE_REM),
            ),
        )
        val nap = SleepSessionRecord(
            startTime = napStart,
            startZoneOffset = ZoneOffset.UTC,
            endTime = napEnd,
            endZoneOffset = ZoneOffset.UTC,
            metadata = Metadata.unknownRecordingMethod(),
            stages = listOf(
                SleepSessionRecord.Stage(napStart, napMid, SleepSessionRecord.STAGE_TYPE_LIGHT),
                SleepSessionRecord.Stage(napMid, napEnd, SleepSessionRecord.STAGE_TYPE_REM),
            ),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(listOf(sourceA, sourceB, nap))
        assertNotNull(result)
        assertEquals(420, result!!.totalMinutes)
        assertEquals(120, result.deepMinutes)
        assertEquals(90, result.remMinutes)
        assertEquals(210, result.lightMinutes)
        assertNull(HealthConnectSleepRepository.aggregateSleepSessions(emptyList()))
    }
}
