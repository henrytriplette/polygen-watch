package it.triplette.polygenwatch.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ChallengesTest {

    @Test
    fun `math problems check their own answer`() {
        val random = Random(42)
        repeat(50) {
            val p = MathProblem.next(random)
            assertTrue(p.text, p.check(p.answer.toString()))
            assertFalse(p.check((p.answer + 1).toString()))
            assertFalse(p.check(""))
        }
        assertEquals(56, MathProblem(7, 8, times = true).answer)
        assertEquals("23 + 48", MathProblem(23, 48, times = false).text)
    }

    @Test
    fun `shakes count once per jolt and need the full set`() {
        val counter = ShakeCounter(needed = 3)
        // Resting phone: gravity only.
        assertFalse(counter.onSample(0f, 0f, 9.81f, 0))
        // A jolt counts; a second sample in the same jolt doesn't.
        assertTrue(counter.onSample(30f, 0f, 9.81f, 1_000))
        assertFalse(counter.onSample(30f, 0f, 9.81f, 1_100))
        assertTrue(counter.onSample(0f, 30f, 9.81f, 1_400))
        assertFalse(counter.done)
        assertTrue(counter.onSample(-30f, 0f, 9.81f, 1_800))
        assertTrue(counter.done)
        assertEquals(1f, counter.progress)
        assertFalse(counter.onSample(-30f, 0f, 9.81f, 3_000))
    }

    @Test
    fun `vibration ramps up and repeats at full strength`() {
        val (timings, amplitudes, repeat) = VibrationRamp.waveform()
        assertEquals(timings.size, amplitudes.size)
        val pulses = amplitudes.filter { it > 0 }
        assertEquals(VibrationRamp.STEPS, pulses.size)
        assertEquals(pulses.sorted(), pulses)
        assertEquals(255, pulses.last())
        assertEquals(255, amplitudes[repeat])
    }

    @Test
    fun `primary timer is the soonest running one`() {
        val timers = Timers(
            timers = listOf(
                TimerState(1, running = true, endElapsed = 9_000),
                TimerState(2, running = true, endElapsed = 5_000),
                TimerState(3, running = false, remaining = 1_000),
            ),
        )
        assertEquals(2, timers.primary?.id)
        assertEquals(3, Timers(listOf(TimerState(1, remaining = 5), TimerState(3, remaining = 5))).primary?.id)
        assertEquals(null, Timers().primary)
    }
}
