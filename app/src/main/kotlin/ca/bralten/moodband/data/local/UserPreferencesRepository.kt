package ca.bralten.moodband.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ca.bralten.moodband.domain.model.AppModality
import ca.bralten.moodband.domain.model.ManualSleepReminderMode
import ca.bralten.moodband.domain.model.MoodLoggingMode
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.domain.model.ThreePeriodReminderMode
import ca.bralten.moodband.domain.model.UserPreferences
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.moodbandDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "moodband_prefs",
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val OVERNIGHT_CUTOFF_MINUTES = intPreferencesKey("overnight_cutoff_minutes")
        val SLEEP_TRACKING_MODE = stringPreferencesKey("sleep_tracking_mode")
        val MANUAL_SLEEP_REMINDER_MODE = stringPreferencesKey("manual_sleep_reminder_mode")
        val PREFERRED_HC_SLEEP_SOURCE = stringPreferencesKey("preferred_hc_sleep_source")
        val MOOD_REMINDER_ENABLED = booleanPreferencesKey("mood_reminder_enabled")
        val MOOD_REMINDER_TIME_MINUTES = intPreferencesKey("mood_reminder_time_minutes")
        val SLEEP_REMINDER_TIME_MINUTES = intPreferencesKey("sleep_reminder_time_minutes")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val ENABLED_INDICATORS = stringSetPreferencesKey("enabled_indicators")
        val APP_MODALITY = stringPreferencesKey("app_modality")
        val HAS_COMPLETED_MODALITY_CHOICE = booleanPreferencesKey("has_completed_modality_choice")
        val LOCAL_SUBJECT_ID = stringPreferencesKey("local_subject_id")
        val LOCAL_PASS_THE_PHONE_OBSERVER_ID = stringPreferencesKey("local_pass_the_phone_observer_id")
        val PASS_THE_PHONE_OBSERVER_ENABLED = booleanPreferencesKey("pass_the_phone_observer_enabled")
        val PASS_THE_PHONE_OBSERVER_LABEL = stringPreferencesKey("pass_the_phone_observer_label")
        val PASS_THE_PHONE_INDICATORS = stringSetPreferencesKey("pass_the_phone_indicators")
        val HAS_INITIALIZED_PASS_THE_PHONE_INDICATORS = booleanPreferencesKey("has_initialized_pass_the_phone_indicators")
        val SHOW_OBSERVER_OVERLAY_ON_CHARTS = booleanPreferencesKey("show_observer_overlay_on_charts")
        val STANDALONE_OBSERVER_ID = stringPreferencesKey("standalone_observer_id")
        val PAIRED_SUBJECT_ID = stringPreferencesKey("paired_subject_id")
        val STANDALONE_OBSERVER_LABEL = stringPreferencesKey("standalone_observer_label")
        val STANDALONE_INDICATORS = stringSetPreferencesKey("standalone_indicators")
        val STANDALONE_OVERNIGHT_CUTOFF_MINUTES = intPreferencesKey("standalone_overnight_cutoff_minutes")
        val OBSERVER_REMINDER_ENABLED = booleanPreferencesKey("observer_reminder_enabled")
        val OBSERVER_REMINDER_TIME_MINUTES = intPreferencesKey("observer_reminder_time_minutes")
        val LAST_EXPORTED_AT_EPOCH_MILLIS = longPreferencesKey("last_exported_at_epoch_millis")
        val COMPANION_SYNC_REMINDER_ENABLED = booleanPreferencesKey("companion_sync_reminder_enabled")
        val COMPANION_SYNC_REMINDER_DAYS = intPreferencesKey("companion_sync_reminder_days")
        val COMPANION_SYNC_REMINDER_ENABLED_AT = longPreferencesKey("companion_sync_reminder_enabled_at_epoch_millis")
        val LAST_COMPANION_SYNC_NOTIFIED_AT = longPreferencesKey("last_companion_sync_notified_at_epoch_millis")
        val COMPANION_SYNC_BANNER_SNOOZED_UNTIL = longPreferencesKey("companion_sync_banner_snoozed_until_epoch_millis")
        val DEFAULT_MOOD_LOGGING_MODE = stringPreferencesKey("default_mood_logging_mode")
        val THREE_PERIOD_REMINDER_MODE = stringPreferencesKey("three_period_reminder_mode")
        val PASS_THE_PHONE_DEFAULT_MOOD_MODE = stringPreferencesKey("pass_the_phone_default_mood_mode")
        val STANDALONE_DEFAULT_MOOD_MODE = stringPreferencesKey("standalone_default_mood_mode")
        val STANDALONE_THREE_PERIOD_REMINDER_MODE = stringPreferencesKey("standalone_three_period_reminder_mode")
    }

    val preferences: Flow<UserPreferences> = context.moodbandDataStore.data.map { prefs ->
        val sleepMode = prefs[Keys.SLEEP_TRACKING_MODE]
            ?.let { runCatching { SleepTrackingMode.valueOf(it) }.getOrNull() }
            ?: SleepTrackingMode.MANUAL

        val manualSleepReminderMode = prefs[Keys.MANUAL_SLEEP_REMINDER_MODE]
            ?.let { runCatching { ManualSleepReminderMode.valueOf(it) }.getOrNull() }
            ?: ManualSleepReminderMode.WITH_MOOD_CHECKIN

        val enabledIndicators = prefs[Keys.ENABLED_INDICATORS]
            .orEmpty()
            .mapNotNull { OrthogonalIndicator.fromKey(it) }
            .toSet()

        val appModality = prefs[Keys.APP_MODALITY]
            ?.let { runCatching { AppModality.valueOf(it) }.getOrNull() }
            ?: AppModality.PRIMARY

        val passThePhoneIndicators = prefs[Keys.PASS_THE_PHONE_INDICATORS]
            .orEmpty()
            .mapNotNull { OrthogonalIndicator.fromKey(it) }
            .toSet()

        val standaloneIndicators = prefs[Keys.STANDALONE_INDICATORS]
            .orEmpty()
            .mapNotNull { OrthogonalIndicator.fromKey(it) }
            .toSet()

        val defaultMoodMode = MoodLoggingMode.fromKey(prefs[Keys.DEFAULT_MOOD_LOGGING_MODE])
        val threePeriodReminderMode = prefs[Keys.THREE_PERIOD_REMINDER_MODE]
            ?.let { runCatching { ThreePeriodReminderMode.valueOf(it) }.getOrNull() }
            ?: ThreePeriodReminderMode.EVENING_ONLY
        val passThePhoneDefaultMoodMode = MoodLoggingMode.fromKey(prefs[Keys.PASS_THE_PHONE_DEFAULT_MOOD_MODE])
        val standaloneDefaultMoodMode = MoodLoggingMode.fromKey(prefs[Keys.STANDALONE_DEFAULT_MOOD_MODE])
        val standaloneThreePeriodReminderMode = prefs[Keys.STANDALONE_THREE_PERIOD_REMINDER_MODE]
            ?.let { runCatching { ThreePeriodReminderMode.valueOf(it) }.getOrNull() }
            ?: ThreePeriodReminderMode.EVENING_ONLY

        UserPreferences(
            overnightCutoffMinutes = (prefs[Keys.OVERNIGHT_CUTOFF_MINUTES] ?: 6 * 60).coerceIn(0, 23 * 60 + 59),
            sleepTrackingMode = sleepMode,
            manualSleepReminderMode = manualSleepReminderMode,
            preferredHealthConnectSleepSource = prefs[Keys.PREFERRED_HC_SLEEP_SOURCE]?.takeIf { it.isNotBlank() },
            moodReminderEnabled = prefs[Keys.MOOD_REMINDER_ENABLED] ?: false,
            moodReminderTimeMinutes = (prefs[Keys.MOOD_REMINDER_TIME_MINUTES] ?: 20 * 60).coerceIn(0, 23 * 60 + 59),
            sleepReminderTimeMinutes = (prefs[Keys.SLEEP_REMINDER_TIME_MINUTES] ?: 8 * 60).coerceIn(0, 23 * 60 + 59),
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR_ENABLED] ?: true,
            enabledIndicators = enabledIndicators,
            appModality = appModality,
            hasCompletedModalityChoice = prefs[Keys.HAS_COMPLETED_MODALITY_CHOICE] ?: false,
            localSubjectId = prefs[Keys.LOCAL_SUBJECT_ID].orEmpty(),
            localPassThePhoneObserverId = prefs[Keys.LOCAL_PASS_THE_PHONE_OBSERVER_ID].orEmpty(),
            passThePhoneObserverEnabled = prefs[Keys.PASS_THE_PHONE_OBSERVER_ENABLED] ?: false,
            passThePhoneObserverLabel = prefs[Keys.PASS_THE_PHONE_OBSERVER_LABEL].orEmpty(),
            passThePhoneIndicators = passThePhoneIndicators,
            hasInitializedPassThePhoneIndicators = prefs[Keys.HAS_INITIALIZED_PASS_THE_PHONE_INDICATORS] ?: false,
            showObserverOverlayOnCharts = prefs[Keys.SHOW_OBSERVER_OVERLAY_ON_CHARTS] ?: true,
            standaloneObserverId = prefs[Keys.STANDALONE_OBSERVER_ID].orEmpty(),
            pairedSubjectId = prefs[Keys.PAIRED_SUBJECT_ID]?.takeIf { it.isNotBlank() },
            standaloneObserverLabel = prefs[Keys.STANDALONE_OBSERVER_LABEL].orEmpty(),
            standaloneIndicators = standaloneIndicators,
            standaloneOvernightCutoffMinutes = (prefs[Keys.STANDALONE_OVERNIGHT_CUTOFF_MINUTES] ?: 6 * 60).coerceIn(0, 23 * 60 + 59),
            observerReminderEnabled = prefs[Keys.OBSERVER_REMINDER_ENABLED] ?: false,
            observerReminderTimeMinutes = (prefs[Keys.OBSERVER_REMINDER_TIME_MINUTES] ?: 20 * 60).coerceIn(0, 23 * 60 + 59),
            lastExportedAtEpochMillis = prefs[Keys.LAST_EXPORTED_AT_EPOCH_MILLIS] ?: 0L,
            companionSyncReminderEnabled = prefs[Keys.COMPANION_SYNC_REMINDER_ENABLED] ?: false,
            companionSyncReminderDays = (prefs[Keys.COMPANION_SYNC_REMINDER_DAYS] ?: 21).coerceIn(1, 90),
            companionSyncReminderEnabledAtEpochMillis = prefs[Keys.COMPANION_SYNC_REMINDER_ENABLED_AT] ?: 0L,
            lastCompanionSyncNotifiedAtEpochMillis = prefs[Keys.LAST_COMPANION_SYNC_NOTIFIED_AT] ?: 0L,
            companionSyncBannerSnoozedUntilEpochMillis = prefs[Keys.COMPANION_SYNC_BANNER_SNOOZED_UNTIL] ?: 0L,
            defaultMoodLoggingMode = defaultMoodMode,
            threePeriodReminderMode = threePeriodReminderMode,
            passThePhoneDefaultMoodMode = passThePhoneDefaultMoodMode,
            standaloneDefaultMoodMode = standaloneDefaultMoodMode,
            standaloneThreePeriodReminderMode = standaloneThreePeriodReminderMode,
        )
    }

    suspend fun getCurrent(): UserPreferences = preferences.first()

    suspend fun ensureIdentityInitialized(hasExistingUserData: Boolean) {
        context.moodbandDataStore.edit { prefs ->
            if (prefs[Keys.LOCAL_SUBJECT_ID].isNullOrBlank()) {
                prefs[Keys.LOCAL_SUBJECT_ID] = UUID.randomUUID().toString()
            }
            if (prefs[Keys.LOCAL_PASS_THE_PHONE_OBSERVER_ID].isNullOrBlank()) {
                prefs[Keys.LOCAL_PASS_THE_PHONE_OBSERVER_ID] = UUID.randomUUID().toString()
            }
            if (prefs[Keys.STANDALONE_OBSERVER_ID].isNullOrBlank()) {
                var candidate = UUID.randomUUID().toString()
                val passId = prefs[Keys.LOCAL_PASS_THE_PHONE_OBSERVER_ID]
                while (candidate == passId) {
                    candidate = UUID.randomUUID().toString()
                }
                prefs[Keys.STANDALONE_OBSERVER_ID] = candidate
            }
            val hasPriorPrefs = prefs.asMap().keys.any {
                it != Keys.LOCAL_SUBJECT_ID &&
                    it != Keys.LOCAL_PASS_THE_PHONE_OBSERVER_ID &&
                    it != Keys.STANDALONE_OBSERVER_ID &&
                    it != Keys.APP_MODALITY &&
                    it != Keys.HAS_COMPLETED_MODALITY_CHOICE
            }
            if (prefs[Keys.HAS_COMPLETED_MODALITY_CHOICE] == null && (hasExistingUserData || hasPriorPrefs)) {
                prefs[Keys.APP_MODALITY] = AppModality.PRIMARY.name
                prefs[Keys.HAS_COMPLETED_MODALITY_CHOICE] = true
            }
        }
    }

    suspend fun setOvernightCutoffMinutes(minutes: Int) {
        context.moodbandDataStore.edit { it[Keys.OVERNIGHT_CUTOFF_MINUTES] = minutes.coerceIn(0, 23 * 60 + 59) }
    }

    suspend fun setSleepTrackingMode(mode: SleepTrackingMode) {
        context.moodbandDataStore.edit { it[Keys.SLEEP_TRACKING_MODE] = mode.name }
    }

    suspend fun setManualSleepReminderMode(mode: ManualSleepReminderMode) {
        context.moodbandDataStore.edit { it[Keys.MANUAL_SLEEP_REMINDER_MODE] = mode.name }
    }

    suspend fun setPreferredHealthConnectSleepSource(packageName: String?) {
        context.moodbandDataStore.edit { prefs ->
            val clean = packageName?.trim().orEmpty()
            if (clean.isEmpty()) {
                prefs.remove(Keys.PREFERRED_HC_SLEEP_SOURCE)
            } else {
                prefs[Keys.PREFERRED_HC_SLEEP_SOURCE] = clean
            }
        }
    }

    suspend fun setMoodReminderEnabled(enabled: Boolean) {
        context.moodbandDataStore.edit { it[Keys.MOOD_REMINDER_ENABLED] = enabled }
    }

    suspend fun setMoodReminderTimeMinutes(minutes: Int) {
        context.moodbandDataStore.edit { it[Keys.MOOD_REMINDER_TIME_MINUTES] = minutes.coerceIn(0, 23 * 60 + 59) }
    }

    suspend fun setSleepReminderTimeMinutes(minutes: Int) {
        context.moodbandDataStore.edit { it[Keys.SLEEP_REMINDER_TIME_MINUTES] = minutes.coerceIn(0, 23 * 60 + 59) }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.moodbandDataStore.edit { it[Keys.DYNAMIC_COLOR_ENABLED] = enabled }
    }

    suspend fun setIndicatorEnabled(indicator: OrthogonalIndicator, enabled: Boolean) {
        context.moodbandDataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_INDICATORS].orEmpty().toMutableSet()
            if (enabled) {
                current.add(indicator.name)
            } else {
                current.remove(indicator.name)
            }
            prefs[Keys.ENABLED_INDICATORS] = current
        }
    }

    suspend fun setEnabledIndicators(indicators: Set<OrthogonalIndicator>) {
        context.moodbandDataStore.edit { prefs ->
            prefs[Keys.ENABLED_INDICATORS] = indicators.map { it.name }.toSet()
        }
    }

    suspend fun setPassThePhoneObserverEnabled(enabled: Boolean) {
        context.moodbandDataStore.edit { prefs ->
            prefs[Keys.PASS_THE_PHONE_OBSERVER_ENABLED] = enabled
            if (enabled && prefs[Keys.HAS_INITIALIZED_PASS_THE_PHONE_INDICATORS] != true) {
                prefs[Keys.PASS_THE_PHONE_INDICATORS] = OrthogonalIndicator.defaultObserverPreset
                    .map { it.name }
                    .toSet()
                prefs[Keys.HAS_INITIALIZED_PASS_THE_PHONE_INDICATORS] = true
            }
        }
    }

    suspend fun setPassThePhoneObserverLabel(label: String) {
        context.moodbandDataStore.edit { prefs ->
            val clean = label.trim()
            if (clean.isEmpty()) {
                prefs.remove(Keys.PASS_THE_PHONE_OBSERVER_LABEL)
            } else {
                prefs[Keys.PASS_THE_PHONE_OBSERVER_LABEL] = clean
            }
        }
    }

    suspend fun setPassThePhoneIndicatorEnabled(indicator: OrthogonalIndicator, enabled: Boolean) {
        context.moodbandDataStore.edit { prefs ->
            val current = prefs[Keys.PASS_THE_PHONE_INDICATORS].orEmpty().toMutableSet()
            if (enabled) {
                current.add(indicator.name)
            } else {
                current.remove(indicator.name)
            }
            prefs[Keys.PASS_THE_PHONE_INDICATORS] = current
            prefs[Keys.HAS_INITIALIZED_PASS_THE_PHONE_INDICATORS] = true
        }
    }

    suspend fun setShowObserverOverlayOnCharts(show: Boolean) {
        context.moodbandDataStore.edit { it[Keys.SHOW_OBSERVER_OVERLAY_ON_CHARTS] = show }
    }

    suspend fun setAppModality(modality: AppModality, markChoiceCompleted: Boolean = true) {
        context.moodbandDataStore.edit { prefs ->
            prefs[Keys.APP_MODALITY] = modality.name
            if (markChoiceCompleted) {
                prefs[Keys.HAS_COMPLETED_MODALITY_CHOICE] = true
            }
        }
    }

    suspend fun applySeedConfig(
        subjectId: String,
        indicators: Set<OrthogonalIndicator>,
        overnightCutoffMinutes: Int?,
        applyIndicators: Boolean,
    ) {
        context.moodbandDataStore.edit { prefs ->
            prefs[Keys.PAIRED_SUBJECT_ID] = subjectId.trim()
            if (applyIndicators) {
                prefs[Keys.STANDALONE_INDICATORS] = indicators.map { it.name }.toSet()
            }
            if (overnightCutoffMinutes != null) {
                prefs[Keys.STANDALONE_OVERNIGHT_CUTOFF_MINUTES] = overnightCutoffMinutes.coerceIn(0, 23 * 60 + 59)
            }
            prefs[Keys.APP_MODALITY] = AppModality.STANDALONE_OBSERVER.name
            prefs[Keys.HAS_COMPLETED_MODALITY_CHOICE] = true
        }
    }

    suspend fun setStandaloneObserverLabel(label: String) {
        context.moodbandDataStore.edit { prefs ->
            val clean = label.trim()
            if (clean.isEmpty()) {
                prefs.remove(Keys.STANDALONE_OBSERVER_LABEL)
            } else {
                prefs[Keys.STANDALONE_OBSERVER_LABEL] = clean
            }
        }
    }

    suspend fun setStandaloneIndicatorEnabled(indicator: OrthogonalIndicator, enabled: Boolean) {
        context.moodbandDataStore.edit { prefs ->
            val current = prefs[Keys.STANDALONE_INDICATORS].orEmpty().toMutableSet()
            if (enabled) {
                current.add(indicator.name)
            } else {
                current.remove(indicator.name)
            }
            prefs[Keys.STANDALONE_INDICATORS] = current
        }
    }

    suspend fun setStandaloneOvernightCutoffMinutes(minutes: Int) {
        context.moodbandDataStore.edit {
            it[Keys.STANDALONE_OVERNIGHT_CUTOFF_MINUTES] = minutes.coerceIn(0, 23 * 60 + 59)
        }
    }

    suspend fun setObserverReminderEnabled(enabled: Boolean) {
        context.moodbandDataStore.edit { it[Keys.OBSERVER_REMINDER_ENABLED] = enabled }
    }

    suspend fun setObserverReminderTimeMinutes(minutes: Int) {
        context.moodbandDataStore.edit {
            it[Keys.OBSERVER_REMINDER_TIME_MINUTES] = minutes.coerceIn(0, 23 * 60 + 59)
        }
    }

    suspend fun setLastExportedAtEpochMillis(epochMillis: Long) {
        context.moodbandDataStore.edit { it[Keys.LAST_EXPORTED_AT_EPOCH_MILLIS] = epochMillis }
    }

    suspend fun setCompanionSyncReminderEnabled(enabled: Boolean, nowEpochMillis: Long) {
        context.moodbandDataStore.edit { prefs ->
            prefs[Keys.COMPANION_SYNC_REMINDER_ENABLED] = enabled
            if (enabled) {
                if ((prefs[Keys.COMPANION_SYNC_REMINDER_ENABLED_AT] ?: 0L) <= 0L) {
                    prefs[Keys.COMPANION_SYNC_REMINDER_ENABLED_AT] = nowEpochMillis
                }
                val snoozedUntil = prefs[Keys.COMPANION_SYNC_BANNER_SNOOZED_UNTIL] ?: 0L
                if (snoozedUntil > 0L && snoozedUntil <= nowEpochMillis) {
                    prefs.remove(Keys.COMPANION_SYNC_BANNER_SNOOZED_UNTIL)
                }
            }
        }
    }

    suspend fun setCompanionSyncReminderDays(days: Int) {
        context.moodbandDataStore.edit {
            it[Keys.COMPANION_SYNC_REMINDER_DAYS] = days.coerceIn(1, 90)
        }
    }

    suspend fun setLastCompanionSyncNotifiedAtEpochMillis(epochMillis: Long) {
        context.moodbandDataStore.edit { it[Keys.LAST_COMPANION_SYNC_NOTIFIED_AT] = epochMillis }
    }

    suspend fun setCompanionSyncBannerSnoozedUntilEpochMillis(epochMillis: Long) {
        context.moodbandDataStore.edit { it[Keys.COMPANION_SYNC_BANNER_SNOOZED_UNTIL] = epochMillis }
    }

    suspend fun setDefaultMoodLoggingMode(mode: MoodLoggingMode) {
        context.moodbandDataStore.edit { it[Keys.DEFAULT_MOOD_LOGGING_MODE] = mode.name }
    }

    suspend fun setThreePeriodReminderMode(mode: ThreePeriodReminderMode) {
        context.moodbandDataStore.edit { it[Keys.THREE_PERIOD_REMINDER_MODE] = mode.name }
    }

    suspend fun setPassThePhoneDefaultMoodMode(mode: MoodLoggingMode) {
        context.moodbandDataStore.edit { it[Keys.PASS_THE_PHONE_DEFAULT_MOOD_MODE] = mode.name }
    }

    suspend fun setStandaloneDefaultMoodMode(mode: MoodLoggingMode) {
        context.moodbandDataStore.edit { it[Keys.STANDALONE_DEFAULT_MOOD_MODE] = mode.name }
    }

    suspend fun setStandaloneThreePeriodReminderMode(mode: ThreePeriodReminderMode) {
        context.moodbandDataStore.edit { it[Keys.STANDALONE_THREE_PERIOD_REMINDER_MODE] = mode.name }
    }
}
