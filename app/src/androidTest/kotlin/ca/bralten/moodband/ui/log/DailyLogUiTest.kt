package ca.bralten.moodband.ui.log

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.bralten.moodband.data.health.HealthConnectSleepRepository
import ca.bralten.moodband.data.local.MoodbandDatabase
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.data.repository.MedicationRepository
import ca.bralten.moodband.data.repository.MoodLogRepository
import ca.bralten.moodband.domain.model.MedicationMaster
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.ui.theme.MoodbandTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DailyLogUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: MoodbandDatabase
    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var medRepo: MedicationRepository
    private lateinit var logRepo: MoodLogRepository
    private lateinit var hcRepo: HealthConnectSleepRepository
    private lateinit var viewModelStore: ViewModelStore
    private val fixedClock = Clock.fixed(Instant.parse("2026-11-26T16:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        viewModelStore = ViewModelStore()
        db = Room.inMemoryDatabaseBuilder(context, MoodbandDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsRepo = UserPreferencesRepository(context)
        medRepo = MedicationRepository(db.medicationMasterDao())
        logRepo = MoodLogRepository(db.dailyLogDao(), fixedClock)
        hcRepo = HealthConnectSleepRepository(context)

        runBlocking {
            prefsRepo.setDefaultMoodLoggingMode(MoodLoggingMode.FULL_DAY)
            prefsRepo.setSleepTrackingMode(SleepTrackingMode.MANUAL)
            prefsRepo.setEnabledIndicators(emptySet())
            medRepo.saveMedication(
                MedicationMaster(
                    name = "Quetiapine",
                    unit = "mg",
                    isScheduled = false,
                    scheduledDefaultDose = null,
                    scheduledDefaultNote = "",
                    isPrn = true,
                    prnSingleDose = 25.0,
                ),
            )
        }
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        composeRule.waitForIdle()
        db.close()
    }

    private fun createViewModel(): DailyLogViewModel {
        return ViewModelProvider(
            viewModelStore,
            DailyLogViewModel.Factory(
                moodLogRepository = logRepo,
                medicationRepository = medRepo,
                preferencesRepository = prefsRepo,
                healthConnectRepository = hcRepo,
                clock = fixedClock,
            ),
        )[DailyLogViewModel::class.java]
    }

    @Test
    fun twoStepMoodPickerAndPrnConsolidationSaveCleanly() {
        val vm = createViewModel()
        composeRule.setContent {
            MoodbandTheme {
                DailyLogScreen(
                    viewModel = vm,
                    healthConnectPermissions = emptySet(),
                    onNavigateToMedications = {},
                )
            }
        }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Baseline Mood").fetchSemanticsNodes().isNotEmpty()
        }

        // 1. Open baseline mood picker -> select 60 -> select +3 (63) -> Apply 63
        composeRule.onNodeWithTag("baseline_mood_selector").performClick()
        composeRule.onNodeWithText("Mildly elevated mood").performClick()
        composeRule.onNodeWithTag("offset_3").performClick()
        composeRule.onNodeWithText("Apply 63").performClick()

        composeRule.onNodeWithText("63").assertIsDisplayed()

        // 2. Scroll to PRN button and tap "+ Add Dose" twice -> 50 mg (2x)
        composeRule.onNodeWithTag("daily_log_list")
            .performScrollToNode(hasTestTag("add_prn_dose_Quetiapine"))
        composeRule.onNodeWithTag("add_prn_dose_Quetiapine").performClick()
        composeRule.onNodeWithTag("add_prn_dose_Quetiapine").performClick()
        composeRule.onNodeWithText("50 mg (2x)").assertIsDisplayed()

        // 3. Explicit Save
        composeRule.onNodeWithTag("save_entry_button").performClick()
        composeRule.waitUntil(5_000) {
            !vm.uiState.value.isSaving &&
                vm.uiState.value.hasExistingEntry &&
                runBlocking { logRepo.getLogForDate(java.time.LocalDate.of(2026, 11, 26)) != null }
        }

        val saved = runBlocking { logRepo.getLogForDate(java.time.LocalDate.of(2026, 11, 26))!! }
        assertEquals(63, saved.baselineMood)
        assertEquals(50.0, saved.medicationLogs.first().totalDose, 0.001)
        assertEquals(2, saved.medicationLogs.first().prnDoseCount)
    }

    @Test
    fun sleepCardIsHiddenWhenSleepTrackingModeIsDisabled() {
        runBlocking {
            prefsRepo.setSleepTrackingMode(SleepTrackingMode.DISABLED)
        }
        val vm = createViewModel()
        composeRule.setContent {
            MoodbandTheme {
                DailyLogScreen(
                    viewModel = vm,
                    healthConnectPermissions = emptySet(),
                    onNavigateToMedications = {},
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Baseline Mood").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("sleep_entry_card").assertDoesNotExist()
        composeRule.onNodeWithTag("sleep_note_field").assertDoesNotExist()
        composeRule.onNodeWithTag("orthogonal_indicators_card").assertDoesNotExist()
        composeRule.onNodeWithTag("add_transient_high_btn").assertIsNotEnabled()
    }

    @Test
    fun additionalMedicationSupportsCurrentDualModePreviousAndOneOffOnSavedDay() {
        val today = java.time.LocalDate.of(2026, 11, 26)
        val yesterday = today.minusDays(1)
        runBlocking {
            // Save an existing day BEFORE adding dual-mode master med, and save a past one-off med
            logRepo.saveDailyLog(
                ca.bralten.moodband.domain.model.DailyLog(
                    date = yesterday,
                    baselineMood = 50,
                    transientHigh = null,
                    transientLow = null,
                    dailyNote = "",
                    sleepMinutes = null,
                    sleepSource = ca.bralten.moodband.domain.model.SleepSource.NONE,
                    sleepNote = "",
                    medicationLogs = listOf(
                        ca.bralten.moodband.domain.model.DailyMedicationLog(
                            entryDate = yesterday,
                            masterMedicationId = null,
                            medicationNameSnapshot = "Melatonin",
                            unitSnapshot = "mg",
                            doseType = ca.bralten.moodband.domain.model.DoseType.PRN,
                            taken = true,
                            totalDose = 5.0,
                            prnDoseCount = 1,
                            timingNote = "Night",
                        ),
                    ),
                ),
            )
            logRepo.saveDailyLog(
                ca.bralten.moodband.domain.model.DailyLog(
                    date = today,
                    baselineMood = 55,
                    transientHigh = null,
                    transientLow = null,
                    dailyNote = "Already saved",
                    sleepMinutes = 420,
                    sleepSource = ca.bralten.moodband.domain.model.SleepSource.MANUAL,
                    sleepNote = "",
                    medicationLogs = emptyList(),
                ),
            )
            // Add a dual-mode medication to master list AFTER today was already saved
            medRepo.saveMedication(
                MedicationMaster(
                    name = "Lithium",
                    unit = "mg",
                    isScheduled = true,
                    scheduledDefaultDose = 600.0,
                    scheduledDefaultNote = "Once daily (PM)",
                    isPrn = true,
                    prnSingleDose = 150.0,
                ),
            )
        }

        val vm = createViewModel()
        composeRule.setContent {
            MoodbandTheme {
                DailyLogScreen(
                    viewModel = vm,
                    healthConnectPermissions = emptySet(),
                    onNavigateToMedications = {},
                )
            }
        }

        composeRule.waitUntil(5_000) {
            vm.uiState.value.hasExistingEntry &&
                vm.uiState.value.activeMedMasters.any { it.name == "Lithium" } &&
                vm.uiState.value.previousMedications.any { it.name == "Melatonin" }
        }

        // Scroll to Additional Medication button on saved day and open sheet
        composeRule.onNodeWithTag("daily_log_list")
            .performScrollToNode(hasTestTag("additional_medication_button"))
        composeRule.onNodeWithTag("additional_medication_button").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("one_off_medication_btn").fetchSemanticsNodes().isNotEmpty()
        }

        // Dual-mode master med shows separate Daily and PRN buttons; pick Daily, verify prefill, override dose
        composeRule.onNodeWithTag("additional_med_list")
            .performScrollToNode(hasTestTag("pick_master_scheduled_Lithium"))
        composeRule.onNodeWithTag("pick_master_scheduled_Lithium").assertIsDisplayed()
        composeRule.onNodeWithTag("pick_master_prn_Lithium").assertIsDisplayed()
        composeRule.onNodeWithTag("pick_master_scheduled_Lithium").performClick()
        composeRule.onNodeWithText("600").assertIsDisplayed()
        composeRule.onNodeWithTag("additional_med_dose_field").performTextReplacement("750")
        composeRule.onNodeWithTag("confirm_additional_med_btn").performClick()
        composeRule.onNodeWithText("750 mg • Once daily (PM)").assertIsDisplayed()

        // Open sheet again -> pick Previously Logged (Melatonin) -> no default pre-filled -> enter 3 mg
        composeRule.onNodeWithTag("daily_log_list")
            .performScrollToNode(hasTestTag("additional_medication_button"))
        composeRule.onNodeWithTag("additional_medication_button").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("additional_med_list").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("additional_med_list")
            .performScrollToNode(hasTestTag("pick_previous_Melatonin"))
        composeRule.onNodeWithTag("pick_previous_Melatonin").performClick()
        composeRule.onNodeWithTag("confirm_additional_med_btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("additional_med_dose_field").performTextInput("3")
        composeRule.onNodeWithTag("confirm_additional_med_btn").performClick()

        // Open sheet again -> add One-Off medication
        composeRule.onNodeWithTag("daily_log_list")
            .performScrollToNode(hasTestTag("additional_medication_button"))
        composeRule.onNodeWithTag("additional_medication_button").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("one_off_medication_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("one_off_medication_btn").performClick()
        composeRule.onNodeWithTag("one_off_name_field").performTextInput("Ibuprofen")
        composeRule.onNodeWithTag("additional_med_dose_field").performTextInput("400")
        composeRule.onNodeWithTag("confirm_additional_med_btn").performClick()

        // Save Changes and verify all 3 persisted cleanly
        composeRule.onNodeWithTag("save_entry_button").performClick()
        composeRule.waitUntil(5_000) {
            !vm.uiState.value.isSaving && !vm.uiState.value.isDirty
        }
        val saved = runBlocking { logRepo.getLogForDate(today)!! }
        assertEquals(3, saved.medicationLogs.size)
        assertEquals(750.0, saved.medicationLogs.first { it.medicationNameSnapshot == "Lithium" }.totalDose, 0.001)
        assertEquals(3.0, saved.medicationLogs.first { it.medicationNameSnapshot == "Melatonin" }.totalDose, 0.001)
        assertEquals(400.0, saved.medicationLogs.first { it.medicationNameSnapshot == "Ibuprofen" }.totalDose, 0.001)
    }

    @Test
    fun manualSleepHoursAndMinutesPersistWithoutCursorReset() {
        val vm = createViewModel()
        composeRule.setContent {
            MoodbandTheme {
                DailyLogScreen(
                    viewModel = vm,
                    healthConnectPermissions = emptySet(),
                    onNavigateToMedications = {},
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Baseline Mood").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("daily_log_list")
            .performScrollToNode(hasTestTag("sleep_hours_field"))
        composeRule.onNodeWithTag("sleep_hours_field").performTextInput("7")
        composeRule.onNodeWithTag("sleep_minutes_field").performTextInput("05")

        composeRule.onNodeWithText("7h 5m").assertIsDisplayed()
        composeRule.onNodeWithTag("sleep_stages_breakdown").assertDoesNotExist()
        composeRule.onNodeWithTag("save_entry_button").performClick()
        composeRule.waitUntil(5_000) {
            !vm.uiState.value.isSaving && vm.uiState.value.hasExistingEntry
        }

        val saved = runBlocking { logRepo.getLogForDate(java.time.LocalDate.of(2026, 11, 26))!! }
        assertEquals(425, saved.sleepMinutes)
        assertNull(saved.sleepRemMinutes)
        assertNull(saved.sleepLightMinutes)
        assertNull(saved.sleepDeepMinutes)
    }

    @Test
    fun healthConnectSleepStagesDisplayAndManualOverrideClearsStages() {
        val today = java.time.LocalDate.of(2026, 11, 26)
        runBlocking {
            prefsRepo.setSleepTrackingMode(SleepTrackingMode.HEALTH_CONNECT)
            logRepo.saveDailyLog(
                ca.bralten.moodband.domain.model.DailyLog(
                    date = today,
                    baselineMood = 50,
                    transientHigh = null,
                    transientLow = null,
                    dailyNote = "",
                    sleepMinutes = 435,
                    sleepSource = ca.bralten.moodband.domain.model.SleepSource.HEALTH_CONNECT,
                    sleepNote = "",
                    sleepRemMinutes = 95,
                    sleepLightMinutes = 250,
                    sleepDeepMinutes = 90,
                ),
            )
        }

        val vm = createViewModel()
        composeRule.setContent {
            MoodbandTheme {
                DailyLogScreen(
                    viewModel = vm,
                    healthConnectPermissions = emptySet(),
                    onNavigateToMedications = {},
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("sleep_stages_breakdown").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("sleep_stages_breakdown").assertIsDisplayed()
        composeRule.onNodeWithText("1h 30m").assertIsDisplayed()
        composeRule.onNodeWithText("1h 35m").assertIsDisplayed()
        composeRule.onNodeWithText("4h 10m").assertIsDisplayed()

        composeRule.onNodeWithTag("daily_log_list")
            .performScrollToNode(hasTestTag("sleep_entry_card"))
        composeRule.onNodeWithText("Override").performClick()
        composeRule.onNodeWithText("Manual Sleep Override").assertIsDisplayed()
        composeRule.onNodeWithText("Save").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("sleep_stages_breakdown").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("save_entry_button").performClick()
        composeRule.waitUntil(5_000) {
            !vm.uiState.value.isSaving && !vm.uiState.value.isDirty
        }

        val saved = runBlocking { logRepo.getLogForDate(today)!! }
        assertEquals(ca.bralten.moodband.domain.model.SleepSource.MANUAL, saved.sleepSource)
        assertNull(saved.sleepRemMinutes)
        assertNull(saved.sleepLightMinutes)
        assertNull(saved.sleepDeepMinutes)
    }

    @Test
    fun orthogonalIndicatorsDefaultToZeroAndPersistSingleTapSeverities() {
        runBlocking {
            prefsRepo.setEnabledIndicators(
                setOf(
                    OrthogonalIndicator.RACING_CROWDED_THOUGHTS,
                    OrthogonalIndicator.TRAPPED_PANICKED,
                    OrthogonalIndicator.SPIRALING_RUMINATION,
                ),
            )
        }

        val vm = createViewModel()
        composeRule.setContent {
            MoodbandTheme {
                DailyLogScreen(
                    viewModel = vm,
                    healthConnectPermissions = emptySet(),
                    onNavigateToMedications = {},
                )
            }
        }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("orthogonal_indicators_card").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("daily_log_list")
            .performScrollToNode(hasTestTag("indicators_section_UPWARD"))
        composeRule.onNodeWithTag("indicators_section_UPWARD").assertIsDisplayed()
        composeRule.onNodeWithTag("daily_log_list")
            .performScrollToNode(hasTestTag("indicators_section_DOWNWARD"))
        composeRule.onNodeWithTag("indicators_section_DOWNWARD").assertIsDisplayed()

        // Tap level 3 for Racing/Crowded Thoughts and level 2 for Trapped/Panicked; leave Spiraling at 0
        composeRule.onNodeWithTag("daily_log_list")
            .performScrollToNode(hasTestTag("indicator_RACING_CROWDED_THOUGHTS_3"))
        composeRule.onNodeWithTag("indicator_RACING_CROWDED_THOUGHTS_3").performClick()

        composeRule.onNodeWithTag("daily_log_list")
            .performScrollToNode(hasTestTag("indicator_TRAPPED_PANICKED_2"))
        composeRule.onNodeWithTag("indicator_TRAPPED_PANICKED_2").performClick()

        composeRule.onNodeWithTag("save_entry_button").performClick()
        composeRule.waitUntil(5_000) {
            !vm.uiState.value.isSaving && vm.uiState.value.hasExistingEntry
        }

        val saved = runBlocking { logRepo.getLogForDate(java.time.LocalDate.of(2026, 11, 26))!! }
        assertEquals(
            mapOf(
                OrthogonalIndicator.RACING_CROWDED_THOUGHTS to 3,
                OrthogonalIndicator.TRAPPED_PANICKED to 2,
            ),
            saved.indicatorScores,
        )
    }

    @Test
    fun switchingToThreePeriodDefersScheduledMedsUntilEveningAndPersists() {
        runBlocking {
            medRepo.saveMedication(
                MedicationMaster(
                    name = "Lithium",
                    unit = "mg",
                    isScheduled = true,
                    scheduledDefaultDose = 600.0,
                    scheduledDefaultNote = "PM",
                    isPrn = false,
                    prnSingleDose = null,
                ),
            )
        }

        val vm = createViewModel()
        composeRule.setContent {
            MoodbandTheme {
                DailyLogScreen(
                    viewModel = vm,
                    healthConnectPermissions = emptySet(),
                    onNavigateToMedications = {},
                )
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("switch_to_three_period_btn").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("daily_log_list")
            .performScrollToNode(hasTestTag("switch_to_three_period_btn"))
        composeRule.onNodeWithTag("switch_to_three_period_btn").performClick()

        // Enter Morning score -> scheduled meds remain deferred
        composeRule.onNodeWithTag("period_slot_MORNING").performClick()
        composeRule.onNodeWithText("Mildly elevated mood").performClick()
        composeRule.onNodeWithText("Apply 60").performClick()
        assertEquals(0, vm.uiState.value.medicationLogs.size)

        // Enter Evening score -> scheduled meds auto-populate as taken
        composeRule.onNodeWithTag("period_slot_EVENING").performClick()
        composeRule.onNodeWithText("Mildly elevated mood").performClick()
        composeRule.onNodeWithTag("offset_-2").performClick()
        composeRule.onNodeWithText("Apply 58").performClick()
        assertEquals(1, vm.uiState.value.medicationLogs.size)

        composeRule.onNodeWithTag("save_entry_button").performClick()
        composeRule.waitUntil(5_000) {
            !vm.uiState.value.isSaving && vm.uiState.value.hasExistingEntry
        }

        val saved = runBlocking { logRepo.getLogForDate(java.time.LocalDate.of(2026, 11, 26))!! }
        assertEquals(MoodLoggingMode.THREE_PERIOD, saved.moodMode)
        assertNull(saved.baselineMood)
        assertEquals(60, saved.morningMood)
        assertNull(saved.afternoonMood)
        assertEquals(58, saved.eveningMood)
        assertEquals(1, saved.medicationLogs.size)
        assertEquals("Lithium", saved.medicationLogs.first().medicationNameSnapshot)
    }
}
