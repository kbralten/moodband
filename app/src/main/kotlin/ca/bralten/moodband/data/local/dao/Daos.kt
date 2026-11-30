package ca.bralten.moodband.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import ca.bralten.moodband.data.local.entity.DailyEntryEntity
import ca.bralten.moodband.data.local.entity.DailyEntryWithMedications
import ca.bralten.moodband.data.local.entity.DailyIndicatorLogEntity
import ca.bralten.moodband.data.local.entity.DailyMedicationLogEntity
import ca.bralten.moodband.data.local.entity.MedicationMasterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyLogDao {
    @Transaction
    @Query("SELECT * FROM daily_entries WHERE date = :date")
    fun observeEntryWithMeds(date: String): Flow<DailyEntryWithMedications?>

    @Transaction
    @Query("SELECT * FROM daily_entries WHERE date = :date")
    suspend fun getEntryWithMeds(date: String): DailyEntryWithMedications?

    @Transaction
    @Query("SELECT * FROM daily_entries WHERE date >= :startDate AND date <= :endDate ORDER BY date ASC")
    fun observeEntriesInRange(startDate: String, endDate: String): Flow<List<DailyEntryWithMedications>>

    @Transaction
    @Query("SELECT * FROM daily_entries WHERE date >= :startDate AND date <= :endDate ORDER BY date ASC")
    suspend fun getEntriesInRange(startDate: String, endDate: String): List<DailyEntryWithMedications>

    @Transaction
    @Query("SELECT * FROM daily_entries ORDER BY date ASC")
    fun observeAllEntries(): Flow<List<DailyEntryWithMedications>>

    @Transaction
    @Query("SELECT * FROM daily_entries ORDER BY date ASC")
    suspend fun getAllEntries(): List<DailyEntryWithMedications>

    @Upsert
    suspend fun upsertEntry(entry: DailyEntryEntity)

    @Query("DELETE FROM daily_medication_logs WHERE entryDate = :date")
    suspend fun deleteMedLogsForDate(date: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedLogs(logs: List<DailyMedicationLogEntity>)

    @Query("DELETE FROM daily_indicator_logs WHERE entryDate = :date")
    suspend fun deleteIndicatorLogsForDate(date: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIndicatorLogs(logs: List<DailyIndicatorLogEntity>)

    @Transaction
    suspend fun saveFullDailyLog(
        entry: DailyEntryEntity,
        medLogs: List<DailyMedicationLogEntity>,
        indicatorLogs: List<DailyIndicatorLogEntity> = emptyList(),
    ) {
        upsertEntry(entry)
        deleteMedLogsForDate(entry.date)
        if (medLogs.isNotEmpty()) {
            insertMedLogs(medLogs)
        }
        deleteIndicatorLogsForDate(entry.date)
        if (indicatorLogs.isNotEmpty()) {
            insertIndicatorLogs(indicatorLogs)
        }
    }

    @Query("DELETE FROM daily_entries WHERE date = :date")
    suspend fun deleteEntry(date: String)

    @Query(
        """
        SELECT medicationNameSnapshot, unitSnapshot
        FROM daily_medication_logs
        GROUP BY LOWER(TRIM(medicationNameSnapshot)), LOWER(TRIM(unitSnapshot))
        ORDER BY MAX(entryDate) DESC, medicationNameSnapshot COLLATE NOCASE ASC
        """,
    )
    fun observeLoggedMedicationHistory(): Flow<List<HistoricalMedicationTuple>>
}

data class HistoricalMedicationTuple(
    val medicationNameSnapshot: String,
    val unitSnapshot: String,
)

@Dao
interface MedicationMasterDao {
    @Query("SELECT * FROM medication_masters WHERE isArchived = 0 ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeActiveMedications(): Flow<List<MedicationMasterEntity>>

    @Query("SELECT * FROM medication_masters WHERE isArchived = 0 ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    suspend fun getActiveMedications(): List<MedicationMasterEntity>

    @Query("SELECT * FROM medication_masters ORDER BY isArchived ASC, sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeAllMedications(): Flow<List<MedicationMasterEntity>>

    @Query("SELECT * FROM medication_masters WHERE id = :id")
    suspend fun getById(id: Long): MedicationMasterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: MedicationMasterEntity): Long

    @Update
    suspend fun update(entity: MedicationMasterEntity)

    @Query("UPDATE medication_masters SET isArchived = 1 WHERE id = :id")
    suspend fun archive(id: Long)
}
