package it.triplette.polygenwatch.clock

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import it.triplette.polygenwatch.MainActivity
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.ui.Tab

/**
 * The stopwatch in the shade: a live chronometer with Pause and Lap while running, the frozen
 * time with Resume and Reset while paused, nothing once reset.
 */
object StopwatchNotifier {

    fun update(context: Context, state: StopwatchState) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (state.idle) {
            manager.cancel(Notifications.ID_STOPWATCH)
            return
        }
        Notifications.ensureChannels(context)
        val elapsed = state.elapsed(SystemClock.elapsedRealtime())
        val open = PendingIntent.getActivity(
            context, 20,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, Tab.STOPWATCH.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val laps = state.laps.size
        val builder = NotificationCompat.Builder(context, Notifications.CHANNEL_STOPWATCH)
            .setSmallIcon(R.drawable.ic_tile_stopwatch)
            .setContentTitle(context.getString(if (state.running) R.string.stopwatch_running else R.string.stopwatch_paused))
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setSubText(if (laps > 0) context.resources.getQuantityString(R.plurals.stopwatch_laps, laps, laps) else null)
        if (state.running) {
            builder.setOngoing(true)
                .setUsesChronometer(true)
                .setWhen(System.currentTimeMillis() - elapsed)
                .setShowWhen(true)
                .addAction(0, context.getString(R.string.action_pause), action(context, StopwatchReceiver.ACTION_PAUSE))
                .addAction(0, context.getString(R.string.action_lap), action(context, StopwatchReceiver.ACTION_LAP))
        } else {
            builder.setContentText(StopwatchFormat.format(elapsed))
                .addAction(0, context.getString(R.string.action_resume), action(context, StopwatchReceiver.ACTION_START))
                .addAction(0, context.getString(R.string.action_reset), action(context, StopwatchReceiver.ACTION_RESET))
        }
        runCatching { manager.notify(Notifications.ID_STOPWATCH, builder.build()) }
    }

    private fun action(context: Context, name: String): PendingIntent = PendingIntent.getBroadcast(
        context, name.hashCode(),
        Intent(context, StopwatchReceiver::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class StopwatchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_START -> Stopwatch.start(context)
            ACTION_PAUSE -> Stopwatch.pause(context)
            ACTION_LAP -> Stopwatch.lap(context)
            ACTION_RESET -> Stopwatch.reset(context)
        }
    }

    companion object {
        const val ACTION_START = "it.triplette.polygenwatch.STOPWATCH_START"
        const val ACTION_PAUSE = "it.triplette.polygenwatch.STOPWATCH_PAUSE"
        const val ACTION_LAP = "it.triplette.polygenwatch.STOPWATCH_LAP"
        const val ACTION_RESET = "it.triplette.polygenwatch.STOPWATCH_RESET"
    }
}
