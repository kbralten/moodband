package ca.bralten.moodband.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ca.bralten.moodband.MainActivity
import ca.bralten.moodband.MoodbandApplication
import ca.bralten.moodband.R
import ca.bralten.moodband.data.exchange.CompanionSyncReminderEvaluator
import ca.bralten.moodband.domain.model.AppModality
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.ManualSleepReminderMode
import ca.bralten.moodband.domain.model.ObserverLog
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.domain.model.UserPreferences
import ca.bralten.moodband.domain.mood.MoodPeriodFormatting
import ca.bralten.moodband.domain.time.EffectiveDateResolver
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object ReminderConstants {
    const val CHANNEL_MOOD = "mood_reminders"
    const val CHANNEL_SLEEP = "sleep_reminders"
    const val CHANNEL_OBSERVER = "observer_reminders"
    const val CHANNEL_SYNC_REMINDER = "observer_sync_reminders"

    const val ACTION_REMINDER_MOOD = "ca.bralten.moodband.action.REMINDER_MOOD"
    const val ACTION_REMINDER_SLEEP = "ca.bralten.moodband.action.REMINDER_SLEEP"
    const val ACTION_REMINDER_OBSERVER = "ca.bralten.moodband.action.REMINDER_OBSERVER"
    const val ACTION_REMINDER_SYNC = "ca.bralten.moodband.action.REMINDER_SYNC"

    const val EXTRA_DEEP_LINK_TARGET = "extra_deep_link_target"
    const val TARGET_MOOD = "mood"
    const val TARGET_SLEEP = "sleep"
    const val TARGET_OBSERVER = "observer"
    const val TARGET_SYNC_REQUEST = "sync_request"

    private const val REQ_CODE_MOOD = 1001
    private const val REQ_CODE_SLEEP = 1002
    private const val REQ_CODE_OBSERVER = 1003
    private const val REQ_CODE_SYNC = 1004
    private const val NOTIF_ID_MOOD = 2001
    private const val NOTIF_ID_SLEEP = 2002
    private const val NOTIF_ID_OBSERVER = 2003
    private const val NOTIF_ID_SYNC = 2004

    fun createNotificationChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val moodChannel = NotificationChannel(
            CHANNEL_MOOD,
            context.getString(R.string.notif_channel_mood_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notif_channel_mood_desc)
        }
        val sleepChannel = NotificationChannel(
            CHANNEL_SLEEP,
            context.getString(R.string.notif_channel_sleep_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notif_channel_sleep_desc)
        }
        val observerChannel = NotificationChannel(
            CHANNEL_OBSERVER,
            context.getString(R.string.notif_channel_observer_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notif_channel_observer_desc)
        }
        val syncChannel = NotificationChannel(
            CHANNEL_SYNC_REMINDER,
            context.getString(R.string.notif_channel_sync_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notif_channel_sync_desc)
        }
        manager.createNotificationChannel(moodChannel)
        manager.createNotificationChannel(sleepChannel)
        manager.createNotificationChannel(observerChannel)
        manager.createNotificationChannel(syncChannel)
    }

    fun moodReceiverPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER_MOOD
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_CODE_MOOD,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun sleepReceiverPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER_SLEEP
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_CODE_SLEEP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun observerReceiverPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER_OBSERVER
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_CODE_OBSERVER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun syncReceiverPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER_SYNC
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_CODE_SYNC,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun notificationIdForTarget(target: String): Int = when (target) {
        TARGET_SLEEP -> NOTIF_ID_SLEEP
        TARGET_OBSERVER -> NOTIF_ID_OBSERVER
        TARGET_SYNC_REQUEST -> NOTIF_ID_SYNC
        else -> NOTIF_ID_MOOD
    }
}

class ReminderScheduler(private val context: Context) {
    private val alarmManager: AlarmManager? =
        context.getSystemService(AlarmManager::class.java)

