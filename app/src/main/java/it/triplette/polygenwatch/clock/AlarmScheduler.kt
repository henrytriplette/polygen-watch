package it.triplette.polygenwatch.clock

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import it.triplette.polygenwatch.MainActivity
import it.triplette.polygenwatch.ui.Tab
import java.time.ZoneId

/**
 * Hands alarms to the system with setAlarmClock, which survives Doze, shows the alarm icon and
 * feeds "next alarm" to the lock screen. Snoozes use their own request code so they don't
 * clobber the alarm's next regular ring.
 */
object AlarmScheduler {
    const val SNOOZE_MINUTES = 10L
    private const val SNOOZE_OFFSET = 100_000

    fun schedule(context: Context, alarm: Alarm, now: Long = System.currentTimeMillis()) {
        if (!alarm.enabled) {
            cancel(context, alarm.id)
            return
        }
        val at = AlarmMath.nextTrigger(alarm, now, ZoneId.systemDefault())
        setClock(context, at, fire(context, alarm.id, snooze = false), alarm.id)
        UpcomingAlarms.schedule(context, alarm, at, now)
    }

    fun snooze(context: Context, alarmId: Int, now: Long = System.currentTimeMillis()) {
        val minutes = AlarmRepository.get(context, alarmId)?.snoozeMinutes?.toLong() ?: SNOOZE_MINUTES
        val at = now + minutes * 60_000
        setClock(context, at, fire(context, alarmId, snooze = true), alarmId)
        AlarmRepository.setSnooze(context, alarmId, at)
    }

    fun cancel(context: Context, alarmId: Int) {
        val manager = context.getSystemService(AlarmManager::class.java)
        manager.cancel(fire(context, alarmId, snooze = false))
        cancelSnooze(context, alarmId)
        UpcomingAlarms.cancel(context, alarmId)
    }

    fun cancelSnooze(context: Context, alarmId: Int) {
        context.getSystemService(AlarmManager::class.java).cancel(fire(context, alarmId, snooze = true))
        AlarmRepository.clearSnooze(context, alarmId)
    }

    /** After boot, a clock change or an upgrade: the system forgets pending alarms. */
    fun rescheduleAll(context: Context) {
        AlarmRepository.all(context).forEach { schedule(context, it) }
        val now = System.currentTimeMillis()
        AlarmRepository.snoozes(context).value.orEmpty().forEach { (id, at) ->
            if (at > now) setClock(context, at, fire(context, id, snooze = true), id)
            else AlarmRepository.clearSnooze(context, id)
        }
    }

    private fun setClock(context: Context, at: Long, operation: PendingIntent, alarmId: Int) {
        val show = PendingIntent.getActivity(
            context, alarmId,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, Tab.ALARM.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        context.getSystemService(AlarmManager::class.java)
            .setAlarmClock(AlarmManager.AlarmClockInfo(at, show), operation)
    }

    private fun fire(context: Context, alarmId: Int, snooze: Boolean): PendingIntent = PendingIntent.getBroadcast(
        context,
        alarmId + if (snooze) SNOOZE_OFFSET else 0,
        Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_FIRE)
            .putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
            .putExtra(AlarmReceiver.EXTRA_SNOOZE, snooze),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
