package ca.bralten.moodband

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ca.bralten.moodband.domain.model.UserPreferences
import ca.bralten.moodband.notifications.ReminderConstants
import ca.bralten.moodband.ui.analytics.InsightsScreen
import ca.bralten.moodband.ui.analytics.InsightsViewModel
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
import ca.bralten.moodband.ui.settings.IndicatorSettingsTarget
import ca.bralten.moodband.ui.settings.OrthogonalIndicatorsSettingsScreen
import ca.bralten.moodband.ui.settings.OrthogonalIndicatorsSettingsViewModel
import ca.bralten.moodband.ui.settings.SettingsScreen
import ca.bralten.moodband.ui.settings.SettingsViewModel
import ca.bralten.moodband.ui.theme.MoodbandTheme
import java.time.LocalDate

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
    @StringRes val labelRes: Int,
    val icon: ImageVector,
)

private val topLevelTabs = listOf(
    BottomNavTab(Routes.LOG, R.string.nav_log, Icons.Outlined.EditNote),
    BottomNavTab(Routes.HISTORY, R.string.nav_history, Icons.Outlined.CalendarMonth),
    BottomNavTab(Routes.INSIGHTS, R.string.nav_insights, Icons.Outlined.Analytics),
    BottomNavTab(Routes.SETTINGS, R.string.nav_settings, Icons.Outlined.Settings),
)

class MainActivity : ComponentActivity() {
    private val deepLinkTarget = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        deepLinkTarget.value = intent?.getStringExtra(ReminderConstants.EXTRA_DEEP_LINK_TARGET)

        val container = (application as MoodbandApplication).container
        setContent {
            val prefs by container.preferencesRepository.preferences.collectAsStateWithLifecycle(
                initialValue = UserPreferences(),
            )
            MoodbandTheme(dynamicColor = prefs.dynamicColorEnabled) {
                MoodbandRoot(
                    container = container,
                    deepLinkTarget = deepLinkTarget.value,
                    onConsumeDeepLink = { deepLinkTarget.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkTarget.value = intent.getStringExtra(ReminderConstants.EXTRA_DEEP_LINK_TARGET)
    }
}

@Composable
private fun MoodbandRoot(
    container: AppContainer,
    deepLinkTarget: String?,
    onConsumeDeepLink: () -> Unit,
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
        if (deepLinkTarget != null) {
            dailyLogViewModel.openFromDeepLink(deepLinkTarget)
            navigateToRoute(Routes.LOG)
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
                    ),
                )
                SettingsScreen(
                    viewModel = settingsVm,
                    healthConnectRepository = container.healthConnectRepository,
                    onNavigateToIndicators = { navController.navigate(Routes.INDICATORS) },
                    onNavigateToObserverIndicators = { navController.navigate(Routes.OBSERVER_INDICATORS) },
                    onNavigateToMedications = { navController.navigate(Routes.MEDICATIONS) },
                    onNavigateToExport = { navController.navigate(Routes.EXPORT) },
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
