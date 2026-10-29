package it.triplette.polygenwatch.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.LruCache
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.design.Doto
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Doto digits drawn in our own process, for launchers (HyperOS among them) that replace app fonts
 * inside widgets. Each bitmap is an ALPHA_8 mask covering one full Doto line box (1.2em tall,
 * 0.6em per character), so it drops into the same layout slots as the TextClocks and takes the
 * widget's tint.
 */
object DigitBitmaps {
    /** Keeps a minute's worth of size variants across a few widgets. */
    private val cache = LruCache<String, Bitmap>(24)

    @Volatile
    private var typeface: Typeface? = null

    /** Caps the bitmap scale; past ~3px per dp the dots are already crisp. */
    private const val MAX_SCALE = 3f

    fun render(context: Context, text: String, emDp: Float): Bitmap {
        val scale = minOf(context.resources.displayMetrics.density, MAX_SCALE)
        val emPx = emDp * scale
        val key = "$text@${emPx.roundToInt()}"
        cache.get(key)?.let { return it }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font(context)
            textSize = emPx
        }
        val width = ceil(Doto.DIGIT_ADVANCE * text.length * emPx).toInt().coerceAtLeast(1)
        val height = ceil(Doto.LINE_HEIGHT * emPx).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        Canvas(bitmap).drawText(text, 0f, Doto.ASCENT * emPx, paint)
        cache.put(key, bitmap)
        return bitmap
    }

    private fun font(context: Context): Typeface =
        typeface ?: context.resources.getFont(R.font.doto_black).also { typeface = it }
}
