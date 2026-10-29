package it.triplette.polygenwatch.ui.clock

import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** Clock read-outs for the app screens. Digits stay Latin: Doto has no other numerals. */
object TimeText {
    /** ("07:30", null) in 24h, ("7:30", "AM") in 12h. */
    fun hm(hour: Int, minute: Int, is24: Boolean): Pair<String, String?> {
        if (is24) return "%02d:%02d".format(Locale.ROOT, hour, minute) to null
        val h = (hour % 12).let { if (it == 0) 12 else it }
        return "%02d:%02d".format(Locale.ROOT, h, minute) to if (hour < 12) "AM" else "PM"
    }

    fun hm(time: ZonedDateTime, is24: Boolean) = hm(time.hour, time.minute, is24)

    /** "THU · 29 OCT" in the user's language. */
    fun dateKicker(time: ZonedDateTime, locale: Locale = Locale.getDefault()): String =
        "${time.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} · %02d ${time.month.getDisplayName(TextStyle.SHORT, locale)}"
            .format(Locale.ROOT, time.dayOfMonth)
            .uppercase(locale)

    /** The week in the locale's order (Monday-first in most of Europe, Sunday-first in the US). */
    fun week(locale: Locale = Locale.getDefault()): List<DayOfWeek> {
        val first = WeekFields.of(locale).firstDayOfWeek
        return (0L until 7L).map { first.plus(it) }
    }

    /** "FRI" in the user's language. */
    fun dayShort(day: DayOfWeek, locale: Locale = Locale.getDefault()): String =
        day.getDisplayName(TextStyle.SHORT, locale).uppercase(locale)

    fun dayLetter(day: DayOfWeek, locale: Locale = Locale.getDefault()): String =
        day.getDisplayName(TextStyle.NARROW, locale)

    /** "MON TUE FRI", "WEEKDAYS", "EVERY DAY", "ONCE". */
    fun days(days: Set<DayOfWeek>, locale: Locale = Locale.getDefault()): String = when {
        days.isEmpty() -> "ONCE"
        days.size == 7 -> "EVERY DAY"
        days == DayOfWeek.entries.take(5).toSet() -> "WEEKDAYS"
        days == setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> "WEEKENDS"
        else -> week(locale).filter { it in days }.joinToString(" ") { it.getDisplayName(TextStyle.SHORT, locale) }.uppercase(locale)
    }
}
