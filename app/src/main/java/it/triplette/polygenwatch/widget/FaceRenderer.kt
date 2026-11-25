package it.triplette.polygenwatch.widget

import android.content.Context
import android.content.res.ColorStateList
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.data.BatteryState
import it.triplette.polygenwatch.data.CalendarEvent
import it.triplette.polygenwatch.data.EventFormat
import it.triplette.polygenwatch.data.WeatherFormat
import it.triplette.polygenwatch.data.WeatherSnapshot
import it.triplette.polygenwatch.design.Doto
import it.triplette.polygenwatch.design.Palette
import it.triplette.polygenwatch.design.ThemePair
import it.triplette.polygenwatch.design.WidgetPalettes
import it.triplette.polygenwatch.settings.AppSettings
import it.triplette.polygenwatch.settings.DigitMode
import it.triplette.polygenwatch.settings.ThemeMode
import it.triplette.polygenwatch.settings.WidgetConfig
import it.triplette.polygenwatch.settings.orSystem
import it.triplette.polygenwatch.settings.resolveIs24Hour
import it.triplette.polygenwatch.ui.clock.TimeText
import it.triplette.polygenwatch.widget.canvas.CanvasRenderer
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale

/** Calendar + battery snapshot for the Micrographics face. */
data class LiveData(
    val now: Long,
    val calendarAccess: Boolean,
    val event: CalendarEvent?,
    val battery: BatteryState,
    /** Next alarm from any app, as the system reports it. */
    val nextAlarm: Long? = null,
    val weather: WeatherSnapshot? = null,
    val fahrenheit: Boolean = false,
) {
    val strip: DotStrip.Layers by lazy {
        DotStrip.render(Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY))
    }
}

/**
 * Builds the RemoteViews for every face. The widgets, the in-app previews and the configure
 * screen all go through here, so what you see in the app is what lands on the home screen.
 *
 * Layouts are white in XML; colours are applied here per widget theme. For [ThemeMode.SYSTEM]
 * each colour is a light/night pair and the launcher picks; forced themes pass the same value twice.
 */
class FaceRenderer(private val context: Context) {

    fun responsive(
        face: ClockFace,
        config: WidgetConfig,
        app: AppSettings,
        sizes: List<SizeF>,
        data: LiveData?,
        now: Long = System.currentTimeMillis(),
    ): RemoteViews {
        // Canvas faces carry bitmaps for every size, so they get at most two (portrait and
        // landscape), each with half the pixel budget.
        val distinct = sizes.distinct().take(if (face.painter != null) MAX_CANVAS_SIZES else MAX_SIZES)
        if (distinct.size == 1) return build(face, config, app, distinct[0], data, now)
        return RemoteViews(distinct.associateWith { build(face, config, app, it, data, now, distinct.size) })
    }

    fun build(
        face: ClockFace,
        config: WidgetConfig,
        app: AppSettings,
        size: SizeF,
        data: LiveData?,
        now: Long = System.currentTimeMillis(),
        sizeCount: Int = 1,
    ): RemoteViews {
        val palettes = WidgetPalettes.forAccent(context, config.accent)
        face.painter?.let { painter ->
            val is24 = resolveIs24Hour(config.hours, app.hours).orSystem(context)
            val share = 1f / sizeCount
            val rv = CanvasRenderer(context).build(painter, config, palettes, size, data, now, is24, share)
            chrome(rv, Painter(rv, config.theme, palettes), config)
            rv.setOnClickPendingIntent(android.R.id.background, Intents.alarms(context))
            return rv
        }

        val w = size.width
        val h = size.height
        val compact = face == ClockFace.MICROGRAPHICS && w < COMPACT_WIDTH
        val layout = when (face) {
            ClockFace.DOT_MATRIX -> R.layout.widget_dot_matrix
            ClockFace.DOT_MATRIX_DATE -> R.layout.widget_dot_matrix_date
            ClockFace.MICROGRAPHICS -> if (compact) R.layout.widget_micrographics_compact else R.layout.widget_micrographics
            else -> error("$face is a canvas face")
        }
        val rv = RemoteViews(context.packageName, layout)
        val paint = Painter(rv, config.theme, palettes)

        chrome(rv, paint, config)
        val is24 = resolveIs24Hour(config.hours, app.hours)
        timeRow(rv, paint, config, is24)
        val digits = if (app.digits == DigitMode.DRAWN) drawnDigits(is24.orSystem(context), now) else null
        rv.setOnClickPendingIntent(android.R.id.background, Intents.alarms(context))

        when (face) {
            ClockFace.DOT_MATRIX -> {
                val em = fit((w - 40) / Doto.TIME_ROW_WIDTH, (h - 24) / Doto.LINE_HEIGHT)
                sizeTimeRow(rv, paint, em, tighten = false, digits)
            }

            ClockFace.DOT_MATRIX_DATE -> {
                kicker(rv, paint, config, is24, wordmark = false)
                rule(rv, paint, config)
                val weather = data?.weather?.takeIf { h >= WEATHER_MIN_HEIGHT }
                if (weather != null) {
                    rv.setViewVisibility(R.id.weather_row, View.VISIBLE)
                    rv.setImageViewResource(R.id.weather_icon, WeatherFormat.sky(weather.code, weather.isDay).icon)
                    rv.setTextViewText(R.id.weather_temp, WeatherFormat.temperature(weather.tempC, data.fahrenheit))
                    paint.tint(R.id.weather_icon) { it.text }
                    paint.text(R.id.weather_temp) { it.text }
                }
                val weatherH = if (weather != null) WEATHER_ROW_H else 0f
                val em = fit((w - 48) / Doto.TIME_ROW_WIDTH, (h - 28 - KICKER_H - 4 - weatherH) / TIGHT_HEIGHT)
                sizeTimeRow(rv, paint, em, tighten = true, digits)
            }

            ClockFace.MICROGRAPHICS -> micrographics(rv, paint, config, is24, w, h, compact, data, digits)
        }
        return rv
    }

