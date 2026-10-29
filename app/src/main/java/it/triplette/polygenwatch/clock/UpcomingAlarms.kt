package it.triplette.polygenwatch.clock

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import it.triplette.polygenwatch.MainActivity
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.settings.WidgetHours
import it.triplette.polygenwatch.settings.orSystem
import it.triplette.polygenwatch.settings.resolveIs24Hour
import it.triplette.polygenwatch.ui.Tab
import it.triplette.polygenwatch.ui.clock.TimeText
import java.time.Instant
import java.time.ZoneId

/**
 * A quiet heads-up [LEAD_MS] before each alarm, with "Dismiss" to let you off early: a one-time
 * alarm switches off, a repeating one skips just this occurrence.
 */
object UpcomingAlarms {
    const val LEAD_MS = 30 * 60_000L
    private const val ID_OFFSET = 1_000

    /** Called whenever [alarm] is (re)scheduled to ring at [at]. */
    fun schedule(context: Context, alarm: Alarm, at: Long, now: Long = System.currentTimeMillis()) {
        cancel(context, alarm.id)
        if (at - now <= LEAD_MS) {
            post(context, alarm, at, now)
        } else {
            context.getSystemService(AlarmManager::class.java)
                .setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at - LEAD_MS, show(context, alarm.id))
        }
    }

    fun cancel(context: Context, alarmId: Int) {
        context.getSystemService(AlarmManager::class.java).cancel(show(context, alarmId))
        context.getSystemService(NotificationManager::class.java).cancel(ID_OFFSET + alarmId)
    }

    fun post(context: Context, alarm: Alarm, at: Long, now: Long = System.currentTimeMillis()) {
        if (at <= now) return
        Notifications.ensureChannels(context)
        val is24 = resolveIs24Hour(WidgetHours.DEFAULT, SettingsStore(context).app().hours).orSystem(context)
        val (time, suffix) = TimeText.hm(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()), is24)
        val text = listOfNotNull(time + suffix?.let { " $it" }.orEmpty(), alarm.label.ifBlank { null }).joinToString(" · ")
        val open = PendingIntent.getActivity(
            context, ID_OFFSET + alarm.id,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, Tab.ALARM.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, Notifications.CHANNEL_UPCOMING)
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setContentTitle(context.getString(R.string.upcoming_alarm))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(at - now)
            .addAction(0, context.getString(R.string.action_dismiss_now), dismiss(context, alarm.id, at))
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java).notify(ID_OFFSET + alarm.id, notification)
        }
    }

    /** "Dismiss" on the heads-up: off for a one-time alarm, skip this one for a repeating alarm. */
    fun dismissEarly(context: Context, alarmId: Int, at: Long) {
        val alarm = AlarmRepository.get(context, alarmId) ?: return
        val updated = if (alarm.repeating) alarm.copy(skipped = at) else alarm.copy(enabled = false)
        cancel(context, alarmId)
        // Saving reschedules, which arms the heads-up for the following occurrence.
        AlarmRepository.save(context, updated)
    }

    private fun show(context: Context, alarmId: Int): PendingIntent = PendingIntent.getBroadcast(
        context, ID_OFFSET + alarmId,
        Intent(context, UpcomingReceiver::class.java)
            .setAction(UpcomingReceiver.ACTION_SHOW)
            .putExtra(UpcomingReceiver.EXTRA_ALARM_ID, alarmId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun dismiss(context: Context, alarmId: Int, at: Long): PendingIntent = PendingIntent.getBroadcast(
        context, 2 * ID_OFFSET + alarmId,
        Intent(context, UpcomingReceiver::class.java)
            .setAction(UpcomingReceiver.ACTION_DISMISS)
            .putExtra(UpcomingReceiver.EXTRA_ALARM_ID, alarmId)
            .putExtra(UpcomingReceiver.EXTRA_AT, at),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class UpcomingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ALARM_ID, -1)
        val alarm = AlarmRepository.get(context, id) ?: return
        when (intent.action) {
            ACTION_SHOW -> if (alarm.enabled) {
                val at = AlarmMath.nextTrigger(alarm, System.currentTimeMillis(), ZoneId.systemDefault())
                UpcomingAlarms.post(context, alarm, at)
            }

            ACTION_DISMISS -> UpcomingAlarms.dismissEarly(context, id, intent.getLongExtra(EXTRA_AT, 0))
        }
    }

    companion object {
        const val ACTION_SHOW = "it.triplette.polygenwatch.UPCOMING_SHOW"
        const val ACTION_DISMISS = "it.triplette.polygenwatch.UPCOMING_DISMISS"
        const val EXTRA_ALARM_ID = "alarm_id"
        const val EXTRA_AT = "at"
    }
}
