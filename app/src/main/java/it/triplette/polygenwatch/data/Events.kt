package it.triplette.polygenwatch.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CalendarEvent(
    val id: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val declined: Boolean,
)

/** The when-line under an event title. [live] events are happening now and carry the accent. */
data class WhenLine(val text: String, val live: Boolean)

object EventPicker {
    /** First timed event that hasn't ended and wasn't declined; ongoing events win over later ones. */
    fun pick(events: List<CalendarEvent>, now: Long): CalendarEvent? =
        events
            .asSequence()
            .filter { !it.allDay && !it.declined && it.end > now }
            .sortedWith(compareBy<CalendarEvent> { it.begin }.thenBy { it.end })
            .firstOrNull()

    /** When the widget next needs redrawing for this event: its start (to go live) or its end. */
    fun nextBoundary(event: CalendarEvent?, now: Long): Long? = when {
        event == null -> null
        event.begin > now -> event.begin
        else -> event.end
    }
}

object EventFormat {
    private const val SOON_MINUTES = 60L

    fun whenLine(
        event: CalendarEvent,
        now: Long,
        zone: ZoneId,
        is24Hour: Boolean,
        locale: Locale = Locale.getDefault(),
    ): WhenLine {
        val time = DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", locale)
        val begin = Instant.ofEpochMilli(event.begin).atZone(zone)
        val end = Instant.ofEpochMilli(event.end).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

        if (event.begin <= now) {
            return WhenLine("NOW → ${end.format(time)}", live = true)
        }

        val minutes = (event.begin - now) / 60_000
        if (minutes < SOON_MINUTES) {
            return WhenLine("IN ${maxOf(minutes, 1)} MIN · ${begin.format(time)}", live = false)
        }

        val day: LocalDate = begin.toLocalDate()
        val text = when (day) {
            today -> "${begin.format(time)} → ${end.format(time)}"
            today.plusDays(1) -> "TMRW ${begin.format(time)}"
            else -> "${begin.format(DateTimeFormatter.ofPattern("EEE dd MMM", locale))} ${begin.format(time)}"
        }
        return WhenLine(text.uppercase(locale), live = false)
    }
}
