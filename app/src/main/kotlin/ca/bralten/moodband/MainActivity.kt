package ca.bralten.moodband

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ca.bralten.moodband.data.exchange.CompanionSyncReminderEvaluator
import ca.bralten.moodband.data.exchange.CompanionSyncReminderState
import ca.bralten.moodband.data.exchange.MoodbandDecodeResult
import ca.bralten.moodband.data.exchange.MoodbandFileCodec
import ca.bralten.moodband.data.exchange.ObserverImportPreview
import ca.bralten.moodband.data.exchange.SeedConfigCodec
import ca.bralten.moodband.data.exchange.SeedConfigParseResult
import ca.bralten.moodband.data.exchange.SeedConfigPayload
import ca.bralten.moodband.data.exchange.SingleDayObsCodec
import ca.bralten.moodband.data.exchange.SingleDayObsParseResult
import ca.bralten.moodband.data.exchange.SyncRequestCodec
import ca.bralten.moodband.data.exchange.SyncRequestParseResult
import ca.bralten.moodband.data.exchange.SyncRequestPayload
import ca.bralten.moodband.domain.model.AppModality
import ca.bralten.moodband.domain.model.UserPreferences
import ca.bralten.moodband.notifications.ReminderConstants
import ca.bralten.moodband.ui.analytics.InsightsScreen
import ca.bralten.moodband.ui.analytics.InsightsViewModel
import ca.bralten.moodband.ui.exchange.ImportPreviewDialog
import ca.bralten.moodband.ui.exchange.RequestCompanionSyncDialog
import ca.bralten.moodband.ui.export.PdfExportScreen
import ca.bralten.moodband.ui.export.PdfExportViewModel
import ca.bralten.moodband.ui.history.HistoryScreen
import ca.bralten.moodband.ui.history.HistoryViewModel
import ca.bralten.moodband.ui.log.DailyLogScreen
import ca.bralten.moodband.ui.log.DailyLogViewModel
import ca.bralten.moodband.ui.medications.MedicationManagerScreen
import ca.bralten.moodband.ui.medications.MedicationManagerViewModel
import ca.bralten.moodband.ui.observer.ObserverCheckInScreen
import ca.bralten.moodband.ui.observer.ObserverCheckInViewModel
import ca.bralten.moodband.ui.observer.ObserverPairingGateScreen
import ca.bralten.moodband.ui.observer.StandaloneObserverRoot
import ca.bralten.moodband.ui.onboarding.RolePickerScreen
import ca.bralten.moodband.ui.settings.IndicatorSettingsTarget
import ca.bralten.moodband.ui.settings.OrthogonalIndicatorsSettingsScreen
import ca.bralten.moodband.ui.settings.OrthogonalIndicatorsSettingsViewModel
import ca.bralten.moodband.ui.settings.SettingsScreen
import ca.bralten.moodband.ui.settings.SettingsViewModel
import ca.bralten.moodband.ui.theme.MoodbandTheme
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object Routes {
    const val LOG = "log"
    const val HISTORY = "history"
    const val INSIGHTS = "insights"
    const val SETTINGS = "settings"
    const val INDICATORS = "indicators"
    const val OBSERVER_INDICATORS = "observer_indicators"
    const val MEDICATIONS = "medications"
    const val EXPORT = "export"
    const val PASS_THE_PHONE_OBSERVER = "observer_checkin/{dateIso}"

    fun passThePhoneObserver(date: LocalDate): String = "observer_checkin/$date"
}

private data class BottomNavTab(
    val route: String,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
)

private val topLevelTabs = listOf(
    BottomNavTab(Routes.LOG, R.string.nav_log, Icons.Outlined.EditNote),
    BottomNavTab(Routes.HISTORY, R.string.nav_history, Icons.Outlined.CalendarMonth),
    BottomNavTab(Routes.INSIGHTS, R.string.nav_insights, Icons.Outlined.Analytics),
    BottomNavTab(Routes.SETTINGS, R.string.nav_settings, Icons.Outlined.Settings),
)

private sealed interface SeedConfigDialogState {
    data class SameSubjectConfirm(val payload: SeedConfigPayload) : SeedConfigDialogState
    data class DifferentSubjectConfirm(val payload: SeedConfigPayload) : SeedConfigDialogState
    data class SwitchFromPrimaryConfirm(val payload: SeedConfigPayload) : SeedConfigDialogState
}

