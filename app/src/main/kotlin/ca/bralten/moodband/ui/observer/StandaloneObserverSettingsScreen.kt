package ca.bralten.moodband.ui.observer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.bralten.moodband.R
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.domain.model.AppModality
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.ThreePeriodReminderMode
import ca.bralten.moodband.domain.model.UserPreferences
import ca.bralten.moodband.notifications.ReminderScheduler
import ca.bralten.moodband.ui.common.formatLocalTime
import ca.bralten.moodband.ui.exchange.QrCodeHelper
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StandaloneObserverSettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {
    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setObserverReminderEnabled(enabled)
            reminderScheduler.syncSchedules(preferencesRepository.getCurrent())
        }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            preferencesRepository.setObserverReminderTimeMinutes(hour * 60 + minute)
            reminderScheduler.syncSchedules(preferencesRepository.getCurrent())
        }
    }

    fun setOvernightCutoff(hour: Int, minute: Int) {
        viewModelScope.launch {
            preferencesRepository.setStandaloneOvernightCutoffMinutes(hour * 60 + minute)
        }
    }

    fun setObserverLabel(label: String) {
        viewModelScope.launch {
            preferencesRepository.setStandaloneObserverLabel(label)
        }
    }

    fun setDefaultMoodMode(mode: MoodLoggingMode) {
        viewModelScope.launch {
            preferencesRepository.setStandaloneDefaultMoodMode(mode)
        }
    }

    fun setThreePeriodReminderMode(mode: ThreePeriodReminderMode) {
        viewModelScope.launch {
            preferencesRepository.setStandaloneThreePeriodReminderMode(mode)
        }
    }

    fun switchToPrimaryMode() {
        viewModelScope.launch {
            preferencesRepository.setAppModality(AppModality.PRIMARY, markChoiceCompleted = true)
            reminderScheduler.syncSchedules(preferencesRepository.getCurrent())
        }
    }

    class Factory(
        private val preferencesRepository: UserPreferencesRepository,
        private val reminderScheduler: ReminderScheduler,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StandaloneObserverSettingsViewModel(preferencesRepository, reminderScheduler) as T
        }
    }
}

