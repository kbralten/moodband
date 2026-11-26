package ca.bralten.moodband.ui.medications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.bralten.moodband.R
import ca.bralten.moodband.data.repository.MedicationRepository
import ca.bralten.moodband.domain.model.MedicationMaster
import ca.bralten.moodband.ui.log.formatDose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MedicationManagerViewModel(
    private val medicationRepository: MedicationRepository,
) : ViewModel() {
    val activeMedications: StateFlow<List<MedicationMaster>> =
        medicationRepository.observeActiveMedications()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun saveMedication(medication: MedicationMaster) {
        viewModelScope.launch {
            medicationRepository.saveMedication(medication)
        }
    }

    fun archiveMedication(id: Long) {
        viewModelScope.launch {
            medicationRepository.archiveMedication(id)
        }
    }

    class Factory(
        private val medicationRepository: MedicationRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MedicationManagerViewModel(medicationRepository) as T
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationManagerScreen(
    viewModel: MedicationManagerViewModel,
    onNavigateBack: () -> Unit,
) {
    val medications by viewModel.activeMedications.collectAsStateWithLifecycle()
    var editingMedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var isEditorOpen by rememberSaveable { mutableStateOf(false) }
    var pendingArchiveId by rememberSaveable { mutableStateOf<Long?>(null) }

    val editingMed = editingMedId?.let { id -> medications.firstOrNull { it.id == id } }
    val pendingArchiveMed = pendingArchiveId?.let { id -> medications.firstOrNull { it.id == id } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.med_mgr_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingMedId = null
                    isEditorOpen = true
                },
            ) {
                Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.med_mgr_add))
            }
        },
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Text(
                    text = stringResource(R.string.med_mgr_snapshot_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (medications.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                stringResource(R.string.med_mgr_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.med_mgr_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(medications, key = { it.id }) { med ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = med.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (med.isScheduled) {
                                    val noteSuffix = if (med.scheduledDefaultNote.isNotBlank()) " • ${med.scheduledDefaultNote}" else ""
                                    Text(
                                        text = "Scheduled: ${formatDose(med.scheduledDefaultDose ?: 0.0, med.unit)}$noteSuffix",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                if (med.isPrn) {
                                    Text(
                                        text = "PRN single dose: ${formatDose(med.prnSingleDose ?: 0.0, med.unit)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    editingMedId = med.id
                                    isEditorOpen = true
                                },
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit ${med.name}")
                            }
                            IconButton(onClick = { pendingArchiveId = med.id }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Archive ${med.name}",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingArchiveMed?.let { med ->
        AlertDialog(
            onDismissRequest = { pendingArchiveId = null },
            title = { Text(stringResource(R.string.med_mgr_archive_title, med.name)) },
            text = { Text(stringResource(R.string.med_mgr_archive_body, med.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.archiveMedication(med.id)
                        pendingArchiveId = null
                    },
                ) {
                    Text(stringResource(R.string.med_mgr_archive_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingArchiveId = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (isEditorOpen) {
        MedicationEditorDialog(
            initial = editingMed,
            onDismiss = { isEditorOpen = false },
            onSave = { med ->
                viewModel.saveMedication(med)
                isEditorOpen = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicationEditorDialog(
    initial: MedicationMaster?,
    onDismiss: () -> Unit,
    onSave: (MedicationMaster) -> Unit,
) {
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var unit by rememberSaveable(initial?.id) { mutableStateOf(initial?.unit ?: "mg") }
    var isScheduled by rememberSaveable(initial?.id) { mutableStateOf(initial?.isScheduled ?: true) }
    var scheduledDoseText by rememberSaveable(initial?.id) {
        mutableStateOf(
            initial?.scheduledDefaultDose?.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
            }.orEmpty(),
        )
    }
    var scheduledNote by rememberSaveable(initial?.id) { mutableStateOf(initial?.scheduledDefaultNote.orEmpty()) }
    var isPrn by rememberSaveable(initial?.id) { mutableStateOf(initial?.isPrn ?: false) }
    var prnDoseText by rememberSaveable(initial?.id) {
        mutableStateOf(
            initial?.prnSingleDose?.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
            }.orEmpty(),
        )
    }

    val quickUnits = listOf("mg", "mcg", "mL", "tab")
    val quickTimingChips = listOf(
        "Once daily (AM)",
        "Once daily (PM)",
        "Twice daily (BID)",
        "With food",
    )

    val scheduledDoseVal = scheduledDoseText.toDoubleOrNull()
    val prnDoseVal = prnDoseText.toDoubleOrNull()
    val isValid = name.isNotBlank() &&
        (isScheduled || isPrn) &&
        (!isScheduled || (scheduledDoseVal != null && scheduledDoseVal > 0.0)) &&
        (!isPrn || (prnDoseVal != null && prnDoseVal > 0.0))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (initial == null) R.string.med_mgr_add else R.string.med_mgr_edit),
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.med_mgr_name_label)) },
                    placeholder = { Text(stringResource(R.string.med_mgr_name_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text(stringResource(R.string.med_mgr_unit_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (u in quickUnits) {
                        FilterChip(
                            selected = unit.equals(u, ignoreCase = true),
                            onClick = { unit = u },
                            label = { Text(u) },
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.med_mgr_scheduled_toggle),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Switch(checked = isScheduled, onCheckedChange = { isScheduled = it })
                }

                if (isScheduled) {
                    OutlinedTextField(
                        value = scheduledDoseText,
                        onValueChange = { scheduledDoseText = it },
                        label = { Text("Default Total Daily Dose ($unit)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = scheduledNote,
                        onValueChange = { scheduledNote = it },
                        label = { Text("Frequency / Timing Note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (chip in quickTimingChips) {
                            SuggestionChip(
                                onClick = {
                                    scheduledNote = if (scheduledNote.isBlank()) {
                                        chip
                                    } else if (!scheduledNote.contains(chip)) {
                                        "$scheduledNote, $chip"
                                    } else {
                                        scheduledNote
                                    }
                                },
                                label = { Text(chip) },
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.med_mgr_prn_toggle),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Switch(checked = isPrn, onCheckedChange = { isPrn = it })
                }

                if (isPrn) {
                    OutlinedTextField(
                        value = prnDoseText,
                        onValueChange = { prnDoseText = it },
                        label = { Text("Default Single Dose ($unit)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                onClick = {
                    onSave(
                        MedicationMaster(
                            id = initial?.id ?: 0L,
                            name = name.trim(),
                            unit = unit.trim(),
                            isScheduled = isScheduled,
                            scheduledDefaultDose = if (isScheduled) scheduledDoseVal else null,
                            scheduledDefaultNote = if (isScheduled) scheduledNote.trim() else "",
                            isPrn = isPrn,
                            prnSingleDose = if (isPrn) prnDoseVal else null,
                            sortOrder = initial?.sortOrder ?: 0,
                            isArchived = false,
                        ),
                    )
                },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