    private fun micrographics(
        rv: RemoteViews, paint: Painter, config: WidgetConfig, is24: Boolean?,
        w: Float, h: Float, compact: Boolean, data: LiveData?, digits: Pair<String, String>?,
    ) {
        kicker(rv, paint, config, is24, wordmark = !compact && w >= 300)
        listOf(R.id.divider_top, R.id.divider_bottom, R.id.footer_divider).forEach { paint.tint(it) { p -> p.line } }

        val em: Float
        if (compact) {
            val innerH = h - 26
            val showEvent = innerH - COMPACT_FIXED_WITH_EVENT >= 40
            rv.setViewVisibility(R.id.event_block, if (showEvent) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.divider_top, if (showEvent) View.VISIBLE else View.GONE)
            rv.setInt(R.id.event_title, "setMaxLines", 1)
            val timeH = innerH - if (showEvent) COMPACT_FIXED_WITH_EVENT else COMPACT_FIXED
            em = fit((w - 32) / Doto.TIME_ROW_WIDTH, timeH / TIGHT_HEIGHT)
        } else {
            paint.tint(R.id.divider_mid) { it.line }
            val bodyH = h - 30 - REGULAR_FIXED
            val timeColW = (w - 40 - 29) * 0.56f
            rv.setInt(R.id.event_title, "setMaxLines", if (bodyH > 70) 2 else 1)
            em = fit(timeColW / Doto.TIME_ROW_WIDTH, bodyH / TIGHT_HEIGHT)
        }
        sizeTimeRow(rv, paint, em, tighten = true, digits)

        event(rv, paint, config, data, is24.orSystem(context))
        footer(rv, paint, config, data, showAlarm = !compact, is24 = is24.orSystem(context))
    }

    // --- pieces ----------------------------------------------------------------------------

    private fun chrome(rv: RemoteViews, paint: Painter, config: WidgetConfig) {
        val solid = if (config.solidBackground) View.VISIBLE else View.GONE
        listOf(R.id.chrome_fill, R.id.chrome_dots, R.id.chrome_stroke).forEach { rv.setViewVisibility(it, solid) }
        paint.tint(R.id.chrome_fill) { it.bg }
        paint.tint(R.id.chrome_dots) { it.dot }
        paint.tint(R.id.chrome_stroke) { it.line }
        // On bare wallpaper the hairline grey disappears; lift the brackets to muted ink.
        val bracket: (Palette) -> Int = if (config.solidBackground) { p -> p.lineStrong } else { p -> p.textMute }
        listOf(R.id.bracket_tl, R.id.bracket_tr, R.id.bracket_br, R.id.bracket_bl).forEach { paint.tint(it, bracket) }
    }

    private fun timeRow(rv: RemoteViews, paint: Painter, config: WidgetConfig, is24: Boolean?) {
        val hours = when (is24) {
            null -> "hh" to "HH"
            true -> "HH" to "HH"
            false -> "hh" to "hh"
        }
        rv.setCharSequence(R.id.clock_hours, "setFormat12Hour", hours.first)
        rv.setCharSequence(R.id.clock_hours, "setFormat24Hour", hours.second)
        paint.text(R.id.clock_hours) { it.text }
        paint.text(R.id.clock_minutes) { it.text }
        paint.tint(R.id.colon, ACCENT)
    }

