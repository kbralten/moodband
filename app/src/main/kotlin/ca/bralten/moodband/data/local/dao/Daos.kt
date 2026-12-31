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
import ca.bralten.moodband.data.local.entity.ObserverEntryEntity
import ca.bralten.moodband.data.local.entity.ObserverIndicatorLogEntity
import ca.bralten.moodband.data.local.entity.ObserverProfileEntity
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

    @Query("SELECT COUNT(*) FROM daily_entries")
    suspend fun countEntries(): Int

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

    @Query("SELECT COUNT(*) FROM medication_masters")
    suspend fun countMedications(): Int
}

@Dao
interface ObserverLogDao {
    @Query("SELECT * FROM observer_entries WHERE subjectId = :subjectId AND logDate = :logDate ORDER BY updatedAtEpochMillis DESC, observerId ASC")
    fun observeEntriesForSubjectOnDate(subjectId: String, logDate: String): Flow<List<ObserverEntryEntity>>

    @Query("SELECT * FROM observer_entries WHERE logDate = :logDate AND subjectId = :subjectId AND observerId = :observerId")
    suspend fun getEntry(logDate: String, subjectId: String, observerId: String): ObserverEntryEntity?

    @Query("SELECT * FROM observer_entries WHERE subjectId = :subjectId AND logDate >= :startDate AND logDate <= :endDate ORDER BY logDate ASC, updatedAtEpochMillis DESC")
    fun observeEntriesForSubjectInRange(
        subjectId: String,
        startDate: String,
        endDate: String,
    ): Flow<List<ObserverEntryEntity>>

    @Query("SELECT * FROM observer_entries WHERE subjectId = :subjectId ORDER BY logDate ASC, updatedAtEpochMillis DESC")
    fun observeAllEntriesForSubject(subjectId: String): Flow<List<ObserverEntryEntity>>

    @Query("SELECT * FROM observer_entries WHERE subjectId = :subjectId ORDER BY logDate ASC, updatedAtEpochMillis DESC")
    suspend fun getAllEntriesForSubject(subjectId: String): List<ObserverEntryEntity>

    @Query("SELECT * FROM observer_entries WHERE observerId = :observerId AND subjectId = :subjectId ORDER BY logDate ASC")
    fun observeEntriesForObserverAndSubject(observerId: String, subjectId: String): Flow<List<ObserverEntryEntity>>

    @Query("SELECT * FROM observer_entries WHERE observerId = :observerId AND subjectId = :subjectId AND logDate >= :startDate AND logDate <= :endDate ORDER BY logDate ASC")
    fun observeEntriesForObserverAndSubjectInRange(
        observerId: String,
        subjectId: String,
        startDate: String,
        endDate: String,
    ): Flow<List<ObserverEntryEntity>>

    @Query("SELECT * FROM observer_entries WHERE observerId = :observerId AND subjectId = :subjectId ORDER BY logDate ASC")
    suspend fun getEntriesForObserverAndSubject(observerId: String, subjectId: String): List<ObserverEntryEntity>

    @Query("SELECT * FROM observer_indicator_logs WHERE subjectId = :subjectId AND logDate = :logDate")
    fun observeIndicatorsForSubjectOnDate(subjectId: String, logDate: String): Flow<List<ObserverIndicatorLogEntity>>

    @Query("SELECT * FROM observer_indicator_logs WHERE logDate = :logDate AND subjectId = :subjectId AND observerId = :observerId")
    suspend fun getIndicatorsForEntry(
        logDate: String,
        subjectId: String,
        observerId: String,
    ): List<ObserverIndicatorLogEntity>

    @Query("SELECT * FROM observer_indicator_logs WHERE subjectId = :subjectId AND logDate >= :startDate AND logDate <= :endDate")
    fun observeIndicatorsForSubjectInRange(
        subjectId: String,
        startDate: String,
        endDate: String,
    ): Flow<List<ObserverIndicatorLogEntity>>

    @Query("SELECT * FROM observer_indicator_logs WHERE subjectId = :subjectId")
    fun observeAllIndicatorsForSubject(subjectId: String): Flow<List<ObserverIndicatorLogEntity>>

    @Query("SELECT * FROM observer_indicator_logs WHERE subjectId = :subjectId")
    suspend fun getAllIndicatorsForSubject(subjectId: String): List<ObserverIndicatorLogEntity>

    @Query("SELECT * FROM observer_indicator_logs WHERE observerId = :observerId AND subjectId = :subjectId")
    fun observeIndicatorsForObserverAndSubject(
        observerId: String,
        subjectId: String,
    ): Flow<List<ObserverIndicatorLogEntity>>

