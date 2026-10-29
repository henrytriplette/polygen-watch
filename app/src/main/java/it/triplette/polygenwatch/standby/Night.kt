package it.triplette.polygenwatch.standby

import it.triplette.polygenwatch.design.Palette
import it.triplette.polygenwatch.settings.NightMode
import java.time.LocalTime

/**
 * The bedside look: everything in dim reds on black. Red light is the least disruptive at night,
 * and on OLED the black ground stays fully off.
 */
val NightPalette = Palette(
    bg = 0xFF000000.toInt(),
    panel = 0xFF080102.toInt(),
    panel2 = 0xFF140304.toInt(),
    panel3 = 0xFF1C0506.toInt(),
    well = 0xFF050101.toInt(),
    line = 0xFF2A0709.toInt(),
    lineStrong = 0xFF3D0A0D.toInt(),
    text = 0xFFB3141B.toInt(),
    textBright = 0xFFCC1820.toInt(),
    textDim = 0xFF6E0C11.toInt(),
    textMute = 0xFF5A0A0E.toInt(),
    textGhost = 0xFF33070A.toInt(),
    accent = 0xFFE01E26.toInt(),
    accentSoft = 0x24E01E26,
    dot = 0x14B3141B,
    hover = 0x0FB3141B,
)

object NightRule {
    /** Night hours for AUTO: from 22:00 until 07:00. */
    val START: LocalTime = LocalTime.of(22, 0)
    val END: LocalTime = LocalTime.of(7, 0)

    /** Below this the room counts as dark (a bedside lamp is ~10-50 lux). */
    const val DARK_LUX = 3f

    fun isNight(mode: NightMode, time: LocalTime, lux: Float?): Boolean = when (mode) {
        NightMode.OFF -> false
        NightMode.ALWAYS -> true
        NightMode.AUTO -> !time.isBefore(START) || time.isBefore(END) || (lux != null && lux < DARK_LUX)
    }

    /**
     * Burn-in guard: the face drifts around a 3×3 grid, one step a minute, so no pixel stays lit
     * in the same place all night. Returns an offset in units of the step.
     */
    fun shift(minuteOfDay: Int): Pair<Int, Int> {
        val i = minuteOfDay % 9
        return (i % 3 - 1) to (i / 3 - 1)
    }
}