    fun syncSchedules(prefs: UserPreferences, now: ZonedDateTime = ZonedDateTime.now()) {
        val manager = alarmManager ?: return
        val moodPending = ReminderConstants.moodReceiverPendingIntent(context)
        val sleepPending = ReminderConstants.sleepReceiverPendingIntent(context)
        val observerPending = ReminderConstants.observerReceiverPendingIntent(context)
        val syncPending = ReminderConstants.syncReceiverPendingIntent(context)

        if (prefs.appModality == AppModality.STANDALONE_OBSERVER) {
            manager.cancel(moodPending)
            manager.cancel(sleepPending)
            manager.cancel(syncPending)
            if (prefs.observerReminderEnabled) {
                scheduleNextDailyAlarm(manager, prefs.observerReminderTime, observerPending, now)
            } else {
                manager.cancel(observerPending)
            }
            return
        }

        // Primary Mode
        manager.cancel(observerPending)
        if (prefs.moodReminderEnabled) {
            scheduleNextDailyAlarm(manager, prefs.moodReminderTime, moodPending, now)
        } else {
            manager.cancel(moodPending)
        }

        val shouldScheduleSleep = prefs.sleepTrackingMode == SleepTrackingMode.MANUAL &&
            prefs.manualSleepReminderMode == ManualSleepReminderMode.MORNING_REMINDER
        if (shouldScheduleSleep) {
            scheduleNextDailyAlarm(manager, prefs.sleepReminderTime, sleepPending, now)
        } else {
            manager.cancel(sleepPending)
        }

        if (prefs.companionSyncReminderEnabled) {
            val syncCheckTime = if (prefs.moodReminderEnabled) prefs.moodReminderTime else LocalTime.of(18, 0)
            scheduleNextDailyAlarm(manager, syncCheckTime, syncPending, now)
        } else {
            manager.cancel(syncPending)
        }
    }

    private fun scheduleNextDailyAlarm(
        manager: AlarmManager,
        time: LocalTime,
        pendingIntent: PendingIntent,
        now: ZonedDateTime,
    ) {
        var trigger = now.withHour(time.hour).withMinute(time.minute).withSecond(0).withNano(0)
        if (!trigger.isAfter(now)) {
            trigger = trigger.plusDays(1)
        }
        val triggerMillis = trigger.toInstant().toEpochMilli()
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (canExact) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        }
    }
}

object ReminderCompletenessEvaluator {
    fun shouldPostPrimaryMoodReminder(
        prefs: UserPreferences,
        logForEffectiveDay: DailyLog?,
    ): Boolean {
        if (prefs.appModality != AppModality.PRIMARY || !prefs.moodReminderEnabled) return false
        if (logForEffectiveDay == null) return true
        return !MoodPeriodFormatting.isDayMoodComplete(
            mode = logForEffectiveDay.moodMode,
            baseline = logForEffectiveDay.baselineMood,
            morning = logForEffectiveDay.morningMood,
            afternoon = logForEffectiveDay.afternoonMood,
            evening = logForEffectiveDay.eveningMood,
            threePeriodRule = prefs.threePeriodReminderMode,
        )
    }

