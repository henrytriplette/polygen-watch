package it.triplette.polygenwatch.clock

import kotlin.math.sqrt
import kotlin.random.Random

/** What it takes to dismiss an alarm. Snooze is always one tap. */
enum class Challenge { NONE, MATH, SHAKE }

/** A sum awake enough to need thinking: two-digit addition, or a small multiplication. */
data class MathProblem(val a: Int, val b: Int, val times: Boolean) {
    val answer: Int get() = if (times) a * b else a + b
    val text: String get() = "$a ${if (times) "×" else "+"} $b"

    fun check(input: String): Boolean = input.toIntOrNull() == answer

    companion object {
        fun next(random: Random = Random.Default): MathProblem =
            if (random.nextBoolean()) MathProblem(random.nextInt(12, 90), random.nextInt(12, 90), times = false)
            else MathProblem(random.nextInt(3, 10), random.nextInt(12, 30), times = true)
    }
}

/**
 * Counts deliberate shakes from accelerometer samples: a jolt above [THRESHOLD_G] counts once,
 * then further jolts are ignored for [DEBOUNCE_MS] so one wave of the arm isn't five shakes.
 */
class ShakeCounter(private val needed: Int = NEEDED) {
    var count = 0
        private set
    private var lastShake = Long.MIN_VALUE / 2

    val done: Boolean get() = count >= needed
    val progress: Float get() = (count.toFloat() / needed).coerceAtMost(1f)

    /** Feed one sample in m/s²; returns true when it counted as a shake. */
    fun onSample(x: Float, y: Float, z: Float, timeMs: Long): Boolean {
        if (done) return false
        val g = sqrt(x * x + y * y + z * z) / GRAVITY
        if (g < THRESHOLD_G || timeMs - lastShake < DEBOUNCE_MS) return false
        lastShake = timeMs
        count++
        return true
    }

    companion object {
        const val NEEDED = 20
        const val THRESHOLD_G = 2.2f
        const val DEBOUNCE_MS = 250L
        private const val GRAVITY = 9.81f
    }
}
