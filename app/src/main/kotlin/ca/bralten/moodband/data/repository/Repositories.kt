package ca.bralten.moodband.data.repository

import ca.bralten.moodband.data.local.dao.DailyLogDao
import ca.bralten.moodband.data.local.dao.MedicationMasterDao
import ca.bralten.moodband.data.local.entity.DailyEntryEntity
import ca.bralten.moodband.data.local.entity.DailyEntryWithMedications
import ca.bralten.moodband.data.local.entity.DailyIndicatorLogEntity
import ca.bralten.moodband.data.local.entity.DailyMedicationLogEntity
import ca.bralten.moodband.data.local.entity.MedicationMasterEntity
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DailyMedicationLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.MedicationMaster
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.PreviouslyLoggedMedication
import ca.bralten.moodband.domain.model.SleepSource
import ca.bralten.moodband.domain.mood.FieveDunnerScale
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MedicationRepository(
    private val dao: MedicationMasterDao,
) {
    fun observeActiveMedications(): Flow<List<MedicationMaster>> =
        dao.observeActiveMedications().map { list -> list.map { it.toDomain() } }

    suspend fun getActiveMedications(): List<MedicationMaster> =
        dao.getActiveMedications().map { it.toDomain() }

    fun observeAllMedications(): Flow<List<MedicationMaster>> =
        dao.observeAllMedications().map { list -> list.map { it.toDomain() } }

    suspend fun saveMedication(medication: MedicationMaster): Long {
        val entity = medication.toEntity()
        return if (entity.id == 0L) {
            dao.insert(entity)
        } else {
            dao.update(entity)
            entity.id
        }
    }

    suspend fun archiveMedication(id: Long) {
        dao.archive(id)
    }

    private fun MedicationMasterEntity.toDomain(): MedicationMaster = MedicationMaster(
        id = id,
        name = name,
        unit = unit,
        isScheduled = isScheduled,
        scheduledDefaultDose = scheduledDefaultDose,
        scheduledDefaultNote = scheduledDefaultNote,
        isPrn = isPrn,
        prnSingleDose = prnSingleDose,
        sortOrder = sortOrder,
        isArchived = isArchived,
    )

    private fun MedicationMaster.toEntity(): MedicationMasterEntity = MedicationMasterEntity(
        id = id,
        name = name.trim(),
        unit = unit.trim(),
        isScheduled = isScheduled,
        scheduledDefaultDose = if (isScheduled) scheduledDefaultDose else null,
        scheduledDefaultNote = if (isScheduled) scheduledDefaultNote.trim() else "",
        isPrn = isPrn,
        prnSingleDose = if (isPrn) prnSingleDose else null,
        sortOrder = sortOrder,
        isArchived = isArchived,
    )
}

