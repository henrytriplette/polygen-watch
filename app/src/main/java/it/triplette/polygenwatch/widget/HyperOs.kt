package it.triplette.polygenwatch.widget

import android.os.Build

/**
 * HyperOS 4's launcher applies RemoteViews with its own code. It draws AnalogClock hands around
 * the wrong point and leaves out the second hand, so analog faces get their hands painted there.
 */
object HyperOs {
    private const val REWRITTEN_LAUNCHER = 4

    val misplacesAnalogHands: Boolean by lazy {
        Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) &&
            (majorVersion(Build.VERSION.INCREMENTAL) ?: 0) >= REWRITTEN_LAUNCHER
    }

    /** "OS4.0.8.0.XOAEUXM" -> 4; null for MIUI and other builds. */
    fun majorVersion(incremental: String): Int? =
        Regex("""^OS(\d+)\.""").find(incremental)?.groupValues?.get(1)?.toIntOrNull()
}
