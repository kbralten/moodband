package ca.bralten.moodband.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import ca.bralten.moodband.data.local.dao.DailyLogDao
import ca.bralten.moodband.data.local.dao.MedicationMasterDao
import ca.bralten.moodband.data.local.entity.DailyEntryEntity
import ca.bralten.moodband.data.local.entity.DailyMedicationLogEntity
import ca.bralten.moodband.data.local.entity.MedicationMasterEntity

@Database(
    entities = [
        DailyEntryEntity::class,
        MedicationMasterEntity::class,
        DailyMedicationLogEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class MoodbandDatabase : RoomDatabase() {
    abstract fun dailyLogDao(): DailyLogDao
    abstract fun medicationMasterDao(): MedicationMasterDao

    companion object {
        const val DATABASE_NAME = "moodband.db"

        fun create(context: Context): MoodbandDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                MoodbandDatabase::class.java,
                DATABASE_NAME,
            )
                // Keep SQLite in a single primary DB file for reliable Android Auto Backup.
                .setJournalMode(JournalMode.TRUNCATE)
                .build()
        }
    }
}
