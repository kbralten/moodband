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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Switch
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
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.ExportFormat
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.PdfExportRange
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.export.CsvReportGenerator
import ca.bralten.moodband.export.PdfReportGenerator
import java.time.Clock
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PdfExportUiState(
    val allLogs: List<DailyLog> = emptyList(),
    val allObserverLogs: List<ObserverLog> = emptyList(),
    val includeSleep: Boolean = true,
    val activeIndicators: List<OrthogonalIndicator> = emptyList(),
    val initialMonth: YearMonth = YearMonth.now(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class PdfExportViewModel(
    moodLogRepository: MoodLogRepository,
    preferencesRepository: UserPreferencesRepository,
    private val pdfReportGenerator: PdfReportGenerator,
    private val csvReportGenerator: CsvReportGenerator,
    observerLogRepository: ObserverLogRepository? = null,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    private val observerLogsFlow = preferencesRepository.preferences
        .map { it.localSubjectId }
        .distinctUntilChanged()
        .flatMapLatest { subjectId ->
            if (observerLogRepository == null || subjectId.isBlank()) {
                flowOf(emptyList())
            } else {
                observerLogRepository.observeAllLogsForSubject(subjectId)
            }
        }

    val uiState: StateFlow<PdfExportUiState> = combine(
        moodLogRepository.observeAllLogs(),
        observerLogsFlow,
        preferencesRepository.preferences,
    ) { logs, observerLogs, prefs ->
        PdfExportUiState(
            allLogs = logs,
            allObserverLogs = observerLogs,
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
        filteredObserverLogs: List<ObserverLog> = emptyList(),
        includeObserver: Boolean = true,
    ) = pdfReportGenerator.generateReport(
        range = range,
        entries = filteredLogs,
        includeSleep = includeSleep,
        activeIndicators = activeIndicators,
        observerEntries = filteredObserverLogs,
        includeObserver = includeObserver,
    )

    suspend fun exportCsv(
        range: PdfExportRange,
        filteredLogs: List<DailyLog>,
        includeSleep: Boolean,
        activeIndicators: List<OrthogonalIndicator>,
        filteredObserverLogs: List<ObserverLog> = emptyList(),
        includeObserver: Boolean = true,
    ) = csvReportGenerator.generateCsv(
        range = range,
        entries = filteredLogs,
        includeSleep = includeSleep,
        activeIndicators = activeIndicators,
        observerEntries = filteredObserverLogs,
        includeObserver = includeObserver,
    )

    class Factory(
        private val moodLogRepository: MoodLogRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val pdfReportGenerator: PdfReportGenerator,
        private val csvReportGenerator: CsvReportGenerator,
        private val observerLogRepository: ObserverLogRepository? = null,
        private val clock: Clock,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PdfExportViewModel(
                moodLogRepository = moodLogRepository,
                preferencesRepository = preferencesRepository,
                pdfReportGenerator = pdfReportGenerator,
                csvReportGenerator = csvReportGenerator,
                observerLogRepository = observerLogRepository,
                clock = clock,
            ) as T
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

    var exportFormatName by rememberSaveable { mutableStateOf(ExportFormat.PDF.name) }
    var exportKindName by rememberSaveable { mutableStateOf(ExportKind.MONTHLY.name) }
    var selectedMonthStr by rememberSaveable { mutableStateOf(state.initialMonth.toString()) }
    var selectedYear by rememberSaveable { mutableIntStateOf(state.initialMonth.year) }
    var includeObserver by rememberSaveable { mutableStateOf(true) }
    var isGenerating by remember { mutableStateOf(false) }

    val exportFormat = runCatching { ExportFormat.valueOf(exportFormatName) }.getOrDefault(ExportFormat.PDF)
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

    val filteredObserverLogs = remember(state.allObserverLogs, range) {
        when (range) {
            is PdfExportRange.Monthly -> state.allObserverLogs.filter {
                !it.date.isBefore(range.yearMonth.atDay(1)) && !it.date.isAfter(range.yearMonth.atEndOfMonth())
            }
            is PdfExportRange.Yearly -> state.allObserverLogs.filter { it.date.year == range.year }
            PdfExportRange.AllTime -> state.allObserverLogs
        }
    }

    val observerDaysCount = remember(filteredObserverLogs) {
        filteredObserverLogs.map { it.date }.toSet().size
    }
    val hasObserverInRange = observerDaysCount > 0
    val effectiveIncludeObserver = includeObserver && hasObserverInRange
    val totalPreviewDays = remember(filteredLogs, filteredObserverLogs, effectiveIncludeObserver) {
        if (effectiveIncludeObserver) {
            (filteredLogs.map { it.date } + filteredObserverLogs.map { it.date }).toSet().size
        } else {
            filteredLogs.size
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
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.export_format_title), style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))

                        Column(modifier = Modifier.selectableGroup()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = exportFormat == ExportFormat.PDF,
                                        onClick = { exportFormatName = ExportFormat.PDF.name },
                                        role = Role.RadioButton,
                                    )
                                    .padding(vertical = 8.dp),
                            ) {
                                RadioButton(selected = exportFormat == ExportFormat.PDF, onClick = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.export_format_pdf), style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = stringResource(R.string.export_format_pdf_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = exportFormat == ExportFormat.CSV,
                                        onClick = { exportFormatName = ExportFormat.CSV.name },
                                        role = Role.RadioButton,
                                    )
                                    .padding(vertical = 8.dp),
                            ) {
                                RadioButton(selected = exportFormat == ExportFormat.CSV, onClick = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.export_format_csv), style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = stringResource(R.string.export_format_csv_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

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

                if (hasObserverInRange) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.export_include_observer_title),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = stringResource(R.string.export_include_observer_desc, observerDaysCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = includeObserver,
                                onCheckedChange = { includeObserver = it },
                            )
                        }
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.export_preview_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (effectiveIncludeObserver) {
                                stringResource(R.string.export_preview_count_with_observer, totalPreviewDays, observerDaysCount)
                            } else {
                                stringResource(R.string.export_preview_count, totalPreviewDays)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(
                                if (exportFormat == ExportFormat.PDF) {
                                    R.string.export_preview_desc
                                } else {
                                    R.string.export_preview_desc_csv
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Button(
                enabled = !isGenerating,
                onClick = {
                    scope.launch {
                        isGenerating = true
                        try {
                            val shareIntent = when (exportFormat) {
                                ExportFormat.PDF -> {
                                    val result = viewModel.export(
                                        range = range,
                                        filteredLogs = filteredLogs,
                                        includeSleep = state.includeSleep,
                                        activeIndicators = state.activeIndicators,
                                        filteredObserverLogs = filteredObserverLogs,
                                        includeObserver = effectiveIncludeObserver,
                                    )
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, result.contentUri)
                                        putExtra(Intent.EXTRA_SUBJECT, "Moodband Clinical Report")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                }
                                ExportFormat.CSV -> {
                                    val result = viewModel.exportCsv(
                                        range = range,
                                        filteredLogs = filteredLogs,
                                        includeSleep = state.includeSleep,
                                        activeIndicators = state.activeIndicators,
                                        filteredObserverLogs = filteredObserverLogs,
                                        includeObserver = effectiveIncludeObserver,
                                    )
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/csv"
                                        putExtra(Intent.EXTRA_STREAM, result.contentUri)
                                        putExtra(Intent.EXTRA_SUBJECT, "Moodband Historic Data (CSV)")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                }
                            }
                            val chooserTitle = if (exportFormat == ExportFormat.PDF) {
                                "Share Moodband PDF Report"
                            } else {
                                "Share Moodband CSV Data"
                            }
                            context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
                        } catch (t: Throwable) {
                            snackbarHostState.showSnackbar("Export failed: ${t.message ?: "Unknown error"}")
                        } finally {
                            isGenerating = false
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (exportFormat == ExportFormat.PDF) {
                                R.string.export_generating
                            } else {
                                R.string.export_generating_csv
                            },
                        ),
                    )
                } else {
                    Icon(Icons.Outlined.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (exportFormat == ExportFormat.PDF) {
                                R.string.export_generate_share
                            } else {
                                R.string.export_generate_share_csv
                            },
                        ),
                    )
                }
            }
        }
    }
}
