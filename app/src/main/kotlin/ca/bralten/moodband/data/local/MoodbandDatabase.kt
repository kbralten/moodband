package ca.bralten.moodband.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ca.bralten.moodband.data.local.dao.DailyLogDao
import ca.bralten.moodband.data.local.dao.MedicationMasterDao
import ca.bralten.moodband.data.local.entity.DailyEntryEntity
import ca.bralten.moodband.data.local.entity.DailyIndicatorLogEntity
import ca.bralten.moodband.data.local.entity.DailyMedicationLogEntity
import ca.bralten.moodband.data.local.entity.MedicationMasterEntity

@Database(
    entities = [
        DailyEntryEntity::class,
        MedicationMasterEntity::class,
        DailyMedicationLogEntity::class,
        DailyIndicatorLogEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class MoodbandDatabase : RoomDatabase() {
    abstract fun dailyLogDao(): DailyLogDao
    abstract fun medicationMasterDao(): MedicationMasterDao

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

        fun create(context: Context): MoodbandDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                MoodbandDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                // Keep SQLite in a single primary DB file for reliable Android Auto Backup.
                .setJournalMode(JournalMode.TRUNCATE)
                .build()
        }
    }
}
