package ca.bralten.moodband.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ca.bralten.moodband.domain.model.ManualSleepReminderMode
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.domain.model.UserPreferences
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
        val MOOD_REMINDER_ENABLED = booleanPreferencesKey("mood_reminder_enabled")
        val MOOD_REMINDER_TIME_MINUTES = intPreferencesKey("mood_reminder_time_minutes")
        val SLEEP_REMINDER_TIME_MINUTES = intPreferencesKey("sleep_reminder_time_minutes")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
    }

    val preferences: Flow<UserPreferences> = context.moodbandDataStore.data.map { prefs ->
        val sleepMode = prefs[Keys.SLEEP_TRACKING_MODE]
            ?.let { runCatching { SleepTrackingMode.valueOf(it) }.getOrNull() }
            ?: SleepTrackingMode.MANUAL

        val manualSleepReminderMode = prefs[Keys.MANUAL_SLEEP_REMINDER_MODE]
            ?.let { runCatching { ManualSleepReminderMode.valueOf(it) }.getOrNull() }
            ?: ManualSleepReminderMode.WITH_MOOD_CHECKIN

        UserPreferences(
            overnightCutoffMinutes = (prefs[Keys.OVERNIGHT_CUTOFF_MINUTES] ?: 6 * 60).coerceIn(0, 23 * 60 + 59),
            sleepTrackingMode = sleepMode,
            manualSleepReminderMode = manualSleepReminderMode,
            moodReminderEnabled = prefs[Keys.MOOD_REMINDER_ENABLED] ?: false,
            moodReminderTimeMinutes = (prefs[Keys.MOOD_REMINDER_TIME_MINUTES] ?: 20 * 60).coerceIn(0, 23 * 60 + 59),
            sleepReminderTimeMinutes = (prefs[Keys.SLEEP_REMINDER_TIME_MINUTES] ?: 8 * 60).coerceIn(0, 23 * 60 + 59),
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR_ENABLED] ?: true,
        )
    }

    suspend fun getCurrent(): UserPreferences = preferences.first()

    suspend fun setOvernightCutoffMinutes(minutes: Int) {
        context.moodbandDataStore.edit { it[Keys.OVERNIGHT_CUTOFF_MINUTES] = minutes.coerceIn(0, 23 * 60 + 59) }
    }

    suspend fun setSleepTrackingMode(mode: SleepTrackingMode) {
        context.moodbandDataStore.edit { it[Keys.SLEEP_TRACKING_MODE] = mode.name }
    }

    suspend fun setManualSleepReminderMode(mode: ManualSleepReminderMode) {
        context.moodbandDataStore.edit { it[Keys.MANUAL_SLEEP_REMINDER_MODE] = mode.name }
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
}
