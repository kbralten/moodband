package ca.bralten.moodband.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.bralten.moodband.data.exchange.MoodbandFileCodec
import ca.bralten.moodband.data.exchange.SingleDayObsCodec
import ca.bralten.moodband.data.exchange.SingleDayObsParseResult
import ca.bralten.moodband.data.repository.MedicationRepository
import ca.bralten.moodband.data.repository.MoodLogRepository
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DailyMedicationLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.MedicationMaster
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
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
import org.junit.Assert.assertNull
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

    @Test
    fun orthogonalIndicatorsPersistUpdateZeroAndCascadeDelete() = runBlocking {
        val logDate = LocalDate.of(2026, 11, 22)
        logRepo.saveDailyLog(
            DailyLog(
                date = logDate,
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                dailyNote = "Baseline mood but trapped",
                sleepMinutes = null,
                sleepSource = SleepSource.NONE,
                sleepNote = "",
                indicatorScores = mapOf(
                    OrthogonalIndicator.RACING_CROWDED_THOUGHTS to 2,
                    OrthogonalIndicator.TRAPPED_PANICKED to 2,
                    OrthogonalIndicator.SPIRALING_RUMINATION to 3,
                    OrthogonalIndicator.ANXIETY to 0,
                ),
            ),
        )

        val loaded = logRepo.getLogForDate(logDate)!!
        assertEquals(
            mapOf(
                OrthogonalIndicator.RACING_CROWDED_THOUGHTS to 2,
                OrthogonalIndicator.TRAPPED_PANICKED to 2,
                OrthogonalIndicator.SPIRALING_RUMINATION to 3,
            ),
            loaded.indicatorScores,
        )

        // Setting an indicator back to 0 removes it from persisted indicator rows
        logRepo.saveDailyLog(
            loaded.copy(
                indicatorScores = mapOf(
                    OrthogonalIndicator.RACING_CROWDED_THOUGHTS to 0,
                    OrthogonalIndicator.TRAPPED_PANICKED to 0,
                    OrthogonalIndicator.SPIRALING_RUMINATION to 1,
                ),
            ),
        )
        val updated = logRepo.getLogForDate(logDate)!!
        assertEquals(mapOf(OrthogonalIndicator.SPIRALING_RUMINATION to 1), updated.indicatorScores)

        // Deleting daily entry cascades to daily_indicator_logs
        logRepo.deleteDailyLog(logDate)
        val cursor = db.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM daily_indicator_logs WHERE entryDate = ?",
            arrayOf(logDate.toString()),
        )
        cursor.use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun migration1To2PreservesExistingEntriesAndSupportsIndicators() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.nanoTime()}.db"
        try {
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(1) {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `daily_entries` (`date` TEXT NOT NULL, `baselineMood` INTEGER, `transientHigh` INTEGER, `transientLow` INTEGER, `dailyNote` TEXT NOT NULL, `sleepMinutes` INTEGER, `sleepSource` TEXT NOT NULL, `sleepNote` TEXT NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`date`))",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `medication_masters` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `unit` TEXT NOT NULL, `isScheduled` INTEGER NOT NULL, `scheduledDefaultDose` REAL, `scheduledDefaultNote` TEXT NOT NULL, `isPrn` INTEGER NOT NULL, `prnSingleDose` REAL, `sortOrder` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL)",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `daily_medication_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `entryDate` TEXT NOT NULL, `masterMedicationId` INTEGER, `medicationNameSnapshot` TEXT NOT NULL, `unitSnapshot` TEXT NOT NULL, `doseType` TEXT NOT NULL, `taken` INTEGER NOT NULL, `totalDose` REAL NOT NULL, `prnDoseCount` INTEGER NOT NULL, `timingNote` TEXT NOT NULL, FOREIGN KEY(`entryDate`) REFERENCES `daily_entries`(`date`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_daily_medication_logs_entryDate` ON `daily_medication_logs` (`entryDate`)",
                                )
                                db.execSQL(
                                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_medication_logs_entryDate_masterMedicationId_doseType` ON `daily_medication_logs` (`entryDate`, `masterMedicationId`, `doseType`)",
                                )
                                db.execSQL(
                                    "INSERT INTO `daily_entries` VALUES ('2026-11-19', 50, NULL, NULL, 'Before migration', 420, 'MANUAL', '', 1000, 1000)",
                                )
                            }

                            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                        },
                    )
                    .build(),
            )
            helper.writableDatabase.close()

            val migratedDb = Room.databaseBuilder(context, MoodbandDatabase::class.java, dbName)
                .addMigrations(
                    MoodbandDatabase.MIGRATION_1_2,
                    MoodbandDatabase.MIGRATION_2_3,
                    MoodbandDatabase.MIGRATION_3_4,
                    MoodbandDatabase.MIGRATION_4_5,
                )
                .allowMainThreadQueries()
                .build()
            try {
                val migratedRepo = MoodLogRepository(migratedDb.dailyLogDao(), fixedClock)
                val existing = migratedRepo.getLogForDate(LocalDate.of(2026, 11, 19))!!
                assertEquals(50, existing.baselineMood)
                assertEquals("Before migration", existing.dailyNote)
                assertEquals(emptyMap<OrthogonalIndicator, Int>(), existing.indicatorScores)
                assertNull(existing.sleepRemMinutes)
                assertNull(existing.sleepLightMinutes)
                assertNull(existing.sleepDeepMinutes)

                migratedRepo.saveDailyLog(
                    existing.copy(
                        indicatorScores = mapOf(OrthogonalIndicator.TRAPPED_PANICKED to 2),
                    ),
                )
                val updated = migratedRepo.getLogForDate(LocalDate.of(2026, 11, 19))!!
                assertEquals(mapOf(OrthogonalIndicator.TRAPPED_PANICKED to 2), updated.indicatorScores)
            } finally {
                migratedDb.close()
            }
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migration2To3PreservesExistingEntriesAndSupportsSleepStages() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_2_3_test_${System.nanoTime()}.db"
        try {
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(2) {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `daily_entries` (`date` TEXT NOT NULL, `baselineMood` INTEGER, `transientHigh` INTEGER, `transientLow` INTEGER, `dailyNote` TEXT NOT NULL, `sleepMinutes` INTEGER, `sleepSource` TEXT NOT NULL, `sleepNote` TEXT NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`date`))",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `medication_masters` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `unit` TEXT NOT NULL, `isScheduled` INTEGER NOT NULL, `scheduledDefaultDose` REAL, `scheduledDefaultNote` TEXT NOT NULL, `isPrn` INTEGER NOT NULL, `prnSingleDose` REAL, `sortOrder` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL)",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `daily_medication_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `entryDate` TEXT NOT NULL, `masterMedicationId` INTEGER, `medicationNameSnapshot` TEXT NOT NULL, `unitSnapshot` TEXT NOT NULL, `doseType` TEXT NOT NULL, `taken` INTEGER NOT NULL, `totalDose` REAL NOT NULL, `prnDoseCount` INTEGER NOT NULL, `timingNote` TEXT NOT NULL, FOREIGN KEY(`entryDate`) REFERENCES `daily_entries`(`date`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_daily_medication_logs_entryDate` ON `daily_medication_logs` (`entryDate`)",
                                )
                                db.execSQL(
                                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_medication_logs_entryDate_masterMedicationId_doseType` ON `daily_medication_logs` (`entryDate`, `masterMedicationId`, `doseType`)",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `daily_indicator_logs` (`entryDate` TEXT NOT NULL, `indicatorId` TEXT NOT NULL, `severity` INTEGER NOT NULL, PRIMARY KEY(`entryDate`, `indicatorId`), FOREIGN KEY(`entryDate`) REFERENCES `daily_entries`(`date`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_daily_indicator_logs_entryDate` ON `daily_indicator_logs` (`entryDate`)",
                                )
                                db.execSQL(
                                    "INSERT INTO `daily_entries` VALUES ('2026-11-23', 48, NULL, NULL, 'Before v3 migration', 430, 'HEALTH_CONNECT', '', 1000, 1000)",
                                )
                                db.execSQL(
                                    "INSERT INTO `daily_indicator_logs` VALUES ('2026-11-23', 'ANXIETY', 2)",
                                )
                            }

                            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                        },
                    )
                    .build(),
            )
            helper.writableDatabase.close()

            val migratedDb = Room.databaseBuilder(context, MoodbandDatabase::class.java, dbName)
                .addMigrations(
                    MoodbandDatabase.MIGRATION_1_2,
                    MoodbandDatabase.MIGRATION_2_3,
                    MoodbandDatabase.MIGRATION_3_4,
                    MoodbandDatabase.MIGRATION_4_5,
                )
                .allowMainThreadQueries()
                .build()
            try {
                val migratedRepo = MoodLogRepository(migratedDb.dailyLogDao(), fixedClock)
                val existing = migratedRepo.getLogForDate(LocalDate.of(2026, 11, 23))!!
                assertEquals(48, existing.baselineMood)
                assertEquals(430, existing.sleepMinutes)
                assertEquals(mapOf(OrthogonalIndicator.ANXIETY to 2), existing.indicatorScores)
                assertNull(existing.sleepRemMinutes)
                assertNull(existing.sleepLightMinutes)
                assertNull(existing.sleepDeepMinutes)

                migratedRepo.saveDailyLog(
                    existing.copy(
                        sleepRemMinutes = 95,
                        sleepLightMinutes = 245,
                        sleepDeepMinutes = 90,
                    ),
                )
                val updated = migratedRepo.getLogForDate(LocalDate.of(2026, 11, 23))!!
                assertEquals(95, updated.sleepRemMinutes)
                assertEquals(245, updated.sleepLightMinutes)
                assertEquals(90, updated.sleepDeepMinutes)
            } finally {
                migratedDb.close()
            }
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun sleepStagesPersistForHealthConnectAndClearOnManualOverride() = runBlocking {
        val logDate = LocalDate.of(2026, 11, 24)
        logRepo.saveDailyLog(
            DailyLog(
                date = logDate,
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                dailyNote = "",
                sleepMinutes = 420,
                sleepSource = SleepSource.HEALTH_CONNECT,
                sleepNote = "",
                sleepRemMinutes = 90,
                sleepLightMinutes = 240,
                sleepDeepMinutes = 90,
            ),
        )

        val hcLoaded = logRepo.getLogForDate(logDate)!!
        assertEquals(SleepSource.HEALTH_CONNECT, hcLoaded.sleepSource)
        assertEquals(90, hcLoaded.sleepRemMinutes)
        assertEquals(240, hcLoaded.sleepLightMinutes)
        assertEquals(90, hcLoaded.sleepDeepMinutes)

        // Switching to MANUAL clears stage values even if stale values are passed in
        logRepo.saveDailyLog(
            hcLoaded.copy(
                sleepMinutes = 450,
                sleepSource = SleepSource.MANUAL,
            ),
        )
        val manualLoaded = logRepo.getLogForDate(logDate)!!
        assertEquals(SleepSource.MANUAL, manualLoaded.sleepSource)
        assertEquals(450, manualLoaded.sleepMinutes)
        assertNull(manualLoaded.sleepRemMinutes)
        assertNull(manualLoaded.sleepLightMinutes)
        assertNull(manualLoaded.sleepDeepMinutes)
    }

    @Test
    fun migration3To4PreservesExistingDataAndSupportsObserverEntries() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_3_4_test_${System.nanoTime()}.db"
        try {
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(3) {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `daily_entries` (`date` TEXT NOT NULL, `baselineMood` INTEGER, `transientHigh` INTEGER, `transientLow` INTEGER, `dailyNote` TEXT NOT NULL, `sleepMinutes` INTEGER, `sleepSource` TEXT NOT NULL, `sleepNote` TEXT NOT NULL, `sleepRemMinutes` INTEGER, `sleepLightMinutes` INTEGER, `sleepDeepMinutes` INTEGER, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`date`))",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `medication_masters` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `unit` TEXT NOT NULL, `isScheduled` INTEGER NOT NULL, `scheduledDefaultDose` REAL, `scheduledDefaultNote` TEXT NOT NULL, `isPrn` INTEGER NOT NULL, `prnSingleDose` REAL, `sortOrder` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL)",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `daily_medication_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `entryDate` TEXT NOT NULL, `masterMedicationId` INTEGER, `medicationNameSnapshot` TEXT NOT NULL, `unitSnapshot` TEXT NOT NULL, `doseType` TEXT NOT NULL, `taken` INTEGER NOT NULL, `totalDose` REAL NOT NULL, `prnDoseCount` INTEGER NOT NULL, `timingNote` TEXT NOT NULL, FOREIGN KEY(`entryDate`) REFERENCES `daily_entries`(`date`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_daily_medication_logs_entryDate` ON `daily_medication_logs` (`entryDate`)",
                                )
                                db.execSQL(
                                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_medication_logs_entryDate_masterMedicationId_doseType` ON `daily_medication_logs` (`entryDate`, `masterMedicationId`, `doseType`)",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `daily_indicator_logs` (`entryDate` TEXT NOT NULL, `indicatorId` TEXT NOT NULL, `severity` INTEGER NOT NULL, PRIMARY KEY(`entryDate`, `indicatorId`), FOREIGN KEY(`entryDate`) REFERENCES `daily_entries`(`date`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_daily_indicator_logs_entryDate` ON `daily_indicator_logs` (`entryDate`)",
                                )
                                db.execSQL(
                                    "INSERT INTO `daily_entries` VALUES ('2026-12-20', 52, NULL, NULL, 'Before v4 migration', 440, 'HEALTH_CONNECT', '', 90, 250, 100, 1000, 1000)",
                                )
                            }

                            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                        },
                    )
                    .build(),
            )
            helper.writableDatabase.close()

            val migratedDb = Room.databaseBuilder(context, MoodbandDatabase::class.java, dbName)
                .addMigrations(
                    MoodbandDatabase.MIGRATION_1_2,
                    MoodbandDatabase.MIGRATION_2_3,
                    MoodbandDatabase.MIGRATION_3_4,
                    MoodbandDatabase.MIGRATION_4_5,
                )
                .allowMainThreadQueries()
                .build()
            try {
                val migratedMoodRepo = MoodLogRepository(migratedDb.dailyLogDao(), fixedClock)
                val migratedObsRepo = ObserverLogRepository(migratedDb.observerLogDao(), fixedClock)

                val existing = migratedMoodRepo.getLogForDate(LocalDate.of(2026, 12, 20))!!
                assertEquals(52, existing.baselineMood)
                assertEquals(90, existing.sleepRemMinutes)

                val subjectId = "subj-uuid-1"
                val obsPassId = "obs-pass-uuid"
                val obsStandaloneId = "obs-standalone-uuid"
                // Observer-only date (no row in daily_entries)
                val obsOnlyDate = LocalDate.of(2026, 12, 21)

                migratedObsRepo.saveObserverLog(
                    ObserverLog(
                        date = obsOnlyDate,
                        subjectId = subjectId,
                        observerId = obsPassId,
                        observerLabel = "Partner",
                        baselineMood = 66,
                        transientHigh = 74,
                        transientLow = null,
                        note = "Fast talking at dinner",
                        indicatorScores = mapOf(OrthogonalIndicator.PRESSURED_SPEECH to 2),
                        unknownIndicatorScores = mapOf("future_indicator_v9" to 3),
                    ),
                    isLocalPassThePhone = true,
                )
                migratedObsRepo.saveObserverLog(
                    ObserverLog(
                        date = obsOnlyDate,
                        subjectId = subjectId,
                        observerId = obsStandaloneId,
                        observerLabel = "Alex",
                        baselineMood = 62,
                        transientHigh = null,
                        transientLow = null,
                        note = "Separate observer record",
                        indicatorScores = mapOf(OrthogonalIndicator.IRRITABILITY to 1),
                    ),
                    isLocalPassThePhone = false,
                )

                val allForDay = migratedObsRepo.observeLogsForSubjectOnDate(subjectId, obsOnlyDate).first()
                assertEquals(2, allForDay.size)

                val passLoaded = migratedObsRepo.getLog(obsOnlyDate, subjectId, obsPassId)!!
                assertEquals(66, passLoaded.baselineMood)
                assertEquals(mapOf(OrthogonalIndicator.PRESSURED_SPEECH to 2), passLoaded.indicatorScores)
                assertEquals(mapOf("future_indicator_v9" to 3), passLoaded.unknownIndicatorScores)
                assertEquals(true, migratedObsRepo.observeHasUnknownIndicators(subjectId).first())

                // Deleting pass-the-phone entry cascades its indicator rows without affecting standalone entry
                migratedObsRepo.deleteObserverLog(obsOnlyDate, subjectId, obsPassId)
                assertNull(migratedObsRepo.getLog(obsOnlyDate, subjectId, obsPassId))
                assertNotNull(migratedObsRepo.getLog(obsOnlyDate, subjectId, obsStandaloneId))
                assertEquals(false, migratedObsRepo.observeHasUnknownIndicators(subjectId).first())

                val cursor = migratedDb.openHelper.readableDatabase.query(
                    "SELECT COUNT(*) FROM observer_indicator_logs WHERE observerId = ?",
                    arrayOf(obsPassId),
                )
                cursor.use {
                    it.moveToFirst()
                    assertEquals(0, it.getInt(0))
                }
            } finally {
                migratedDb.close()
            }
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun importObserverBatchIsIdempotentAndPreservesSeparateObserverIds() = runBlocking {
        val obsRepo = ObserverLogRepository(db.observerLogDao(), fixedClock)
        val subjectId = "subj-local"
        val passId = "obs-pass"
        val standaloneId = "obs-standalone"
        val d1 = LocalDate.of(2026, 12, 10)
        val d2 = LocalDate.of(2026, 12, 11)

        // Seed a Pass-the-Phone entry on d1
        obsRepo.saveObserverLog(
            ObserverLog(
                date = d1,
                subjectId = subjectId,
                observerId = passId,
                observerLabel = "Pass",
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
                note = "Local couch check-in",
            ),
            isLocalPassThePhone = true,
        )

        val initialBatch = listOf(
            ObserverLog(
                date = d1,
                subjectId = subjectId,
                observerId = standaloneId,
                observerLabel = "Partner",
                baselineMood = 60,
                transientHigh = null,
                transientLow = null,
                note = "v1",
                indicatorScores = mapOf(OrthogonalIndicator.IRRITABILITY to 1),
                unknownIndicatorScores = mapOf("future_ind_x" to 2),
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 2_000L,
            ),
            ObserverLog(
                date = d2,
                subjectId = subjectId,
                observerId = standaloneId,
                observerLabel = "Partner",
                baselineMood = 64,
                transientHigh = null,
                transientLow = null,
                note = "d2 v1",
                createdAtEpochMillis = 1_500L,
                updatedAtEpochMillis = 2_500L,
            ),
        )

        val first = obsRepo.importObserverBatch(subjectId, standaloneId, "Partner", initialBatch)
        assertEquals(2, first.newCount)
        assertEquals(0, first.updatedCount)
        assertEquals(0, first.skippedCount)

        // Re-importing identical batch skips all rows
        val duplicate = obsRepo.importObserverBatch(subjectId, standaloneId, "Partner", initialBatch)
        assertEquals(0, duplicate.newCount)
        assertEquals(0, duplicate.updatedCount)
        assertEquals(2, duplicate.skippedCount)

        // Mixed batch: d1 is older (skipped), d2 is newer (updated)
        val mixed = listOf(
            initialBatch[0].copy(baselineMood = 40, note = "stale", updatedAtEpochMillis = 1_999L),
            initialBatch[1].copy(baselineMood = 70, note = "d2 v2", updatedAtEpochMillis = 3_000L),
        )
        val third = obsRepo.importObserverBatch(subjectId, standaloneId, "Partner", mixed)
        assertEquals(0, third.newCount)
        assertEquals(1, third.updatedCount)
        assertEquals(1, third.skippedCount)

        val loadedD1 = obsRepo.getLog(d1, subjectId, standaloneId)!!
        assertEquals(60, loadedD1.baselineMood)
        assertEquals("v1", loadedD1.note)
        assertEquals(mapOf("future_ind_x" to 2), loadedD1.unknownIndicatorScores)

        val loadedD2 = obsRepo.getLog(d2, subjectId, standaloneId)!!
        assertEquals(70, loadedD2.baselineMood)
        assertEquals("d2 v2", loadedD2.note)

        // Pass-the-Phone entry on d1 remained completely untouched
        val passLoaded = obsRepo.getLog(d1, subjectId, passId)!!
        assertEquals(50, passLoaded.baselineMood)
        assertEquals("Local couch check-in", passLoaded.note)
    }

    @Test
    fun singleDayObsImportAndBatchImportCoexistIdempotently() = runBlocking {
        val obsRepo = ObserverLogRepository(db.observerLogDao(), fixedClock)
        val subjectId = "subj-sync"
        val observerId = "obs-partner"
        val d1 = LocalDate.of(2026, 12, 20)
        val d2 = LocalDate.of(2026, 12, 21)

        // 1. Import Day 1 via single-day moodband://obs QR link
        val qrV1 = SingleDayObsCodec.encode(
            ObserverLog(
                date = d1,
                subjectId = subjectId,
                observerId = observerId,
                observerLabel = "Partner",
                baselineMood = 62,
                transientHigh = null,
                transientLow = null,
                note = "Quick QR share",
                indicatorScores = mapOf(OrthogonalIndicator.IRRITABILITY to 2),
                unknownIndicatorScores = mapOf("future_ind_z" to 1),
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 2_000L,
            ),
        )
        val parsedV1 = (SingleDayObsCodec.parse(qrV1) as SingleDayObsParseResult.Success).payload
        val envV1 = SingleDayObsCodec.toBatchEnvelope(parsedV1)
        val res1 = obsRepo.importObserverBatch(
            targetSubjectId = subjectId,
            observerId = envV1.observerId,
            observerLabel = envV1.observerLabel,
            incomingLogs = MoodbandFileCodec.toDomainLogs(envV1, subjectId),
        )
        assertEquals(1, res1.newCount)
        assertEquals(0, res1.updatedCount)

        // 2. Import overlapping batch (Day 1 unchanged -> skipped, Day 2 new -> inserted)
        val res2 = obsRepo.importObserverBatch(
            targetSubjectId = subjectId,
            observerId = observerId,
            observerLabel = "Partner",
            incomingLogs = listOf(
                ObserverLog(
                    date = d1,
                    subjectId = subjectId,
                    observerId = observerId,
                    observerLabel = "Partner",
                    baselineMood = 62,
                    transientHigh = null,
                    transientLow = null,
                    note = "Quick QR share",
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 2_000L,
                ),
                ObserverLog(
                    date = d2,
                    subjectId = subjectId,
                    observerId = observerId,
                    observerLabel = "Partner",
                    baselineMood = 55,
                    transientHigh = null,
                    transientLow = null,
                    note = "Batch day 2",
                    createdAtEpochMillis = 3_000L,
                    updatedAtEpochMillis = 3_000L,
                ),
            ),
        )
        assertEquals(1, res2.newCount)
        assertEquals(0, res2.updatedCount)
        assertEquals(1, res2.skippedCount)

        // 3. Import updated Day 1 via single-day link with newer timestamp
        val qrV2 = SingleDayObsCodec.encode(
            ObserverLog(
                date = d1,
                subjectId = subjectId,
                observerId = observerId,
                observerLabel = "Partner",
                baselineMood = 70,
                transientHigh = 78,
                transientLow = null,
                note = "Updated QR share",
                indicatorScores = mapOf(OrthogonalIndicator.IRRITABILITY to 3),
                unknownIndicatorScores = mapOf("future_ind_z" to 2),
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 4_000L,
            ),
        )
        val parsedV2 = (SingleDayObsCodec.parse(qrV2) as SingleDayObsParseResult.Success).payload
        val envV2 = SingleDayObsCodec.toBatchEnvelope(parsedV2)
        val res3 = obsRepo.importObserverBatch(
            targetSubjectId = subjectId,
            observerId = envV2.observerId,
            observerLabel = envV2.observerLabel,
            incomingLogs = MoodbandFileCodec.toDomainLogs(envV2, subjectId),
        )
        assertEquals(0, res3.newCount)
        assertEquals(1, res3.updatedCount)

        val finalD1 = obsRepo.getLog(d1, subjectId, observerId)!!
        assertEquals(70, finalD1.baselineMood)
        assertEquals(78, finalD1.transientHigh)
        assertEquals("Updated QR share", finalD1.note)
        assertEquals(mapOf("future_ind_z" to 2), finalD1.unknownIndicatorScores)
        assertNotNull(obsRepo.getLog(d2, subjectId, observerId))
    }

    @Test
    fun companionSyncStatusesExcludePassThePhoneAndReturnLatestLogDate() = runBlocking {
        val obsRepo = ObserverLogRepository(db.observerLogDao(), fixedClock)
        val subjectId = "subj-primary"
        val otherSubjectId = "subj-other"

        // Pass-the-Phone profile should be excluded from companion sync statuses
        obsRepo.saveObserverLog(
            ObserverLog(
                date = LocalDate.of(2026, 12, 30),
                subjectId = subjectId,
                observerId = "obs-pass",
                observerLabel = "Couch",
                baselineMood = 50,
                transientHigh = null,
                transientLow = null,
            ),
            isLocalPassThePhone = true,
        )

        // Companion A has multiple entries; should return MAX(logDate)
        obsRepo.importObserverBatch(
            targetSubjectId = subjectId,
            observerId = "obs-a",
            observerLabel = "Alex",
            incomingLogs = listOf(
                ObserverLog(
                    date = LocalDate.of(2026, 12, 1),
                    subjectId = subjectId,
                    observerId = "obs-a",
                    observerLabel = "Alex",
                    baselineMood = 55,
                    transientHigh = null,
                    transientLow = null,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
                ObserverLog(
                    date = LocalDate.of(2026, 12, 10),
                    subjectId = subjectId,
                    observerId = "obs-a",
                    observerLabel = "Alex",
                    baselineMood = 60,
                    transientHigh = null,
                    transientLow = null,
                    createdAtEpochMillis = 2_000L,
                    updatedAtEpochMillis = 2_000L,
                ),
            ),
        )

        // Companion B only has entries for a different subjectId -> latestLogDate for subjectId is null
        obsRepo.saveObserverLog(
            ObserverLog(
                date = LocalDate.of(2026, 12, 28),
                subjectId = otherSubjectId,
                observerId = "obs-b",
                observerLabel = "Sam",
                baselineMood = 62,
                transientHigh = null,
                transientLow = null,
            ),
            isLocalPassThePhone = false,
        )

        val statuses = obsRepo.getCompanionSyncStatuses(subjectId)
        assertEquals(2, statuses.size)
        assertEquals("obs-a", statuses[0].observerId)
        assertEquals("Alex", statuses[0].displayLabel)
        assertEquals(LocalDate.of(2026, 12, 10), statuses[0].latestLogDate)
        assertEquals("obs-b", statuses[1].observerId)
        assertEquals("Sam", statuses[1].displayLabel)
        assertNull(statuses[1].latestLogDate)
    }

    @Test
    fun migration4To5PreservesExistingDataAndEnforcesThreePeriodMutualExclusion() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_4_5_test_${System.nanoTime()}.db"
        try {
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(4) {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `daily_entries` (`date` TEXT NOT NULL, `baselineMood` INTEGER, `transientHigh` INTEGER, `transientLow` INTEGER, `dailyNote` TEXT NOT NULL, `sleepMinutes` INTEGER, `sleepSource` TEXT NOT NULL, `sleepNote` TEXT NOT NULL, `sleepRemMinutes` INTEGER, `sleepLightMinutes` INTEGER, `sleepDeepMinutes` INTEGER, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`date`))",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `medication_masters` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `unit` TEXT NOT NULL, `isScheduled` INTEGER NOT NULL, `scheduledDefaultDose` REAL, `scheduledDefaultNote` TEXT NOT NULL, `isPrn` INTEGER NOT NULL, `prnSingleDose` REAL, `sortOrder` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL)",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `daily_medication_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `entryDate` TEXT NOT NULL, `masterMedicationId` INTEGER, `medicationNameSnapshot` TEXT NOT NULL, `unitSnapshot` TEXT NOT NULL, `doseType` TEXT NOT NULL, `taken` INTEGER NOT NULL, `totalDose` REAL NOT NULL, `prnDoseCount` INTEGER NOT NULL, `timingNote` TEXT NOT NULL, FOREIGN KEY(`entryDate`) REFERENCES `daily_entries`(`date`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_daily_medication_logs_entryDate` ON `daily_medication_logs` (`entryDate`)",
                                )
                                db.execSQL(
                                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_medication_logs_entryDate_masterMedicationId_doseType` ON `daily_medication_logs` (`entryDate`, `masterMedicationId`, `doseType`)",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `daily_indicator_logs` (`entryDate` TEXT NOT NULL, `indicatorId` TEXT NOT NULL, `severity` INTEGER NOT NULL, PRIMARY KEY(`entryDate`, `indicatorId`), FOREIGN KEY(`entryDate`) REFERENCES `daily_entries`(`date`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_daily_indicator_logs_entryDate` ON `daily_indicator_logs` (`entryDate`)",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `observer_profiles` (`observerId` TEXT NOT NULL, `displayLabel` TEXT NOT NULL, `isLocalPassThePhone` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`observerId`))",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `observer_entries` (`logDate` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `observerId` TEXT NOT NULL, `baselineMood` INTEGER, `transientHigh` INTEGER, `transientLow` INTEGER, `note` TEXT NOT NULL, `observerLabelSnapshot` TEXT NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`logDate`, `subjectId`, `observerId`))",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_observer_entries_subjectId_logDate` ON `observer_entries` (`subjectId`, `logDate`)",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_observer_entries_observerId_logDate` ON `observer_entries` (`observerId`, `logDate`)",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_observer_entries_logDate` ON `observer_entries` (`logDate`)",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `observer_indicator_logs` (`logDate` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `observerId` TEXT NOT NULL, `indicatorId` TEXT NOT NULL, `severity` INTEGER NOT NULL, `isUnknownIndicator` INTEGER NOT NULL, PRIMARY KEY(`logDate`, `subjectId`, `observerId`, `indicatorId`), FOREIGN KEY(`logDate`, `subjectId`, `observerId`) REFERENCES `observer_entries`(`logDate`, `subjectId`, `observerId`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_observer_indicator_logs_logDate_subjectId_observerId` ON `observer_indicator_logs` (`logDate`, `subjectId`, `observerId`)",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_observer_indicator_logs_isUnknownIndicator` ON `observer_indicator_logs` (`isUnknownIndicator`)",
                                )
                                db.execSQL(
                                    "INSERT INTO `daily_entries` VALUES ('2026-12-28', 54, 66, 44, 'Legacy full day', 420, 'MANUAL', '', NULL, NULL, NULL, 1000, 1000)",
                                )
                                db.execSQL(
                                    "INSERT INTO `observer_entries` VALUES ('2026-12-28', 's1', 'o1', 58, NULL, NULL, 'Legacy obs', 'Partner', 1000, 1000)",
                                )
                            }

                            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                        },
                    )
                    .build(),
            )
            helper.writableDatabase.close()

            val migratedDb = Room.databaseBuilder(context, MoodbandDatabase::class.java, dbName)
                .addMigrations(
                    MoodbandDatabase.MIGRATION_1_2,
                    MoodbandDatabase.MIGRATION_2_3,
                    MoodbandDatabase.MIGRATION_3_4,
                    MoodbandDatabase.MIGRATION_4_5,
                )
                .allowMainThreadQueries()
                .build()
            try {
                val migratedMoodRepo = MoodLogRepository(migratedDb.dailyLogDao(), fixedClock)
                val migratedObsRepo = ObserverLogRepository(migratedDb.observerLogDao(), fixedClock)
                val d = LocalDate.of(2026, 12, 28)

                val legacy = migratedMoodRepo.getLogForDate(d)!!
                assertEquals(MoodLoggingMode.FULL_DAY, legacy.moodMode)
                assertEquals(54, legacy.baselineMood)
                assertEquals(66, legacy.transientHigh)
                assertNull(legacy.morningMood)

                val legacyObs = migratedObsRepo.getLog(d, "s1", "o1")!!
                assertEquals(MoodLoggingMode.FULL_DAY, legacyObs.moodMode)
                assertEquals(58, legacyObs.baselineMood)

                // Switch Primary to THREE_PERIOD -> strips baseline & transients
                migratedMoodRepo.saveDailyLog(
                    legacy.copy(
                        moodMode = MoodLoggingMode.THREE_PERIOD,
                        morningMood = 40,
                        afternoonMood = 50,
                        eveningMood = 60,
                    ),
                )
                val threePeriod = migratedMoodRepo.getLogForDate(d)!!
                assertEquals(MoodLoggingMode.THREE_PERIOD, threePeriod.moodMode)
                assertNull(threePeriod.baselineMood)
                assertNull(threePeriod.transientHigh)
                assertNull(threePeriod.transientLow)
                assertEquals(40, threePeriod.morningMood)
                assertEquals(50, threePeriod.afternoonMood)
                assertEquals(60, threePeriod.eveningMood)

                // Switch Observer to THREE_PERIOD -> strips baseline
                migratedObsRepo.saveObserverLog(
                    legacyObs.copy(
                        moodMode = MoodLoggingMode.THREE_PERIOD,
                        morningMood = 42,
                        afternoonMood = null,
                        eveningMood = 62,
                    ),
                )
                val threePeriodObs = migratedObsRepo.getLog(d, "s1", "o1")!!
                assertEquals(MoodLoggingMode.THREE_PERIOD, threePeriodObs.moodMode)
                assertNull(threePeriodObs.baselineMood)
                assertEquals(42, threePeriodObs.morningMood)
                assertNull(threePeriodObs.afternoonMood)
                assertEquals(62, threePeriodObs.eveningMood)
            } finally {
                migratedDb.close()
            }
        } finally {
            context.deleteDatabase(dbName)
        }
    }
}
