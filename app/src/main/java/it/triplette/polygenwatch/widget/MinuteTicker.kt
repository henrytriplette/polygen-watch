package it.triplette.polygenwatch.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import it.triplette.polygenwatch.settings.DigitMode
import it.triplette.polygenwatch.settings.SettingsStore
import kotlin.concurrent.thread

/**
 * Redraws canvas faces, and drawn-mode digits, at each minute boundary.
 *
 * Uses a non-waking RTC alarm: it fires on time while the screen is on, and while the device
 * sleeps it waits for the next wake. That covers every moment a home-screen widget is visible
 * without waking the phone. Exact timing comes from USE_EXACT_ALARM (this is a clock app); if
 * exact alarms are unavailable it falls back to an inexact one.
 */
object MinuteTicker {
    /** Land just after the boundary so the redraw reads the new minute. */
    private const val SLACK_MS = 250L

    fun sync(context: Context) {
        val drawn = SettingsStore(context).app().digits == DigitMode.DRAWN
        val needed = ClockFace.entries.any { face ->
            (face.ticking || drawn) && face.widgetIds(context).isNotEmpty()
        }
        if (needed) schedule(context) else cancel(context)
    }

    fun schedule(context: Context, now: Long = System.currentTimeMillis()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val next = (now / 60_000 + 1) * 60_000 + SLACK_MS
        val pi = pendingIntent(context)
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExact(AlarmManager.RTC, next, pi)
        } else {
            alarms.set(AlarmManager.RTC, next, pi)
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, TickReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class TickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        thread(name = "pw-tick") {
            try {
                // Re-arm first: the chain is one alarm deep, so a redraw that throws must not end it.
                MinuteTicker.sync(context)
                WidgetUpdater.updateAll(context, tick = true)
            } finally {
                pending.finish()
            }
        }
    }
}
