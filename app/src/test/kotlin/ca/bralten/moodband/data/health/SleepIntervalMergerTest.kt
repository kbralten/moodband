package ca.bralten.moodband.data.health

import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Device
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

    @Test
    fun `overlapping Fitbit and Withings sessions respect preferred source and never double count stages`() {
        val base = Instant.parse("2026-12-23T05:04:00Z")
        fun atMin(min: Long): Instant = base.plusSeconds(min * 60L)

        // Fitbit: 68m Deep + 89m REM + 252m Light = 409m asleep (with 31m Awake = 440m in bed)
        val fitbitStages = listOf(
            SleepSessionRecord.Stage(atMin(0), atMin(15), SleepSessionRecord.STAGE_TYPE_AWAKE),
            SleepSessionRecord.Stage(atMin(15), atMin(83), SleepSessionRecord.STAGE_TYPE_DEEP),     // 68m
            SleepSessionRecord.Stage(atMin(83), atMin(172), SleepSessionRecord.STAGE_TYPE_REM),     // 89m
            SleepSessionRecord.Stage(atMin(172), atMin(424), SleepSessionRecord.STAGE_TYPE_LIGHT),  // 252m
            SleepSessionRecord.Stage(atMin(424), atMin(440), SleepSessionRecord.STAGE_TYPE_AWAKE),
        )
        val fitbit = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = atMin(0),
            end = atMin(440),
            stages = fitbitStages,
            lastModified = Instant.parse("2026-12-23T12:30:00Z"),
        )

        // Withings: shifted awake windows and conflicting stage labels
        // 53m Deep + 49m REM + 314m Light = 416m asleep (with 24m Awake = 440m in bed)
        val withingsStages = listOf(
            SleepSessionRecord.Stage(atMin(0), atMin(53), SleepSessionRecord.STAGE_TYPE_DEEP),      // 53m
            SleepSessionRecord.Stage(atMin(53), atMin(67), SleepSessionRecord.STAGE_TYPE_AWAKE),    // 14m awake (Fitbit says Deep!)
            SleepSessionRecord.Stage(atMin(67), atMin(116), SleepSessionRecord.STAGE_TYPE_REM),     // 49m
            SleepSessionRecord.Stage(atMin(116), atMin(430), SleepSessionRecord.STAGE_TYPE_LIGHT),  // 314m (overlaps Fitbit REM!)
            SleepSessionRecord.Stage(atMin(430), atMin(440), SleepSessionRecord.STAGE_TYPE_AWAKE),  // 10m awake
        )
        val withings = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = atMin(0),
            end = atMin(440),
            stages = withingsStages,
            lastModified = Instant.parse("2026-12-23T12:45:00Z"),
        )

        val fitbitResult = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(fitbit, withings),
            preferredSourcePackage = "com.fitbit.FitbitMobile",
        )!!
        assertEquals(409, fitbitResult.totalMinutes)
        assertEquals(68, fitbitResult.deepMinutes)
        assertEquals(89, fitbitResult.remMinutes)
        assertEquals(252, fitbitResult.lightMinutes)

        val withingsResult = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(fitbit, withings),
            preferredSourcePackage = "com.withings.wiscale2",
        )!!
        assertEquals(416, withingsResult.totalMinutes)
        assertEquals(53, withingsResult.deepMinutes)
        assertEquals(49, withingsResult.remMinutes)
        assertEquals(314, withingsResult.lightMinutes)

        val autoResult = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(fitbit, withings),
            preferredSourcePackage = null,
        )!!
        val stageSum = (autoResult.deepMinutes ?: 0) + (autoResult.remMinutes ?: 0) + (autoResult.lightMinutes ?: 0)
        assertEquals(autoResult.totalMinutes, stageSum)
        // Auto mode picks the longer detailed source (Withings: 416m vs Fitbit: 409m)
        assertEquals(416, autoResult.totalMinutes)
    }

    @Test
    fun `falls back to secondary source when preferred source has no session`() {
        val start = Instant.parse("2026-12-22T06:00:00Z")
        val end = Instant.parse("2026-12-22T12:00:00Z")
        val withingsOnly = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = start,
            end = end,
            stages = listOf(SleepSessionRecord.Stage(start, end, SleepSessionRecord.STAGE_TYPE_LIGHT)),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(withingsOnly),
            preferredSourcePackage = "com.fitbit.FitbitMobile",
        )!!
        assertEquals(360, result.totalMinutes)
        assertEquals(360, result.lightMinutes)
        assertEquals(0, result.remMinutes)
        assertEquals(0, result.deepMinutes)
    }

    @Test
    fun `preserves non-overlapping nap from secondary source alongside preferred overnight session`() {
        val nightStart = Instant.parse("2026-12-23T05:00:00Z")
        val nightEnd = Instant.parse("2026-12-23T11:00:00Z") // 360m
        val napStart = Instant.parse("2026-12-23T19:00:00Z")
        val napEnd = Instant.parse("2026-12-23T19:45:00Z") // 45m

        val fitbitNight = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = nightStart,
            end = nightEnd,
            stages = listOf(SleepSessionRecord.Stage(nightStart, nightEnd, SleepSessionRecord.STAGE_TYPE_LIGHT)),
        )
        val withingsNight = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = nightStart,
            end = nightEnd.plusSeconds(30 * 60L), // 390m, overlaps Fitbit
            stages = listOf(
                SleepSessionRecord.Stage(
                    nightStart,
                    nightEnd.plusSeconds(30 * 60L),
                    SleepSessionRecord.STAGE_TYPE_DEEP,
                ),
            ),
        )
        val withingsNap = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = napStart,
            end = napEnd,
            stages = listOf(SleepSessionRecord.Stage(napStart, napEnd, SleepSessionRecord.STAGE_TYPE_REM)),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(fitbitNight, withingsNight, withingsNap),
            preferredSourcePackage = "com.fitbit.FitbitMobile",
        )!!
        assertEquals(405, result.totalMinutes)
        assertEquals(360, result.lightMinutes)
        assertEquals(45, result.remMinutes)
        assertEquals(0, result.deepMinutes)
    }

    @Test
    fun `keeps fragmented segments from preferred source when overlapping a single secondary session`() {
        val t0 = Instant.parse("2026-12-23T05:00:00Z")
        val t1 = Instant.parse("2026-12-23T08:00:00Z") // 180m
        val t2 = Instant.parse("2026-12-23T08:30:00Z") // 30m awake gap
        val t3 = Instant.parse("2026-12-23T12:00:00Z") // 210m

        val fitbitPart1 = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = t0,
            end = t1,
            stages = listOf(SleepSessionRecord.Stage(t0, t1, SleepSessionRecord.STAGE_TYPE_DEEP)),
        )
        val fitbitPart2 = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = t2,
            end = t3,
            stages = listOf(SleepSessionRecord.Stage(t2, t3, SleepSessionRecord.STAGE_TYPE_LIGHT)),
        )
        val withingsContinuous = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = t0,
            end = t3,
            stages = listOf(SleepSessionRecord.Stage(t0, t3, SleepSessionRecord.STAGE_TYPE_REM)),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(fitbitPart1, fitbitPart2, withingsContinuous),
            preferredSourcePackage = "com.fitbit.FitbitMobile",
        )!!
        assertEquals(390, result.totalMinutes)
        assertEquals(180, result.deepMinutes)
        assertEquals(210, result.lightMinutes)
        assertEquals(0, result.remMinutes)
    }

    @Test
    fun `mutually exclusive stage sweep prevents overlapping stages from exceeding total minutes`() {
        val t0 = Instant.parse("2026-12-23T05:00:00Z")
        val t1 = Instant.parse("2026-12-23T07:00:00Z") // 120m REM & Light overlap -> REM wins
        val t2 = Instant.parse("2026-12-23T08:00:00Z") // 60m Light only

        // Two overlapping sessions from the same source (SleepSessionRecord forbids overlaps inside a single record)
        val sessionA = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = t0,
            end = t1,
            stages = listOf(SleepSessionRecord.Stage(t0, t1, SleepSessionRecord.STAGE_TYPE_REM)),
        )
        val sessionB = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = t0,
            end = t2,
            stages = listOf(SleepSessionRecord.Stage(t0, t2, SleepSessionRecord.STAGE_TYPE_LIGHT)),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(listOf(sessionA, sessionB))!!
        assertEquals(180, result.totalMinutes)
        assertEquals(120, result.remMinutes)
        assertEquals(60, result.lightMinutes)
        assertEquals(0, result.deepMinutes)
    }

    @Test
    fun `auto mode prefers source with detailed stages over slightly longer unstaged source`() {
        val t0 = Instant.parse("2026-12-23T05:00:00Z")
        val t1 = Instant.parse("2026-12-23T11:30:00Z") // 390m staged
        val t2 = Instant.parse("2026-12-23T12:00:00Z") // 420m unstaged

        val staged = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = t0,
            end = t1,
            stages = listOf(SleepSessionRecord.Stage(t0, t1, SleepSessionRecord.STAGE_TYPE_LIGHT)),
        )
        val unstaged = sessionWithSource(
            packageName = "com.example.simpletracker",
            start = t0,
            end = t2,
            stages = emptyList(),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(unstaged, staged),
            preferredSourcePackage = null,
        )!!
        assertEquals(390, result.totalMinutes)
        assertEquals(390, result.lightMinutes)
    }

    @Test
    fun `falls back to fuller source when preferred source has severely incomplete partial record`() {
        val base = Instant.parse("2026-12-12T04:03:00Z") // 11:03 PM EST
        fun atMin(min: Long): Instant = base.plusSeconds(min * 60L)

        // Fitbit full night: 68m Deep + 120m REM + 367m Light = 555m asleep (with 49m Awake = 604m)
        val fitbitNight = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = atMin(0),
            end = atMin(604),
            stages = listOf(
                SleepSessionRecord.Stage(atMin(0), atMin(49), SleepSessionRecord.STAGE_TYPE_AWAKE),
                SleepSessionRecord.Stage(atMin(49), atMin(117), SleepSessionRecord.STAGE_TYPE_DEEP),    // 68m
                SleepSessionRecord.Stage(atMin(117), atMin(237), SleepSessionRecord.STAGE_TYPE_REM),    // 120m
                SleepSessionRecord.Stage(atMin(237), atMin(604), SleepSessionRecord.STAGE_TYPE_LIGHT),  // 367m
            ),
        )
        // Fitbit non-overlapping nap: 8m asleep (11:33–11:53 AM)
        val fitbitNap = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = atMin(750),
            end = atMin(770),
            stages = listOf(
                SleepSessionRecord.Stage(atMin(750), atMin(758), SleepSessionRecord.STAGE_TYPE_SLEEPING), // 8m
                SleepSessionRecord.Stage(atMin(758), atMin(770), SleepSessionRecord.STAGE_TYPE_AWAKE),
            ),
        )
        // Partial Withings record overlapping Fitbit overnight: only 57m (30m Deep, 12m REM, 15m Light)
        val withingsPartial = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = atMin(100),
            end = atMin(157),
            stages = listOf(
                SleepSessionRecord.Stage(atMin(100), atMin(130), SleepSessionRecord.STAGE_TYPE_DEEP),   // 30m
                SleepSessionRecord.Stage(atMin(130), atMin(142), SleepSessionRecord.STAGE_TYPE_REM),    // 12m
                SleepSessionRecord.Stage(atMin(142), atMin(157), SleepSessionRecord.STAGE_TYPE_LIGHT),  // 15m
            ),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(fitbitNight, fitbitNap, withingsPartial),
            preferredSourcePackage = "com.withings.wiscale2",
            labelForPackage = { pkg ->
                when (pkg) {
                    "com.fitbit.FitbitMobile" -> "Fitbit"
                    "com.withings.wiscale2" -> "Withings"
                    else -> pkg
                }
            },
        )!!

        assertEquals(563, result.totalMinutes) // 555 + 8
        assertEquals(68, result.deepMinutes)
        assertEquals(120, result.remMinutes)
        assertEquals(367, result.lightMinutes)
        assertEquals(
            "Fitbit (in Health Connect: Fitbit 9h 23m, Withings 57m)",
            result.sourceSummary,
        )
    }

    @Test
    fun `preferred source still wins when both sources capture full night with moderate difference`() {
        val start = Instant.parse("2026-12-12T05:00:00Z")
        val preferred = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = start,
            end = start.plusSeconds(330 * 60L), // 5h 30m (81% of secondary; gap 75m >= 60m)
            stages = listOf(
                SleepSessionRecord.Stage(start, start.plusSeconds(330 * 60L), SleepSessionRecord.STAGE_TYPE_LIGHT),
            ),
        )
        val secondary = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = start,
            end = start.plusSeconds(405 * 60L), // 6h 45m
            stages = listOf(
                SleepSessionRecord.Stage(start, start.plusSeconds(405 * 60L), SleepSessionRecord.STAGE_TYPE_LIGHT),
            ),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(preferred, secondary),
            preferredSourcePackage = "com.withings.wiscale2",
        )!!
        assertEquals(330, result.totalMinutes)
    }

    @Test
    fun `preferred source still wins on short overlapping naps with gap under 60 minutes`() {
        val start = Instant.parse("2026-12-12T19:00:00Z")
        val preferredNap = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = start,
            end = start.plusSeconds(20 * 60L), // 20m (< 50% of 50m, but gap 30m < 60m)
            stages = listOf(
                SleepSessionRecord.Stage(start, start.plusSeconds(20 * 60L), SleepSessionRecord.STAGE_TYPE_LIGHT),
            ),
        )
        val secondaryNap = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = start,
            end = start.plusSeconds(50 * 60L), // 50m
            stages = listOf(
                SleepSessionRecord.Stage(start, start.plusSeconds(50 * 60L), SleepSessionRecord.STAGE_TYPE_LIGHT),
            ),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(preferredNap, secondaryNap),
            preferredSourcePackage = "com.withings.wiscale2",
        )!!
        assertEquals(20, result.totalMinutes)
    }

    @Test
    fun `source summary omits breakdown when only a single source is present`() {
        val start = Instant.parse("2026-12-12T05:00:00Z")
        val end = start.plusSeconds(420 * 60L)
        val fitbitOnly = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = start,
            end = end,
            stages = listOf(SleepSessionRecord.Stage(start, end, SleepSessionRecord.STAGE_TYPE_LIGHT)),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(fitbitOnly),
            labelForPackage = { "Fitbit" },
        )!!
        assertEquals("Fitbit", result.sourceSummary)
    }

    @Test
    fun `falls back to staged alternative when preferred source has no detailed stages`() {
        val base = Instant.parse("2026-12-07T03:31:00Z")
        fun atMin(min: Long): Instant = base.plusSeconds(min * 60L)

        // Dec 7: Withings 496m with zero stages; Health 436m with 100% stage coverage (412m asleep)
        val withingsUnstaged = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = atMin(0),
            end = atMin(496),
            stages = emptyList(),
        )
        val healthStaged = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = atMin(54),
            end = atMin(490), // 436m
            stages = listOf(
                SleepSessionRecord.Stage(atMin(54), atMin(78), SleepSessionRecord.STAGE_TYPE_AWAKE),   // 24m
                SleepSessionRecord.Stage(atMin(78), atMin(162), SleepSessionRecord.STAGE_TYPE_DEEP),   // 84m
                SleepSessionRecord.Stage(atMin(162), atMin(247), SleepSessionRecord.STAGE_TYPE_REM),   // 85m
                SleepSessionRecord.Stage(atMin(247), atMin(490), SleepSessionRecord.STAGE_TYPE_LIGHT), // 243m
            ),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(withingsUnstaged, healthStaged),
            preferredSourcePackage = "com.withings.wiscale2",
        )!!
        assertEquals(412, result.totalMinutes)
        assertEquals(84, result.deepMinutes)
        assertEquals(85, result.remMinutes)
        assertEquals(243, result.lightMinutes)
    }

    @Test
    fun `falls back when preferred source has incomplete stage coverage under 85 percent and missing 60m`() {
        val base = Instant.parse("2026-12-10T03:05:00Z")
        fun atMin(min: Long): Instant = base.plusSeconds(min * 60L)

        // Dec 10: Withings 549m session, stages only cover 425m (77.4%, missing 124m pre-midnight)
        val withingsTruncated = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = atMin(0),
            end = atMin(549),
            stages = listOf(
                SleepSessionRecord.Stage(atMin(124), atMin(139), SleepSessionRecord.STAGE_TYPE_AWAKE), // 15m
                SleepSessionRecord.Stage(atMin(139), atMin(201), SleepSessionRecord.STAGE_TYPE_DEEP),  // 62m
                SleepSessionRecord.Stage(atMin(201), atMin(278), SleepSessionRecord.STAGE_TYPE_REM),   // 77m
                SleepSessionRecord.Stage(atMin(278), atMin(549), SleepSessionRecord.STAGE_TYPE_LIGHT), // 271m
            ),
        )
        // Health 484m session with 100% stage coverage (468m asleep)
        val healthComplete = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = atMin(62),
            end = atMin(546), // 484m
            stages = listOf(
                SleepSessionRecord.Stage(atMin(62), atMin(78), SleepSessionRecord.STAGE_TYPE_AWAKE),   // 16m
                SleepSessionRecord.Stage(atMin(78), atMin(168), SleepSessionRecord.STAGE_TYPE_DEEP),   // 90m
                SleepSessionRecord.Stage(atMin(168), atMin(289), SleepSessionRecord.STAGE_TYPE_REM),   // 121m
                SleepSessionRecord.Stage(atMin(289), atMin(546), SleepSessionRecord.STAGE_TYPE_LIGHT), // 257m
            ),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(withingsTruncated, healthComplete),
            preferredSourcePackage = "com.withings.wiscale2",
        )!!
        assertEquals(468, result.totalMinutes)
        assertEquals(90, result.deepMinutes)
        assertEquals(121, result.remMinutes)
        assertEquals(257, result.lightMinutes)
    }

    @Test
    fun `does not fall back from incomplete preferred source to tiny secondary fragment`() {
        val base = Instant.parse("2026-10-30T03:06:00Z")
        fun atMin(min: Long): Instant = base.plusSeconds(min * 60L)

        // Oct 30: Withings 321m session with 249m stages (77.6%, 150m asleep)
        val withings = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = atMin(0),
            end = atMin(321),
            stages = listOf(
                SleepSessionRecord.Stage(atMin(0), atMin(99), SleepSessionRecord.STAGE_TYPE_AWAKE),    // 99m
                SleepSessionRecord.Stage(atMin(99), atMin(169), SleepSessionRecord.STAGE_TYPE_DEEP),   // 70m
                SleepSessionRecord.Stage(atMin(169), atMin(205), SleepSessionRecord.STAGE_TYPE_REM),   // 36m
                SleepSessionRecord.Stage(atMin(205), atMin(249), SleepSessionRecord.STAGE_TYPE_LIGHT), // 44m
            ),
        )
        // Health tiny 35m fragment (21m asleep, 100% coverage) — too short to override
        val healthFragment = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = atMin(88),
            end = atMin(123), // 35m
            stages = listOf(
                SleepSessionRecord.Stage(atMin(88), atMin(102), SleepSessionRecord.STAGE_TYPE_AWAKE),  // 14m
                SleepSessionRecord.Stage(atMin(102), atMin(123), SleepSessionRecord.STAGE_TYPE_LIGHT), // 21m
            ),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(withings, healthFragment),
            preferredSourcePackage = "com.withings.wiscale2",
        )!!
        assertEquals(150, result.totalMinutes)
        assertEquals(70, result.deepMinutes)
        assertEquals(36, result.remMinutes)
        assertEquals(44, result.lightMinutes)
    }

    @Test
    fun `keeps preferred source when stage coverage is at least 85 percent despite minor gap`() {
        val base = Instant.parse("2026-11-30T03:46:00Z")
        fun atMin(min: Long): Instant = base.plusSeconds(min * 60L)

        // Nov 30: Withings 497m session with 472m stages (~95% coverage, 417m asleep)
        val withings = sessionWithSource(
            packageName = "com.withings.wiscale2",
            start = atMin(0),
            end = atMin(497),
            stages = listOf(
                SleepSessionRecord.Stage(atMin(0), atMin(55), SleepSessionRecord.STAGE_TYPE_AWAKE),    // 55m
                SleepSessionRecord.Stage(atMin(55), atMin(101), SleepSessionRecord.STAGE_TYPE_DEEP),   // 46m
                SleepSessionRecord.Stage(atMin(101), atMin(214), SleepSessionRecord.STAGE_TYPE_REM),   // 113m
                SleepSessionRecord.Stage(atMin(214), atMin(472), SleepSessionRecord.STAGE_TYPE_LIGHT), // 258m
            ),
        )
        // Health 410m with 100% coverage
        val health = sessionWithSource(
            packageName = "com.fitbit.FitbitMobile",
            start = atMin(10),
            end = atMin(420),
            stages = listOf(
                SleepSessionRecord.Stage(atMin(10), atMin(420), SleepSessionRecord.STAGE_TYPE_LIGHT),
            ),
        )

        val result = HealthConnectSleepRepository.aggregateSleepSessions(
            sessions = listOf(withings, health),
            preferredSourcePackage = "com.withings.wiscale2",
        )!!
        assertEquals(417, result.totalMinutes)
        assertEquals(46, result.deepMinutes)
        assertEquals(113, result.remMinutes)
        assertEquals(258, result.lightMinutes)
    }

    private fun sessionWithSource(
        packageName: String,
        start: Instant,
        end: Instant,
        stages: List<SleepSessionRecord.Stage>,
        lastModified: Instant = Instant.EPOCH,
    ): SleepSessionRecord {
        val constructor = Metadata::class.java.getConstructor(
            Int::class.javaPrimitiveType,
            String::class.java,
            DataOrigin::class.java,
            Instant::class.java,
            String::class.java,
            Long::class.javaPrimitiveType,
            Device::class.java,
        )
        val metadata = constructor.newInstance(
            Metadata.RECORDING_METHOD_AUTOMATICALLY_RECORDED,
            "",
            DataOrigin(packageName),
            lastModified,
            null,
            0L,
            null,
        )
        return SleepSessionRecord(
            startTime = start,
            startZoneOffset = ZoneOffset.UTC,
            endTime = end,
            endZoneOffset = ZoneOffset.UTC,
            metadata = metadata,
            stages = stages,
        )
    }
}