    fun shouldPostStandaloneObserverReminder(
        prefs: UserPreferences,
        logForEffectiveDay: ObserverLog?,
    ): Boolean {
        if (prefs.appModality != AppModality.STANDALONE_OBSERVER || !prefs.observerReminderEnabled) return false
        if (logForEffectiveDay == null) return true
        return !MoodPeriodFormatting.isDayMoodComplete(
            mode = logForEffectiveDay.moodMode,
            baseline = logForEffectiveDay.baselineMood,
            morning = logForEffectiveDay.morningMood,
            afternoon = logForEffectiveDay.afternoonMood,
            evening = logForEffectiveDay.eveningMood,
            threePeriodRule = prefs.standaloneThreePeriodReminderMode,
        )
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderConstants.createNotificationChannels(context)
        val target = when (intent.action) {
            ReminderConstants.ACTION_REMINDER_SLEEP -> ReminderConstants.TARGET_SLEEP
            ReminderConstants.ACTION_REMINDER_OBSERVER -> ReminderConstants.TARGET_OBSERVER
            ReminderConstants.ACTION_REMINDER_SYNC -> ReminderConstants.TARGET_SYNC_REQUEST
            else -> ReminderConstants.TARGET_MOOD
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? MoodbandApplication
                val container = app?.container
                val prefs = container?.preferencesRepository?.getCurrent() ?: UserPreferences()
                container?.reminderScheduler?.syncSchedules(prefs)

                var customBody: String? = null
                val shouldPost = when (target) {
                    ReminderConstants.TARGET_SYNC_REQUEST -> {
                        if (container == null ||
                            prefs.appModality != AppModality.PRIMARY ||
                            !prefs.companionSyncReminderEnabled ||
                            prefs.localSubjectId.isBlank()
                        ) {
                            false
                        } else {
                            val nowMillis = container.clock.millis()
                            val today = LocalDate.now(container.clock)
                            val statuses = container.observerLogRepository.getCompanionSyncStatuses(prefs.localSubjectId)
                            val reminderState = CompanionSyncReminderEvaluator.evaluate(
                                statuses = statuses,
                                thresholdDays = prefs.companionSyncReminderDays,
                                today = today,
                                reminderEnabledAtEpochMillis = prefs.companionSyncReminderEnabledAtEpochMillis,
                                nowEpochMillis = nowMillis,
                            )
                            val post = CompanionSyncReminderEvaluator.shouldPostNotification(
                                reminderState = reminderState,
                                lastNotifiedAtEpochMillis = prefs.lastCompanionSyncNotifiedAtEpochMillis,
                                nowEpochMillis = nowMillis,
                            )
                            if (post) {
                                container.preferencesRepository.setLastCompanionSyncNotifiedAtEpochMillis(nowMillis)
                                customBody = if (reminderState.staleCompanions.size == 1) {
                                    val only = reminderState.staleCompanions[0]
                                    if (only.observerId == null) {
                                        context.getString(R.string.notif_sync_request_body_none_yet, reminderState.thresholdDays)
                                    } else {
                                        context.getString(R.string.notif_sync_request_body_single, only.label, reminderState.thresholdDays)
                                    }
                                } else {
                                    context.getString(
                                        R.string.notif_sync_request_body_multi,
                                        reminderState.staleCompanions.size,
                                        reminderState.thresholdDays,
                                    )
                                }
                            }
                            post
                        }
                    }
                    ReminderConstants.TARGET_OBSERVER -> {
                        if (prefs.appModality != AppModality.STANDALONE_OBSERVER || !prefs.observerReminderEnabled) {
                            false
                        } else if (container == null) {
                            true
                        } else {
                            val now = ZonedDateTime.now(container.clock)
                            val effectiveDate = EffectiveDateResolver.effectiveLogDate(
                                now,
                                prefs.standaloneOvernightCutoffTime,
                            )
                            val subjectId = prefs.pairedSubjectId.orEmpty()
                            val observerId = prefs.standaloneObserverId
                            val existing = if (subjectId.isNotBlank() && observerId.isNotBlank()) {
                                container.observerLogRepository.getLog(effectiveDate, subjectId, observerId)
                            } else {
                                null
                            }
                            ReminderCompletenessEvaluator.shouldPostStandaloneObserverReminder(prefs, existing)
                        }
                    }
                    ReminderConstants.TARGET_SLEEP ->
                        prefs.appModality == AppModality.PRIMARY &&
                            prefs.sleepTrackingMode == SleepTrackingMode.MANUAL &&
                            prefs.manualSleepReminderMode == ManualSleepReminderMode.MORNING_REMINDER
                    else -> {
                        if (prefs.appModality != AppModality.PRIMARY || !prefs.moodReminderEnabled) {
                            false
                        } else if (container == null) {
                            true
                        } else {
                            val now = ZonedDateTime.now(container.clock)
                            val effectiveDate = EffectiveDateResolver.effectiveLogDate(
                                now,
                                prefs.overnightCutoffTime,
                            )
                            val existing = container.moodLogRepository.getLogForDate(effectiveDate)
                            ReminderCompletenessEvaluator.shouldPostPrimaryMoodReminder(prefs, existing)
                        }
                    }
                }

                if (shouldPost) {
                    postNotification(context, target, customBody)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postNotification(context: Context, target: String, bodyOverride: String? = null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ReminderConstants.EXTRA_DEEP_LINK_TARGET, target)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            ReminderConstants.notificationIdForTarget(target),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val channelId = when (target) {
            ReminderConstants.TARGET_SLEEP -> ReminderConstants.CHANNEL_SLEEP
            ReminderConstants.TARGET_OBSERVER -> ReminderConstants.CHANNEL_OBSERVER
            ReminderConstants.TARGET_SYNC_REQUEST -> ReminderConstants.CHANNEL_SYNC_REMINDER
            else -> ReminderConstants.CHANNEL_MOOD
        }
        val title = context.getString(
            when (target) {
                ReminderConstants.TARGET_SLEEP -> R.string.notif_sleep_title
                ReminderConstants.TARGET_OBSERVER -> R.string.notif_observer_title
                ReminderConstants.TARGET_SYNC_REQUEST -> R.string.notif_sync_request_title
                else -> R.string.notif_mood_title
            },
        )
        val body = bodyOverride ?: context.getString(
            when (target) {
                ReminderConstants.TARGET_SLEEP -> R.string.notif_sleep_body
                ReminderConstants.TARGET_OBSERVER -> R.string.notif_observer_body
                ReminderConstants.TARGET_SYNC_REQUEST -> R.string.notif_sync_request_body_generic
                else -> R.string.notif_mood_body
            },
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_moodband)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(
                ReminderConstants.notificationIdForTarget(target),
                notification,
            )
        } catch (_: SecurityException) {
            // Permission revoked concurrently; skip notification safely.
        }
    }
}

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isSupportedAction = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
        if (!isSupportedAction) {
            return
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? MoodbandApplication ?: return@launch
                val prefs = app.container.preferencesRepository.getCurrent()
                app.container.reminderScheduler.syncSchedules(prefs)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
