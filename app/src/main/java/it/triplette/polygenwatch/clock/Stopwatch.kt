package it.triplette.polygenwatch.clock

import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * Stopwatch kept as timestamps rather than a ticking counter, so it keeps time with the app
 * closed. [laps] holds the total elapsed time at each lap press.
 */
data class StopwatchState(
    val running: Boolean = false,
    /** elapsedRealtime when the current run started. */
    val startedAt: Long = 0,
    /** Time banked from earlier runs. */
    val banked: Long = 0,
    val laps: List<Long> = emptyList(),
) {
    fun elapsed(now: Long): Long = banked + if (running) now - startedAt else 0
    val idle: Boolean get() = !running && banked == 0L
}

object Stopwatch {
    private const val PREFS = "polygen_watch_stopwatch"
    private val mutable = MutableStateFlow<StopwatchState?>(null)

    fun state(context: Context): StateFlow<StopwatchState?> {
        if (mutable.value == null) mutable.value = load(context)
        return mutable
    }

    fun start(context: Context) = update(context) {
        if (it.running) it else it.copy(running = true, startedAt = SystemClock.elapsedRealtime())
    }

    fun pause(context: Context) = update(context) {
        if (!it.running) it else it.copy(running = false, banked = it.elapsed(SystemClock.elapsedRealtime()))
    }

    fun lap(context: Context) = update(context) {
        if (!it.running) it else it.copy(laps = it.laps + it.elapsed(SystemClock.elapsedRealtime()))
    }

    fun reset(context: Context) = update(context) { StopwatchState() }

    /** elapsedRealtime restarts at boot; bank what we can't measure any more. */
    fun onBoot(context: Context) = update(context) { it.copy(running = false) }

    private fun update(context: Context, change: (StopwatchState) -> StopwatchState) {
        val next = change(state(context).value ?: StopwatchState())
        mutable.value = next
        StopwatchNotifier.update(context, next)
        StopwatchTileService.refresh(context)
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean("running", next.running)
            putLong("started", next.startedAt)
            putLong("banked", next.banked)
            putString("laps", next.laps.joinToString(","))
        }
    }

    private fun load(context: Context): StopwatchState =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).run {
            StopwatchState(
                running = getBoolean("running", false),
                startedAt = getLong("started", 0),
                banked = getLong("banked", 0),
                laps = getString("laps", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() },
            )
        }
}

object StopwatchFormat {
    /** "00:12.34" under an hour, "1:02:03.45" past it. Centiseconds, truncated. */
    fun format(ms: Long): String {
        val cs = (ms / 10) % 100
        val s = (ms / 1000) % 60
        val m = (ms / 60_000) % 60
        val h = ms / 3_600_000
        return if (h > 0) "%d:%02d:%02d.%02d".format(Locale.ROOT, h, m, s, cs) else "%02d:%02d.%02d".format(Locale.ROOT, m, s, cs)
    }

    /** Lap durations from cumulative split times. */
    fun lapDurations(splits: List<Long>): List<Long> = splits.mapIndexed { i, t -> t - (splits.getOrNull(i - 1) ?: 0) }
}
