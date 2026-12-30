package ca.bralten.moodband.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "daily_entries")
data class DailyEntryEntity(
    @PrimaryKey
    val date: String,
    val baselineMood: Int?,
    val transientHigh: Int?,
    val transientLow: Int?,
    val dailyNote: String,
    val sleepMinutes: Int?,
    val sleepSource: String,
    val sleepNote: String,
    val sleepRemMinutes: Int? = null,
    val sleepLightMinutes: Int? = null,
    val sleepDeepMinutes: Int? = null,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    @ColumnInfo(defaultValue = "'FULL_DAY'")
    val moodMode: String = "FULL_DAY",
    val morningMood: Int? = null,
    val afternoonMood: Int? = null,
    val eveningMood: Int? = null,
)

@Entity(tableName = "medication_masters")
data class MedicationMasterEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val unit: String,
    val isScheduled: Boolean,
    val scheduledDefaultDose: Double?,
    val scheduledDefaultNote: String,
    val isPrn: Boolean,
    val prnSingleDose: Double?,
    val sortOrder: Int,
    val isArchived: Boolean = false,
)

@Entity(
    tableName = "daily_medication_logs",
    foreignKeys = [
        ForeignKey(
            entity = DailyEntryEntity::class,
            parentColumns = ["date"],
            childColumns = ["entryDate"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["entryDate"]),
        Index(value = ["entryDate", "masterMedicationId", "doseType"], unique = true),
    ],
)
data class DailyMedicationLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val entryDate: String,
    val masterMedicationId: Long?,
    val medicationNameSnapshot: String,
    val unitSnapshot: String,
    val doseType: String,
    val taken: Boolean,
    val totalDose: Double,
    val prnDoseCount: Int,
    val timingNote: String,
)

@Entity(
    tableName = "daily_indicator_logs",
    primaryKeys = ["entryDate", "indicatorId"],
    foreignKeys = [
        ForeignKey(
            entity = DailyEntryEntity::class,
            parentColumns = ["date"],
            childColumns = ["entryDate"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["entryDate"]),
    ],
)
data class DailyIndicatorLogEntity(
    val entryDate: String,
    val indicatorId: String,
    val severity: Int,
)

data class DailyEntryWithMedications(
    @Embedded
    val entry: DailyEntryEntity,
    @Relation(
        parentColumn = "date",
        entityColumn = "entryDate",
    )
    val medicationLogs: List<DailyMedicationLogEntity>,
    @Relation(
        parentColumn = "date",
        entityColumn = "entryDate",
    )
    val indicatorLogs: List<DailyIndicatorLogEntity> = emptyList(),
)

@Entity(tableName = "observer_profiles")
data class ObserverProfileEntity(
    @PrimaryKey
    val observerId: String,
    val displayLabel: String,
    val isLocalPassThePhone: Boolean,
    val updatedAtEpochMillis: Long,
)

@Entity(
    tableName = "observer_entries",
    primaryKeys = ["logDate", "subjectId", "observerId"],
    indices = [
        Index(value = ["subjectId", "logDate"]),
        Index(value = ["observerId", "logDate"]),
        Index(value = ["logDate"]),
    ],
)
data class ObserverEntryEntity(
    val logDate: String,
    val subjectId: String,
    val observerId: String,
    val baselineMood: Int?,
    val transientHigh: Int?,
    val transientLow: Int?,
    val note: String,
    val observerLabelSnapshot: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    @ColumnInfo(defaultValue = "'FULL_DAY'")
    val moodMode: String = "FULL_DAY",
    val morningMood: Int? = null,
    val afternoonMood: Int? = null,
    val eveningMood: Int? = null,
)

@Entity(
    tableName = "observer_indicator_logs",
    primaryKeys = ["logDate", "subjectId", "observerId", "indicatorId"],
    foreignKeys = [
        ForeignKey(
            entity = ObserverEntryEntity::class,
            parentColumns = ["logDate", "subjectId", "observerId"],
            childColumns = ["logDate", "subjectId", "observerId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["logDate", "subjectId", "observerId"]),
        Index(value = ["isUnknownIndicator"]),
    ],
)
data class ObserverIndicatorLogEntity(
    val logDate: String,
    val subjectId: String,
    val observerId: String,
    val indicatorId: String,
    val severity: Int,
    val isUnknownIndicator: Boolean,
)