class MainActivity : ComponentActivity() {
    private val deepLinkTarget = mutableStateOf<String?>(null)
    private val pendingSeedConfigUri = mutableStateOf<String?>(null)
    private val pendingSingleDayObsUri = mutableStateOf<String?>(null)
    private val pendingSyncRequestUri = mutableStateOf<String?>(null)
    private val pendingImportFileUri = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntent(intent)

        val container = (application as MoodbandApplication).container
        setContent {
            val prefs by container.preferencesRepository.preferences.collectAsStateWithLifecycle(
                initialValue = null,
            )
            val scope = rememberCoroutineScope()
            var errorDialogMessage by remember { mutableStateOf<String?>(null) }
            var seedDialogState by remember { mutableStateOf<SeedConfigDialogState?>(null) }
            var importPreview by remember { mutableStateOf<ObserverImportPreview?>(null) }
            var isCommittingImport by remember { mutableStateOf(false) }
            var pendingImportSwitchToPrimary by remember { mutableStateOf<Uri?>(null) }
            var pendingSingleDaySwitchToPrimary by remember { mutableStateOf<String?>(null) }
            var activeSyncRequestForStandalone by remember { mutableStateOf<SyncRequestPayload?>(null) }
            var mismatchSyncRequestForStandalone by remember { mutableStateOf<SyncRequestPayload?>(null) }
            var syncRequestSwitchToObserver by remember { mutableStateOf<SyncRequestPayload?>(null) }
            var notificationSyncDialogState by remember { mutableStateOf<CompanionSyncReminderState?>(null) }

            fun toast(message: String) {
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
            }

            fun applySeedConfig(payload: SeedConfigPayload, applyIndicators: Boolean) {
                scope.launch {
                    container.preferencesRepository.applySeedConfig(
                        subjectId = payload.subjectId,
                        indicators = payload.indicators,
                        overnightCutoffMinutes = payload.overnightCutoffMinutes,
                        applyIndicators = applyIndicators,
                    )
                    container.reminderScheduler.syncSchedules(container.preferencesRepository.getCurrent())
                    val baseMsg = getString(R.string.seed_config_paired_success)
                    val fullMsg = if (payload.unknownIndicatorIds.isNotEmpty()) {
                        "$baseMsg (${payload.unknownIndicatorIds.size} newer indicator(s) skipped)"
                    } else {
                        baseMsg
                    }
                    toast(fullMsg)
                }
            }

            fun handleSeedConfigUri(rawUri: String, currentPrefs: UserPreferences) {
                when (val parsed = SeedConfigCodec.parse(rawUri)) {
                    is SeedConfigParseResult.Error -> {
                        errorDialogMessage = parsed.message
                    }
                    is SeedConfigParseResult.Success -> {
                        val payload = parsed.payload
                        when {
                            !currentPrefs.hasCompletedModalityChoice ||
                                (currentPrefs.appModality == AppModality.STANDALONE_OBSERVER &&
                                    !currentPrefs.isStandalonePaired) -> {
                                applySeedConfig(payload, applyIndicators = true)
                            }
                            currentPrefs.appModality == AppModality.STANDALONE_OBSERVER &&
                                currentPrefs.pairedSubjectId == payload.subjectId -> {
                                seedDialogState = SeedConfigDialogState.SameSubjectConfirm(payload)
                            }
                            currentPrefs.appModality == AppModality.STANDALONE_OBSERVER -> {
                                seedDialogState = SeedConfigDialogState.DifferentSubjectConfirm(payload)
                            }
                            else -> {
                                seedDialogState = SeedConfigDialogState.SwitchFromPrimaryConfirm(payload)
                            }
                        }
                    }
                }
            }

            fun handleImportFileUri(uri: Uri, currentPrefs: UserPreferences) {
                if (currentPrefs.appModality == AppModality.STANDALONE_OBSERVER) {
                    pendingImportSwitchToPrimary = uri
                    return
                }
                scope.launch {
                    val bytes = withContext(Dispatchers.IO) {
                        runCatching {
                            contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        }.getOrNull()
                    }
                    if (bytes == null) {
                        errorDialogMessage = getString(R.string.import_error_unreadable_file)
                        return@launch
                    }
                    when (val decoded = MoodbandFileCodec.decode(bytes)) {
                        is MoodbandDecodeResult.Error -> {
                            errorDialogMessage = decoded.message
                        }
                        is MoodbandDecodeResult.Success -> {
                            val localSubjectId = currentPrefs.localSubjectId.ifBlank {
                                container.preferencesRepository.ensureIdentityInitialized(hasExistingUserData = true)
                                container.preferencesRepository.getCurrent().localSubjectId
                            }
                            importPreview = container.observerSyncManager.analyzeImport(
                                envelope = decoded.envelope,
                                localSubjectId = localSubjectId,
                            )
                        }
                    }
                }
            }

            fun handleSingleDayObsUri(rawUri: String, currentPrefs: UserPreferences) {
                when (val parsed = SingleDayObsCodec.parse(rawUri)) {
                    is SingleDayObsParseResult.Error -> {
                        errorDialogMessage = parsed.message
                    }
                    is SingleDayObsParseResult.Success -> {
                        if (currentPrefs.appModality == AppModality.STANDALONE_OBSERVER) {
                            pendingSingleDaySwitchToPrimary = rawUri
                            return
                        }
                        scope.launch {
                            val localSubjectId = currentPrefs.localSubjectId.ifBlank {
                                container.preferencesRepository.ensureIdentityInitialized(hasExistingUserData = true)
                                container.preferencesRepository.getCurrent().localSubjectId
                            }
                            val envelope = SingleDayObsCodec.toBatchEnvelope(parsed.payload)
                            importPreview = container.observerSyncManager.analyzeImport(
                                envelope = envelope,
                                localSubjectId = localSubjectId,
                            )
                        }
                    }
                }
            }

            fun handleSyncRequestUri(rawUri: String, currentPrefs: UserPreferences) {
                when (val parsed = SyncRequestCodec.parse(rawUri)) {
                    is SyncRequestParseResult.Error -> {
                        errorDialogMessage = parsed.message
                    }
                    is SyncRequestParseResult.Success -> {
                        val payload = parsed.payload
                        when {
                            currentPrefs.appModality == AppModality.STANDALONE_OBSERVER &&
                                !currentPrefs.isStandalonePaired -> {
                                errorDialogMessage = getString(R.string.sync_request_pairing_required)
                            }
                            currentPrefs.appModality == AppModality.STANDALONE_OBSERVER &&
                                currentPrefs.pairedSubjectId != payload.subjectId -> {
                                mismatchSyncRequestForStandalone = payload
                            }
                            currentPrefs.appModality == AppModality.STANDALONE_OBSERVER -> {
                                activeSyncRequestForStandalone = payload
                            }
                            currentPrefs.isStandalonePaired -> {
                                syncRequestSwitchToObserver = payload
                            }
                            else -> {
                                errorDialogMessage = getString(R.string.sync_request_companion_only_info)
                            }
                        }
                    }
                }
            }

            fun handleMoodbandUri(rawUri: String, currentPrefs: UserPreferences) {
                val parsed = runCatching { java.net.URI(rawUri.trim()) }.getOrNull()
                if (parsed != null && SingleDayObsCodec.SCHEME.equals(parsed.scheme, ignoreCase = true)) {
                    when {
                        SingleDayObsCodec.HOST_OBS.equals(parsed.host, ignoreCase = true) ->
                            handleSingleDayObsUri(rawUri, currentPrefs)
                        SyncRequestCodec.HOST_SYNC.equals(parsed.host, ignoreCase = true) ->
                            handleSyncRequestUri(rawUri, currentPrefs)
                        else -> handleSeedConfigUri(rawUri, currentPrefs)
                    }
                } else {
                    handleSeedConfigUri(rawUri, currentPrefs)
                }
            }

            // Dispatch queued incoming deep links / files once DataStore preferences are ready.
            LaunchedEffect(prefs != null, pendingSeedConfigUri.value) {
                val loadedPrefs = prefs ?: return@LaunchedEffect
                val uri = pendingSeedConfigUri.value ?: return@LaunchedEffect
                pendingSeedConfigUri.value = null
                handleSeedConfigUri(uri, loadedPrefs)
            }

            LaunchedEffect(prefs != null, pendingSingleDayObsUri.value) {
                val loadedPrefs = prefs ?: return@LaunchedEffect
                val uri = pendingSingleDayObsUri.value ?: return@LaunchedEffect
                pendingSingleDayObsUri.value = null
                handleSingleDayObsUri(uri, loadedPrefs)
            }

            LaunchedEffect(prefs != null, pendingSyncRequestUri.value) {
                val loadedPrefs = prefs ?: return@LaunchedEffect
                val uri = pendingSyncRequestUri.value ?: return@LaunchedEffect
                pendingSyncRequestUri.value = null
                handleSyncRequestUri(uri, loadedPrefs)
            }

            LaunchedEffect(prefs != null, deepLinkTarget.value) {
                val loadedPrefs = prefs ?: return@LaunchedEffect
                if (deepLinkTarget.value == ReminderConstants.TARGET_SYNC_REQUEST &&
                    loadedPrefs.appModality == AppModality.PRIMARY
                ) {
                    deepLinkTarget.value = null
                    val statuses = if (loadedPrefs.localSubjectId.isNotBlank()) {
                        container.observerLogRepository.getCompanionSyncStatuses(loadedPrefs.localSubjectId)
                    } else {
                        emptyList()
                    }
                    notificationSyncDialogState = CompanionSyncReminderEvaluator.evaluate(
                        statuses = statuses,
                        thresholdDays = loadedPrefs.companionSyncReminderDays,
                        today = LocalDate.now(container.clock),
                        reminderEnabledAtEpochMillis = loadedPrefs.companionSyncReminderEnabledAtEpochMillis,
                        nowEpochMillis = container.clock.millis(),
                    )
                }
            }

            LaunchedEffect(prefs != null, pendingImportFileUri.value) {
                val loadedPrefs = prefs ?: return@LaunchedEffect
                val uri = pendingImportFileUri.value ?: return@LaunchedEffect
                pendingImportFileUri.value = null
                handleImportFileUri(uri, loadedPrefs)
            }

            MoodbandTheme(dynamicColor = prefs?.dynamicColorEnabled ?: true) {
                val currentPrefs = prefs
                if (currentPrefs == null) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
                } else {
                    when {
                        !currentPrefs.hasCompletedModalityChoice -> {
                            RolePickerScreen(
                                onSelectModality = { chosen ->
                                    scope.launch {
                                        container.preferencesRepository.setAppModality(
                                            modality = chosen,
                                            markChoiceCompleted = true,
                                        )
                                        container.reminderScheduler.syncSchedules(
                                            container.preferencesRepository.getCurrent(),
                                        )
                                    }
                                },
                            )
                        }
                        currentPrefs.appModality == AppModality.STANDALONE_OBSERVER &&
                            !currentPrefs.isStandalonePaired -> {
                            ObserverPairingGateScreen(
                                onSeedConfigUri = { raw -> handleSeedConfigUri(raw, currentPrefs) },
                                onSwitchToPrimaryMode = {
                                    scope.launch {
                                        container.preferencesRepository.setAppModality(
                                            modality = AppModality.PRIMARY,
                                            markChoiceCompleted = true,
                                        )
                                        container.reminderScheduler.syncSchedules(
                                            container.preferencesRepository.getCurrent(),
                                        )
                                    }
                                },
                            )
                        }
                        currentPrefs.appModality == AppModality.STANDALONE_OBSERVER -> {
                            StandaloneObserverRoot(
                                container = container,
                                deepLinkTarget = deepLinkTarget.value,
                                onConsumeDeepLink = { deepLinkTarget.value = null },
                                onSeedConfigUri = { raw -> handleMoodbandUri(raw, currentPrefs) },
                                pendingSyncRequest = activeSyncRequestForStandalone,
                                onConsumeSyncRequest = { activeSyncRequestForStandalone = null },
                            )
                        }
                        else -> {
                            MoodbandRoot(
                                container = container,
                                deepLinkTarget = deepLinkTarget.value,
                                onConsumeDeepLink = { deepLinkTarget.value = null },
                                onImportMoodbandUri = { uri -> handleImportFileUri(uri, currentPrefs) },
                                onHandleObserverUri = { raw -> handleMoodbandUri(raw, currentPrefs) },
                            )
                        }
                    }

                    // Global Seed Config dialogs
                    when (val dialog = seedDialogState) {
                        is SeedConfigDialogState.SameSubjectConfirm -> {
                            AlertDialog(
                                onDismissRequest = { seedDialogState = null },
                                title = { Text(stringResource(R.string.repair_same_title)) },
                                text = {
                                    Text(
                                        stringResource(
                                            R.string.repair_same_body,
                                            dialog.payload.indicators.size,
                                        ),
                                    )
                                },
                                confirmButton = {
                                    Button(onClick = {
                                        seedDialogState = null
                                        applySeedConfig(dialog.payload, applyIndicators = true)
                                    }) {
                                        Text(stringResource(R.string.repair_apply_defaults))
                                    }
                                },
                                dismissButton = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = { seedDialogState = null }) {
                                            Text(stringResource(R.string.action_cancel))
                                        }
                                        TextButton(onClick = {
                                            seedDialogState = null
                                            applySeedConfig(dialog.payload, applyIndicators = false)
                                        }) {
                                            Text(stringResource(R.string.repair_keep_mine))
                                        }
                                    }
                                },
                            )
                        }
                        is SeedConfigDialogState.DifferentSubjectConfirm -> {
                            AlertDialog(
                                onDismissRequest = { seedDialogState = null },
                                title = { Text(stringResource(R.string.repair_diff_title)) },
                                text = { Text(stringResource(R.string.repair_diff_body)) },
                                confirmButton = {
                                    Button(onClick = {
                                        seedDialogState = null
                                        applySeedConfig(dialog.payload, applyIndicators = true)
                                    }) {
                                        Text(stringResource(R.string.repair_switch_and_pair))
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { seedDialogState = null }) {
                                        Text(stringResource(R.string.action_cancel))
                                    }
                                },
                            )
                        }
                        is SeedConfigDialogState.SwitchFromPrimaryConfirm -> {
                            AlertDialog(
                                onDismissRequest = { seedDialogState = null },
                                title = { Text(stringResource(R.string.repair_from_primary_title)) },
                                text = { Text(stringResource(R.string.repair_from_primary_body)) },
                                confirmButton = {
                                    Button(onClick = {
                                        seedDialogState = null
                                        applySeedConfig(dialog.payload, applyIndicators = true)
                                    }) {
                                        Text(stringResource(R.string.repair_switch_and_pair))
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { seedDialogState = null }) {
                                        Text(stringResource(R.string.action_cancel))
                                    }
                                },
                            )
                        }
                        null -> Unit
                    }

                    // Global .moodband Import Preview dialog
                    importPreview?.let { preview ->
                        ImportPreviewDialog(
                            preview = preview,
                            isCommitting = isCommittingImport,
                            onDismiss = { importPreview = null },
                            onConfirmImport = {
                                scope.launch {
                                    isCommittingImport = true
                                    try {
                                        val localSubjectId = container.preferencesRepository.getCurrent().localSubjectId
                                        val result = container.observerSyncManager.commitImport(
                                            envelope = preview.envelope,
                                            localSubjectId = localSubjectId,
                                        )
                                        importPreview = null
                                        toast(
                                            getString(
                                                R.string.import_result_toast,
                                                result.newCount,
                                                result.updatedCount,
                                                result.skippedCount,
                                            ),
                                        )
                                    } finally {
                                        isCommittingImport = false
                                    }
                                }
                            },
                        )
                    }

                    pendingImportSwitchToPrimary?.let { pendingUri ->
                        AlertDialog(
                            onDismissRequest = { pendingImportSwitchToPrimary = null },
                            title = { Text(stringResource(R.string.import_wrong_mode_title)) },
                            text = { Text(stringResource(R.string.import_wrong_mode_body)) },
                            confirmButton = {
                                Button(onClick = {
                                    pendingImportSwitchToPrimary = null
                                    scope.launch {
                                        container.preferencesRepository.setAppModality(
                                            modality = AppModality.PRIMARY,
                                            markChoiceCompleted = true,
                                        )
                                        container.reminderScheduler.syncSchedules(
                                            container.preferencesRepository.getCurrent(),
                                        )
                                        pendingImportFileUri.value = pendingUri
                                    }
                                }) {
                                    Text(stringResource(R.string.action_switch))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingImportSwitchToPrimary = null }) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                            },
                        )
                    }

                    pendingSingleDaySwitchToPrimary?.let { pendingObsUri ->
                        AlertDialog(
                            onDismissRequest = { pendingSingleDaySwitchToPrimary = null },
                            title = { Text(stringResource(R.string.single_obs_wrong_mode_title)) },
                            text = { Text(stringResource(R.string.single_obs_wrong_mode_body)) },
                            confirmButton = {
                                Button(onClick = {
                                    pendingSingleDaySwitchToPrimary = null
                                    scope.launch {
                                        container.preferencesRepository.setAppModality(
                                            modality = AppModality.PRIMARY,
                                            markChoiceCompleted = true,
                                        )
                                        container.reminderScheduler.syncSchedules(
                                            container.preferencesRepository.getCurrent(),
                                        )
                                        pendingSingleDayObsUri.value = pendingObsUri
                                    }
                                }) {
                                    Text(stringResource(R.string.action_switch))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingSingleDaySwitchToPrimary = null }) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                            },
                        )
                    }

                    mismatchSyncRequestForStandalone?.let { payload ->
                        AlertDialog(
                            onDismissRequest = { mismatchSyncRequestForStandalone = null },
                            title = { Text(stringResource(R.string.sync_request_mismatch_title)) },
                            text = { Text(stringResource(R.string.sync_request_mismatch_body)) },
                            confirmButton = {
                                Button(onClick = {
                                    mismatchSyncRequestForStandalone = null
                                    activeSyncRequestForStandalone = payload
                                }) {
                                    Text(stringResource(R.string.sync_request_open_sync_anyway))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { mismatchSyncRequestForStandalone = null }) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                            },
                        )
                    }

                    syncRequestSwitchToObserver?.let { payload ->
                        AlertDialog(
                            onDismissRequest = { syncRequestSwitchToObserver = null },
                            title = { Text(stringResource(R.string.sync_request_wrong_mode_title)) },
                            text = { Text(stringResource(R.string.sync_request_wrong_mode_body)) },
                            confirmButton = {
                                Button(onClick = {
                                    syncRequestSwitchToObserver = null
                                    scope.launch {
                                        container.preferencesRepository.setAppModality(
                                            modality = AppModality.STANDALONE_OBSERVER,
                                            markChoiceCompleted = true,
                                        )
                                        container.reminderScheduler.syncSchedules(
                                            container.preferencesRepository.getCurrent(),
                                        )
                                        activeSyncRequestForStandalone = payload
                                    }
                                }) {
                                    Text(stringResource(R.string.action_switch))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { syncRequestSwitchToObserver = null }) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                            },
                        )
                    }

                    notificationSyncDialogState?.let { syncState ->
                        RequestCompanionSyncDialog(
                            subjectId = currentPrefs.localSubjectId,
                            staleCompanions = syncState.staleCompanions,
                            thresholdDays = syncState.thresholdDays,
                            onDismiss = { notificationSyncDialogState = null },
                            onSnooze = {
                                scope.launch {
                                    val snoozeUntil = container.clock.millis() +
                                        CompanionSyncReminderEvaluator.SNOOZE_DAYS * 86_400_000L
                                    container.preferencesRepository
                                        .setCompanionSyncBannerSnoozedUntilEpochMillis(snoozeUntil)
                                }
                            },
                        )
                    }

                    errorDialogMessage?.let { msg ->
                        AlertDialog(
                            onDismissRequest = { errorDialogMessage = null },
                            title = { Text(stringResource(R.string.error_dialog_title)) },
                            text = { Text(msg) },
                            confirmButton = {
                                Button(onClick = { errorDialogMessage = null }) {
                                    Text(stringResource(R.string.action_done))
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(ReminderConstants.EXTRA_DEEP_LINK_TARGET)?.let { target ->
            deepLinkTarget.value = target
            intent.removeExtra(ReminderConstants.EXTRA_DEEP_LINK_TARGET)
        }
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val data = intent.data ?: return
                if (SeedConfigCodec.SCHEME.equals(data.scheme, ignoreCase = true) &&
                    SeedConfigCodec.HOST_CONFIG.equals(data.host, ignoreCase = true)
                ) {
                    pendingSeedConfigUri.value = data.toString()
                } else if (SingleDayObsCodec.SCHEME.equals(data.scheme, ignoreCase = true) &&
                    SingleDayObsCodec.HOST_OBS.equals(data.host, ignoreCase = true)
                ) {
                    pendingSingleDayObsUri.value = data.toString()
                } else if (SyncRequestCodec.SCHEME.equals(data.scheme, ignoreCase = true) &&
                    SyncRequestCodec.HOST_SYNC.equals(data.host, ignoreCase = true)
                ) {
                    pendingSyncRequestUri.value = data.toString()
                } else {
                    pendingImportFileUri.value = data
                }
            }
            Intent.ACTION_SEND -> {
                val streamUri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (streamUri != null) {
                    pendingImportFileUri.value = streamUri
                }
            }
        }
    }
}

