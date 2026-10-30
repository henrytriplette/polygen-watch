package it.triplette.polygenwatch.clock

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.SystemClock
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import it.triplette.polygenwatch.R

/**
 * Quick Settings tiles. Tap toggles (start / pause / resume); long-press opens the tab, through
 * MainActivity's QS_TILE_PREFERENCES filter. The tiles refresh whenever the panel opens and when
 * the controllers ask for it after a change.
 */
class TimerTileService : TileService() {

    override fun onStartListening() = render()

    /** Acts on the primary timer: pause the soonest running one, resume a paused one, or start again. */
    override fun onClick() {
        val timers = TimerController.state(this).value ?: Timers()
        val primary = timers.primary
        when {
            primary == null -> TimerController.start(this, timers.lastDuration.takeIf { it > 0 } ?: DEFAULT_MS)
            primary.running -> TimerController.pause(this, primary.id)
            else -> TimerController.resume(this, primary.id)
        }
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val timers = TimerController.state(this).value ?: Timers()
        val primary = timers.primary
        val left = primary?.remainingAt(SystemClock.elapsedRealtime()) ?: 0
        val more = (timers.timers.size - 1).takeIf { it > 0 }?.let { " +$it" }.orEmpty()
        tile.label = primary?.label?.ifBlank { null } ?: getString(R.string.tile_timer)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_timer)
        tile.state = if (primary?.running == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = when {
            primary == null -> getString(R.string.tile_start, formatTimer(timers.lastDuration.takeIf { it > 0 } ?: DEFAULT_MS))
            primary.running -> getString(R.string.tile_left, formatTimer(left)) + more
            else -> getString(R.string.tile_paused, formatTimer(left)) + more
        }
        tile.updateTile()
    }

    companion object {
        private const val DEFAULT_MS = 5 * 60_000L

        fun refresh(context: Context) =
            requestListeningState(context, ComponentName(context, TimerTileService::class.java))
    }
}

class StopwatchTileService : TileService() {

    override fun onStartListening() = render()

    override fun onClick() {
        val state = Stopwatch.state(this).value ?: StopwatchState()
        if (state.running) Stopwatch.pause(this) else Stopwatch.start(this)
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val state = Stopwatch.state(this).value ?: StopwatchState()
        val elapsed = StopwatchFormat.format(state.elapsed(SystemClock.elapsedRealtime())).substringBefore('.')
        tile.label = getString(R.string.tile_stopwatch)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_stopwatch)
        tile.state = if (state.running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = when {
            state.running -> getString(R.string.tile_running, elapsed)
            !state.idle -> getString(R.string.tile_paused, elapsed)
            else -> getString(R.string.tile_ready)
        }
        tile.updateTile()
    }

    companion object {
        fun refresh(context: Context) =
            requestListeningState(context, ComponentName(context, StopwatchTileService::class.java))
    }
}