    /** Hours and minutes for drawn mode, as the TextClocks would format them. */
    private fun drawnDigits(is24: Boolean, now: Long): Pair<String, String> {
        val time = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        val hour = if (is24) time.hour else (time.hour % 12).let { if (it == 0) 12 else it }
        return "%02d".format(Locale.ROOT, hour) to "%02d".format(Locale.ROOT, time.minute)
    }

    private fun sizeTimeRow(rv: RemoteViews, paint: Painter, em: Float, tighten: Boolean, digits: Pair<String, String>?) {
        val dip = TypedValue.COMPLEX_UNIT_DIP
        if (digits != null) {
            val (hours, minutes) = digits
            listOf(R.id.clock_hours, R.id.clock_minutes).forEach { rv.setViewVisibility(it, View.GONE) }
            listOf(R.id.digits_hours to hours, R.id.digits_minutes to minutes).forEach { (id, text) ->
                rv.setViewVisibility(id, View.VISIBLE)
                rv.setDrawnImage(id, DigitBitmaps.render(context, text, em))
                rv.setViewLayoutWidth(id, em * Doto.DIGIT_ADVANCE * text.length, dip)
                rv.setViewLayoutHeight(id, em * Doto.LINE_HEIGHT, dip)
                paint.tint(id) { it.text }
            }
            rv.setContentDescription(R.id.time_row, "$hours:$minutes")
        }
        rv.setTextViewTextSize(R.id.clock_hours, dip, em)
        rv.setTextViewTextSize(R.id.clock_minutes, dip, em)
        rv.setViewLayoutWidth(R.id.colon, em * Doto.COLON_WIDTH, dip)
        rv.setViewLayoutHeight(R.id.colon, em * Doto.LINE_HEIGHT, dip)
        if (tighten) {
            // Pull neighbours into the empty band above/below the dot grid.
            val pull = -em * (Doto.BOX_SLACK - TIGHT_GAP)
            rv.setViewLayoutMargin(R.id.time_row, RemoteViews.MARGIN_TOP, pull, dip)
            rv.setViewLayoutMargin(R.id.time_row, RemoteViews.MARGIN_BOTTOM, pull, dip)
        }
    }

    private fun kicker(rv: RemoteViews, paint: Painter, config: WidgetConfig, is24: Boolean?, wordmark: Boolean) {
        rv.setViewVisibility(R.id.kicker_label, if (wordmark) View.VISIBLE else View.GONE)
        paint.tint(R.id.mark, ACCENT)
        paint.text(R.id.kicker_label) { it.textDim }
        paint.text(R.id.clock_date) { it.text }
        paint.text(R.id.clock_ampm) { it.textMute }
        val ampm = when (is24) {
            null -> "a" to ""
            true -> "" to ""
            false -> "a" to "a"
        }
        rv.setCharSequence(R.id.clock_ampm, "setFormat12Hour", ampm.first)
        rv.setCharSequence(R.id.clock_ampm, "setFormat24Hour", ampm.second)
    }

    private fun rule(rv: RemoteViews, paint: Painter, config: WidgetConfig) {
        paint.tint(R.id.rule_line) { it.lineStrong }
        paint.tint(R.id.rule_accent, ACCENT)
    }

    private fun event(rv: RemoteViews, paint: Painter, config: WidgetConfig, data: LiveData?, is24: Boolean) {
        paint.text(R.id.event_label) { it.textMute }
        if (data == null) {
            // Preview without data: keep the sample strings from XML.
            paint.text(R.id.event_title) { it.text }
            paint.text(R.id.event_when) { it.textDim }
            return
        }
        val event = data.event
        when {
            !data.calendarAccess -> {
                rv.setTextViewText(R.id.event_title, context.getString(R.string.event_no_access))
                rv.setTextViewText(R.id.event_when, context.getString(R.string.event_no_access_hint))
                paint.text(R.id.event_title) { it.textGhost }
                paint.text(R.id.event_when) { it.textMute }
                rv.setOnClickPendingIntent(R.id.event_block, Intents.requestCalendar(context))
            }

            event == null -> {
                rv.setTextViewText(R.id.event_title, context.getString(R.string.event_none_title))
                rv.setTextViewText(R.id.event_when, context.getString(R.string.event_none))
                paint.text(R.id.event_title) { it.textDim }
                paint.text(R.id.event_when) { it.textGhost }
                rv.setOnClickPendingIntent(R.id.event_block, Intents.calendar(context, data.now))
            }

            else -> {
                val line = EventFormat.whenLine(event, data.now, ZoneId.systemDefault(), is24)
                rv.setTextViewText(R.id.event_title, event.title)
                rv.setTextViewText(R.id.event_when, line.text)
                paint.text(R.id.event_title) { it.text }
                paint.text(R.id.event_when, if (line.live) ACCENT else { p -> p.textDim })
                rv.setOnClickPendingIntent(R.id.event_block, Intents.event(context, event))
            }
        }
    }