@Composable
private fun MoodbandRoot(
    container: AppContainer,
    deepLinkTarget: String?,
    onConsumeDeepLink: () -> Unit,
    onImportMoodbandUri: (Uri) -> Unit,
    onHandleObserverUri: (String) -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val dailyLogViewModel: DailyLogViewModel = viewModel(
        factory = DailyLogViewModel.Factory(
            moodLogRepository = container.moodLogRepository,
            observerLogRepository = container.observerLogRepository,
            medicationRepository = container.medicationRepository,
            preferencesRepository = container.preferencesRepository,
            healthConnectRepository = container.healthConnectRepository,
            clock = container.clock,
        ),
    )
    val dailyLogState by dailyLogViewModel.uiState.collectAsStateWithLifecycle()
    var pendingTabNavigation by rememberSaveable { mutableStateOf<String?>(null) }

    fun navigateToRoute(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(deepLinkTarget) {
        if (deepLinkTarget == ReminderConstants.TARGET_MOOD || deepLinkTarget == ReminderConstants.TARGET_SLEEP) {
            dailyLogViewModel.openFromDeepLink(deepLinkTarget)
            navigateToRoute(Routes.LOG)
            onConsumeDeepLink()
        } else if (deepLinkTarget != null) {
            onConsumeDeepLink()
        }
    }

    val showBottomBar = currentRoute in topLevelTabs.map { it.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    for (tab in topLevelTabs) {
                        val label = stringResource(tab.labelRes)
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                if (currentRoute == Routes.LOG && tab.route != Routes.LOG && dailyLogState.isDirty) {
                                    pendingTabNavigation = tab.route
                                } else {
                                    navigateToRoute(tab.route)
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = label) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.LOG,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.LOG) {
                DailyLogScreen(
                    viewModel = dailyLogViewModel,
                    healthConnectPermissions = container.healthConnectRepository.requiredPermissions,
                    onNavigateToIndicators = { navController.navigate(Routes.INDICATORS) },
                    onNavigateToMedications = { navController.navigate(Routes.MEDICATIONS) },
                    onOpenPassThePhoneObserver = { date ->
                        navController.navigate(Routes.passThePhoneObserver(date))
                    },
                )
            }
            composable(Routes.HISTORY) {
                val historyVm: HistoryViewModel = viewModel(
                    factory = HistoryViewModel.Factory(
                        moodLogRepository = container.moodLogRepository,
                        preferencesRepository = container.preferencesRepository,
                        observerLogRepository = container.observerLogRepository,
                        clock = container.clock,
                    ),
                )
                HistoryScreen(
                    viewModel = historyVm,
                    onOpenDate = { date ->
                        dailyLogViewModel.selectDate(date)
                        navigateToRoute(Routes.LOG)
                    },
                )
            }
            composable(Routes.INSIGHTS) {
                val insightsVm: InsightsViewModel = viewModel(
                    factory = InsightsViewModel.Factory(
                        moodLogRepository = container.moodLogRepository,
                        preferencesRepository = container.preferencesRepository,
                        observerLogRepository = container.observerLogRepository,
                        clock = container.clock,
                    ),
                )
                InsightsScreen(
                    viewModel = insightsVm,
                    onOpenExport = { navController.navigate(Routes.EXPORT) },
                )
            }
            composable(Routes.SETTINGS) {
                val settingsVm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        preferencesRepository = container.preferencesRepository,
                        medicationRepository = container.medicationRepository,
                        moodLogRepository = container.moodLogRepository,
                        healthConnectRepository = container.healthConnectRepository,
                        healthConnectSleepDebugExporter = container.healthConnectSleepDebugExporter,
                        reminderScheduler = container.reminderScheduler,
                        observerLogRepository = container.observerLogRepository,
                        clock = container.clock,
                    ),
                )
                SettingsScreen(
                    viewModel = settingsVm,
                    healthConnectRepository = container.healthConnectRepository,
                    onNavigateToIndicators = { navController.navigate(Routes.INDICATORS) },
                    onNavigateToObserverIndicators = { navController.navigate(Routes.OBSERVER_INDICATORS) },
                    onNavigateToMedications = { navController.navigate(Routes.MEDICATIONS) },
                    onNavigateToExport = { navController.navigate(Routes.EXPORT) },
                    onImportMoodbandUri = onImportMoodbandUri,
                    onHandleObserverUri = onHandleObserverUri,
                )
            }
            composable(Routes.INDICATORS) {
                val indicatorsVm: OrthogonalIndicatorsSettingsViewModel = viewModel(
                    factory = OrthogonalIndicatorsSettingsViewModel.Factory(
                        preferencesRepository = container.preferencesRepository,
                        target = IndicatorSettingsTarget.PRIMARY,
                    ),
                )
                OrthogonalIndicatorsSettingsScreen(
                    viewModel = indicatorsVm,
                    onNavigateBack = { navController.popBackStack() },
                    target = IndicatorSettingsTarget.PRIMARY,
                )
            }
            composable(Routes.OBSERVER_INDICATORS) {
                val observerIndicatorsVm: OrthogonalIndicatorsSettingsViewModel = viewModel(
                    factory = OrthogonalIndicatorsSettingsViewModel.Factory(
                        preferencesRepository = container.preferencesRepository,
                        target = IndicatorSettingsTarget.PASS_THE_PHONE_OBSERVER,
                    ),
                )
                OrthogonalIndicatorsSettingsScreen(
                    viewModel = observerIndicatorsVm,
                    onNavigateBack = { navController.popBackStack() },
                    target = IndicatorSettingsTarget.PASS_THE_PHONE_OBSERVER,
                )
            }
            composable(
                route = Routes.PASS_THE_PHONE_OBSERVER,
                arguments = listOf(navArgument("dateIso") { type = NavType.StringType }),
            ) { entry ->
                val dateIso = entry.arguments?.getString("dateIso")
                val targetDate = dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?: LocalDate.now(container.clock)
                val observerVm: ObserverCheckInViewModel = viewModel(
                    factory = ObserverCheckInViewModel.Factory(
                        date = targetDate,
                        observerLogRepository = container.observerLogRepository,
                        preferencesRepository = container.preferencesRepository,
                    ),
                )
                ObserverCheckInScreen(
                    viewModel = observerVm,
                    onFinished = { navController.popBackStack() },
                )
            }
            composable(Routes.MEDICATIONS) {
                val medsVm: MedicationManagerViewModel = viewModel(
                    factory = MedicationManagerViewModel.Factory(container.medicationRepository),
                )
                MedicationManagerScreen(
                    viewModel = medsVm,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable(Routes.EXPORT) {
                val exportVm: PdfExportViewModel = viewModel(
                    factory = PdfExportViewModel.Factory(
                        moodLogRepository = container.moodLogRepository,
                        preferencesRepository = container.preferencesRepository,
                        pdfReportGenerator = container.pdfReportGenerator,
                        csvReportGenerator = container.csvReportGenerator,
                        observerLogRepository = container.observerLogRepository,
                        clock = container.clock,
                    ),
                )
                PdfExportScreen(
                    viewModel = exportVm,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }
    }

    pendingTabNavigation?.let { targetRoute ->
        AlertDialog(
            onDismissRequest = { pendingTabNavigation = null },
            title = { Text(stringResource(R.string.dialog_unsaved_title)) },
            text = { Text(stringResource(R.string.dialog_unsaved_leave_body, dailyLogState.selectedDate.toString())) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingTabNavigation = null
                        dailyLogViewModel.saveCurrentEntry {
                            navigateToRoute(targetRoute)
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_save_and_leave))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingTabNavigation = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            pendingTabNavigation = null
                            dailyLogViewModel.discardUnsavedChanges()
                            navigateToRoute(targetRoute)
                        },
                    ) {
                        Text(stringResource(R.string.action_discard))
                    }
                }
            },
        )
    }
}
