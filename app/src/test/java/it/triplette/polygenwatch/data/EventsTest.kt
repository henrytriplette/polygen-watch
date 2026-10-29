package it.triplette.polygenwatch.data

import it.triplette.polygenwatch.settings.HourFormat
import it.triplette.polygenwatch.settings.WidgetHours
import it.triplette.polygenwatch.settings.resolveIs24Hour
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class EventsTest {
    private val zone = ZoneId.of("Europe/Rome")
    private fun at(h: Int, m: Int = 0, day: Int = 29) =
        LocalDateTime.of(2026, 10, day, h, m).atZone(zone).toInstant().toEpochMilli()

    private fun event(id: Long, begin: Long, end: Long, allDay: Boolean = false, declined: Boolean = false) =
        CalendarEvent(id, "E$id", begin, end, allDay, declined)

    @Test
    fun `pick skips ended, all-day and declined events`() {
        val now = at(10)
        val events = listOf(
            event(1, at(8), at(9)),                          // ended
            event(2, at(0), at(0, day = 30), allDay = true), // all-day
            event(3, at(11), at(12), declined = true),       // declined
            event(4, at(13), at(14)),
        )
        assertEquals(4L, EventPicker.pick(events, now)?.id)
    }

    @Test
    fun `pick prefers the ongoing event`() {
        val now = at(10)
        val events = listOf(event(1, at(11), at(12)), event(2, at(9, 30), at(10, 30)))
        assertEquals(2L, EventPicker.pick(events, now)?.id)
    }

    @Test
    fun `pick returns null when nothing is left`() {
        assertNull(EventPicker.pick(emptyList(), at(10)))
    }

    @Test
    fun `next boundary is start for upcoming and end for ongoing`() {
        assertEquals(at(11), EventPicker.nextBoundary(event(1, at(11), at(12)), at(10)))
        assertEquals(at(12), EventPicker.nextBoundary(event(1, at(9), at(12)), at(10)))
        assertNull(EventPicker.nextBoundary(null, at(10)))
    }

    @Test
    fun `ongoing event is live`() {
        val line = EventFormat.whenLine(event(1, at(9), at(10, 30)), at(10), zone, is24Hour = true, Locale.UK)
        assertEquals("NOW → 10:30", line.text)
        assertTrue(line.live)
    }

    @Test
    fun `event within the hour counts down`() {
        val line = EventFormat.whenLine(event(1, at(10, 25), at(11)), at(10), zone, is24Hour = true, Locale.UK)
        assertEquals("IN 25 MIN · 10:25", line.text)
        assertFalse(line.live)
    }

    @Test
    fun `later today shows the range`() {
        val line = EventFormat.whenLine(event(1, at(14, 30), at(15)), at(10), zone, is24Hour = true, Locale.UK)
        assertEquals("14:30 → 15:00", line.text)
    }

    @Test
    fun `tomorrow and later days`() {
        val tmrw = EventFormat.whenLine(event(1, at(9, day = 30), at(10, day = 30)), at(10), zone, true, Locale.UK)
        assertEquals("TMRW 09:00", tmrw.text)
        val later = EventFormat.whenLine(event(1, at(9, day = 31), at(10, day = 31)), at(10), zone, true, Locale.UK)
        assertEquals("SAT 31 OCT 09:00", later.text)
    }

    @Test
    fun `twelve hour format`() {
        val line = EventFormat.whenLine(event(1, at(14, 30), at(15)), at(10), zone, is24Hour = false, Locale.US)
        assertEquals("2:30 PM → 3:00 PM", line.text)
    }

    @Test
    fun `widget hour setting overrides the app default`() {
        assertNull(resolveIs24Hour(WidgetHours.DEFAULT, HourFormat.SYSTEM))
        assertTrue(resolveIs24Hour(WidgetHours.DEFAULT, HourFormat.H24)!!)
        assertFalse(resolveIs24Hour(WidgetHours.H12, HourFormat.H24)!!)
        assertTrue(resolveIs24Hour(WidgetHours.H24, HourFormat.H12)!!)
    }
}
