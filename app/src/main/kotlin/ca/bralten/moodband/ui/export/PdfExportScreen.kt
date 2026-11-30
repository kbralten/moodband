package ca.bralten.moodband.ui.export

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.bralten.moodband.R
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.data.repository.MoodLogRepository
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.PdfExportRange
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.export.PdfReportGenerator
import java.time.Clock
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PdfExportUiState(
    val allLogs: List<DailyLog> = emptyList(),
    val includeSleep: Boolean = true,
    val activeIndicators: List<OrthogonalIndicator> = emptyList(),
    val initialMonth: YearMonth = YearMonth.now(),
)

class PdfExportViewModel(
    moodLogRepository: MoodLogRepository,
    preferencesRepository: UserPreferencesRepository,
    private val pdfReportGenerator: PdfReportGenerator,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    val uiState: StateFlow<PdfExportUiState> = combine(
        moodLogRepository.observeAllLogs(),
        preferencesRepository.preferences,
    ) { logs, prefs ->
        PdfExportUiState(
            allLogs = logs,
            includeSleep = prefs.sleepTrackingMode != SleepTrackingMode.DISABLED,
            activeIndicators = prefs.enabledIndicatorsOrdered,
            initialMonth = YearMonth.now(clock),
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        PdfExportUiState(initialMonth = YearMonth.now(clock)),
    )

    suspend fun export(
        range: PdfExportRange,
        filteredLogs: List<DailyLog>,
        includeSleep: Boolean,
        activeIndicators: List<OrthogonalIndicator>,
    ) = pdfReportGenerator.generateReport(range, filteredLogs, includeSleep, activeIndicators)

    class Factory(
        private val moodLogRepository: MoodLogRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val pdfReportGenerator: PdfReportGenerator,
        private val clock: Clock,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PdfExportViewModel(moodLogRepository, preferencesRepository, pdfReportGenerator, clock) as T
        }
    }
}

private enum class ExportKind { MONTHLY, YEARLY, ALL_TIME }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfExportScreen(
    viewModel: PdfExportViewModel,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val exportMonthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

    var exportKindName by rememberSaveable { mutableStateOf(ExportKind.MONTHLY.name) }
    var selectedMonthStr by rememberSaveable { mutableStateOf(state.initialMonth.toString()) }
    var selectedYear by rememberSaveable { mutableIntStateOf(state.initialMonth.year) }
    var isGenerating by remember { mutableStateOf(false) }

    val exportKind = runCatching { ExportKind.valueOf(exportKindName) }.getOrDefault(ExportKind.MONTHLY)
    val selectedMonth = YearMonth.parse(selectedMonthStr)

    val range: PdfExportRange = when (exportKind) {
        ExportKind.MONTHLY -> PdfExportRange.Monthly(selectedMonth)
        ExportKind.YEARLY -> PdfExportRange.Yearly(selectedYear)
        ExportKind.ALL_TIME -> PdfExportRange.AllTime
    }

    val filteredLogs = remember(state.allLogs, range) {
        when (range) {
            is PdfExportRange.Monthly -> state.allLogs.filter {
                !it.date.isBefore(range.yearMonth.atDay(1)) && !it.date.isAfter(range.yearMonth.atEndOfMonth())
            }
            is PdfExportRange.Yearly -> state.allLogs.filter { it.date.year == range.year }
            PdfExportRange.AllTime -> state.allLogs
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.export_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.export_range_title), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(modifier = Modifier.selectableGroup()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = exportKind == ExportKind.MONTHLY,
                                    onClick = { exportKindName = ExportKind.MONTHLY.name },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = 8.dp),
                        ) {
                            RadioButton(selected = exportKind == ExportKind.MONTHLY, onClick = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.export_monthly), modifier = Modifier.weight(1f))
                        }
                        if (exportKind == ExportKind.MONTHLY) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                IconButton(onClick = { selectedMonthStr = selectedMonth.minusMonths(1).toString() }) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = stringResource(R.string.cd_previous_month),
                                    )
                                }
                                Text(
                                    text = selectedMonth.format(exportMonthFormatter),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                IconButton(onClick = { selectedMonthStr = selectedMonth.plusMonths(1).toString() }) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.cd_next_month),
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = exportKind == ExportKind.YEARLY,
                                    onClick = { exportKindName = ExportKind.YEARLY.name },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = 8.dp),
                        ) {
                            RadioButton(selected = exportKind == ExportKind.YEARLY, onClick = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.export_yearly), modifier = Modifier.weight(1f))
                        }
                        if (exportKind == ExportKind.YEARLY) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                IconButton(onClick = { selectedYear -= 1 }) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous year")
                                }
                                Text(
                                    text = selectedYear.toString(),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                IconButton(onClick = { selectedYear += 1 }) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next year")
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = exportKind == ExportKind.ALL_TIME,
                                    onClick = { exportKindName = ExportKind.ALL_TIME.name },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = 8.dp),
                        ) {
                            RadioButton(selected = exportKind == ExportKind.ALL_TIME, onClick = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.export_all_time), modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.export_preview_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = stringResource(R.string.export_preview_count, filteredLogs.size),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.export_preview_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Button(
                enabled = !isGenerating,
                onClick = {
                    scope.launch {
                        isGenerating = true
                        try {
                            val result = viewModel.export(range, filteredLogs, state.includeSleep, state.activeIndicators)
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(Intent.EXTRA_STREAM, result.contentUri)
                                putExtra(Intent.EXTRA_SUBJECT, "Moodband Clinical Report")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Moodband PDF Report"))
                        } catch (t: Throwable) {
                            snackbarHostState.showSnackbar("Export failed: ${t.message ?: "Unknown error"}")
                        } finally {
                            isGenerating = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.export_generating))
                } else {
                    Icon(Icons.Outlined.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.export_generate_share))
                }
            }
        }
    }
}