    private fun footer(rv: RemoteViews, paint: Painter, config: WidgetConfig, data: LiveData?, showAlarm: Boolean, is24: Boolean) {
        paint.text(R.id.day_label) { it.textMute }
        paint.text(R.id.battery_value) { it.text }
        paint.text(R.id.battery_label) { it.textMute }
        data?.strip?.let { strip ->
            rv.setDrawnImage(R.id.progress_empty, strip.empty)
            rv.setDrawnImage(R.id.progress_done, strip.done)
            rv.setDrawnImage(R.id.progress_now, strip.now)
        }
        // HyperOS 4's launcher ignores the tint on these, leaving the whole bar one colour.
        paint.filter(R.id.progress_empty) { it.textGhost }
        paint.filter(R.id.progress_done) { it.text }
        paint.filter(R.id.progress_now, ACCENT)
        if (data == null) return

        val alarm = data.nextAlarm?.takeIf { showAlarm }
        listOf(R.id.alarm_divider, R.id.alarm_label, R.id.alarm_value).forEach {
            rv.setViewVisibility(it, if (alarm != null) View.VISIBLE else View.GONE)
        }
        if (alarm != null) {
            val (time, suffix) = TimeText.hm(Instant.ofEpochMilli(alarm).atZone(ZoneId.systemDefault()), is24)
            rv.setTextViewText(R.id.alarm_value, time + suffix.orEmpty().take(1))
            paint.tint(R.id.alarm_divider) { it.line }
            paint.text(R.id.alarm_label) { it.textMute }
            paint.text(R.id.alarm_value) { it.text }
        }

        val battery = data.battery
        rv.setTextViewText(R.id.battery_value, "${battery.percent}%")
        rv.setTextViewText(
            R.id.battery_label,
            context.getString(if (battery.charging) R.string.label_charging else R.string.label_battery),
        )
        if (battery.charging) paint.text(R.id.battery_label, ACCENT)
        if (!battery.charging && battery.percent <= LOW_BATTERY) paint.text(R.id.battery_value, ACCENT)
    }


    private fun fit(byWidth: Float, byHeight: Float): Float = minOf(byWidth, byHeight).coerceIn(MIN_EM, MAX_EM)

    private class Painter(private val rv: RemoteViews, private val mode: ThemeMode, private val palettes: ThemePair) {
        private fun pair(pick: (Palette) -> Int): Pair<Int, Int> = when (mode) {
            ThemeMode.SYSTEM -> pick(palettes.light) to pick(palettes.dark)
            ThemeMode.DARK -> pick(palettes.dark) to pick(palettes.dark)
            ThemeMode.LIGHT -> pick(palettes.light) to pick(palettes.light)
        }

        fun text(id: Int, pick: (Palette) -> Int) {
            val (day, night) = pair(pick)
            rv.setColorInt(id, "setTextColor", day, night)
        }

        fun tint(id: Int, pick: (Palette) -> Int) {
            val (day, night) = pair(pick)
            rv.setColorStateList(id, "setImageTintList", ColorStateList.valueOf(day), ColorStateList.valueOf(night))
        }

        /** Like [tint], as a colour filter; it wins over any tint. */
        fun filter(id: Int, pick: (Palette) -> Int) {
            val (day, night) = pair(pick)
            rv.setColorInt(id, "setColorFilter", day, night)
        }
    }

    companion object {
        private val ACCENT: (Palette) -> Int = { it.accent }
        private const val MAX_SIZES = 16
        /** Canvas faces paint a bitmap set per size; two covers portrait and landscape. */
        private const val MAX_CANVAS_SIZES = 2
        private const val MIN_EM = 14f
        private const val MAX_EM = 180f
        private const val LOW_BATTERY = 15
        private const val COMPACT_WIDTH = 260f

        /** Gap kept between the digits and their neighbours when the line box is tightened, in em. */
        private const val TIGHT_GAP = 0.08f
        private const val TIGHT_HEIGHT = Doto.LINE_HEIGHT - 2 * (Doto.BOX_SLACK - TIGHT_GAP)

        // Approximate heights (dp) of the fixed rows around the time, used to size the digits.
        private const val KICKER_H = 15f
        private const val WEATHER_ROW_H = 26f
        private const val WEATHER_MIN_HEIGHT = 110f
        private const val REGULAR_FIXED = KICKER_H + 11 + 11 + 15
        private const val COMPACT_FIXED = KICKER_H + 17 + 15
        private const val COMPACT_FIXED_WITH_EVENT = KICKER_H + 9 + 56 + 17 + 15
    }
}
