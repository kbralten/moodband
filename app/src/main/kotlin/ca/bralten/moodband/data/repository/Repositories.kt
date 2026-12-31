package ca.bralten.moodband.data.repository

import ca.bralten.moodband.data.local.dao.CompanionSyncStatusTuple
import ca.bralten.moodband.data.local.dao.DailyLogDao
import ca.bralten.moodband.data.local.dao.MedicationMasterDao
import ca.bralten.moodband.data.local.dao.ObserverLogDao
import ca.bralten.moodband.data.local.entity.DailyEntryEntity
import ca.bralten.moodband.data.local.entity.DailyEntryWithMedications
import ca.bralten.moodband.data.local.entity.DailyIndicatorLogEntity
import ca.bralten.moodband.data.local.entity.DailyMedicationLogEntity
import ca.bralten.moodband.data.local.entity.MedicationMasterEntity
import ca.bralten.moodband.data.local.entity.ObserverEntryEntity
import ca.bralten.moodband.data.local.entity.ObserverIndicatorLogEntity
import ca.bralten.moodband.data.local.entity.ObserverProfileEntity
import ca.bralten.moodband.domain.model.CompanionSyncStatus
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DailyMedicationLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.MedicationMaster
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.ObserverBatchImportCommitResult
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.PreviouslyLoggedMedication
import ca.bralten.moodband.domain.model.SleepSource
import ca.bralten.moodband.domain.mood.FieveDunnerScale
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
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

        val effectiveMode = log.moodMode
        val clampedBaseline: Int?
        val validHigh: Int?
        val validLow: Int?
        val clampedMorning: Int?
        val clampedAfternoon: Int?
        val clampedEvening: Int?
        if (effectiveMode == MoodLoggingMode.THREE_PERIOD) {
            clampedBaseline = null
            validHigh = null
            validLow = null
            clampedMorning = log.morningMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
            clampedAfternoon = log.afternoonMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
            clampedEvening = log.eveningMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
        } else {
            clampedBaseline = log.baselineMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
            val reconciled = FieveDunnerScale.reconcileTransients(
                baseline = clampedBaseline,
                transientHigh = log.transientHigh,
                transientLow = log.transientLow,
            )
            validHigh = reconciled.first
            validLow = reconciled.second
            clampedMorning = null
            clampedAfternoon = null
            clampedEvening = null
        }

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
            moodMode = effectiveMode.name,
            morningMood = clampedMorning,
            afternoonMood = clampedAfternoon,
            eveningMood = clampedEvening,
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
            moodMode = MoodLoggingMode.fromKey(entry.moodMode),
            morningMood = entry.morningMood,
            afternoonMood = entry.afternoonMood,
            eveningMood = entry.eveningMood,
        )
    }

    companion object {
        /**
         * Builds the initial medication logs for a day draft.
         * Saved days preserve exact historical snapshots; unlogged days pre-populate active
         * Scheduled medications as Taken at their current defaults without writing to disk,
         * EXCEPT in THREE_PERIOD mode where scheduled meds are deferred until evening check-in.
         */
        fun buildInitialDraftMedLogs(
            date: LocalDate,
            existingLog: DailyLog?,
            activeMasters: List<MedicationMaster>,
            moodMode: MoodLoggingMode = MoodLoggingMode.FULL_DAY,
        ): List<DailyMedicationLog> {
            if (existingLog != null) {
                return existingLog.medicationLogs
            }
            if (moodMode == MoodLoggingMode.THREE_PERIOD) {
                return emptyList()
            }
            return buildDefaultScheduledMedLogs(date, activeMasters)
        }

        fun buildDefaultScheduledMedLogs(
            date: LocalDate,
            activeMasters: List<MedicationMaster>,
        ): List<DailyMedicationLog> {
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

class ObserverLogRepository(
    private val dao: ObserverLogDao,
    private val clock: Clock,
) {
    fun observeLogsForSubjectOnDate(subjectId: String, date: LocalDate): Flow<List<ObserverLog>> {
        val dateStr = date.toString()
        return combine(
            dao.observeEntriesForSubjectOnDate(subjectId, dateStr),
            dao.observeIndicatorsForSubjectOnDate(subjectId, dateStr),
        ) { entries, indicators ->
            mapToDomain(entries, indicators)
        }
    }

    suspend fun getLog(date: LocalDate, subjectId: String, observerId: String): ObserverLog? {
        val dateStr = date.toString()
        val entry = dao.getEntry(dateStr, subjectId, observerId) ?: return null
        val indicators = dao.getIndicatorsForEntry(dateStr, subjectId, observerId)
        return toDomain(entry, indicators)
    }

    fun observeLogsForSubjectInRange(
        subjectId: String,
        start: LocalDate,
        end: LocalDate,
    ): Flow<List<ObserverLog>> {
        val startStr = start.toString()
        val endStr = end.toString()
        return combine(
            dao.observeEntriesForSubjectInRange(subjectId, startStr, endStr),
            dao.observeIndicatorsForSubjectInRange(subjectId, startStr, endStr),
        ) { entries, indicators ->
            mapToDomain(entries, indicators)
        }
    }

    fun observeAllLogsForSubject(subjectId: String): Flow<List<ObserverLog>> {
        return combine(
            dao.observeAllEntriesForSubject(subjectId),
            dao.observeAllIndicatorsForSubject(subjectId),
        ) { entries, indicators ->
            mapToDomain(entries, indicators)
        }
    }

    suspend fun getAllLogsForSubject(subjectId: String): List<ObserverLog> {
        val entries = dao.getAllEntriesForSubject(subjectId)
        val indicators = dao.getAllIndicatorsForSubject(subjectId)
        return mapToDomain(entries, indicators)
    }

    fun observeLogsForObserverAndSubject(observerId: String, subjectId: String): Flow<List<ObserverLog>> {
        return combine(
            dao.observeEntriesForObserverAndSubject(observerId, subjectId),
            dao.observeIndicatorsForObserverAndSubject(observerId, subjectId),
        ) { entries, indicators ->
            mapToDomain(entries, indicators)
        }
    }

    fun observeLogsForObserverAndSubjectInRange(
        observerId: String,
        subjectId: String,
        start: LocalDate,
        end: LocalDate,
    ): Flow<List<ObserverLog>> {
        val startStr = start.toString()
        val endStr = end.toString()
        return combine(
            dao.observeEntriesForObserverAndSubjectInRange(observerId, subjectId, startStr, endStr),
            dao.observeIndicatorsForObserverAndSubjectInRange(observerId, subjectId, startStr, endStr),
        ) { entries, indicators ->
            mapToDomain(entries, indicators)
        }
    }

    suspend fun getLogsForObserverAndSubject(observerId: String, subjectId: String): List<ObserverLog> {
        val entries = dao.getEntriesForObserverAndSubject(observerId, subjectId)
        val indicators = dao.getIndicatorsForObserverAndSubject(observerId, subjectId)
        return mapToDomain(entries, indicators)
    }

    /**
     * Idempotent batch merge keyed by (logDate, targetSubjectId, observerId).
     * Preserves incoming updatedAtEpochMillis verbatim so re-importing overlapping ranges
     * safely skips identical or older entries.
     */
    suspend fun importObserverBatch(
        targetSubjectId: String,
        observerId: String,
        observerLabel: String,
        incomingLogs: List<ObserverLog>,
    ): ObserverBatchImportCommitResult {
        val cleanLabel = observerLabel.trim()
        val nowMillis = clock.millis()
        var newCount = 0
        var updatedCount = 0
        var skippedCount = 0
        val toPersist = mutableListOf<Pair<ObserverEntryEntity, List<ObserverIndicatorLogEntity>>>()

        // Deduplicate within the incoming batch itself by picking newest updatedAtEpochMillis per date.
        val dedupedIncoming = incomingLogs
            .groupBy { it.date }
            .values
            .map { dayLogs -> dayLogs.maxBy { it.updatedAtEpochMillis } }
            .sortedBy { it.date }

        for (incoming in dedupedIncoming) {
            val dateKey = incoming.date.toString()
            val existing = dao.getEntry(dateKey, targetSubjectId, observerId)
            val incomingUpdatedAt = incoming.updatedAtEpochMillis.takeIf { it > 0L } ?: nowMillis
            val incomingCreatedAt = incoming.createdAtEpochMillis.takeIf { it > 0L } ?: incomingUpdatedAt

            val shouldWrite = when {
                existing == null -> {
                    newCount++
                    true
                }
                incomingUpdatedAt > existing.updatedAtEpochMillis -> {
                    updatedCount++
                    true
                }
                else -> {
                    skippedCount++
                    false
                }
            }
            if (!shouldWrite) continue

            val effectiveMode = incoming.moodMode
            val clampedBaseline: Int?
            val validHigh: Int?
            val validLow: Int?
            val clampedMorning: Int?
            val clampedAfternoon: Int?
            val clampedEvening: Int?
            if (effectiveMode == MoodLoggingMode.THREE_PERIOD) {
                clampedBaseline = null
                validHigh = null
                validLow = null
                clampedMorning = incoming.morningMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
                clampedAfternoon = incoming.afternoonMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
                clampedEvening = incoming.eveningMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
            } else {
                clampedBaseline = incoming.baselineMood?.coerceIn(
                    FieveDunnerScale.MIN_SCORE,
                    FieveDunnerScale.MAX_SCORE,
                )
                val reconciled = FieveDunnerScale.reconcileTransients(
                    baseline = clampedBaseline,
                    transientHigh = incoming.transientHigh,
                    transientLow = incoming.transientLow,
                )
                validHigh = reconciled.first
                validLow = reconciled.second
                clampedMorning = null
                clampedAfternoon = null
                clampedEvening = null
            }
            val createdAt = if (existing != null) {
                minOf(existing.createdAtEpochMillis, incomingCreatedAt)
            } else {
                incomingCreatedAt
            }

            val entryEntity = ObserverEntryEntity(
                logDate = dateKey,
                subjectId = targetSubjectId,
                observerId = observerId,
                baselineMood = clampedBaseline,
                transientHigh = validHigh,
                transientLow = validLow,
                note = incoming.note.trim(),
                observerLabelSnapshot = cleanLabel.ifBlank { incoming.observerLabel.trim() },
                createdAtEpochMillis = createdAt,
                updatedAtEpochMillis = incomingUpdatedAt,
                moodMode = effectiveMode.name,
                morningMood = clampedMorning,
                afternoonMood = clampedAfternoon,
                eveningMood = clampedEvening,
            )

            val indicatorEntities = buildIndicatorEntities(
                dateKey = dateKey,
                subjectId = targetSubjectId,
                observerId = observerId,
                knownScores = incoming.indicatorScores,
                unknownScores = incoming.unknownIndicatorScores,
            )
            toPersist.add(entryEntity to indicatorEntities)
        }

        if (toPersist.isNotEmpty()) {
            dao.saveBatchImportedObserverLogs(
                profile = ObserverProfileEntity(
                    observerId = observerId,
                    displayLabel = cleanLabel,
                    isLocalPassThePhone = false,
                    updatedAtEpochMillis = nowMillis,
                ),
                entriesWithIndicators = toPersist,
            )
        }

        return ObserverBatchImportCommitResult(
            newCount = newCount,
            updatedCount = updatedCount,
            skippedCount = skippedCount,
        )
    }

    fun observeHasUnknownIndicators(subjectId: String): Flow<Boolean> {
        return dao.observeUnknownIndicatorsForSubject(subjectId).map { rows ->
            rows.any { OrthogonalIndicator.fromKey(it.indicatorId) == null }
        }
    }

    fun observeCompanionSyncStatuses(subjectId: String): Flow<List<CompanionSyncStatus>> {
        return dao.observeCompanionSyncStatuses(subjectId).map { tuples ->
            tuples.map { it.toDomain() }
        }
    }

    suspend fun getCompanionSyncStatuses(subjectId: String): List<CompanionSyncStatus> {
        return dao.getCompanionSyncStatuses(subjectId).map { it.toDomain() }
    }

    private fun CompanionSyncStatusTuple.toDomain(): CompanionSyncStatus = CompanionSyncStatus(
        observerId = observerId,
        displayLabel = displayLabel,
        latestLogDate = latestLogDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        latestUpdatedAtEpochMillis = latestUpdatedAtEpochMillis,
    )

    suspend fun saveObserverLog(
        log: ObserverLog,
        isLocalPassThePhone: Boolean = true,
    ) {
        val nowMillis = clock.millis()
        val dateKey = log.date.toString()
        val existing = dao.getEntry(dateKey, log.subjectId, log.observerId)
        val createdAt = existing?.createdAtEpochMillis
            ?: log.createdAtEpochMillis.takeIf { it > 0L }
            ?: nowMillis

        val effectiveMode = log.moodMode
        val clampedBaseline: Int?
        val validHigh: Int?
        val validLow: Int?
        val clampedMorning: Int?
        val clampedAfternoon: Int?
        val clampedEvening: Int?
        if (effectiveMode == MoodLoggingMode.THREE_PERIOD) {
            clampedBaseline = null
            validHigh = null
            validLow = null
            clampedMorning = log.morningMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
            clampedAfternoon = log.afternoonMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
            clampedEvening = log.eveningMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
        } else {
            clampedBaseline = log.baselineMood?.coerceIn(FieveDunnerScale.MIN_SCORE, FieveDunnerScale.MAX_SCORE)
            val reconciled = FieveDunnerScale.reconcileTransients(
                baseline = clampedBaseline,
                transientHigh = log.transientHigh,
                transientLow = log.transientLow,
            )
            validHigh = reconciled.first
            validLow = reconciled.second
            clampedMorning = null
            clampedAfternoon = null
            clampedEvening = null
        }

        val labelSnapshot = log.observerLabel.trim()
        val entryEntity = ObserverEntryEntity(
            logDate = dateKey,
            subjectId = log.subjectId,
            observerId = log.observerId,
            baselineMood = clampedBaseline,
            transientHigh = validHigh,
            transientLow = validLow,
            note = log.note.trim(),
            observerLabelSnapshot = labelSnapshot,
            createdAtEpochMillis = createdAt,
            updatedAtEpochMillis = nowMillis,
            moodMode = effectiveMode.name,
            morningMood = clampedMorning,
            afternoonMood = clampedAfternoon,
            eveningMood = clampedEvening,
        )

        val indicatorEntities = buildIndicatorEntities(
            dateKey = dateKey,
            subjectId = log.subjectId,
            observerId = log.observerId,
            knownScores = log.indicatorScores,
            unknownScores = log.unknownIndicatorScores,
        )

        dao.upsertProfile(
            ObserverProfileEntity(
                observerId = log.observerId,
                displayLabel = labelSnapshot,
                isLocalPassThePhone = isLocalPassThePhone,
                updatedAtEpochMillis = nowMillis,
            ),
        )
        dao.saveFullObserverLog(entryEntity, indicatorEntities)
    }

    private fun buildIndicatorEntities(
        dateKey: String,
        subjectId: String,
        observerId: String,
        knownScores: Map<OrthogonalIndicator, Int>,
        unknownScores: Map<String, Int>,
    ): List<ObserverIndicatorLogEntity> = buildList {
        for ((indicator, severity) in knownScores) {
            if (severity in 1..OrthogonalIndicator.MAX_SEVERITY) {
                add(
                    ObserverIndicatorLogEntity(
                        logDate = dateKey,
                        subjectId = subjectId,
                        observerId = observerId,
                        indicatorId = indicator.name,
                        severity = severity,
                        isUnknownIndicator = false,
                    ),
                )
            }
        }
        for ((rawId, severity) in unknownScores) {
            val cleanId = rawId.trim()
            if (cleanId.isNotEmpty() && severity in 1..OrthogonalIndicator.MAX_SEVERITY) {
                val resolved = OrthogonalIndicator.fromKey(cleanId)
                add(
                    ObserverIndicatorLogEntity(
                        logDate = dateKey,
                        subjectId = subjectId,
                        observerId = observerId,
                        indicatorId = resolved?.name ?: cleanId,
                        severity = severity,
                        isUnknownIndicator = resolved == null,
                    ),
                )
            }
        }
    }

    suspend fun deleteObserverLog(date: LocalDate, subjectId: String, observerId: String) {
        dao.deleteEntry(date.toString(), subjectId, observerId)
    }

    private fun mapToDomain(
        entries: List<ObserverEntryEntity>,
        indicators: List<ObserverIndicatorLogEntity>,
    ): List<ObserverLog> {
        val grouped = indicators.groupBy { Triple(it.logDate, it.subjectId, it.observerId) }
        return entries.map { entry ->
            toDomain(entry, grouped[Triple(entry.logDate, entry.subjectId, entry.observerId)].orEmpty())
        }
    }

    private fun toDomain(
        entry: ObserverEntryEntity,
        indicatorRows: List<ObserverIndicatorLogEntity>,
    ): ObserverLog {
        val knownRaw = mutableMapOf<OrthogonalIndicator, Int>()
        val unknownRaw = LinkedHashMap<String, Int>()
        for (row in indicatorRows) {
            if (row.severity !in 1..OrthogonalIndicator.MAX_SEVERITY) continue
            val resolved = OrthogonalIndicator.fromKey(row.indicatorId)
            if (resolved != null) {
                knownRaw[resolved] = row.severity
            } else {
                unknownRaw[row.indicatorId] = row.severity
            }
        }
        val orderedKnown = LinkedHashMap<OrthogonalIndicator, Int>()
        for (indicator in OrthogonalIndicator.entries) {
            knownRaw[indicator]?.let { orderedKnown[indicator] = it }
        }
        return ObserverLog(
            date = LocalDate.parse(entry.logDate),
            subjectId = entry.subjectId,
            observerId = entry.observerId,
            observerLabel = entry.observerLabelSnapshot,
            baselineMood = entry.baselineMood,
            transientHigh = entry.transientHigh,
            transientLow = entry.transientLow,
            note = entry.note,
            indicatorScores = orderedKnown,
            unknownIndicatorScores = unknownRaw,
            createdAtEpochMillis = entry.createdAtEpochMillis,
            updatedAtEpochMillis = entry.updatedAtEpochMillis,
            moodMode = MoodLoggingMode.fromKey(entry.moodMode),
            morningMood = entry.morningMood,
            afternoonMood = entry.afternoonMood,
            eveningMood = entry.eveningMood,
        )
    }

    companion object {
        /**
         * For v1 UI, keeps Pass-the-Phone and Standalone observer IDs strictly separate in storage
         * and selects the single most recently updated entry per calendar date (tie-break by observerId).
         */
        fun selectLatestPerDate(logs: List<ObserverLog>): Map<LocalDate, ObserverLog> {
            return logs
                .groupBy { it.date }
                .mapValues { (_, dayLogs) ->
                    dayLogs.maxWith(
                        compareBy<ObserverLog> { it.updatedAtEpochMillis }
                            .thenBy { it.observerId },
                    )
                }
        }
    }
}
