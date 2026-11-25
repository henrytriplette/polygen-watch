package it.triplette.polygenwatch.widget.canvas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.design.Palette
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Colour roles a face paints in. Each becomes one alpha-mask layer, tinted from the palette. */
enum class Role(val viewId: Int, val color: (Palette) -> Int) {
    PANEL(R.id.layer_panel, { it.panel2 }),
    GHOST(R.id.layer_ghost, { it.textGhost }),
    DIM(R.id.layer_dim, { it.textDim }),
    TEXT(R.id.layer_text, { it.text }),
    ACCENT(R.id.layer_accent, { it.accent }),
}

/** Typefaces loaded once from our own resources (drawn here, so launchers can't swap them). */
class Fonts(context: Context) {
    private val res = context.resources
    val doto: Typeface by lazy { res.getFont(R.font.doto_black) }
    val dotoSquare: Typeface by lazy { res.getFont(R.font.doto_square) }
    val grotesk: Typeface by lazy { res.getFont(R.font.space_grotesk_medium) }
    val groteskBold: Typeface by lazy { res.getFont(R.font.space_grotesk_bold) }
    val mono: Typeface by lazy { res.getFont(R.font.space_mono_regular) }
    val monoBold: Typeface by lazy { res.getFont(R.font.space_mono_bold) }
}

/**
 * Painting surface for a canvas face, in dp. Layers are created on first use, so a face only
 * ships the bitmaps it actually draws in. Angles are degrees clockwise from 12 o'clock.
 */
