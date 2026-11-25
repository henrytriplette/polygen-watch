package it.triplette.polygenwatch.widget.canvas

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Icon
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.design.Palette
import it.triplette.polygenwatch.design.ThemePair
import it.triplette.polygenwatch.settings.ThemeMode
import it.triplette.polygenwatch.settings.WidgetConfig
import it.triplette.polygenwatch.widget.HyperOs
import it.triplette.polygenwatch.widget.LiveData
import it.triplette.polygenwatch.widget.setDrawnImage
import java.time.Instant
import java.time.ZoneId

/**
 * Builds a canvas face: paints it at the widget's size into per-role alpha masks, then stacks
 * and tints them in widget_canvas. The caller adds the shared chrome.
 */
class CanvasRenderer(private val context: Context) {

    fun build(
        painter: FacePainter,
        config: WidgetConfig,
        palettes: ThemePair,
        size: SizeF,
        data: LiveData?,
        now: Long,
        is24: Boolean,
        /** Fraction of the per-update pixel budget this size may use. */
        budgetShare: Float = 1f,
    ): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_canvas)
        rv.setViewVisibility(R.id.preview_name, View.GONE)

        val w = size.width
        val h = size.height
        val canvas = FaceCanvas(context, w, h, FaceCanvas.scaleFor(context, w, h, budgetShare))
        val input = FaceInput(
            Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()), is24, data,
            info = config.info,
            secondZone = config.zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() },
        )
        var hands = painter.paint(canvas, input)
        if (hands != null && HyperOs.misplacesAnalogHands) {
            canvas.hands(hands, input.now.hour, input.now.minute)
            hands = null
        }

        val layers = canvas.bitmaps
        Role.entries.forEach { role ->
            val bitmap = layers[role]
            if (bitmap == null) {
                rv.setViewVisibility(role.viewId, View.GONE)
                return@forEach
            }
            rv.setViewVisibility(role.viewId, View.VISIBLE)
            rv.setDrawnImage(role.viewId, bitmap)
            val (day, night) = pair(config.theme, palettes, role.color)
            rv.setColorStateList(role.viewId, "setImageTintList", ColorStateList.valueOf(day), ColorStateList.valueOf(night))
        }
        rv.setContentDescription(android.R.id.background, input.time)

        if (hands == null) {
            rv.setViewVisibility(R.id.analog, View.GONE)
        } else {
            placeHands(rv, hands, config, palettes)
        }
        return rv
    }

    private fun placeHands(rv: RemoteViews, hands: Hands, config: WidgetConfig, palettes: ThemePair) {
        val dip = TypedValue.COMPLEX_UNIT_DIP
        rv.setViewVisibility(R.id.analog, View.VISIBLE)
        rv.setViewLayoutWidth(R.id.analog, hands.diameter, dip)
        rv.setViewLayoutHeight(R.id.analog, hands.diameter, dip)
        rv.setViewLayoutMargin(R.id.analog, RemoteViews.MARGIN_LEFT, hands.cx - hands.diameter / 2, dip)
        rv.setViewLayoutMargin(R.id.analog, RemoteViews.MARGIN_TOP, hands.cy - hands.diameter / 2, dip)

        val hour = if (hands.thin) R.drawable.hand_thin_hour else R.drawable.hand_hour
        val minute = if (hands.thin) R.drawable.hand_thin_minute else R.drawable.hand_minute
        icon(rv, "setHourHand", hour, config, palettes) { it.text }
        icon(rv, "setMinuteHand", minute, config, palettes) { it.text }
        if (hands.seconds && config.seconds) {
            icon(rv, "setSecondHand", R.drawable.hand_second, config, palettes) { it.accent }
        }
    }

    private fun icon(rv: RemoteViews, method: String, res: Int, config: WidgetConfig, palettes: ThemePair, pick: (Palette) -> Int) {
        val (day, night) = pair(config.theme, palettes, pick)
        rv.setIcon(
            R.id.analog, method,
            Icon.createWithResource(context, res).setTint(day),
            Icon.createWithResource(context, res).setTint(night),
        )
    }

    private fun pair(mode: ThemeMode, palettes: ThemePair, pick: (Palette) -> Int): Pair<Int, Int> = when (mode) {
        ThemeMode.SYSTEM -> pick(palettes.light) to pick(palettes.dark)
        ThemeMode.DARK -> pick(palettes.dark) to pick(palettes.dark)
        ThemeMode.LIGHT -> pick(palettes.light) to pick(palettes.light)
    }
}
