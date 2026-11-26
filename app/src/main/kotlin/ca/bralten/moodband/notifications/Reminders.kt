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
import ca.bralten.moodband.domain.model.ManualSleepReminderMode
import ca.bralten.moodband.domain.model.SleepTrackingMode
import ca.bralten.moodband.domain.model.UserPreferences
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object ReminderConstants {
    const val CHANNEL_MOOD = "mood_reminders"
    const val CHANNEL_SLEEP = "sleep_reminders"

    const val ACTION_REMINDER_MOOD = "ca.bralten.moodband.action.REMINDER_MOOD"
    const val ACTION_REMINDER_SLEEP = "ca.bralten.moodband.action.REMINDER_SLEEP"

    const val EXTRA_DEEP_LINK_TARGET = "extra_deep_link_target"
    const val TARGET_MOOD = "mood"
    const val TARGET_SLEEP = "sleep"

    private const val REQ_CODE_MOOD = 1001
    private const val REQ_CODE_SLEEP = 1002
    private const val NOTIF_ID_MOOD = 2001
    private const val NOTIF_ID_SLEEP = 2002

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
        manager.createNotificationChannel(moodChannel)
        manager.createNotificationChannel(sleepChannel)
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

    fun notificationIdForTarget(target: String): Int =
        if (target == TARGET_SLEEP) NOTIF_ID_SLEEP else NOTIF_ID_MOOD
}

class ReminderScheduler(private val context: Context) {
    private val alarmManager: AlarmManager? =
        context.getSystemService(AlarmManager::class.java)

    fun syncSchedules(prefs: UserPreferences, now: ZonedDateTime = ZonedDateTime.now()) {
        val manager = alarmManager ?: return
        val moodPending = ReminderConstants.moodReceiverPendingIntent(context)
        if (prefs.moodReminderEnabled) {
            scheduleNextDailyAlarm(manager, prefs.moodReminderTime, moodPending, now)
        } else {
            manager.cancel(moodPending)
        }

        val sleepPending = ReminderConstants.sleepReceiverPendingIntent(context)
        val shouldScheduleSleep = prefs.sleepTrackingMode == SleepTrackingMode.MANUAL &&
            prefs.manualSleepReminderMode == ManualSleepReminderMode.MORNING_REMINDER
        if (shouldScheduleSleep) {
            scheduleNextDailyAlarm(manager, prefs.sleepReminderTime, sleepPending, now)
        } else {
            manager.cancel(sleepPending)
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

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderConstants.createNotificationChannels(context)
        val isSleep = intent.action == ReminderConstants.ACTION_REMINDER_SLEEP
        val target = if (isSleep) ReminderConstants.TARGET_SLEEP else ReminderConstants.TARGET_MOOD

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? MoodbandApplication
                val prefs = app?.container?.preferencesRepository?.getCurrent() ?: UserPreferences()
                app?.container?.reminderScheduler?.syncSchedules(prefs)

                val shouldPost = if (isSleep) {
                    prefs.sleepTrackingMode == SleepTrackingMode.MANUAL &&
                        prefs.manualSleepReminderMode == ManualSleepReminderMode.MORNING_REMINDER
                } else {
                    prefs.moodReminderEnabled
                }

                if (shouldPost) {
                    postNotification(context, isSleep, target)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postNotification(context: Context, isSleep: Boolean, target: String) {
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

        val channelId = if (isSleep) ReminderConstants.CHANNEL_SLEEP else ReminderConstants.CHANNEL_MOOD
        val title = context.getString(
            if (isSleep) R.string.notif_sleep_title else R.string.notif_mood_title,
        )
        val body = context.getString(
            if (isSleep) R.string.notif_sleep_body else R.string.notif_mood_body,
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
