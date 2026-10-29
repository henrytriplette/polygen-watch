package it.triplette.polygenwatch.standby

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.view.View
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.design.Palette
import it.triplette.polygenwatch.design.Palettes
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.settings.WidgetHours
import it.triplette.polygenwatch.settings.orSystem
import it.triplette.polygenwatch.settings.resolveIs24Hour
import it.triplette.polygenwatch.widget.ClockFace
import it.triplette.polygenwatch.widget.LiveData
import it.triplette.polygenwatch.widget.WidgetUpdater
import it.triplette.polygenwatch.widget.canvas.FaceCanvas
import it.triplette.polygenwatch.widget.canvas.FaceInput
import it.triplette.polygenwatch.widget.canvas.FacePainter
import it.triplette.polygenwatch.widget.canvas.Hands
import it.triplette.polygenwatch.widget.canvas.Painters
import it.triplette.polygenwatch.widget.canvas.Role
import java.time.ZonedDateTime
import kotlin.concurrent.thread
import kotlin.math.min

/** Faces that work full-screen. Micrographics is a dense widget layout, not a bedside face. */
object StandbyFaces {
    val choices: List<ClockFace> = ClockFace.entries.filter { it != ClockFace.MICROGRAPHICS && it != ClockFace.DOT_MATRIX_DATE }

    fun of(name: String): ClockFace = choices.firstOrNull { it.name == name } ?: ClockFace.DOT_MATRIX

    fun painter(face: ClockFace): FacePainter = face.painter ?: Painters.dotMatrix

    /** Dot Matrix is a wide face; the rest are square. */
    fun wide(face: ClockFace) = face.painter == null
}

/**
 * A clock face painted full-size for stand-by. Repaints its layers once a minute (the analog
 * hands are drawn here every second, minus the second hand at night) and drifts a few dp each
 * minute so a night on an OLED panel doesn't burn the face in.
 */
class StandbyView(context: Context) : View(context) {

    var face: ClockFace = ClockFace.DOT_MATRIX
        set(value) { field = value; invalidateLayers() }

    var night: Boolean = false
        set(value) { if (field != value) { field = value; invalidate() } }

    private val ticker = Handler(Looper.getMainLooper())
    private val density = resources.displayMetrics.density
    private val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private var is24 = true
    @Volatile private var data: LiveData? = null
    private var layers: Map<Role, Bitmap> = emptyMap()
    private var hands: Hands? = null
    private var paintedMinute = -1
    private var paintedSize = 0 to 0

    private val tick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (minuteOfDay() != paintedMinute) {
                invalidateLayers()
                refreshData()
            } else {
                invalidate()
            }
            // Seconds only matter for a sweeping second hand.
            val step = if (hands != null && !night) 1_000L else 60_000L
            ticker.postDelayed(this, step - now % step + 20)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        is24 = resolveIs24Hour(WidgetHours.DEFAULT, SettingsStore(context).app().hours).orSystem(context)
        refreshData()
        ticker.post(tick)
    }

    override fun onDetachedFromWindow() {
        ticker.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    private fun refreshData() {
        val app = context.applicationContext
        thread(name = "pw-standby-data") {
            data = WidgetUpdater.loadLiveData(app, cached = true)
            post { invalidateLayers() }
        }
    }

    private fun invalidateLayers() {
        paintedMinute = -1
        invalidate()
    }

    private fun minuteOfDay(): Int = ZonedDateTime.now().let { it.hour * 60 + it.minute }

    override fun onDraw(canvas: Canvas) {
        val palette: Palette = if (night) NightPalette else Palettes.Dark
        canvas.drawColor(palette.bg)

        // Face box: square faces at 80% of the short side, the wide one at 2:1.
        val boxW: Float
        val boxH: Float
        if (StandbyFaces.wide(face)) {
            boxW = min(width * 0.9f, height * 0.9f * 2f)
            boxH = boxW / 2f
        } else {
            boxW = min(width, height) * 0.8f
            boxH = boxW
        }
        val minute = minuteOfDay()
        if (minute != paintedMinute || paintedSize != (boxW.toInt() to boxH.toInt())) {
            paintLayers(boxW, boxH)
            paintedMinute = minute
            paintedSize = boxW.toInt() to boxH.toInt()
        }

        val (sx, sy) = NightRule.shift(minute)
        val left = (width - boxW) / 2 + sx * SHIFT_DP * density
        val top = (height - boxH) / 2 + sy * SHIFT_DP * density
        Role.entries.forEach { role ->
            val bitmap = layers[role] ?: return@forEach
            layerPaint.color = role.color(palette)
            canvas.drawBitmap(bitmap, left, top, layerPaint)
        }
        hands?.let { drawHands(canvas, it, left, top, palette) }
    }

    private fun paintLayers(boxW: Float, boxH: Float) {
        val fc = FaceCanvas(context, boxW / density, boxH / density, density)
        hands = StandbyFaces.painter(face).paint(fc, FaceInput(ZonedDateTime.now(), is24, data))
        layers = fc.bitmaps
    }

    private fun drawHands(canvas: Canvas, hands: Hands, left: Float, top: Float, palette: Palette) {
        val now = ZonedDateTime.now()
        val cx = left + hands.cx * density
        val cy = top + hands.cy * density
        val half = hands.diameter / 2 * density
        val hour = if (hands.thin) R.drawable.hand_thin_hour else R.drawable.hand_hour
        val minute = if (hands.thin) R.drawable.hand_thin_minute else R.drawable.hand_minute
        val list = buildList {
            add(Triple(hour, (now.hour % 12 + now.minute / 60f) * 30f, palette.text))
            add(Triple(minute, (now.minute + now.second / 60f) * 6f, palette.text))
            if (hands.seconds && !night) add(Triple(R.drawable.hand_second, now.second * 6f, palette.accent))
        }
        list.forEach { (res, deg, color) ->
            val d = context.getDrawable(res)?.mutate() ?: return@forEach
            d.setTint(color)
            d.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
            canvas.save()
            canvas.rotate(deg, cx, cy)
            d.draw(canvas)
            canvas.restore()
        }
    }

    private companion object {
        const val SHIFT_DP = 8
    }
}
