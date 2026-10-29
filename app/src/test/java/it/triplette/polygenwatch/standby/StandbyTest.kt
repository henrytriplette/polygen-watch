package it.triplette.polygenwatch.standby

import it.triplette.polygenwatch.settings.NightMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class StandbyTest {

    @Test
    fun `auto night covers late hours and dark rooms`() {
        assertTrue(NightRule.isNight(NightMode.AUTO, LocalTime.of(23, 30), lux = null))
        assertTrue(NightRule.isNight(NightMode.AUTO, LocalTime.of(6, 59), lux = 200f))
        assertFalse(NightRule.isNight(NightMode.AUTO, LocalTime.of(7, 0), lux = null))
        assertFalse(NightRule.isNight(NightMode.AUTO, LocalTime.of(15, 0), lux = 120f))
        assertTrue(NightRule.isNight(NightMode.AUTO, LocalTime.of(15, 0), lux = 1f))
    }

    @Test
    fun `off and always ignore the clock and the light`() {
        assertFalse(NightRule.isNight(NightMode.OFF, LocalTime.of(2, 0), lux = 0f))
        assertTrue(NightRule.isNight(NightMode.ALWAYS, LocalTime.of(12, 0), lux = 1000f))
    }

    @Test
    fun `the face drifts over a 3x3 grid`() {
        val offsets = (0 until 9).map { NightRule.shift(it) }.toSet()
        assertEquals(9, offsets.size)
        assertTrue(offsets.all { (x, y) -> x in -1..1 && y in -1..1 })
        assertEquals(NightRule.shift(0), NightRule.shift(9))
    }

    @Test
    fun `wind-down lands half an hour before the sleep window`() {
        val alarm = 1_000_000_000L
        val now = alarm - 12 * 3_600_000L
        assertEquals(alarm - 8 * 3_600_000L - 30 * 60_000L, Bedtime.reminderAt(alarm, 480, now))
        // Off, no alarm, or already past it: nothing to schedule.
        assertNull(Bedtime.reminderAt(alarm, 0, now))
        assertNull(Bedtime.reminderAt(null, 480, now))
        assertNull(Bedtime.reminderAt(alarm, 480, alarm - 3_600_000L))
    }
}
