package it.triplette.polygenwatch.standby

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.clock.AlarmMath
import it.triplette.polygenwatch.clock.AlarmRepository
import it.triplette.polygenwatch.clock.Notifications
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.settings.WidgetHours
import it.triplette.polygenwatch.settings.orSystem
import it.triplette.polygenwatch.settings.resolveIs24Hour
import it.triplette.polygenwatch.ui.clock.TimeText
import java.time.Instant
import java.time.ZoneId

/**
 * Wind-down reminder: [WIND_DOWN_MS] before you'd need to be asleep to get your sleep goal
 * before the next alarm (any app's, via AlarmManager.getNextAlarmClock). Re-armed whenever the
 * next alarm changes, at boot, and after it fires.
 */
object Bedtime {
    const val WIND_DOWN_MS = 30 * 60_000L

    /** When to remind, or null when it's off, there's no alarm, or it's already too late. */
    fun reminderAt(nextAlarm: Long?, sleepGoalMinutes: Int, now: Long): Long? {
        if (nextAlarm == null || sleepGoalMinutes <= 0) return null
        val at = nextAlarm - sleepGoalMinutes * 60_000L - WIND_DOWN_MS
        return at.takeIf { it > now }
    }

    fun reschedule(context: Context, now: Long = System.currentTimeMillis()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = reminder(context)
        alarms.cancel(pending)
        val goal = SettingsStore(context).app().sleepGoalMinutes
        val next = alarms.nextAlarmClock?.triggerTime
        val at = reminderAt(next, goal, now) ?: return
        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    fun notify(context: Context, now: Long = System.currentTimeMillis()) {
        val app = SettingsStore(context).app()
        val next = context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime ?: return
        if (app.sleepGoalMinutes <= 0 || next <= now) return
        Notifications.ensureChannels(context)

        val is24 = resolveIs24Hour(WidgetHours.DEFAULT, app.hours).orSystem(context)
        val (time, suffix) = TimeText.hm(Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()), is24)
        // Name the alarm when it's one of ours.
        val label = AlarmRepository.all(context)
            .firstOrNull { it.enabled && AlarmMath.nextTrigger(it, now, ZoneId.systemDefault()) == next }
            ?.label?.takeIf { it.isNotBlank() }
        val hours = app.sleepGoalMinutes / 60
        val minutes = app.sleepGoalMinutes % 60
        val goal = if (minutes == 0) "${hours}h" else "${hours}h ${minutes}m"
        val alarmText = listOfNotNull(time + suffix?.let { " $it" }.orEmpty(), label).joinToString(" · ")

        val standby = PendingIntent.getActivity(
            context, 30, Intent(context, StandbyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, Notifications.CHANNEL_BEDTIME)
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setContentTitle(context.getString(R.string.bedtime_title))
            .setContentText(context.getString(R.string.bedtime_text, goal, alarmText))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(standby)
            .addAction(0, context.getString(R.string.action_standby), standby)
            .setTimeoutAfter(WIND_DOWN_MS * 2)
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java).notify(Notifications.ID_BEDTIME, notification) }
    }

    private fun reminder(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 31, Intent(context, BedtimeReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class BedtimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Bedtime.notify(context)
        // Arm the next night's reminder once this alarm has moved on.
        Bedtime.reschedule(context, System.currentTimeMillis() + 60_000)
    }
}
