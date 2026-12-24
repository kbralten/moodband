package ca.bralten.moodband.export

import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthConnectSleepDebugExporterTest {

    @Test
    fun emptyRecordsProduceValidEmptyJson() {
        val json = HealthConnectSleepDebugExporter.buildDebugJson(
            records = emptyList(),
            preferredSourcePackage = null,
            labelForPackage = { it },
            zoneId = ZoneId.of("America/Toronto"),
            exportedAt = Instant.parse("2026-12-24T14:30:00Z"),
        )

        assertTrue(json.contains("\"exportedAt\": \"2026-12-24T14:30:00Z\""))
        assertTrue(json.contains("\"zoneId\": \"America/Toronto\""))
        assertTrue(json.contains("\"preferredSourcePackage\": null"))
        assertTrue(json.contains("\"totalRecords\": 0"))
        assertTrue(json.contains("\"sources\": []"))
        assertTrue(json.contains("\"aggregatedByWakeDate\": []"))
        assertTrue(json.contains("\"records\": []"))
    }

    @Test
    fun multiSourceRecordsIncludeSourcesAggregationStagesDeviceAndEscaping() {
        val base = Instant.parse("2026-12-12T04:03:00Z") // 11:03 PM EST (-05:00)
        fun atMin(min: Long): Instant = base.plusSeconds(min * 60L)
        val offset = ZoneOffset.ofHours(-5)

        val fitbit = buildRecord(
            packageName = "com.fitbit.FitbitMobile",
            id = "fitbit-id-1",
            clientRecordId = "fb-client-1",
            start = atMin(0),
            end = atMin(604),
            offset = offset,
            title = "Night \"sleep\" \\ test\nline2",
            notes = "Restless\tearly",
            device = Device(
                manufacturer = "Google",
                model = "Pixel Watch 3",
                type = Device.TYPE_WATCH,
            ),
            stages = listOf(
                SleepSessionRecord.Stage(atMin(0), atMin(49), SleepSessionRecord.STAGE_TYPE_AWAKE),
                SleepSessionRecord.Stage(atMin(49), atMin(117), SleepSessionRecord.STAGE_TYPE_DEEP),
                SleepSessionRecord.Stage(atMin(117), atMin(237), SleepSessionRecord.STAGE_TYPE_REM),
                SleepSessionRecord.Stage(atMin(237), atMin(604), SleepSessionRecord.STAGE_TYPE_LIGHT),
            ),
        )
        val withingsPartial = buildRecord(
            packageName = "com.withings.wiscale2",
            id = "withings-id-1",
            clientRecordId = null,
            start = atMin(100),
            end = atMin(157),
            offset = offset,
            title = null,
            notes = null,
            device = null,
            stages = listOf(
                SleepSessionRecord.Stage(atMin(100), atMin(130), SleepSessionRecord.STAGE_TYPE_DEEP),
                SleepSessionRecord.Stage(atMin(130), atMin(142), SleepSessionRecord.STAGE_TYPE_REM),
                SleepSessionRecord.Stage(atMin(142), atMin(157), SleepSessionRecord.STAGE_TYPE_LIGHT),
            ),
        )

        val json = HealthConnectSleepDebugExporter.buildDebugJson(
            records = listOf(withingsPartial, fitbit),
            preferredSourcePackage = "com.withings.wiscale2",
            labelForPackage = { pkg ->
                when (pkg) {
                    "com.fitbit.FitbitMobile" -> "Fitbit"
                    "com.withings.wiscale2" -> "Withings"
                    else -> pkg
                }
            },
            zoneId = ZoneId.of("America/Toronto"),
            exportedAt = Instant.parse("2026-12-24T14:30:00Z"),
        )

        // Top-level & sources
        assertTrue(json.contains("\"preferredSourcePackage\": \"com.withings.wiscale2\""))
        assertTrue(json.contains("\"totalRecords\": 2"))
        assertTrue(json.contains("\"appName\": \"Fitbit\""))
        assertTrue(json.contains("\"appName\": \"Withings\""))

        // Aggregated fallback chooses Fitbit 555m instead of partial Withings 57m
        assertTrue(json.contains("\"wakeDate\": \"2026-12-12\""))
        assertTrue(json.contains("\"selectedSourceSummary\": \"Fitbit (in Health Connect: Fitbit 9h 15m, Withings 57m)\""))
        assertTrue(json.contains("\"totalMinutes\": 555"))
        assertTrue(json.contains("\"deepMinutes\": 68"))
        assertTrue(json.contains("\"remMinutes\": 120"))
        assertTrue(json.contains("\"lightMinutes\": 367"))

        // Raw record fields, device, stages, and JSON escaping
        assertTrue(json.contains("\"id\": \"fitbit-id-1\""))
        assertTrue(json.contains("\"clientRecordId\": \"fb-client-1\""))
        assertTrue(json.contains("\"recordingMethod\": \"AUTOMATICALLY_RECORDED\""))
        assertTrue(json.contains("\"manufacturer\": \"Google\""))
        assertTrue(json.contains("\"model\": \"Pixel Watch 3\""))
        assertTrue(json.contains("\"startZoneOffset\": \"-05:00\""))
        assertTrue(json.contains("\"endZoneOffset\": \"-05:00\""))
        assertTrue(json.contains("\"sessionDurationMinutes\": 604"))
        assertTrue(json.contains("\"asleepMinutes\": 555"))
        assertTrue(json.contains("\"title\": \"Night \\\"sleep\\\" \\\\ test\\nline2\""))
        assertTrue(json.contains("\"notes\": \"Restless\\tearly\""))
        assertTrue(json.contains("\"stage\": \"AWAKE\""))
        assertTrue(json.contains("\"stage\": \"DEEP\""))
        assertTrue(json.contains("\"stage\": \"REM\""))
        assertTrue(json.contains("\"stage\": \"LIGHT\""))
        assertTrue(json.contains("\"durationSeconds\": 2940")) // 49m * 60
        assertTrue(json.contains("\"device\": null"))
        assertTrue(json.contains("\"clientRecordId\": null"))
    }

    private fun buildRecord(
        packageName: String,
        id: String,
        clientRecordId: String?,
        start: Instant,
        end: Instant,
        offset: ZoneOffset,
        title: String?,
        notes: String?,
        device: Device?,
        stages: List<SleepSessionRecord.Stage>,
        lastModified: Instant = Instant.parse("2026-12-12T15:00:00Z"),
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
            id,
            DataOrigin(packageName),
            lastModified,
            clientRecordId,
            1L,
            device,
        )
        return SleepSessionRecord(
            startTime = start,
            startZoneOffset = offset,
            endTime = end,
            endZoneOffset = offset,
            metadata = metadata,
            title = title,
            notes = notes,
            stages = stages,
        )
    }
}
