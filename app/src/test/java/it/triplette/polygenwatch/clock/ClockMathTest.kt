package it.triplette.polygenwatch.clock

import it.triplette.polygenwatch.ui.clock.TimeText
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class ClockMathTest {
    private val rome = ZoneId.of("Europe/Rome")

    // 2026-10-29 is a Thursday.
    private fun at(day: Int, h: Int, m: Int = 0, month: Int = 10) =
        LocalDateTime.of(2026, month, day, h, m).atZone(rome).toInstant().toEpochMilli()

    @Test
    fun `one-time alarm later today rings today`() {
        val alarm = Alarm(1, hour = 18, minute = 30)
        assertEquals(at(29, 18, 30), AlarmMath.nextTrigger(alarm, at(29, 10), rome))
    }

    @Test
    fun `one-time alarm already past rings tomorrow`() {
        val alarm = Alarm(1, hour = 7, minute = 0)
        assertEquals(at(30, 7), AlarmMath.nextTrigger(alarm, at(29, 10), rome))
    }

    @Test
    fun `alarm at exactly now moves to the next occurrence`() {
        val alarm = Alarm(1, hour = 10, minute = 0)
        assertEquals(at(30, 10), AlarmMath.nextTrigger(alarm, at(29, 10), rome))
    }

    @Test
    fun `repeating alarm skips to the next selected day`() {
        val weekdays = Alarm(1, hour = 7, minute = 0, days = DayOfWeek.entries.take(5).toSet())
        // Friday 30 at 08:00 → next is Monday 2 Nov.
        assertEquals(at(2, 7, month = 11), AlarmMath.nextTrigger(weekdays, at(30, 8), rome))
    }

    @Test
    fun `repeating alarm crosses the DST change at local time`() {
        // Clocks go back on Sunday 25 Oct 2026 in Rome; a daily 07:00 stays at 07:00 local.
        val daily = Alarm(1, hour = 7, minute = 0, days = DayOfWeek.entries.toSet())
        assertEquals(at(25, 7), AlarmMath.nextTrigger(daily, at(24, 8), rome))
    }

    @Test
    fun `skipping passes over exactly one occurrence`() {
        val daily = Alarm(1, hour = 7, minute = 0, days = DayOfWeek.entries.toSet())
        val now = at(29, 22)
        val next = AlarmMath.nextOccurrence(daily, now, rome)
        assertEquals(at(30, 7), next)
        val skipped = daily.copy(skipped = next)
        assertEquals(at(31, 7), AlarmMath.nextTrigger(skipped, now, rome))
        // Once the skipped occurrence has gone by, the skip no longer matters.
        assertEquals(at(1, 7, month = 11), AlarmMath.nextTrigger(skipped, at(31, 8), rome))
    }

    @Test
    fun `assistant days use calendar numbering`() {
        assertEquals(setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.SATURDAY), ClockApi.days(listOf(1, 2, 7)))
        assertEquals(emptySet<DayOfWeek>(), ClockApi.days(null))
        assertEquals(setOf(DayOfWeek.WEDNESDAY), ClockApi.days(listOf(4, 0, 9)))
    }

    @Test
    fun `countdown reads in days, hours and minutes`() {
        assertEquals("1D 2H", AlarmMath.countdown(at(30, 12), at(29, 10)))
        assertEquals("7H 05M", AlarmMath.countdown(at(29, 17, 5), at(29, 10)))
        assertEquals("12M", AlarmMath.countdown(at(29, 10, 12), at(29, 10)))
        assertEquals("<1M", AlarmMath.countdown(at(29, 10) + 30_000, at(29, 10)))
    }

    @Test
    fun `timer rounds up to the second`() {
        assertEquals("05:00", formatTimer(300_000))
        assertEquals("00:01", formatTimer(1))
        assertEquals("1:02:03", formatTimer(3_723_000))
    }

    @Test
    fun `stopwatch shows centiseconds`() {
        assertEquals("00:12.34", StopwatchFormat.format(12_345))
        assertEquals("1:00:00.00", StopwatchFormat.format(3_600_000))
        assertEquals(listOf(10L, 15L, 5L), StopwatchFormat.lapDurations(listOf(10, 25, 30)))
    }

    @Test
    fun `world offsets and day`() {
        val now = at(29, 22)
        assertEquals("+8H · TOMORROW", WorldMath.describe(ZoneId.of("Asia/Tokyo"), rome, now))
        assertEquals("−5H · TODAY", WorldMath.describe(ZoneId.of("America/New_York"), rome, now))
        assertEquals("+4H30 · TOMORROW", WorldMath.describe(ZoneId.of("Asia/Kolkata"), rome, now))
        assertEquals("SAME TIME", WorldMath.describe(rome, rome, now))
    }

    @Test
    fun `city names come from zone ids`() {
        val city = City("America/Argentina/Buenos_Aires")
        assertEquals("Buenos Aires", city.name)
        assertEquals("AMERICA · ARGENTINA", city.region)
    }

    @Test
    fun `time text in both formats`() {
        assertEquals("07:05" to null, TimeText.hm(7, 5, is24 = true))
        assertEquals("12:00" to "AM", TimeText.hm(0, 0, is24 = false))
        assertEquals("01:30" to "PM", TimeText.hm(13, 30, is24 = false))
    }

    @Test
    fun `day sets get short names`() {
        assertEquals("ONCE", TimeText.days(emptySet(), Locale.UK))
        assertEquals("WEEKDAYS", TimeText.days(DayOfWeek.entries.take(5).toSet(), Locale.UK))
        assertEquals("EVERY DAY", TimeText.days(DayOfWeek.entries.toSet(), Locale.UK))
        assertEquals("MON FRI", TimeText.days(setOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY), Locale.UK))
    }
}
