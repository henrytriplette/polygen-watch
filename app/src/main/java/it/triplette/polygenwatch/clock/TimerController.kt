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
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** One countdown, on the elapsed-realtime clock so wall-clock changes don't move it. */
data class TimerState(
    val id: Int = 0,
    val label: String = "",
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

data class Timers(
    val timers: List<TimerState> = emptyList(),
    /** Last duration set, for "Again". */
    val lastDuration: Long = 0,
    val presets: List<Long> = DEFAULT_PRESETS,
) {
    /** The timer the tile and assistant act on: the soonest running one, else the newest. */
    val primary: TimerState?
        get() = timers.filter { it.running }.minByOrNull { it.endElapsed } ?: timers.maxByOrNull { it.id }

    companion object {
        val DEFAULT_PRESETS = listOf(1, 3, 5, 10, 15, 30).map { it * 60_000L }
    }
}

/** Any number of named timers, each with its own system alarm and notification. */
object TimerController {
    private const val PREFS = "polygen_watch_timers"
    private const val NOTIFY_OFFSET = 2_000
    private const val ALARM_OFFSET = 3_000
    private const val GROUP = "timers"
    private const val MAX_PRESETS = 8

    private val mutable = MutableStateFlow<Timers?>(null)

    fun state(context: Context): StateFlow<Timers?> {
        if (mutable.value == null) mutable.value = load(context)
        return mutable
    }

    private fun current(context: Context) = state(context).value ?: Timers()

    fun get(context: Context, id: Int): TimerState? = current(context).timers.firstOrNull { it.id == id }

    /** Starts a new timer and returns its id. */
    fun start(context: Context, duration: Long, label: String = ""): Int {
        val now = current(context)
        val id = (now.timers.maxOfOrNull { it.id } ?: 0) + 1
        val timer = TimerState(id, label.trim().take(30), duration, SystemClock.elapsedRealtime() + duration, duration, running = true)
        update(context, now.copy(timers = now.timers + timer, lastDuration = duration))
        return id
    }

    fun pause(context: Context, id: Int) = change(context, id) {
        if (!it.running) it else it.copy(running = false, remaining = it.remainingAt(SystemClock.elapsedRealtime()))
    }

    fun resume(context: Context, id: Int) = change(context, id) {
        if (it.running || it.remaining <= 0) it else it.copy(running = true, endElapsed = SystemClock.elapsedRealtime() + it.remaining)
    }

    /** One more minute on a running or paused timer. */
    fun addMinute(context: Context, id: Int) = change(context, id) {
        if (it.running) it.copy(endElapsed = it.endElapsed + 60_000, duration = it.duration + 60_000)
        else it.copy(remaining = it.remaining + 60_000, duration = it.duration + 60_000)
    }

    fun cancel(context: Context, id: Int) {
        val now = current(context)
        update(context, now.copy(timers = now.timers.filterNot { it.id == id }), removed = listOf(id))
    }

    /** It rang: the timer is done and leaves the list. */
    fun finished(context: Context, id: Int) = cancel(context, id)

    /** elapsedRealtime restarts at boot, so timers can't survive one. */
    fun onBoot(context: Context) {
        val now = current(context)
        update(context, now.copy(timers = emptyList()), removed = now.timers.map { it.id })
    }

    fun addPreset(context: Context, duration: Long) {
        val now = current(context)
        if (duration <= 0 || duration in now.presets) return
        update(context, now.copy(presets = (now.presets + duration).sorted().takeLast(MAX_PRESETS)))
    }

    fun removePreset(context: Context, duration: Long) {
        val now = current(context)
        update(context, now.copy(presets = now.presets - duration))
    }

    private fun change(context: Context, id: Int, f: (TimerState) -> TimerState) {
        val now = current(context)
        update(context, now.copy(timers = now.timers.map { if (it.id == id) f(it) else it }))
    }

    private fun update(context: Context, next: Timers, removed: List<Int> = emptyList()) {
        mutable.value = next
        prefs(context).edit { putString("state", encode(next)) }
        removed.forEach { id ->
            context.getSystemService(AlarmManager::class.java).cancel(fireIntent(context, id))
            context.getSystemService(NotificationManager::class.java).cancel(NOTIFY_OFFSET + id)
        }
        next.timers.forEach {
            schedule(context, it)
            notify(context, it)
        }
        TimerTileService.refresh(context)
    }

    private fun schedule(context: Context, timer: TimerState) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val fire = fireIntent(context, timer.id)
        if (timer.running) alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, timer.endElapsed, fire)
        else alarms.cancel(fire)
    }

    /** Ongoing countdown per timer, grouped in the shade. */
    private fun notify(context: Context, timer: TimerState) {
        Notifications.ensureChannels(context)
        val left = timer.remainingAt(SystemClock.elapsedRealtime())
        val open = PendingIntent.getActivity(
            context, 10,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, Tab.TIMER.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = timer.label.ifBlank {
            context.getString(if (timer.running) R.string.timer_running else R.string.timer_paused)
        }
        val builder = NotificationCompat.Builder(context, Notifications.CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setGroup(GROUP)
            .setContentIntent(open)
        if (timer.running) {
            builder.setUsesChronometer(true).setChronometerCountDown(true).setWhen(System.currentTimeMillis() + left)
                .addAction(0, context.getString(R.string.action_pause), action(context, TimerReceiver.ACTION_PAUSE, timer.id))
        } else {
            builder.setContentText(context.getString(R.string.timer_paused_at, formatTimer(left)))
                .addAction(0, context.getString(R.string.action_resume), action(context, TimerReceiver.ACTION_RESUME, timer.id))
        }
        builder.addAction(0, context.getString(R.string.action_cancel), action(context, TimerReceiver.ACTION_CANCEL, timer.id))
        runCatching { context.getSystemService(NotificationManager::class.java).notify(NOTIFY_OFFSET + timer.id, builder.build()) }
    }

    private fun fireIntent(context: Context, id: Int) = action(context, TimerReceiver.ACTION_FIRE, id, ALARM_OFFSET)

    private fun action(context: Context, name: String, id: Int, offset: Int = name.hashCode() and 0xFFFF): PendingIntent =
        PendingIntent.getBroadcast(
            context, offset * 100 + id,
            Intent(context, TimerReceiver::class.java).setAction(name).putExtra(TimerReceiver.EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun load(context: Context): Timers = decode(prefs(context).getString("state", null))

    fun encode(state: Timers): String = JSONObject()
        .put("last", state.lastDuration)
        .put("presets", JSONArray(state.presets))
        .put("timers", JSONArray().apply {
            state.timers.forEach {
                put(
                    JSONObject().put("id", it.id).put("label", it.label).put("duration", it.duration)
                        .put("end", it.endElapsed).put("remaining", it.remaining).put("running", it.running),
                )
            }
        }).toString()

    fun decode(json: String?): Timers {
        val o = json?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return Timers()
        val presets = o.optJSONArray("presets")?.let { a -> (0 until a.length()).map { a.getLong(it) } } ?: Timers.DEFAULT_PRESETS
        val timers = o.optJSONArray("timers")?.let { a ->
            (0 until a.length()).mapNotNull { i ->
                val t = a.optJSONObject(i) ?: return@mapNotNull null
                TimerState(
                    id = t.getInt("id"), label = t.optString("label"), duration = t.optLong("duration"),
                    endElapsed = t.optLong("end"), remaining = t.optLong("remaining"), running = t.optBoolean("running"),
                )
            }
        }.orEmpty()
        return Timers(timers, o.optLong("last"), presets)
    }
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
        val id = intent.getIntExtra(EXTRA_ID, -1)
        when (intent.action) {
            ACTION_FIRE -> {
                val label = TimerController.get(context, id)?.label.orEmpty()
                TimerController.finished(context, id)
                context.startForegroundService(RingService.timerIntent(context, label))
            }

            ACTION_PAUSE -> TimerController.pause(context, id)
            ACTION_RESUME -> TimerController.resume(context, id)
            ACTION_CANCEL -> TimerController.cancel(context, id)
        }
    }

    companion object {
        const val ACTION_FIRE = "it.triplette.polygenwatch.TIMER_FIRE"
        const val ACTION_PAUSE = "it.triplette.polygenwatch.TIMER_PAUSE"
        const val ACTION_RESUME = "it.triplette.polygenwatch.TIMER_RESUME"
        const val ACTION_CANCEL = "it.triplette.polygenwatch.TIMER_CANCEL"
        const val EXTRA_ID = "timer_id"
    }
}
