package it.triplette.polygenwatch.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint

/**
 * The 24-hour day bar as three white alpha masks (empty, elapsed, current hour).
 * They're tinted separately in the widget, so the bar follows the widget's theme without re-rendering.
 */
object DotStrip {
    const val SLOTS = 24
    private const val PITCH = 30f
    private const val DIAMETER = 18f

    data class Layers(val empty: Bitmap, val done: Bitmap, val now: Bitmap)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }

    fun render(hour: Int): Layers {
        val current = hour.coerceIn(0, SLOTS - 1)
        return Layers(
            empty = strip { it > current },
            done = strip { it < current },
            now = strip { it == current },
        )
    }

    private fun strip(include: (Int) -> Boolean): Bitmap {
        val width = (PITCH * (SLOTS - 1) + DIAMETER).toInt()
        val bitmap = Bitmap.createBitmap(width, DIAMETER.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val r = DIAMETER / 2
        for (i in 0 until SLOTS) {
            if (include(i)) canvas.drawCircle(i * PITCH + r, r, r, paint)
        }
        return bitmap
    }
}