class MoodLogRepository(
    private val dailyLogDao: DailyLogDao,
    private val clock: Clock,
) {
    fun observeLogForDate(date: LocalDate): Flow<DailyLog?> =
        dailyLogDao.observeEntryWithMeds(date.toString()).map { it?.toDomain() }

    suspend fun getLogForDate(date: LocalDate): DailyLog? =
        dailyLogDao.getEntryWithMeds(date.toString())?.toDomain()

    fun observeLogsInRange(start: LocalDate, end: LocalDate): Flow<List<DailyLog>> =
        dailyLogDao.observeEntriesInRange(start.toString(), end.toString())
            .map { list -> list.map { it.toDomain() } }

    suspend fun getLogsInRange(start: LocalDate, end: LocalDate): List<DailyLog> =
        dailyLogDao.getEntriesInRange(start.toString(), end.toString()).map { it.toDomain() }

    fun observeAllLogs(): Flow<List<DailyLog>> =
        dailyLogDao.observeAllEntries().map { list -> list.map { it.toDomain() } }

    suspend fun getAllLogs(): List<DailyLog> =
        dailyLogDao.getAllEntries().map { it.toDomain() }

    fun observeLoggedMedicationHistory(): Flow<List<PreviouslyLoggedMedication>> =
        dailyLogDao.observeLoggedMedicationHistory().map { list ->
            list.map {
                PreviouslyLoggedMedication(
                    name = it.medicationNameSnapshot.trim(),
                    unit = it.unitSnapshot.trim(),
                )
            }
        }

    suspend fun saveDailyLog(log: DailyLog) {
        val nowMillis = clock.millis()
        val existing = dailyLogDao.getEntryWithMeds(log.date.toString())
        val createdAt = existing?.entry?.createdAtEpochMillis
            ?: log.createdAtEpochMillis.takeIf { it > 0L }
            ?: nowMillis

        val clampedBaseline = log.baselineMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
        val (validHigh, validLow) = FieveDunnerScale.reconcileTransients(
            baseline = clampedBaseline,
            transientHigh = log.transientHigh,
            transientLow = log.transientLow,
        )

        val dateKey = log.date.toString()
        val effectiveSleepMinutes = log.sleepMinutes?.coerceAtLeast(0)
        val effectiveSleepSource = if (effectiveSleepMinutes == null) SleepSource.NONE else log.sleepSource
        val keepStages = effectiveSleepSource == SleepSource.HEALTH_CONNECT
        val entryEntity = DailyEntryEntity(
            date = dateKey,
            baselineMood = clampedBaseline,
            transientHigh = validHigh,
            transientLow = validLow,
            dailyNote = log.dailyNote.trim(),
            sleepMinutes = effectiveSleepMinutes,
            sleepSource = effectiveSleepSource.name,
            sleepNote = log.sleepNote.trim(),
            sleepRemMinutes = if (keepStages) log.sleepRemMinutes?.coerceAtLeast(0) else null,
            sleepLightMinutes = if (keepStages) log.sleepLightMinutes?.coerceAtLeast(0) else null,
            sleepDeepMinutes = if (keepStages) log.sleepDeepMinutes?.coerceAtLeast(0) else null,
            createdAtEpochMillis = createdAt,
            updatedAtEpochMillis = nowMillis,
        )

        // Ensure unique snapshot row per (entryDate, masterMedicationId, doseType, name, unit)
        val normalizedMedLogs = log.medicationLogs
            .distinctBy {
                listOf(
                    it.masterMedicationId?.toString() ?: "oneoff",
                    it.doseType.name,
                    it.medicationNameSnapshot.trim().lowercase(),
                    it.unitSnapshot.trim().lowercase(),
                )
            }
            .map { med ->
                DailyMedicationLogEntity(
                    id = 0L,
                    entryDate = dateKey,
                    masterMedicationId = med.masterMedicationId,
                    medicationNameSnapshot = med.medicationNameSnapshot,
                    unitSnapshot = med.unitSnapshot,
                    doseType = med.doseType.name,
                    taken = med.taken,
                    totalDose = med.totalDose.coerceAtLeast(0.0),
                    prnDoseCount = if (med.doseType == DoseType.PRN) med.prnDoseCount.coerceAtLeast(1) else 0,
                    timingNote = med.timingNote.trim(),
                )
            }

        val normalizedIndicatorLogs = log.indicatorScores.entries
            .filter { (_, severity) -> severity in 1..OrthogonalIndicator.MAX_SEVERITY }
            .map { (indicator, severity) ->
                DailyIndicatorLogEntity(
                    entryDate = dateKey,
                    indicatorId = indicator.name,
                    severity = severity,
                )
            }

        dailyLogDao.saveFullDailyLog(entryEntity, normalizedMedLogs, normalizedIndicatorLogs)
    }

    suspend fun deleteDailyLog(date: LocalDate) {
        dailyLogDao.deleteEntry(date.toString())
    }

    private fun DailyEntryWithMedications.toDomain(): DailyLog {
        val parsedDate = LocalDate.parse(entry.date)
        val sleepSrc = runCatching { SleepSource.valueOf(entry.sleepSource) }
            .getOrDefault(SleepSource.NONE)
        val rawIndicatorMap = buildMap {
            for (entity in indicatorLogs) {
                val indicator = OrthogonalIndicator.fromKey(entity.indicatorId) ?: continue
                if (entity.severity in 1..OrthogonalIndicator.MAX_SEVERITY) {
                    put(indicator, entity.severity)
                }
            }
        }
        val orderedIndicatorMap = LinkedHashMap<OrthogonalIndicator, Int>()
        for (indicator in OrthogonalIndicator.entries) {
            rawIndicatorMap[indicator]?.let { orderedIndicatorMap[indicator] = it }
        }
        return DailyLog(
            date = parsedDate,
            baselineMood = entry.baselineMood,
            transientHigh = entry.transientHigh,
            transientLow = entry.transientLow,
            dailyNote = entry.dailyNote,
            sleepMinutes = entry.sleepMinutes,
            sleepSource = sleepSrc,
            sleepNote = entry.sleepNote,
            sleepRemMinutes = entry.sleepRemMinutes,
            sleepLightMinutes = entry.sleepLightMinutes,
            sleepDeepMinutes = entry.sleepDeepMinutes,
            medicationLogs = medicationLogs.map { med ->
                DailyMedicationLog(
                    id = med.id,
                    entryDate = parsedDate,
                    masterMedicationId = med.masterMedicationId,
                    medicationNameSnapshot = med.medicationNameSnapshot,
                    unitSnapshot = med.unitSnapshot,
                    doseType = runCatching { DoseType.valueOf(med.doseType) }.getOrDefault(DoseType.SCHEDULED),
                    taken = med.taken,
                    totalDose = med.totalDose,
                    prnDoseCount = med.prnDoseCount,
                    timingNote = med.timingNote,
                )
            },
            indicatorScores = orderedIndicatorMap,
            createdAtEpochMillis = entry.createdAtEpochMillis,
            updatedAtEpochMillis = entry.updatedAtEpochMillis,
        )
    }

    companion object {
        /**
         * Builds the initial medication logs for a day draft.
         * Saved days preserve exact historical snapshots; unlogged days pre-populate active
         * Scheduled medications as Taken at their current defaults without writing to disk.
         */
        fun buildInitialDraftMedLogs(
            date: LocalDate,
            existingLog: DailyLog?,
            activeMasters: List<MedicationMaster>,
        ): List<DailyMedicationLog> {
            if (existingLog != null) {
                return existingLog.medicationLogs
            }
            return activeMasters
                .filter { it.isScheduled }
                .map { master ->
                    DailyMedicationLog(
                        id = 0L,
                        entryDate = date,
                        masterMedicationId = master.id,
                        medicationNameSnapshot = master.name,
                        unitSnapshot = master.unit,
                        doseType = DoseType.SCHEDULED,
                        taken = true,
                        totalDose = master.scheduledDefaultDose ?: 0.0,
                        prnDoseCount = 0,
                        timingNote = master.scheduledDefaultNote,
                    )
                }
        }

        /**
         * Consolidates PRN doses into a single entry per medication per day.
         * First tap initializes to [MedicationMaster.prnSingleDose] (1x); subsequent taps
         * increment totalDose by prnSingleDose and increment prnDoseCount.
         */
        fun addPrnDose(
            currentLogs: List<DailyMedicationLog>,
            master: MedicationMaster,
            date: LocalDate,
        ): List<DailyMedicationLog> {
            val singleDose = (master.prnSingleDose ?: 0.0).coerceAtLeast(0.0)
            val existingIndex = currentLogs.indexOfFirst {
                it.doseType == DoseType.PRN && it.masterMedicationId == master.id
            }
            if (existingIndex < 0) {
                return currentLogs + DailyMedicationLog(
                    id = 0L,
                    entryDate = date,
                    masterMedicationId = master.id,
                    medicationNameSnapshot = master.name,
                    unitSnapshot = master.unit,
                    doseType = DoseType.PRN,
                    taken = true,
                    totalDose = singleDose,
                    prnDoseCount = 1,
                    timingNote = "",
                )
            }
            return currentLogs.mapIndexed { index, log ->
                if (index == existingIndex) {
                    log.copy(
                        taken = true,
                        totalDose = log.totalDose + singleDose,
                        prnDoseCount = log.prnDoseCount.coerceAtLeast(0) + 1,
                    )
                } else {
                    log
                }
            }
        }

        /**
         * Adds or updates an additional medication entry (from master list, previously logged
         * history, or a one-off medication) on [date].
         * PRN additions consolidate into an existing PRN entry for the same medication; Scheduled
         * additions add a new row or update the matching day row with the chosen dose & timing.
         */
        fun addAdditionalMedicationLog(
            currentLogs: List<DailyMedicationLog>,
            date: LocalDate,
            masterMedicationId: Long?,
            name: String,
            unit: String,
            doseType: DoseType,
            dose: Double,
            timingNote: String,
        ): List<DailyMedicationLog> {
            val cleanName = name.trim()
            val cleanUnit = unit.trim()
            val cleanDose = dose.coerceAtLeast(0.0)
            val cleanNote = timingNote.trim()

            val existingIndex = currentLogs.indexOfFirst { item ->
                item.doseType == doseType && (
                    (masterMedicationId != null && item.masterMedicationId == masterMedicationId) ||
                        (item.medicationNameSnapshot.equals(cleanName, ignoreCase = true) &&
                            item.unitSnapshot.equals(cleanUnit, ignoreCase = true))
                    )
            }

            if (existingIndex < 0) {
                return currentLogs + DailyMedicationLog(
                    id = 0L,
                    entryDate = date,
                    masterMedicationId = masterMedicationId,
                    medicationNameSnapshot = cleanName,
                    unitSnapshot = cleanUnit,
                    doseType = doseType,
                    taken = true,
                    totalDose = cleanDose,
                    prnDoseCount = if (doseType == DoseType.PRN) 1 else 0,
                    timingNote = cleanNote,
                )
            }

            return currentLogs.mapIndexed { index, existing ->
                if (index != existingIndex) {
                    existing
                } else if (doseType == DoseType.PRN) {
                    val mergedNote = when {
                        cleanNote.isBlank() -> existing.timingNote
                        existing.timingNote.isBlank() -> cleanNote
                        existing.timingNote.equals(cleanNote, ignoreCase = true) -> existing.timingNote
                        else -> "${existing.timingNote}; $cleanNote"
                    }
                    existing.copy(
                        taken = true,
                        totalDose = existing.totalDose + cleanDose,
                        prnDoseCount = existing.prnDoseCount.coerceAtLeast(0) + 1,
                        timingNote = mergedNote,
                    )
                } else {
                    existing.copy(
                        taken = true,
                        totalDose = cleanDose,
                        timingNote = cleanNote,
                    )
                }
            }
        }
    }
}
