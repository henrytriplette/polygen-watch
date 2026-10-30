package it.triplette.polygenwatch.clock

import android.os.VibrationEffect

/**
 * Buzzes that grow with the sound: soft pulses rising to full strength over ~20 seconds, then
 * full-strength pulses on repeat. Motors without amplitude control get the plain pattern.
 */
object VibrationRamp {
    const val ON_MS = 600L
    const val OFF_MS = 600L
    const val STEPS = 16
    private const val START = 40

    /** (timings, amplitudes, repeat index) for the ramp. */
    fun waveform(): Triple<LongArray, IntArray, Int> {
        val timings = mutableListOf(0L)
        val amplitudes = mutableListOf(0)
        for (i in 0 until STEPS) {
            timings += ON_MS
            amplitudes += START + (255 - START) * i / (STEPS - 1)
            timings += OFF_MS
            amplitudes += 0
        }
        // Repeat the last full-strength pulse and its pause.
        return Triple(timings.toLongArray(), amplitudes.toIntArray(), timings.size - 2)
    }

    fun effect(amplitudeControl: Boolean): VibrationEffect {
        if (!amplitudeControl) return VibrationEffect.createWaveform(longArrayOf(0, ON_MS, OFF_MS), 0)
        val (timings, amplitudes, repeat) = waveform()
        return VibrationEffect.createWaveform(timings, amplitudes, repeat)
    }
}
