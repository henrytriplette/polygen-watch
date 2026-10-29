package it.triplette.polygenwatch.clock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** setAlarmClock callback. Rolls the alarm forward, then hands off to RingService. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val id = intent.getIntExtra(EXTRA_ALARM_ID, -1)
        val snooze = intent.getBooleanExtra(EXTRA_SNOOZE, false)
        val alarm = AlarmRepository.get(context, id) ?: return
        if (!snooze && !alarm.enabled) return

        if (snooze) AlarmRepository.clearSnooze(context, id)
        if (!snooze) {
            if (alarm.repeating) AlarmScheduler.schedule(context, alarm) // next occurrence
            else AlarmRepository.save(context, alarm.copy(enabled = false))
        }
        context.startForegroundService(RingService.alarmIntent(context, alarm.id))
    }

    companion object {
        const val ACTION_FIRE = "it.triplette.polygenwatch.ALARM_FIRE"
        const val EXTRA_ALARM_ID = "alarm_id"
        const val EXTRA_SNOOZE = "snooze"
    }
}
