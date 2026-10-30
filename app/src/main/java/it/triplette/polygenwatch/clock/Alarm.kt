package it.triplette.polygenwatch.clock

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    /** Empty = rings once, then switches itself off. */
    val days: Set<DayOfWeek> = emptySet(),
    val label: String = "",
    val enabled: Boolean = true,
    val vibrate: Boolean = true,
    /** Ringtone URI; null = the system default alarm sound. */
    val sound: String? = null,
    /** One occurrence (epoch millis) of a repeating alarm to pass over; stale once it's gone by. */
    val skipped: Long? = null,
    val snoozeMinutes: Int = 10,
    val challenge: Challenge = Challenge.NONE,
) {
    val repeating: Boolean get() = days.isNotEmpty()
}

object AlarmMath {
    /** Next time [alarm] rings strictly after [now], in epoch millis, passing over a skipped one. */
    fun nextTrigger(alarm: Alarm, now: Long, zone: ZoneId): Long {
        val next = nextOccurrence(alarm, now, zone)
        return if (next == alarm.skipped) nextOccurrence(alarm, next, zone) else next
    }

    /** The occurrence a skip would apply to: the next one, ignoring any current skip. */
    fun nextOccurrence(alarm: Alarm, now: Long, zone: ZoneId): Long {
        val current = Instant.ofEpochMilli(now).atZone(zone)
        var candidate: ZonedDateTime = current.toLocalDate().atTime(alarm.hour, alarm.minute).atZone(zone)
        if (!candidate.isAfter(current)) candidate = candidate.plusDays(1)
        if (alarm.repeating) {
            while (candidate.dayOfWeek !in alarm.days) candidate = candidate.plusDays(1)
        }
        return candidate.toInstant().toEpochMilli()
    }

    /** "7H 05M", "12M", "<1M": how far away [at] is. */
    fun countdown(at: Long, now: Long): String {
        val minutes = ((at - now) / 60_000).coerceAtLeast(0)
        val days = minutes / (24 * 60)
        val hours = (minutes / 60) % 24
        val mins = minutes % 60
        return when {
            days > 0 -> "${days}D ${hours}H"
            hours > 0 -> "${hours}H %02dM".format(Locale.ROOT, mins)
            mins > 0 -> "${mins}M"
            else -> "<1M"
        }
    }
}

object AlarmJson {
    fun encode(alarms: List<Alarm>): String = JSONArray().apply {
        alarms.forEach { a ->
            put(
                JSONObject()
                    .put("id", a.id)
                    .put("hour", a.hour)
                    .put("minute", a.minute)
                    .put("days", JSONArray(a.days.map { it.value }))
                    .put("label", a.label)
                    .put("enabled", a.enabled)
                    .put("vibrate", a.vibrate)
                    .put("sound", a.sound ?: JSONObject.NULL)
                    .put("skipped", a.skipped ?: JSONObject.NULL)
                    .put("snooze", a.snoozeMinutes)
                    .put("challenge", a.challenge.name),
            )
        }
    }.toString()

    fun decode(json: String?): List<Alarm> {
        if (json.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val days = o.optJSONArray("days")
            Alarm(
                id = o.getInt("id"),
                hour = o.getInt("hour"),
                minute = o.getInt("minute"),
                days = (0 until (days?.length() ?: 0)).map { DayOfWeek.of(days!!.getInt(it)) }.toSet(),
                label = o.optString("label"),
                enabled = o.optBoolean("enabled", true),
                vibrate = o.optBoolean("vibrate", true),
                sound = if (o.isNull("sound")) null else o.optString("sound"),
                skipped = if (o.isNull("skipped")) null else o.optLong("skipped"),
                snoozeMinutes = o.optInt("snooze", 10),
                challenge = Challenge.entries.firstOrNull { it.name == o.optString("challenge") } ?: Challenge.NONE,
            )
        }
    }
}
