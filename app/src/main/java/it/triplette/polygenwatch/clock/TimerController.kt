package it.triplette.polygenwatch.clock

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import it.triplette.polygenwatch.MainActivity
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.ui.Tab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/** One countdown timer, on the elapsed-realtime clock so wall-clock changes don't move it. */
data class TimerState(
    val duration: Long = 0,
    /** elapsedRealtime at which it ends; set while running. */
    val endElapsed: Long = 0,
    /** Time left while paused. */
    val remaining: Long = 0,
    val running: Boolean = false,
) {
    val idle: Boolean get() = !running && remaining <= 0

    fun remainingAt(elapsed: Long): Long = if (running) (endElapsed - elapsed).coerceAtLeast(0) else remaining
}

object TimerController {
    private const val PREFS = "polygen_watch_timer"

    private val mutable = MutableStateFlow<TimerState?>(null)

    fun state(context: Context): StateFlow<TimerState?> {
        if (mutable.value == null) mutable.value = load(context)
        return mutable
    }

    fun start(context: Context, duration: Long) {
        val end = SystemClock.elapsedRealtime() + duration
        set(context, TimerState(duration = duration, endElapsed = end, remaining = duration, running = true))
    }

    fun pause(context: Context) {
        val s = state(context).value ?: return
        if (!s.running) return
        set(context, s.copy(running = false, remaining = s.remainingAt(SystemClock.elapsedRealtime())))
    }

    fun resume(context: Context) {
        val s = state(context).value ?: return
        if (s.running || s.remaining <= 0) return
        set(context, s.copy(running = true, endElapsed = SystemClock.elapsedRealtime() + s.remaining))
    }

    fun cancel(context: Context) = set(context, TimerState())

    /** Called when it fires: back to idle, keeping the last duration for a quick restart. */
    fun finished(context: Context) {
        val s = state(context).value ?: TimerState()
        set(context, TimerState(duration = s.duration))
    }

    /** elapsedRealtime restarts at boot, so a timer can't survive one. */
    fun onBoot(context: Context) = set(context, TimerState())

    private fun set(context: Context, state: TimerState) {
        mutable.value = state
        prefs(context).edit {
            putLong("duration", state.duration)
            putLong("end", state.endElapsed)
            putLong("remaining", state.remaining)
            putBoolean("running", state.running)
        }
        schedule(context, state)
        notify(context, state)
        TimerTileService.refresh(context)
    }

    private fun load(context: Context): TimerState = prefs(context).run {
        TimerState(
            duration = getLong("duration", 0),
            endElapsed = getLong("end", 0),
            remaining = getLong("remaining", 0),
            running = getBoolean("running", false),
        )
    }

    private fun schedule(context: Context, state: TimerState) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val fire = receiverIntent(context, TimerReceiver.ACTION_FIRE)
        if (state.running) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, state.endElapsed, fire)
        } else {
            alarms.cancel(fire)
        }
    }

    /** Ongoing countdown notification while running or paused. */
    private fun notify(context: Context, state: TimerState) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (state.idle) {
            manager.cancel(Notifications.ID_TIMER)
            return
        }
        Notifications.ensureChannels(context)
        val left = state.remainingAt(SystemClock.elapsedRealtime())
        val open = PendingIntent.getActivity(
            context, 10,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, Tab.TIMER.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, Notifications.CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setContentTitle(context.getString(if (state.running) R.string.timer_running else R.string.timer_paused))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.action_cancel), receiverIntent(context, TimerReceiver.ACTION_CANCEL))
        if (state.running) {
            builder.setUsesChronometer(true).setChronometerCountDown(true).setWhen(System.currentTimeMillis() + left)
        } else {
            builder.setContentText(formatTimer(left))
        }
        runCatching { manager.notify(Notifications.ID_TIMER, builder.build()) }
    }

    private fun receiverIntent(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
        context, action.hashCode(),
        Intent(context, TimerReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** "05:00", "1:02:03": a countdown read-out rounded up to the second, like a kitchen timer. */
fun formatTimer(ms: Long): String {
    val total = (ms + 999) / 1000
    val h = total / 3600
    val m = (total / 60) % 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(Locale.ROOT, h, m, s) else "%02d:%02d".format(Locale.ROOT, m, s)
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_FIRE -> {
                TimerController.finished(context)
                context.startForegroundService(RingService.timerIntent(context))
            }

            ACTION_CANCEL -> TimerController.cancel(context)
        }
    }

    companion object {
        const val ACTION_FIRE = "it.triplette.polygenwatch.TIMER_FIRE"
        const val ACTION_CANCEL = "it.triplette.polygenwatch.TIMER_CANCEL"
    }
}
