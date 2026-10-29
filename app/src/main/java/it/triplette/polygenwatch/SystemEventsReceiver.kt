package it.triplette.polygenwatch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import it.triplette.polygenwatch.clock.AlarmScheduler
import it.triplette.polygenwatch.clock.Stopwatch
import it.triplette.polygenwatch.clock.TimerController
import it.triplette.polygenwatch.standby.Bedtime
import it.triplette.polygenwatch.widget.MinuteTicker
import it.triplette.polygenwatch.widget.WidgetUpdater
import it.triplette.polygenwatch.work.WidgetScheduler
import kotlin.concurrent.thread

/**
 * Clock, zone, locale or 12/24h changes (TIME_SET also fires for the 24-hour toggle), and app
 * upgrades, boot and next-alarm changes. Re-arms alarms where the system forgot them and redraws
 * the widgets (event line, day bar, next alarm).
 */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        thread(name = "pw-system-event") {
            try {
                when (intent.action) {
                    Intent.ACTION_BOOT_COMPLETED -> {
                        TimerController.onBoot(context)
                        Stopwatch.onBoot(context)
                        AlarmScheduler.rescheduleAll(context)
                    }
                    // The system drops alarms on upgrade; a clock change moves their wall-clock times.
                    Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED ->
                        AlarmScheduler.rescheduleAll(context)
                }
                Bedtime.reschedule(context)
                WidgetUpdater.updateAll(context)
                if (WidgetScheduler.hasLiveWidgets(context)) WidgetScheduler.start(context)
                MinuteTicker.sync(context)
            } finally {
                pending.finish()
            }
        }
    }
}
