package ca.bralten.moodband.ui.observer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ca.bralten.moodband.AppContainer
import ca.bralten.moodband.R
import ca.bralten.moodband.data.exchange.SyncRequestPayload
import ca.bralten.moodband.notifications.ReminderConstants
import ca.bralten.moodband.ui.settings.IndicatorSettingsTarget
import ca.bralten.moodband.ui.settings.OrthogonalIndicatorsSettingsScreen
import ca.bralten.moodband.ui.settings.OrthogonalIndicatorsSettingsViewModel

private object ObserverRoutes {
    const val LOG = "obs_log"
    const val HISTORY = "obs_history"
    const val SYNC = "obs_sync"
    const val SETTINGS = "obs_settings"
    const val INDICATORS = "obs_indicators"
}

private data class ObserverBottomNavTab(
    val route: String,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
)

private val observerTabs = listOf(
    ObserverBottomNavTab(ObserverRoutes.LOG, R.string.nav_log, Icons.Outlined.EditNote),
    ObserverBottomNavTab(ObserverRoutes.HISTORY, R.string.nav_history, Icons.Outlined.CalendarMonth),
    ObserverBottomNavTab(ObserverRoutes.SYNC, R.string.nav_sync, Icons.Outlined.Sync),
    ObserverBottomNavTab(ObserverRoutes.SETTINGS, R.string.nav_settings, Icons.Outlined.Settings),
)

@Composable
fun StandaloneObserverRoot(
    container: AppContainer,
    deepLinkTarget: String?,
    onConsumeDeepLink: () -> Unit,
    onSeedConfigUri: (String) -> Unit,
    pendingSyncRequest: SyncRequestPayload? = null,
    onConsumeSyncRequest: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val logViewModel: StandaloneObserverLogViewModel = viewModel(
        factory = StandaloneObserverLogViewModel.Factory(
            observerLogRepository = container.observerLogRepository,
            preferencesRepository = container.preferencesRepository,
            clock = container.clock,
        ),
    )
    val logState by logViewModel.uiState.collectAsStateWithLifecycle()
    var pendingTabNavigation by rememberSaveable { mutableStateOf<String?>(null) }
    var activeSyncPromptDays by rememberSaveable { mutableStateOf<Int?>(null) }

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
        if (deepLinkTarget == ReminderConstants.TARGET_OBSERVER) {
            logViewModel.openEffectiveToday()
            navigateToRoute(ObserverRoutes.LOG)
            onConsumeDeepLink()
        } else if (deepLinkTarget != null) {
            onConsumeDeepLink()
        }
    }

    LaunchedEffect(pendingSyncRequest) {
        if (pendingSyncRequest != null) {
            activeSyncPromptDays = pendingSyncRequest.requestedWindowDays ?: 21
            if (currentRoute == ObserverRoutes.LOG && logState.isDirty) {
                pendingTabNavigation = ObserverRoutes.SYNC
            } else {
                navigateToRoute(ObserverRoutes.SYNC)
            }
            onConsumeSyncRequest()
        }
    }

    val showBottomBar = currentRoute in observerTabs.map { it.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    for (tab in observerTabs) {
                        val label = stringResource(tab.labelRes)
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                if (currentRoute == ObserverRoutes.LOG &&
                                    tab.route != ObserverRoutes.LOG &&
                                    logState.isDirty
                                ) {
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
            startDestination = ObserverRoutes.LOG,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(ObserverRoutes.LOG) {
                StandaloneObserverLogScreen(
                    viewModel = logViewModel,
                    onNavigateToIndicators = { navController.navigate(ObserverRoutes.INDICATORS) },
                )
            }
            composable(ObserverRoutes.HISTORY) {
                val historyVm: StandaloneObserverHistoryViewModel = viewModel(
                    factory = StandaloneObserverHistoryViewModel.Factory(
                        observerLogRepository = container.observerLogRepository,
                        preferencesRepository = container.preferencesRepository,
                        clock = container.clock,
                    ),
                )
                StandaloneObserverHistoryScreen(
                    viewModel = historyVm,
                    onOpenDate = { date ->
                        logViewModel.selectDate(date)
                        navigateToRoute(ObserverRoutes.LOG)
                    },
                )
            }
            composable(ObserverRoutes.SYNC) {
                val syncVm: StandaloneObserverSyncViewModel = viewModel(
                    factory = StandaloneObserverSyncViewModel.Factory(
                        observerLogRepository = container.observerLogRepository,
                        preferencesRepository = container.preferencesRepository,
                        observerSyncManager = container.observerSyncManager,
                        clock = container.clock,
                    ),
                )
                StandaloneObserverSyncScreen(
                    viewModel = syncVm,
                    syncRequestPromptDays = activeSyncPromptDays,
                    onDismissSyncRequestPrompt = { activeSyncPromptDays = null },
                )
            }
            composable(ObserverRoutes.SETTINGS) {
                val settingsVm: StandaloneObserverSettingsViewModel = viewModel(
                    factory = StandaloneObserverSettingsViewModel.Factory(
                        preferencesRepository = container.preferencesRepository,
                        reminderScheduler = container.reminderScheduler,
                    ),
                )
                StandaloneObserverSettingsScreen(
                    viewModel = settingsVm,
                    onNavigateToIndicators = { navController.navigate(ObserverRoutes.INDICATORS) },
                    onSeedConfigUri = onSeedConfigUri,
                )
            }
            composable(ObserverRoutes.INDICATORS) {
                val indicatorsVm: OrthogonalIndicatorsSettingsViewModel = viewModel(
                    factory = OrthogonalIndicatorsSettingsViewModel.Factory(
                        preferencesRepository = container.preferencesRepository,
                        target = IndicatorSettingsTarget.STANDALONE_OBSERVER,
                    ),
                )
                OrthogonalIndicatorsSettingsScreen(
                    viewModel = indicatorsVm,
                    onNavigateBack = { navController.popBackStack() },
                    target = IndicatorSettingsTarget.STANDALONE_OBSERVER,
                )
            }
        }
    }

    pendingTabNavigation?.let { targetRoute ->
        AlertDialog(
            onDismissRequest = { pendingTabNavigation = null },
            title = { Text(stringResource(R.string.dialog_unsaved_title)) },
            text = { Text(stringResource(R.string.dialog_unsaved_leave_body, logState.selectedDate.toString())) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingTabNavigation = null
                        logViewModel.saveCurrentEntry { navigateToRoute(targetRoute) }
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
                            logViewModel.discardUnsavedChanges()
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
