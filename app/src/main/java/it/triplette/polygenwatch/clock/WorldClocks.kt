package it.triplette.polygenwatch.clock

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

data class City(val zoneId: String) {
    /** "America/Argentina/Buenos_Aires" → "Buenos Aires". */
    val name: String get() = zoneId.substringAfterLast('/').replace('_', ' ')

    /** "America/Argentina/Buenos_Aires" → "AMERICA · ARGENTINA". */
    val region: String get() = zoneId.substringBeforeLast('/', "").replace('_', ' ').replace("/", " · ").uppercase(Locale.ROOT)
}

object WorldClocks {
    private const val PREFS = "polygen_watch_world"
    private val mutable = MutableStateFlow<List<City>?>(null)

    fun cities(context: Context): StateFlow<List<City>?> {
        if (mutable.value == null) {
            mutable.value = prefs(context).getString("zones", null)
                ?.split(',')?.filter { it.isNotBlank() }?.map(::City)
                ?: DEFAULTS.map(::City)
        }
        return mutable
    }

    fun add(context: Context, zoneId: String) {
        val list = cities(context).value.orEmpty()
        if (list.any { it.zoneId == zoneId }) return
        write(context, list + City(zoneId))
    }

    fun remove(context: Context, zoneId: String) = write(context, cities(context).value.orEmpty().filterNot { it.zoneId == zoneId })

    private fun write(context: Context, list: List<City>) {
        mutable.value = list
        prefs(context).edit { putString("zones", list.joinToString(",") { it.zoneId }) }
    }

    /** Pickable zones: "Region/City" ids only, sorted by city. */
    val allCities: List<City> by lazy {
        ZoneId.getAvailableZoneIds()
            .filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") && it.first().isUpperCase() }
            .map(::City)
            .sortedBy { it.name }
    }

    fun search(query: String): List<City> {
        val q = query.trim()
        if (q.isEmpty()) return allCities
        return allCities.filter { it.name.contains(q, ignoreCase = true) || it.zoneId.contains(q, ignoreCase = true) }
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val DEFAULTS = listOf("Europe/London", "America/New_York", "Asia/Tokyo")
}

object WorldMath {
    /** "+6H · TODAY", "−1H30 · YESTERDAY", "SAME TIME": offset from [local] and the day there. */
    fun describe(zone: ZoneId, local: ZoneId, now: Long): String {
        val instant = Instant.ofEpochMilli(now)
        val there = instant.atZone(zone)
        val here = instant.atZone(local)
        val diffMinutes = (there.offset.totalSeconds - here.offset.totalSeconds) / 60
        val day = when (there.toLocalDate().compareTo(here.toLocalDate())) {
            0 -> "TODAY"
            in 1..Int.MAX_VALUE -> "TOMORROW"
            else -> "YESTERDAY"
        }
        if (diffMinutes == 0) return "SAME TIME"
        val sign = if (diffMinutes > 0) "+" else "−"
        val h = abs(diffMinutes) / 60
        val m = abs(diffMinutes) % 60
        val offset = if (m == 0) "$sign${h}H" else "$sign${h}H%02d".format(Locale.ROOT, m)
        return "$offset · $day"
    }
}
