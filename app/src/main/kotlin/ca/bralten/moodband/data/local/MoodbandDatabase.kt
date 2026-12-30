package ca.bralten.moodband.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ca.bralten.moodband.data.local.dao.DailyLogDao
import ca.bralten.moodband.data.local.dao.MedicationMasterDao
import ca.bralten.moodband.data.local.dao.ObserverLogDao
import ca.bralten.moodband.data.local.entity.DailyEntryEntity
import ca.bralten.moodband.data.local.entity.DailyIndicatorLogEntity
import ca.bralten.moodband.data.local.entity.DailyMedicationLogEntity
import ca.bralten.moodband.data.local.entity.MedicationMasterEntity
import ca.bralten.moodband.data.local.entity.ObserverEntryEntity
import ca.bralten.moodband.data.local.entity.ObserverIndicatorLogEntity
import ca.bralten.moodband.data.local.entity.ObserverProfileEntity

@Database(
    entities = [
        DailyEntryEntity::class,
        MedicationMasterEntity::class,
        DailyMedicationLogEntity::class,
        DailyIndicatorLogEntity::class,
        ObserverProfileEntity::class,
        ObserverEntryEntity::class,
        ObserverIndicatorLogEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class MoodbandDatabase : RoomDatabase() {
    abstract fun dailyLogDao(): DailyLogDao
    abstract fun medicationMasterDao(): MedicationMasterDao
    abstract fun observerLogDao(): ObserverLogDao

    companion object {
        const val DATABASE_NAME = "moodband.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `daily_indicator_logs` (`entryDate` TEXT NOT NULL, `indicatorId` TEXT NOT NULL, `severity` INTEGER NOT NULL, PRIMARY KEY(`entryDate`, `indicatorId`), FOREIGN KEY(`entryDate`) REFERENCES `daily_entries`(`date`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_daily_indicator_logs_entryDate` ON `daily_indicator_logs` (`entryDate`)",
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `daily_entries` ADD COLUMN `sleepRemMinutes` INTEGER")
                db.execSQL("ALTER TABLE `daily_entries` ADD COLUMN `sleepLightMinutes` INTEGER")
                db.execSQL("ALTER TABLE `daily_entries` ADD COLUMN `sleepDeepMinutes` INTEGER")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `daily_entries` ADD COLUMN `moodMode` TEXT NOT NULL DEFAULT 'FULL_DAY'")
                db.execSQL("ALTER TABLE `daily_entries` ADD COLUMN `morningMood` INTEGER")
                db.execSQL("ALTER TABLE `daily_entries` ADD COLUMN `afternoonMood` INTEGER")
                db.execSQL("ALTER TABLE `daily_entries` ADD COLUMN `eveningMood` INTEGER")
                db.execSQL("ALTER TABLE `observer_entries` ADD COLUMN `moodMode` TEXT NOT NULL DEFAULT 'FULL_DAY'")
                db.execSQL("ALTER TABLE `observer_entries` ADD COLUMN `morningMood` INTEGER")
                db.execSQL("ALTER TABLE `observer_entries` ADD COLUMN `afternoonMood` INTEGER")
                db.execSQL("ALTER TABLE `observer_entries` ADD COLUMN `eveningMood` INTEGER")
            }
        }

        fun create(context: Context): MoodbandDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                MoodbandDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                // Keep SQLite in a single primary DB file for reliable Android Auto Backup.
                .setJournalMode(JournalMode.TRUNCATE)
                .build()
        }
    }
}