    @Query("SELECT * FROM observer_indicator_logs WHERE observerId = :observerId AND subjectId = :subjectId AND logDate >= :startDate AND logDate <= :endDate")
    fun observeIndicatorsForObserverAndSubjectInRange(
        observerId: String,
        subjectId: String,
        startDate: String,
        endDate: String,
    ): Flow<List<ObserverIndicatorLogEntity>>

    @Query("SELECT * FROM observer_indicator_logs WHERE observerId = :observerId AND subjectId = :subjectId")
    suspend fun getIndicatorsForObserverAndSubject(
        observerId: String,
        subjectId: String,
    ): List<ObserverIndicatorLogEntity>

    @Query("SELECT * FROM observer_indicator_logs WHERE subjectId = :subjectId AND isUnknownIndicator = 1")
    fun observeUnknownIndicatorsForSubject(subjectId: String): Flow<List<ObserverIndicatorLogEntity>>

    @Query("SELECT COUNT(*) FROM observer_indicator_logs WHERE subjectId = :subjectId AND isUnknownIndicator = 1")
    fun observeUnknownIndicatorCountForSubject(subjectId: String): Flow<Int>

    @Upsert
    suspend fun upsertProfile(profile: ObserverProfileEntity)

    @Query("SELECT * FROM observer_profiles")
    fun observeProfiles(): Flow<List<ObserverProfileEntity>>

    @Query(
        """
        SELECT
            p.observerId AS observerId,
            p.displayLabel AS displayLabel,
            MAX(e.logDate) AS latestLogDate,
            MAX(e.updatedAtEpochMillis) AS latestUpdatedAtEpochMillis
        FROM observer_profiles p
        LEFT JOIN observer_entries e
            ON e.observerId = p.observerId AND e.subjectId = :subjectId
        WHERE p.isLocalPassThePhone = 0
        GROUP BY p.observerId
        ORDER BY p.displayLabel COLLATE NOCASE ASC, p.observerId ASC
        """,
    )
    fun observeCompanionSyncStatuses(subjectId: String): Flow<List<CompanionSyncStatusTuple>>

    @Query(
        """
        SELECT
            p.observerId AS observerId,
            p.displayLabel AS displayLabel,
            MAX(e.logDate) AS latestLogDate,
            MAX(e.updatedAtEpochMillis) AS latestUpdatedAtEpochMillis
        FROM observer_profiles p
        LEFT JOIN observer_entries e
            ON e.observerId = p.observerId AND e.subjectId = :subjectId
        WHERE p.isLocalPassThePhone = 0
        GROUP BY p.observerId
        ORDER BY p.displayLabel COLLATE NOCASE ASC, p.observerId ASC
        """,
    )
    suspend fun getCompanionSyncStatuses(subjectId: String): List<CompanionSyncStatusTuple>

    @Upsert
    suspend fun upsertEntry(entry: ObserverEntryEntity)

    @Query("DELETE FROM observer_indicator_logs WHERE logDate = :logDate AND subjectId = :subjectId AND observerId = :observerId")
    suspend fun deleteIndicatorsForEntry(logDate: String, subjectId: String, observerId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIndicators(logs: List<ObserverIndicatorLogEntity>)

    @Transaction
    suspend fun saveFullObserverLog(
        entry: ObserverEntryEntity,
        indicators: List<ObserverIndicatorLogEntity>,
    ) {
        upsertEntry(entry)
        deleteIndicatorsForEntry(entry.logDate, entry.subjectId, entry.observerId)
        if (indicators.isNotEmpty()) {
            insertIndicators(indicators)
        }
    }

    @Transaction
    suspend fun saveBatchImportedObserverLogs(
        profile: ObserverProfileEntity,
        entriesWithIndicators: List<Pair<ObserverEntryEntity, List<ObserverIndicatorLogEntity>>>,
    ) {
        upsertProfile(profile)
        for ((entry, indicators) in entriesWithIndicators) {
            saveFullObserverLog(entry, indicators)
        }
    }

    @Query("DELETE FROM observer_entries WHERE logDate = :logDate AND subjectId = :subjectId AND observerId = :observerId")
    suspend fun deleteEntry(logDate: String, subjectId: String, observerId: String)
}

data class CompanionSyncStatusTuple(
    val observerId: String,
    val displayLabel: String,
    val latestLogDate: String?,
    val latestUpdatedAtEpochMillis: Long?,
)
