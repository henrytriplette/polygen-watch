package it.triplette.polygenwatch.clock

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Alarms, persisted as JSON in prefs. Every change reschedules with the system. */
object AlarmRepository {
    private const val PREFS = "polygen_watch_alarms"
    private const val KEY = "alarms"

    private val state = MutableStateFlow<List<Alarm>?>(null)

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