private enum class ObserverTimeTarget { REMINDER, CUTOFF }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandaloneObserverSettingsScreen(
    viewModel: StandaloneObserverSettingsViewModel,
    onNavigateToIndicators: () -> Unit,
    onSeedConfigUri: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var timeTargetName by rememberSaveable { mutableStateOf<String?>(null) }
    var showLabelDialog by rememberSaveable { mutableStateOf(false) }
    var showPasteLinkDialog by rememberSaveable { mutableStateOf(false) }
    var showSwitchPrimaryDialog by rememberSaveable { mutableStateOf(false) }

    val deniedMsg = stringResource(R.string.settings_notif_denied)
    val openSettingsLabel = stringResource(R.string.action_open_settings)
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.setReminderEnabled(true)
        } else {
            scope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = deniedMsg,
                    actionLabel = openSettingsLabel,
                    duration = SnackbarDuration.Long,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                    runCatching { context.startActivity(intent) }
                }
            }
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // 1. Daily Observer Reminder
            item(key = "reminder") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.standalone_settings_reminder_title),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = prefs.observerReminderEnabled,
                                onCheckedChange = { enable ->
                                    if (!enable) {
                                        viewModel.setReminderEnabled(false)
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.setReminderEnabled(true)
                                    }
                                },
                            )
                        }
                        if (prefs.observerReminderEnabled) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { timeTargetName = ObserverTimeTarget.REMINDER.name }
                                    .padding(vertical = 6.dp),
                            ) {
                                Text(stringResource(R.string.settings_reminder_time_label), modifier = Modifier.weight(1f))
                                Text(
                                    text = formatLocalTime(context, prefs.observerReminderTime),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Text(
                                text = stringResource(R.string.settings_reminder_three_period_title),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = stringResource(R.string.settings_reminder_three_period_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Column(modifier = Modifier.selectableGroup()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(
                                            selected = prefs.standaloneThreePeriodReminderMode == ThreePeriodReminderMode.EVENING_ONLY,
                                            onClick = { viewModel.setThreePeriodReminderMode(ThreePeriodReminderMode.EVENING_ONLY) },
                                            role = Role.RadioButton,
                                        )
                                        .padding(vertical = 6.dp),
                                ) {
                                    RadioButton(
                                        selected = prefs.standaloneThreePeriodReminderMode == ThreePeriodReminderMode.EVENING_ONLY,
                                        onClick = null,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.settings_reminder_evening_only))
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(
                                            selected = prefs.standaloneThreePeriodReminderMode == ThreePeriodReminderMode.ALL_THREE_SLOTS,
                                            onClick = { viewModel.setThreePeriodReminderMode(ThreePeriodReminderMode.ALL_THREE_SLOTS) },
                                            role = Role.RadioButton,
                                        )
                                        .padding(vertical = 6.dp),
                                ) {
                                    RadioButton(
                                        selected = prefs.standaloneThreePeriodReminderMode == ThreePeriodReminderMode.ALL_THREE_SLOTS,
                                        onClick = null,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.settings_reminder_all_three))
                                }
                            }
                        }
                    }
                }
            }

            // 2. Observer Profile & Indicators
            item(key = "profile") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showLabelDialog = true }
                                .padding(16.dp),
                        ) {
                            Icon(Icons.Outlined.PeopleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_observer_label_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = prefs.standaloneObserverLabel.ifBlank {
                                        stringResource(R.string.settings_observer_label_default)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onNavigateToIndicators)
                                .padding(16.dp),
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_indicators_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (prefs.standaloneIndicators.isEmpty()) {
                                        stringResource(R.string.settings_indicators_none_enabled)
                                    } else {
                                        stringResource(
                                            R.string.settings_indicators_active_count,
                                            prefs.standaloneIndicators.size,
                                            OrthogonalIndicator.entries.size,
                                        )
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { timeTargetName = ObserverTimeTarget.CUTOFF.name }
                                .padding(16.dp),
                        ) {
                            Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_cutoff_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = formatLocalTime(context, prefs.standaloneOvernightCutoffTime),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                        HorizontalDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_mood_mode_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.settings_mood_mode_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.selectableGroup(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .selectable(
                                            selected = prefs.standaloneDefaultMoodMode == MoodLoggingMode.FULL_DAY,
                                            onClick = { viewModel.setDefaultMoodMode(MoodLoggingMode.FULL_DAY) },
                                            role = Role.RadioButton,
                                        )
                                        .padding(vertical = 4.dp),
                                ) {
                                    RadioButton(
                                        selected = prefs.standaloneDefaultMoodMode == MoodLoggingMode.FULL_DAY,
                                        onClick = null,
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.settings_observer_default_mode_full))
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .selectable(
                                            selected = prefs.standaloneDefaultMoodMode == MoodLoggingMode.THREE_PERIOD,
                                            onClick = { viewModel.setDefaultMoodMode(MoodLoggingMode.THREE_PERIOD) },
                                            role = Role.RadioButton,
                                        )
                                        .padding(vertical = 4.dp),
                                ) {
                                    RadioButton(
                                        selected = prefs.standaloneDefaultMoodMode == MoodLoggingMode.THREE_PERIOD,
                                        onClick = null,
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.settings_observer_default_mode_three))
                                }
                            }
                        }
                    }
                }
            }

            // 3. Pairing & Setup Config
            item(key = "pairing") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.standalone_settings_pairing_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val shortId = prefs.pairedSubjectId?.take(8).orEmpty()
                        Text(
                            text = stringResource(R.string.standalone_settings_paired_id, shortId),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    QrCodeHelper.launchQrCodeScanner(
                                        context = context,
                                        onScanned = onSeedConfigUri,
                                        onError = { msg ->
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        },
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.pairing_scan_short))
                            }
                            OutlinedButton(
                                onClick = { showPasteLinkDialog = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.pairing_paste_short))
                            }
                        }
                    }
                }
            }

            // 4. Modality Switch
            item(key = "switch_mode") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showSwitchPrimaryDialog = true }
                            .padding(16.dp),
                    ) {
                        Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.standalone_settings_switch_primary_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.standalone_settings_switch_primary_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }
        }
    }

    val activeTarget = timeTargetName?.let { runCatching { ObserverTimeTarget.valueOf(it) }.getOrNull() }
    activeTarget?.let { target ->
        val initial = if (target == ObserverTimeTarget.REMINDER) {
            prefs.observerReminderTime
        } else {
            prefs.standaloneOvernightCutoffTime
        }
        val title = if (target == ObserverTimeTarget.REMINDER) {
            stringResource(R.string.standalone_settings_reminder_title)
        } else {
            stringResource(R.string.settings_cutoff_title)
        }
        val pickerState = rememberTimePickerState(
            initialHour = initial.hour,
            initialMinute = initial.minute,
            is24Hour = DateFormat.is24HourFormat(context),
        )
        AlertDialog(
            onDismissRequest = { timeTargetName = null },
            title = { Text(title) },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                Button(onClick = {
                    if (target == ObserverTimeTarget.REMINDER) {
                        viewModel.setReminderTime(pickerState.hour, pickerState.minute)
                    } else {
                        viewModel.setOvernightCutoff(pickerState.hour, pickerState.minute)
                    }
                    timeTargetName = null
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { timeTargetName = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showLabelDialog) {
        var draft by rememberSaveable(prefs.standaloneObserverLabel) {
            mutableStateOf(prefs.standaloneObserverLabel)
        }
        AlertDialog(
            onDismissRequest = { showLabelDialog = false },
            title = { Text(stringResource(R.string.settings_observer_label_dialog_title)) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(32) },
                    label = { Text(stringResource(R.string.settings_observer_label_title)) },
                    placeholder = { Text(stringResource(R.string.observer_default_label)) },
                    singleLine = true,
                    supportingText = { Text(stringResource(R.string.settings_observer_label_dialog_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.setObserverLabel(draft)
                    showLabelDialog = false
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLabelDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showPasteLinkDialog) {
        PasteSetupLinkDialog(
            onDismiss = { showPasteLinkDialog = false },
            onSubmit = { link ->
                showPasteLinkDialog = false
                onSeedConfigUri(link)
            },
        )
    }

    if (showSwitchPrimaryDialog) {
        AlertDialog(
            onDismissRequest = { showSwitchPrimaryDialog = false },
            title = { Text(stringResource(R.string.standalone_settings_switch_primary_title)) },
            text = { Text(stringResource(R.string.standalone_settings_switch_primary_dialog_body)) },
            confirmButton = {
                Button(onClick = {
                    showSwitchPrimaryDialog = false
                    viewModel.switchToPrimaryMode()
                }) {
                    Text(stringResource(R.string.action_switch))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchPrimaryDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
