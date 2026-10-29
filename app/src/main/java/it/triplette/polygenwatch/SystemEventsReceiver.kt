package it.triplette.polygenwatch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import it.triplette.polygenwatch.widget.MinuteTicker
import it.triplette.polygenwatch.widget.WidgetUpdater
import it.triplette.polygenwatch.work.WidgetScheduler
import kotlin.concurrent.thread

/**
 * Clock, zone, locale or 12/24h changes (TIME_SET also fires for the 24-hour toggle), and app
 * upgrades. TextClock follows most of these itself; this redraws the event line and day bar.
 */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        thread(name = "pw-system-event") {
            try {
                WidgetUpdater.updateAll(context)
                if (WidgetScheduler.hasLiveWidgets(context)) WidgetScheduler.start(context)
                MinuteTicker.sync(context)
            } finally {
                pending.finish()
            }
        }
    }
}