class FaceCanvas(
    val context: Context,
    val width: Float,
    val height: Float,
    private val scale: Float,
) {
    val fonts = Fonts(context)
    private val layers = linkedMapOf<Role, Pair<Bitmap, Canvas>>()

    val bitmaps: Map<Role, Bitmap> get() = layers.mapValues { it.value.first }

    fun canvas(role: Role): Canvas = layers.getOrPut(role) {
        val bitmap = Bitmap.createBitmap(
            (width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(1),
            Bitmap.Config.ALPHA_8,
        )
        bitmap to Canvas(bitmap).apply { scale(scale, scale) }
    }.second

    private fun paint(alpha: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.alpha = alpha }

    // --- shapes ------------------------------------------------------------------------------

    fun circle(role: Role, cx: Float, cy: Float, r: Float, alpha: Int = 255) {
        canvas(role).drawCircle(cx, cy, r, paint(alpha))
    }

    /** Sphere-ish disc: bright core fading to the rim. */
    fun orb(role: Role, cx: Float, cy: Float, r: Float) {
        val p = paint().apply {
            shader = RadialGradient(cx - r * 0.3f, cy - r * 0.35f, r * 1.3f, 0xFFFFFFFF.toInt(), 0x66FFFFFF, Shader.TileMode.CLAMP)
        }
        canvas(role).drawCircle(cx, cy, r, p)
    }

    fun ring(role: Role, cx: Float, cy: Float, r: Float, stroke: Float, alpha: Int = 255) {
        canvas(role).drawCircle(cx, cy, r, paint(alpha).apply { style = Paint.Style.STROKE; strokeWidth = stroke })
    }

    fun arc(role: Role, cx: Float, cy: Float, r: Float, startDeg: Float, sweepDeg: Float, stroke: Float, round: Boolean = true) {
        if (sweepDeg <= 0f) return
        val p = paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT
        }
        canvas(role).drawArc(RectF(cx - r, cy - r, cx + r, cy + r), startDeg - 90f, sweepDeg, false, p)
    }

    fun line(role: Role, x1: Float, y1: Float, x2: Float, y2: Float, stroke: Float, round: Boolean = true, alpha: Int = 255) {
        val p = paint(alpha).apply { strokeWidth = stroke; strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT }
        canvas(role).drawLine(x1, y1, x2, y2, p)
    }

    /** A radial mark on a dial, from [r1] to [r2] at [deg]. */
    fun tick(role: Role, cx: Float, cy: Float, deg: Float, r1: Float, r2: Float, stroke: Float) {
        val (x1, y1) = polar(cx, cy, r1, deg)
        val (x2, y2) = polar(cx, cy, r2, deg)
        line(role, x1, y1, x2, y2, stroke)
    }

    fun rect(role: Role, l: Float, t: Float, r: Float, b: Float, radius: Float = 0f, alpha: Int = 255) {
        canvas(role).drawRoundRect(RectF(l, t, r, b), radius, radius, paint(alpha))
    }

    fun outline(role: Role, l: Float, t: Float, r: Float, b: Float, radius: Float, stroke: Float) {
        val p = paint().apply { style = Paint.Style.STROKE; strokeWidth = stroke }
        val h = stroke / 2
        canvas(role).drawRoundRect(RectF(l + h, t + h, r - h, b - h), radius, radius, p)
    }

    /** Cuts a band out of a layer (the split on flip cards). */
    fun clear(role: Role, l: Float, t: Float, r: Float, b: Float) {
        val p = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        canvas(role).drawRect(l, t, r, b, p)
    }

    // --- text --------------------------------------------------------------------------------

    enum class Align { START, CENTER, END }

    private fun textPaint(font: Typeface, size: Float, tracking: Float) = paint().apply {
        typeface = font
        textSize = size
        letterSpacing = tracking
    }

    fun measure(text: String, font: Typeface, size: Float, tracking: Float = 0f): Float =
        textPaint(font, size, tracking).measureText(text)

    /** Draws [text] with its baseline at [y]; returns the drawn width. */
    fun text(
        role: Role, text: String, font: Typeface, size: Float, x: Float, y: Float,
        align: Align = Align.START, tracking: Float = 0f,
    ): Float {
        val p = textPaint(font, size, tracking)
        val w = p.measureText(text)
        val left = when (align) {
            Align.START -> x
            Align.CENTER -> x - w / 2
            Align.END -> x - w
        }
        canvas(role).drawText(text, left, y, p)
        return w
    }

    /** [text] cut to [maxWidth] with an ellipsis. */
    fun ellipsize(text: String, font: Typeface, size: Float, maxWidth: Float, tracking: Float = 0f): String {
        if (measure(text, font, size, tracking) <= maxWidth) return text
        var end = text.length
        while (end > 0 && measure(text.take(end) + "…", font, size, tracking) > maxWidth) end--
        return text.take(end).trimEnd() + "…"
    }

    /** Largest size at which [text] fits [maxWidth], capped at [maxSize]. */
    fun fit(text: String, font: Typeface, maxWidth: Float, maxSize: Float, tracking: Float = 0f): Float {
        val w = measure(text, font, 100f, tracking)
        return if (w <= 0f) maxSize else minOf(maxSize, maxWidth / w * 100f)
    }

    fun icon(role: Role, @DrawableRes res: Int, l: Float, t: Float, size: Float) {
        val drawable = context.getDrawable(res)?.mutate() ?: return
        drawable.setBounds(l.toInt(), t.toInt(), (l + size).toInt(), (t + size).toInt())
        drawable.setTint(0xFFFFFFFF.toInt())
        drawable.draw(canvas(role))
    }

    /** Hour and minute hands in the text role, for hosts whose AnalogClock can't be trusted. */
    fun hands(hands: Hands, hour: Int, minute: Int) {
        val hourRes = if (hands.thin) R.drawable.hand_thin_hour else R.drawable.hand_hour
        val minuteRes = if (hands.thin) R.drawable.hand_thin_minute else R.drawable.hand_minute
        hand(hourRes, hands, (hour % 12 + minute / 60f) * 30f)
        hand(minuteRes, hands, minute * 6f)
    }

    private fun hand(@DrawableRes res: Int, hands: Hands, deg: Float) {
        val drawable = context.getDrawable(res)?.mutate() ?: return
        val canvas = canvas(Role.TEXT)
        canvas.save()
        canvas.translate(hands.cx, hands.cy)
        canvas.rotate(deg)
        // Integer bounds, so draw on the hands' own 300-unit dial and scale that down.
        canvas.scale(hands.diameter / DIAL, hands.diameter / DIAL)
        drawable.setBounds(-DIAL / 2, -DIAL / 2, DIAL / 2, DIAL / 2)
        drawable.setTint(0xFFFFFFFF.toInt())
        drawable.draw(canvas)
        canvas.restore()
    }

    companion object {
        /** Viewport of the hand drawables. */
        private const val DIAL = 300

        /** Point at [r] from (cx, cy), [deg] clockwise from 12 o'clock. */
        fun polar(cx: Float, cy: Float, r: Float, deg: Float): Pair<Float, Float> {
            val rad = Math.toRadians((deg - 90f).toDouble())
            return (cx + r * cos(rad)).toFloat() to (cy + r * sin(rad)).toFloat()
        }

        /**
         * Pixels per dp for the layers. A widget update crosses a binder call with every layer
         * in it, so keep each layer under ~160k pixels rather than full device density.
         */
        fun scaleFor(context: Context, width: Float, height: Float, share: Float = 1f): Float {
            val density = context.resources.displayMetrics.density
            val budget = sqrt(MAX_LAYER_PIXELS * share / (width * height).coerceAtLeast(1f))
            return minOf(density, MAX_SCALE, budget)
        }

        private const val MAX_SCALE = 2f
        private const val MAX_LAYER_PIXELS = 160_000f
    }
}
