package ca.bralten.moodband.data.repository

import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DailyMedicationLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.MedicationMaster
import ca.bralten.moodband.domain.model.SleepSource
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MedicationPrnConsolidationTest {
    private val date = LocalDate.of(2026, 11, 26)

    @Test
    fun `adding PRN dose consolidates into single entry and increments count`() {
        val quetiapine = MedicationMaster(
            id = 10L,
            name = "Quetiapine",
            unit = "mg",
            isScheduled = false,
            scheduledDefaultDose = null,
            scheduledDefaultNote = "",
            isPrn = true,
            prnSingleDose = 25.0,
        )

        val step1 = MoodLogRepository.addPrnDose(emptyList(), quetiapine, date)
        assertEquals(1, step1.size)
        assertEquals(25.0, step1[0].totalDose, 0.001)
        assertEquals(1, step1[0].prnDoseCount)

        val step2 = MoodLogRepository.addPrnDose(step1, quetiapine, date)
        assertEquals(1, step2.size)
        assertEquals(50.0, step2[0].totalDose, 0.001)
        assertEquals(2, step2[0].prnDoseCount)
    }

    @Test
    fun `unlogged day stages scheduled meds as taken while logged day preserves snapshots`() {
        val lithium = MedicationMaster(
            id = 1L,
            name = "Lithium",
            unit = "mg",
            isScheduled = true,
            scheduledDefaultDose = 900.0,
            scheduledDefaultNote = "Twice daily (BID)",
            isPrn = false,
            prnSingleDose = null,
        )

        val draftUnlogged = MoodLogRepository.buildInitialDraftMedLogs(date, existingLog = null, activeMasters = listOf(lithium))
        assertEquals(1, draftUnlogged.size)
        assertTrue(draftUnlogged[0].taken)
        assertEquals(900.0, draftUnlogged[0].totalDose, 0.001)

        val savedHistorical = DailyLog(
            date = date,
            baselineMood = 50,
            transientHigh = null,
            transientLow = null,
            dailyNote = "",
            sleepMinutes = null,
            sleepSource = SleepSource.NONE,
            sleepNote = "",
            medicationLogs = listOf(
                DailyMedicationLog(
                    entryDate = date,
                    masterMedicationId = 1L,
                    medicationNameSnapshot = "Lithium",
                    unitSnapshot = "mg",
                    doseType = DoseType.SCHEDULED,
                    taken = true,
                    totalDose = 600.0,
                    prnDoseCount = 0,
                    timingNote = "Old dose",
                ),
            ),
        )
        val reloaded = MoodLogRepository.buildInitialDraftMedLogs(date, existingLog = savedHistorical, activeMasters = listOf(lithium))
        assertEquals(600.0, reloaded[0].totalDose, 0.001)
        assertEquals("Old dose", reloaded[0].timingNote)
    }

    @Test
    fun `addAdditionalMedicationLog handles new master scheduled, PRN consolidation, and multiple one-offs`() {
        val afterOneOff1 = MoodLogRepository.addAdditionalMedicationLog(
            currentLogs = emptyList(),
            date = date,
            masterMedicationId = null,
            name = "Melatonin",
            unit = "mg",
            doseType = DoseType.PRN,
            dose = 3.0,
            timingNote = "Bedtime",
        )
        val afterOneOff2 = MoodLogRepository.addAdditionalMedicationLog(
            currentLogs = afterOneOff1,
            date = date,
            masterMedicationId = null,
            name = "Ibuprofen",
            unit = "mg",
            doseType = DoseType.PRN,
            dose = 400.0,
            timingNote = "Headache",
        )
        val afterMasterSched = MoodLogRepository.addAdditionalMedicationLog(
            currentLogs = afterOneOff2,
            date = date,
            masterMedicationId = 1L,
            name = "Lithium",
            unit = "mg",
            doseType = DoseType.SCHEDULED,
            dose = 600.0,
            timingNote = "Adjusted today",
        )
        val afterPrnRepeat = MoodLogRepository.addAdditionalMedicationLog(
            currentLogs = afterMasterSched,
            date = date,
            masterMedicationId = null,
            name = "Melatonin",
            unit = "mg",
            doseType = DoseType.PRN,
            dose = 3.0,
            timingNote = "",
        )

        assertEquals(3, afterPrnRepeat.size)
        val melatonin = afterPrnRepeat.first { it.medicationNameSnapshot == "Melatonin" }
        assertEquals(6.0, melatonin.totalDose, 0.001)
        assertEquals(2, melatonin.prnDoseCount)
        assertEquals("Bedtime", melatonin.timingNote)

        val lithium = afterPrnRepeat.first { it.medicationNameSnapshot == "Lithium" }
        assertEquals(DoseType.SCHEDULED, lithium.doseType)
        assertEquals(600.0, lithium.totalDose, 0.001)
        assertEquals("Adjusted today", lithium.timingNote)
    }
}
