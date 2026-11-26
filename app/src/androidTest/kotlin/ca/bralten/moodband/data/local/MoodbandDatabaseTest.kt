package ca.bralten.moodband.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.bralten.moodband.data.repository.MedicationRepository
import ca.bralten.moodband.data.repository.MoodLogRepository
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DailyMedicationLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.MedicationMaster
import ca.bralten.moodband.domain.model.SleepSource
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MoodbandDatabaseTest {
    private lateinit var db: MoodbandDatabase
    private lateinit var medRepo: MedicationRepository
    private lateinit var logRepo: MoodLogRepository
    private val fixedClock = Clock.fixed(Instant.parse("2026-11-26T15:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MoodbandDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        medRepo = MedicationRepository(db.medicationMasterDao())
        logRepo = MoodLogRepository(db.dailyLogDao(), fixedClock)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun editingOrArchivingMasterMedicationDoesNotAlterHistoricalSnapshots() = runBlocking {
        val medId = medRepo.saveMedication(
            MedicationMaster(
                name = "Lithium",
                unit = "mg",
                isScheduled = true,
                scheduledDefaultDose = 600.0,
                scheduledDefaultNote = "Once daily (PM)",
                isPrn = false,
                prnSingleDose = null,
            ),
        )

        val logDate = LocalDate.of(2026, 11, 20)
        logRepo.saveDailyLog(
            DailyLog(
                date = logDate,
                baselineMood = 52,
                transientHigh = 64,
                transientLow = null,
                dailyNote = "Felt steady overall",
                sleepMinutes = 450,
                sleepSource = SleepSource.MANUAL,
                sleepNote = "Solid sleep",
                medicationLogs = listOf(
                    DailyMedicationLog(
                        entryDate = logDate,
                        masterMedicationId = medId,
                        medicationNameSnapshot = "Lithium",
                        unitSnapshot = "mg",
                        doseType = DoseType.SCHEDULED,
                        taken = true,
                        totalDose = 600.0,
                        prnDoseCount = 0,
                        timingNote = "Once daily (PM)",
                    ),
                ),
            ),
        )

        // Update master dose to 900 mg and rename, then archive
        medRepo.saveMedication(
            MedicationMaster(
                id = medId,
                name = "Lithium ER",
                unit = "mg",
                isScheduled = true,
                scheduledDefaultDose = 900.0,
                scheduledDefaultNote = "Twice daily (BID)",
                isPrn = false,
                prnSingleDose = null,
            ),
        )
        medRepo.archiveMedication(medId)

        val loaded = logRepo.getLogForDate(logDate)
        assertNotNull(loaded)
        assertEquals(1, loaded!!.medicationLogs.size)
        val snap = loaded.medicationLogs[0]
        assertEquals("Lithium", snap.medicationNameSnapshot)
        assertEquals(600.0, snap.totalDose, 0.001)
        assertEquals("Once daily (PM)", snap.timingNote)
    }

    @Test
    fun multipleOneOffMedicationsPersistAndAppearInMedicationHistory() = runBlocking {
        val logDate = LocalDate.of(2026, 11, 21)
        logRepo.saveDailyLog(
            DailyLog(
                date = logDate,
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                medicationLogs = listOf(
                    DailyMedicationLog(
                        entryDate = logDate,
                        masterMedicationId = null,
                        medicationNameSnapshot = "Melatonin",
                        unitSnapshot = "mg",
                        doseType = DoseType.PRN,
                        taken = true,
                        totalDose = 3.0,
                        prnDoseCount = 1,
                        timingNote = "Before sleep",
                    ),
                    DailyMedicationLog(
                        entryDate = logDate,
                        masterMedicationId = null,
                        medicationNameSnapshot = "Magnesium",
                        unitSnapshot = "mg",
                        doseType = DoseType.SCHEDULED,
                        taken = true,
                        totalDose = 200.0,
                        prnDoseCount = 0,
                        timingNote = "Evening",
                    ),
                ),
            ),
        )

        val loaded = logRepo.getLogForDate(logDate)!!
        assertEquals(2, loaded.medicationLogs.size)

        val history = logRepo.observeLoggedMedicationHistory().first()
        assertEquals(2, history.size)
        assertEquals(setOf("Melatonin", "Magnesium"), history.map { it.name }.toSet())
    }
}
