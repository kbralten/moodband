package ca.bralten.moodband.ui.log

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.bralten.moodband.R
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.MedicationMaster
import ca.bralten.moodband.domain.model.PreviouslyLoggedMedication

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdditionalMedicationSheet(
    activeMasters: List<MedicationMaster>,
    previousMedications: List<PreviouslyLoggedMedication>,
    onDismiss: () -> Unit,
    onConfirmAdd: (
        masterMedicationId: Long?,
        name: String,
        unit: String,
        doseType: DoseType,
        dose: Double,
        timingNote: String,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inFormStep by rememberSaveable { mutableStateOf(false) }
    var masterMedicationId by rememberSaveable { mutableStateOf<Long?>(null) }
    var formName by rememberSaveable { mutableStateOf("") }
    var formUnit by rememberSaveable { mutableStateOf("mg") }
    var formDoseTypeName by rememberSaveable { mutableStateOf(DoseType.PRN.name) }
    var formDoseText by rememberSaveable { mutableStateOf("") }
    var formTimingNote by rememberSaveable { mutableStateOf("") }
    var isNameAndUnitEditable by rememberSaveable { mutableStateOf(true) }
    var isDoseTypeLocked by rememberSaveable { mutableStateOf(false) }
    var formSubtitle by rememberSaveable { mutableStateOf("") }

    fun openForm(
        masterId: Long?,
        name: String,
        unit: String,
        doseType: DoseType,
        doseText: String,
        timingNote: String,
        nameEditable: Boolean,
        doseTypeLocked: Boolean,
        subtitle: String,
    ) {
        masterMedicationId = masterId
        formName = name
        formUnit = unit
        formDoseTypeName = doseType.name
        formDoseText = doseText
        formTimingNote = timingNote
        isNameAndUnitEditable = nameEditable
        isDoseTypeLocked = doseTypeLocked
        formSubtitle = subtitle
        inFormStep = true
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        if (!inFormStep) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    text = stringResource(R.string.add_med_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.add_med_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        openForm(
                            masterId = null,
                            name = "",
                            unit = "mg",
                            doseType = DoseType.PRN,
                            doseText = "",
                            timingNote = "",
                            nameEditable = true,
                            doseTypeLocked = false,
                            subtitle = "One-off medication for this day",
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("one_off_medication_btn"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.add_med_one_off_btn))
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .testTag("additional_med_list"),
                ) {
                    if (activeMasters.isNotEmpty()) {
                        item(key = "hdr_current") {
                            Text(
                                text = stringResource(R.string.add_med_current_header),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        items(activeMasters, key = { "master_${it.id}" }) { med ->
                            MasterMedicationPickerRow(
                                master = med,
                                onPickScheduled = {
                                    openForm(
                                        masterId = med.id,
                                        name = med.name,
                                        unit = med.unit,
                                        doseType = DoseType.SCHEDULED,
                                        doseText = formatNumericInput(med.scheduledDefaultDose),
                                        timingNote = med.scheduledDefaultNote,
                                        nameEditable = false,
                                        doseTypeLocked = true,
                                        subtitle = "Daily / Scheduled from master list",
                                    )
                                },
                                onPickPrn = {
                                    openForm(
                                        masterId = med.id,
                                        name = med.name,
                                        unit = med.unit,
                                        doseType = DoseType.PRN,
                                        doseText = formatNumericInput(med.prnSingleDose),
                                        timingNote = "",
                                        nameEditable = false,
                                        doseTypeLocked = true,
                                        subtitle = "PRN / As-Needed from master list",
                                    )
                                },
                            )
                        }
                    }

                    if (previousMedications.isNotEmpty()) {
                        item(key = "hdr_previous") {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.add_med_previous_header),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        items(
                            previousMedications,
                            key = { "prev_${it.name.lowercase()}_${it.unit.lowercase()}" },
                        ) { prev ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        openForm(
                                            masterId = null,
                                            name = prev.name,
                                            unit = prev.unit,
                                            doseType = DoseType.PRN,
                                            doseText = "",
                                            timingNote = "",
                                            nameEditable = false,
                                            doseTypeLocked = false,
                                            subtitle = "Previously logged — enter today's dose & timing",
                                        )
                                    }
                                    .testTag("pick_previous_${prev.name}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = prev.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        if (prev.unit.isNotBlank()) {
                                            Text(
                                                text = "Unit: ${prev.unit} • No default pre-filled",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.action_select),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }

                    if (activeMasters.isEmpty() && previousMedications.isEmpty()) {
                        item(key = "empty_hint") {
                            Text(
                                text = stringResource(R.string.add_med_empty_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        } else {
            val doseType = runCatching { DoseType.valueOf(formDoseTypeName) }.getOrDefault(DoseType.PRN)
            val quickUnits = listOf("mg", "mcg", "mL", "tab")
            val quickTimingChips = listOf("Once daily (AM)", "Once daily (PM)", "Twice daily (BID)", "With food")

            val parsedDose = formDoseText.toDoubleOrNull()
            val canConfirm = formName.isNotBlank() && parsedDose != null && parsedDose > 0.0

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { inFormStep = false }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back_to_med_choices),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isNameAndUnitEditable) stringResource(R.string.add_med_one_off_title) else formName,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = formSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (isNameAndUnitEditable) {
                    OutlinedTextField(
                        value = formName,
                        onValueChange = { formName = it },
                        label = { Text(stringResource(R.string.med_mgr_name_label)) },
                        placeholder = { Text("e.g., Hydroxyzine, Melatonin") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("one_off_name_field"),
                    )
                    OutlinedTextField(
                        value = formUnit,
                        onValueChange = { formUnit = it },
                        label = { Text(stringResource(R.string.med_mgr_unit_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (u in quickUnits) {
                            FilterChip(
                                selected = formUnit.equals(u, ignoreCase = true),
                                onClick = { formUnit = u },
                                label = { Text(u) },
                            )
                        }
                    }
                }

                if (!isDoseTypeLocked) {
                    Text(stringResource(R.string.add_med_dosing_type), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = doseType == DoseType.SCHEDULED,
                            onClick = { formDoseTypeName = DoseType.SCHEDULED.name },
                            label = { Text(stringResource(R.string.add_med_type_daily)) },
                        )
                        FilterChip(
                            selected = doseType == DoseType.PRN,
                            onClick = { formDoseTypeName = DoseType.PRN.name },
                            label = { Text(stringResource(R.string.add_med_type_prn)) },
                        )
                    }
                }

                OutlinedTextField(
                    value = formDoseText,
                    onValueChange = { formDoseText = it },
                    label = { Text("Dose (${formUnit.ifBlank { "units" }})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("additional_med_dose_field"),
                )

                OutlinedTextField(
                    value = formTimingNote,
                    onValueChange = { formTimingNote = it },
                    label = { Text("Timing / Reason Note (Optional)") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("additional_med_note_field"),
                )

                if (doseType == DoseType.SCHEDULED) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (chip in quickTimingChips) {
                            SuggestionChip(
                                onClick = {
                                    formTimingNote = if (formTimingNote.isBlank()) {
                                        chip
                                    } else if (!formTimingNote.contains(chip)) {
                                        "$formTimingNote, $chip"
                                    } else {
                                        formTimingNote
                                    }
                                },
                                label = { Text(chip) },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    enabled = canConfirm,
                    onClick = {
                        onConfirmAdd(
                            masterMedicationId,
                            formName.trim(),
                            formUnit.trim(),
                            doseType,
                            parsedDose!!,
                            formTimingNote.trim(),
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_additional_med_btn"),
                ) {
                    Text(stringResource(R.string.add_med_confirm))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MasterMedicationPickerRow(
    master: MedicationMaster,
    onPickScheduled: () -> Unit,
    onPickPrn: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Text(
                text = master.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (master.isScheduled) {
                    val doseLabel = formatDose(master.scheduledDefaultDose ?: 0.0, master.unit)
                    OutlinedButton(
                        onClick = onPickScheduled,
                        modifier = Modifier.testTag("pick_master_scheduled_${master.name}"),
                    ) {
                        Text("Daily ($doseLabel)")
                    }
                }
                if (master.isPrn) {
                    val doseLabel = formatDose(master.prnSingleDose ?: 0.0, master.unit)
                    OutlinedButton(
                        onClick = onPickPrn,
                        modifier = Modifier.testTag("pick_master_prn_${master.name}"),
                    ) {
                        Text("PRN ($doseLabel)")
                    }
                }
            }
        }
    }
}

private fun formatNumericInput(value: Double?): String {
    if (value == null) return ""
    return if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
}
