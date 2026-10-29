package it.triplette.polygenwatch.clock

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Alarms, persisted as JSON in prefs. Every change reschedules with the system. Pending snoozes
 * (alarm id -> when it rings again) are kept alongside so the list can show and cancel them.
 */
object AlarmRepository {
    private const val PREFS = "polygen_watch_alarms"
    private const val KEY = "alarms"
    private const val KEY_SNOOZES = "snoozes"

    private val state = MutableStateFlow<List<Alarm>?>(null)
    private val snoozeState = MutableStateFlow<Map<Int, Long>?>(null)

    fun snoozes(context: Context): StateFlow<Map<Int, Long>?> {
        if (snoozeState.value == null) {
            snoozeState.value = prefs(context).getString(KEY_SNOOZES, "").orEmpty()
                .split(',').mapNotNull { entry ->
                    val (id, at) = entry.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
                    (id.toIntOrNull() ?: return@mapNotNull null) to (at.toLongOrNull() ?: return@mapNotNull null)
                }.toMap()
        }
        return snoozeState
    }

    fun setSnooze(context: Context, id: Int, at: Long) = writeSnoozes(context, snoozes(context).value.orEmpty() + (id to at))

    fun clearSnooze(context: Context, id: Int) {
        val current = snoozes(context).value.orEmpty()
        if (id in current) writeSnoozes(context, current - id)
    }

    private fun writeSnoozes(context: Context, map: Map<Int, Long>) {
        snoozeState.value = map
        prefs(context).edit { putString(KEY_SNOOZES, map.entries.joinToString(",") { "${it.key}=${it.value}" }) }
    }

    fun alarms(context: Context): StateFlow<List<Alarm>?> {
        if (state.value == null) state.value = load(context)
        return state
    }

    fun all(context: Context): List<Alarm> = alarms(context).value.orEmpty()

    fun get(context: Context, id: Int): Alarm? = all(context).firstOrNull { it.id == id }

    fun newId(context: Context): Int = (all(context).maxOfOrNull { it.id } ?: 0) + 1

    fun save(context: Context, alarm: Alarm) {
        val list = all(context).filterNot { it.id == alarm.id } + alarm
        write(context, list.sortedWith(compareBy({ it.hour }, { it.minute })))
        AlarmScheduler.schedule(context, alarm)
    }

    fun delete(context: Context, id: Int) {
        AlarmScheduler.cancel(context, id)
        write(context, all(context).filterNot { it.id == id })
    }

    private fun write(context: Context, alarms: List<Alarm>) {
        state.value = alarms
        prefs(context).edit { putString(KEY, AlarmJson.encode(alarms)) }
    }

    private fun load(context: Context): List<Alarm> = AlarmJson.decode(prefs(context).getString(KEY, null))

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
