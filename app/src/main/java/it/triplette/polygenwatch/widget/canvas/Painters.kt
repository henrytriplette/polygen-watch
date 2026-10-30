package it.triplette.polygenwatch.widget.canvas

import it.triplette.polygenwatch.clock.City
import it.triplette.polygenwatch.clock.WorldClocks
import it.triplette.polygenwatch.clock.WorldMath
import it.triplette.polygenwatch.data.EventFormat
import it.triplette.polygenwatch.data.WeatherFormat
import it.triplette.polygenwatch.settings.InfoSlot
import it.triplette.polygenwatch.design.Doto
import it.triplette.polygenwatch.ui.clock.TimeText
import it.triplette.polygenwatch.widget.LiveData
import it.triplette.polygenwatch.widget.canvas.FaceCanvas.Align
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** Everything a face needs to paint one minute. */
class FaceInput(
    val now: ZonedDateTime,
    val is24: Boolean,
    val data: LiveData?,
    val locale: Locale = Locale.getDefault(),
    /** Modular's info tile. */
    val info: InfoSlot = InfoSlot.WEATHER,
    /** Dual Time's second city; null = the first saved world-clock city. */
    val secondZone: ZoneId? = null,
) {
    private val hm = TimeText.hm(now, is24)
    /** "14:37" (or "02:37" in 12h). */
    val time: String = hm.first
    val suffix: String? = hm.second
    val hours: String = time.substringBefore(':')
    val minutes: String = time.substringAfter(':')
    val day: String = now.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).uppercase(locale)
    val date: String = "${now.dayOfMonth} ${now.month.getDisplayName(TextStyle.SHORT, locale).uppercase(locale)}"
    val dayDate: String = "$day ${now.dayOfMonth}"

    val weather = data?.weather
    val temperature: String? = weather?.let { WeatherFormat.temperature(it.tempC, data?.fahrenheit == true) }
    val sky = weather?.let { WeatherFormat.sky(it.code, it.isDay) }

    /** 0..1 through the current hour / 12-hour dial / day. */
    val minuteFraction: Float get() = (now.minute + now.second / 60f) / 60f
    val hourFraction: Float get() = ((now.hour % 12) + now.minute / 60f) / 12f
    val dayFraction: Float get() = (now.hour + now.minute / 60f) / 24f
}

/** Where to put the self-ticking AnalogClock over a painted dial, in dp. */
data class Hands(val cx: Float, val cy: Float, val diameter: Float, val thin: Boolean = false, val seconds: Boolean = true)

fun interface FacePainter {
    fun paint(c: FaceCanvas, f: FaceInput): Hands?
}

// --- shared pieces ---------------------------------------------------------------------------

/** Clearance from the widget edge past the corner brackets (10dp inset + 14dp arm). */
private const val CORNER = 26f

/** Smallest label worth drawing; below it a face drops detail instead. */
private const val MIN_LABEL = 8.5f

private fun labelSize(c: FaceCanvas) = (min(c.width, c.height) * 0.075f).coerceIn(9f, 14f)

/** "MON" over "27 OCT" in mono. Returns the bottom y. */
private fun dateStack(c: FaceCanvas, f: FaceInput, x: Float, top: Float, size: Float, align: Align = Align.START): Float {
    c.text(Role.DIM, f.day, c.fonts.mono, size, x, top + size, align, tracking = 0.08f)
    c.text(Role.TEXT, f.date, c.fonts.mono, size, x, top + size * 2.4f, align, tracking = 0.08f)
    return top + size * 2.4f
}

/** Cloud icon + "16°". Returns the drawn width, 0 without weather. */
private fun weatherInline(c: FaceCanvas, f: FaceInput, x: Float, baseline: Float, size: Float, align: Align = Align.START): Float {
    val sky = f.sky ?: return 0f
    val temp = f.temperature ?: return 0f
    val iconSize = size * 1.5f
    val gap = size * 0.5f
    val total = iconSize + gap + c.measure(temp, c.fonts.mono, size)
    val left = when (align) {
        Align.START -> x
        Align.CENTER -> x - total / 2
        Align.END -> x - total
    }
    c.icon(Role.TEXT, sky.icon, left, baseline - iconSize * 0.85f, iconSize)
    c.text(Role.TEXT, temp, c.fonts.mono, size, left + iconSize + gap, baseline)
    return total
}

/** 60 dial marks: long bars at the quarters, medium every 5 minutes, fine minute ticks. */
private fun dialTicks(c: FaceCanvas, cx: Float, cy: Float, r: Float) {
    for (i in 0 until 60) {
        val deg = i * 6f
        when {
            i % 15 == 0 -> c.tick(Role.TEXT, cx, cy, deg, r * 0.86f, r, r * 0.03f)
            i % 5 == 0 -> c.tick(Role.DIM, cx, cy, deg, r * 0.9f, r, r * 0.018f)
            else -> c.tick(Role.GHOST, cx, cy, deg, r * 0.94f, r, r * 0.012f)
        }
    }
}

/** Separator dots for drawn Doto read-outs, on rows 2 and 4 of the digit grid. */
private fun dotoColon(c: FaceCanvas, role: Role, x: Float, baseline: Float, em: Float, square: Boolean) {
    val r = 0.045f * em
    for (row in listOf(0.45f, 0.25f)) {
        val cy = baseline - row * em
        if (square) c.rect(role, x - r, cy - r, x + r, cy + r) else c.circle(role, x, cy, r)
    }
}

/** "HH:mm" in Doto at [em], colon dots in [colon]. Returns the drawn width. */
private fun dotoTime(c: FaceCanvas, role: Role, colon: Role, hours: String, minutes: String, x: Float, baseline: Float, em: Float): Float {
    c.text(role, hours, c.fonts.doto, em, x, baseline)
    dotoColon(c, colon, x + 2 * Doto.DIGIT_ADVANCE * em + 0.14f * em, baseline, em, square = false)
    c.text(role, minutes, c.fonts.doto, em, x + (2 * Doto.DIGIT_ADVANCE + Doto.COLON_WIDTH) * em, baseline)
    return (4 * Doto.DIGIT_ADVANCE + Doto.COLON_WIDTH) * em
}


/** The widget's second city, else the first saved world-clock city that isn't here, else London. */
private fun secondZone(c: FaceCanvas, f: FaceInput): ZoneId = f.secondZone
    ?: WorldClocks.cities(c.context).value?.firstOrNull { it.zoneId != f.now.zone.id }?.let { ZoneId.of(it.zoneId) }
    ?: ZoneId.of("Europe/London")

/**
 * "NEW YORK   −5H YDAY PM" between [left] and [right] on baseline [y]: city on the left, offset on
 * the right. When space is tight the right side sheds AM/PM, then the day, before the city is trimmed.
 */
private fun zoneLabel(
    c: FaceCanvas, f: FaceInput, other: ZoneId, there: ZonedDateTime, thereSuffix: String?,
    left: Float, right: Float, y: Float, label: Float,
) {
    val city = City(other.id).name.uppercase(f.locale)
    val hours = WorldMath.describe(other, f.now.zone, f.now.toInstant().toEpochMilli()).substringBefore(" · ")
    val day = when {
        there.toLocalDate().isAfter(f.now.toLocalDate()) -> "TMRW"
        there.toLocalDate().isBefore(f.now.toLocalDate()) -> "YDAY"
        else -> null
    }
    val room = right - left - 10
    val cityMin = c.measure(city.take(7), c.fonts.monoBold, label, 0.14f)
    val offset = listOf(
        listOfNotNull(hours, day, thereSuffix),
        listOfNotNull(hours, day),
        listOf(hours),
    ).map { it.joinToString(" ") }
        .firstOrNull { room - c.measure(it, c.fonts.monoBold, label, 0.14f) >= cityMin } ?: hours
    val offsetW = c.measure(offset, c.fonts.monoBold, label, 0.14f)
    c.text(Role.DIM, offset, c.fonts.monoBold, label, right, y, Align.END, tracking = 0.14f)
    c.text(Role.DIM, c.ellipsize(city, c.fonts.monoBold, label, room - offsetW, 0.14f), c.fonts.monoBold, label, left, y, tracking = 0.14f)
}

/** "NEXT" over the next event's title and when-line, fitted to the cell. */
private fun eventCell(c: FaceCanvas, f: FaceInput, left: Float, right: Float, top: Float, bottom: Float, label: Float) {
    val width = right - left
    c.text(Role.DIM, "NEXT", c.fonts.monoBold, label, left, top, tracking = 0.14f)
    val data = f.data
    val event = data?.event
    val (title, line) = when {
        data == null -> "—" to null
        !data.calendarAccess -> "No calendar" to null
        event == null -> "No events" to null
        else -> event.title to EventFormat.whenLine(event, data.now, f.now.zone, f.is24, f.locale)
    }
    // Height left between "NEXT" and the when-line caps the title, as well as the width.
    val tallest = ((bottom - top) - label * 2.1f) / 0.95f
    val titleSize = minOf(c.fit(title, c.fonts.grotesk, width, label * 1.5f), tallest).coerceAtLeast(label * 0.9f)
    val titleBase = top + label * 0.5f + titleSize * 0.95f
    c.text(Role.TEXT, c.ellipsize(title, c.fonts.grotesk, titleSize, width), c.fonts.grotesk, titleSize, left, titleBase)
    if (line != null) {
        c.text(if (line.live) Role.ACCENT else Role.DIM, c.ellipsize(line.text, c.fonts.mono, label, width), c.fonts.mono, label, left, bottom)
    } else if (event == null && data?.calendarAccess == true) {
        c.text(Role.GHOST, "7 DAYS", c.fonts.mono, label, left, bottom)
    }
}

// --- faces -----------------------------------------------------------------------------------

object Painters {

    /** 13 · Dual Time: here and one other city, each a Doto read-out, the offset in between. */
    val dualTime = FacePainter { c, f ->
        val w = c.width
        val h = c.height
        val label = labelSize(c)
        val local = f.now.zone
        val other = secondZone(c, f)
        val there = f.now.withZoneSameInstant(other)
        val (thereTime, thereSuffix) = TimeText.hm(there, f.is24)

        val rowW = 4 * Doto.DIGIT_ADVANCE + Doto.COLON_WIDTH
        // Two rows of label + digits, split by the accent rule.
        val em = min((w - 28) / rowW, (h - 28 - label * 5f) / 1.7f)
        val left = 14f
        val top = (h - (em * 1.7f + label * 5f)) / 2

        var y = top + label
        c.text(Role.DIM, City(local.id).name.uppercase(f.locale), c.fonts.monoBold, label, left, y, tracking = 0.14f)
        f.suffix?.let { c.text(Role.DIM, it, c.fonts.monoBold, label, w - left, y, Align.END, tracking = 0.14f) }
        y += em * 0.85f
        dotoTime(c, Role.TEXT, Role.ACCENT, f.hours, f.minutes, left, y, em)
        y += em * 0.2f + label * 0.6f
        c.line(Role.GHOST, left, y, w - left, y, 1.2f, round = false)
        c.line(Role.ACCENT, left, y, left + em * 0.45f, y, 2.4f, round = false)

        y += label * 2f
        zoneLabel(c, f, other, there, thereSuffix, left, w - left, y, label)
        y += em * 0.85f
        dotoTime(c, Role.DIM, Role.DIM, thereTime.substringBefore(':'), thereTime.substringAfter(':'), left, y, em)
        null
    }

    /**
     * 15 · Micrographics · Dual (4×4): kicker, local time large, second city beside the next
     * event, weather / next alarm / battery, and the 24-dot day bar, all on hairlines.
     */
    val micrographicsDual = FacePainter { c, f ->
        val w = c.width
        val h = c.height
        val label = (min(w, h) * 0.04f).coerceIn(MIN_LABEL, 13f)
        val pad = (min(w, h) * 0.065f).coerceAtLeast(18f)
        val left = pad
        val right = w - pad
        val gap = label * 0.9f
        val rowW = 4 * Doto.DIGIT_ADVANCE + Doto.COLON_WIDTH
        val other = secondZone(c, f)
        val there = f.now.withZoneSameInstant(other)
        val (thereTime, thereSuffix) = TimeText.hm(there, f.is24)

        // Vertical budget: everything but the two read-outs is fixed, the read-outs share the rest.
        val fixed = pad * 2 + label * 1.4f + gap * 8 + label * 1.4f * 2 + label * 1.8f + label * 1.2f
        val small = 0.55f
        val em = min((right - left) / rowW, (h - fixed) / (0.75f + 0.75f * small)).coerceAtLeast(12f)
        val em2 = min(em * small, ((right - left) / 2 - gap) / rowW)
        fun rule(y: Float) = c.line(Role.GHOST, left, y, right, y, 1f, round = false, alpha = 150)

        // Centre the block when the width, not the height, limits the read-outs.
        val contentH = label * 6f + gap * 8 + (em + em2) * 0.75f
        // Kicker: mark, wordmark (when it fits), date.
        var y = max(pad, (h - contentH) / 2) + label
        c.rect(Role.ACCENT, left, y - label * 0.72f, left + label * 0.62f, y - label * 0.1f)
        val date = "${f.day} · ${f.date}"
        val dateW = c.measure(date, c.fonts.monoBold, label, 0.16f)
        c.text(Role.TEXT, date, c.fonts.monoBold, label, right, y, Align.END, tracking = 0.16f)
        val mark = "POLYGEN·WATCH"
        if (c.measure(mark, c.fonts.monoBold, label, 0.16f) + label * 1.4f + dateW + label * 2 < right - left) {
            c.text(Role.DIM, mark, c.fonts.monoBold, label, left + label * 1.1f, y, tracking = 0.16f)
        }
        y += gap
        rule(y)

        // Local time.
        y += gap + label
        c.text(Role.DIM, City(f.now.zone.id).name.uppercase(f.locale), c.fonts.monoBold, label, left, y, tracking = 0.14f)
        f.suffix?.let { c.text(Role.DIM, it, c.fonts.monoBold, label, right, y, Align.END, tracking = 0.14f) }
        y += em * 0.75f + label * 0.3f
        dotoTime(c, Role.TEXT, Role.ACCENT, f.hours, f.minutes, left, y, em)
        y += gap
        rule(y)

        // Second city | next event.
        val mid = (left + right) / 2
        val cellTop = y
        y += gap + label
        zoneLabel(c, f, other, there, thereSuffix, left, mid - gap, y, label)
        dotoTime(c, Role.DIM, Role.DIM, thereTime.substringBefore(':'), thereTime.substringAfter(':'), left, y + em2 * 0.75f + label * 0.3f, em2)
        val cellBottom = y + em2 * 0.75f + label * 0.3f + gap
        c.line(Role.GHOST, mid, cellTop + gap * 0.6f, mid, cellBottom - gap * 0.6f, 1f, round = false, alpha = 150)
        eventCell(c, f, mid + gap, right, y, cellBottom - gap, label)
        y = cellBottom
        rule(y)

        // Weather | next alarm | battery (weather drops out without a reading).
        y += gap + label * 1.2f
        val stats = buildList {
            if (f.sky != null && f.temperature != null) add("W")
            add("A")
            add("B")
        }
        val colW = (right - left) / stats.size
        stats.forEachIndexed { i, kind ->
            val x = left + colW * i
            if (i > 0) c.line(Role.GHOST, x, y - label * 1.3f, x, y + label * 0.4f, 1f, round = false, alpha = 150)
            val tx = if (i == 0) x else x + gap
            when (kind) {
                "W" -> weatherInline(c, f, tx, y, label * 1.1f)
                "A" -> {
                    val alarm = f.data?.nextAlarm?.let {
                        val (t, s) = TimeText.hm(Instant.ofEpochMilli(it).atZone(f.now.zone), f.is24)
                        t + s?.take(1).orEmpty()
                    } ?: "--:--"
                    val lw = c.text(Role.DIM, "ALM", c.fonts.monoBold, label * 0.85f, tx, y, tracking = 0.14f)
                    c.text(Role.TEXT, alarm, c.fonts.monoBold, label * 1.05f, tx + lw + label * 0.5f, y)
                }
                "B" -> {
                    val battery = f.data?.battery
                    val low = battery != null && !battery.charging && battery.percent <= 15
                    val name = if (battery?.charging == true) "CHG" else "BAT"
                    val lw = c.text(if (battery?.charging == true) Role.ACCENT else Role.DIM, name, c.fonts.monoBold, label * 0.85f, tx, y, tracking = 0.14f)
                    c.text(if (low) Role.ACCENT else Role.TEXT, battery?.let { "${it.percent}%" } ?: "--", c.fonts.monoBold, label * 1.05f, tx + lw + label * 0.5f, y)
                }
            }
        }
        y += gap
        rule(y)

        // Day bar: one dot per hour, red at now.
        y += gap + label * 0.6f
        val lw = c.text(Role.DIM, "DAY", c.fonts.monoBold, label * 0.85f, left, y + label * 0.3f, tracking = 0.14f)
        val start = left + lw + label
        val step = (right - start) / 24f
        val r = min(step * 0.32f, label * 0.32f)
        for (i in 0 until 24) {
            val role = when {
                i == f.now.hour -> Role.ACCENT
                i < f.now.hour -> Role.TEXT
                else -> Role.GHOST
            }
            c.circle(role, start + step * (i + 0.5f), y, r)
        }
        null
    }

    /** Dot Matrix for stand-by: date kicker, Doto read-out with red colon, accent rule, weather. */
    val dotMatrix = FacePainter { c, f ->
        val w = c.width
        val h = c.height
        val label = labelSize(c) * 1.3f
        val rowW = 4 * Doto.DIGIT_ADVANCE + Doto.COLON_WIDTH
        // Block: kicker (label + 0.2em gap) over the digits, rule 0.2em below, weather under it.
        val em = min((w - 28) / rowW, (h - 20 - label * 3.6f) / 1.1f)
        val left = (w - rowW * em) / 2
        val blockTop = (h - (em * 1.1f + label * 3.6f)) / 2
        val baseline = blockTop + label + em * 0.9f
        c.text(Role.DIM, "${f.day} · ${f.date}", c.fonts.monoBold, label, left, baseline - em * 0.9f, tracking = 0.18f)
        f.suffix?.let { c.text(Role.DIM, it, c.fonts.monoBold, label, w - left, baseline - em * 0.9f, Align.END, tracking = 0.18f) }
        c.text(Role.TEXT, f.hours, c.fonts.doto, em, left, baseline)
        dotoColon(c, Role.ACCENT, left + 2 * Doto.DIGIT_ADVANCE * em + 0.14f * em, baseline, em, square = false)
        c.text(Role.TEXT, f.minutes, c.fonts.doto, em, left + (2 * Doto.DIGIT_ADVANCE + Doto.COLON_WIDTH) * em, baseline)
        val ruleY = baseline + em * 0.2f
        c.line(Role.GHOST, left, ruleY, w - left, ruleY, 1.2f, round = false)
        c.line(Role.ACCENT, left, ruleY, left + em * 0.5f, ruleY, 2.4f, round = false)
        weatherInline(c, f, left, ruleY + label * 2.4f, label)
        null
    }

    /** 02 · Analog Minimal: tick dial, date at three o'clock, red seconds. */
    val analogMinimal = FacePainter { c, f ->
        val r = min(c.width, c.height) / 2 - 12
        val cx = c.width / 2
        val cy = c.height / 2
        dialTicks(c, cx, cy, r)
        val size = labelSize(c)
        c.text(Role.DIM, f.day, c.fonts.mono, size, cx + r * 0.42f, cy - size * 0.2f)
        c.text(Role.TEXT, f.now.dayOfMonth.toString(), c.fonts.mono, size, cx + r * 0.42f, cy + size * 1.2f)
        Hands(cx, cy, r * 2)
    }

    /** 05 · Circular Progress: minute arc in red, hour arc in ink, on a ghost track. */
    val circularProgress = FacePainter { c, f ->
        val size = labelSize(c)
        // The ring takes what's left beside the date column, so the date never sits on it.
        val dateW = maxOf(c.measure(f.day, c.fonts.mono, size), c.measure(f.now.dayOfMonth.toString(), c.fonts.mono, size))
        val outer = min(c.width - 14 - CORNER - dateW - 8, c.height - 28) / 2
        val stroke = outer * 0.085f
        val r = outer - stroke / 2
        val cx = 14 + outer
        val cy = c.height / 2
        c.ring(Role.GHOST, cx, cy, r, stroke)
        c.arc(Role.ACCENT, cx, cy, r, 0f, f.minuteFraction * 360f, stroke)
        val hourDeg = f.hourFraction * 360f
        c.arc(Role.TEXT, cx, cy, r, hourDeg - 50f, 50f, stroke)
        val right = c.width - CORNER
        val bottom = c.height - CORNER
        c.text(Role.DIM, f.day, c.fonts.mono, size, right, bottom - size * 1.4f, Align.END)
        c.text(Role.TEXT, f.now.dayOfMonth.toString(), c.fonts.mono, size, right, bottom, Align.END)
        Hands(cx, cy, (r - stroke) * 2 * 0.95f)
    }

    /** 07 · Abstract: two overlapping pills behind thin hands. */
    val abstract = FacePainter { c, f ->
        val w = c.width
        val h = c.height
        val pillW = min(w * 0.36f, h * 0.5f)
        val l1 = w * 0.1f
        c.rect(Role.PANEL, l1, h * 0.14f, l1 + pillW, h * 0.86f, pillW / 2)
        val l2 = l1 + pillW * 0.62f
        c.rect(Role.GHOST, l2, h * 0.24f, l2 + pillW * 0.85f, h * 0.76f, pillW * 0.42f, alpha = 110)
        val size = labelSize(c)
        val x = w - 14
        c.text(Role.DIM, f.day, c.fonts.mono, size, x, h / 2 - size * 0.2f, Align.END)
        c.text(Role.TEXT, f.now.dayOfMonth.toString(), c.fonts.mono, size, x, h / 2 + size * 1.2f, Align.END)
        Hands(l1 + pillW * 0.95f, h / 2, h * 0.72f, thin = true, seconds = false)
    }

    /** 08 · Circle Dots: a minute ring of dots, red at now, time in the middle. */
    val circleDots = FacePainter { c, f ->
        val r = min(c.width, c.height) / 2 - 14
        val cx = c.width / 2
        val cy = c.height / 2
        val minute = f.now.minute
        for (i in 0 until 60) {
            val deg = i * 6f
            when {
                i == minute -> {
                    val (x, y) = FaceCanvas.polar(cx, cy, r, deg)
                    c.circle(Role.ACCENT, x, y, r * 0.03f)
                }
                i % 15 == 0 -> c.tick(Role.TEXT, cx, cy, deg, r * 0.93f, r * 1.04f, r * 0.028f)
                else -> {
                    val (x, y) = FaceCanvas.polar(cx, cy, r, deg)
                    c.circle(if (i < minute) Role.TEXT else Role.GHOST, x, y, r * 0.013f)
                }
            }
        }
        val size = c.fit(f.time, c.fonts.grotesk, r * 1.2f, r * 0.42f)
        c.text(Role.TEXT, f.time, c.fonts.grotesk, size, cx, cy + size * 0.3f, Align.CENTER)
        val label = labelSize(c)
        c.text(Role.DIM, f.dayDate, c.fonts.mono, label, cx, cy + size * 0.3f + label * 1.8f, Align.CENTER, tracking = 0.08f)
        null
    }

    /** 11 · Orbital: the hour is a planet inside the orbit, the minute a red moon on it. */
    val orbital = FacePainter { c, f ->
        val h = c.height
        val r = min(c.width * 0.3f, h / 2 - 12)
        val cx = c.width * 0.06f + r
        val cy = h / 2
        c.ring(Role.GHOST, cx, cy, r, 1.2f)
        val (px, py) = FaceCanvas.polar(cx, cy, r * 0.5f, f.hourFraction * 360f)
        c.orb(Role.TEXT, px, py, r * 0.22f)
        val (mx, my) = FaceCanvas.polar(cx, cy, r, f.minuteFraction * 360f)
        c.circle(Role.ACCENT, mx, my, r * 0.05f)
        val x = cx + r + 10
        val size = c.fit(f.time, c.fonts.grotesk, c.width - x - 10, h * 0.16f)
        val label = min(labelSize(c), c.fit(f.dayDate, c.fonts.mono, c.width - x - 10, 14f, 0.08f))
        c.text(Role.TEXT, f.time, c.fonts.grotesk, size, x, cy)
        c.text(Role.DIM, f.dayDate, c.fonts.mono, label, x, cy + label * 2f, tracking = 0.08f)
        null
    }

    /** 10 · Rail: hours and minutes as filling rails, date and weather beside them. */
    val rail = FacePainter { c, f ->
        val h = c.height
        val top = 16f
        val bottom = h - 16f
        val span = bottom - top
        val x0 = c.width * 0.16f
        val gap = min(c.width * 0.1f, 22f)
        // Minutes: thin rail.
        c.line(Role.GHOST, x0, top, x0, bottom, 3f)
        c.line(Role.DIM, x0, bottom - span * f.minuteFraction, x0, bottom, 3f)
        // Hours: thick rail, ink up to the hour, red for the hour in progress.
        val x1 = x0 + gap
        val thick = 9f
        c.line(Role.GHOST, x1, top, x1, bottom, thick)
        val hourTop = bottom - span * f.dayFraction
        val slot = span / 24f
        c.line(Role.TEXT, x1, hourTop, x1, bottom, thick)
        c.line(Role.ACCENT, x1, hourTop, x1, (hourTop + slot).coerceAtMost(bottom), thick)
        // Divider.
        val x2 = x1 + gap
        c.line(Role.GHOST, x2, top, x2, bottom, 1.2f)

        val x = x2 + 16
        val size = labelSize(c)
        val timeSize = c.fit(f.time, c.fonts.grotesk, c.width - x - 10, h * 0.2f)
        c.text(Role.TEXT, f.time, c.fonts.grotesk, timeSize, x, top + timeSize * 0.9f)
        val dateBottom = dateStack(c, f, x, top + timeSize * 1.2f, size)
        weatherInline(c, f, x, dateBottom + size * 2.4f, size)
        null
    }

    /** 09 · Flip: two split cards with bold digits, date underneath. */
    val flip = FacePainter { c, f ->
        val w = c.width
        val h = c.height
        val size = labelSize(c)
        val pad = 12f
        val gap = w * 0.04f
        val cardW = (w - pad * 2 - gap) / 2
        val cardH = min(cardW * 1.05f, h - pad * 2 - size * 2.6f)
        val top = (h - cardH - size * 2.4f) / 2
        listOf(f.hours to pad, f.minutes to pad + cardW + gap).forEach { (digits, left) ->
            val right = left + cardW
            c.rect(Role.PANEL, left, top, right, top + cardH, cardW * 0.1f)
            val digitSize = c.fit(digits, c.fonts.groteskBold, cardW * 0.82f, cardH * 0.8f)
            c.text(Role.TEXT, digits, c.fonts.groteskBold, digitSize, (left + right) / 2, top + cardH / 2 + digitSize * 0.35f, Align.CENTER)
            val mid = top + cardH / 2
            c.clear(Role.PANEL, left, mid - 1f, right, mid + 1f)
            c.clear(Role.TEXT, left, mid - 1f, right, mid + 1f)
        }
        c.text(Role.DIM, "${f.day} ${f.date}", c.fonts.mono, size, w / 2, top + cardH + size * 2f, Align.CENTER, tracking = 0.2f)
        null
    }

    /** 03 · Typographic: big stacked hours and minutes, red full stop, date at the side. */
    val typographic = FacePainter { c, f ->
        val w = c.width
        val h = c.height
        val left = 14f
        val right = w - 12
        val label = min(labelSize(c), c.fit(f.date, c.fonts.mono, w * 0.3f, 14f, 0.08f))
        val dateW = c.measure(f.date, c.fonts.mono, label, 0.08f)
        val size = min(c.fit("88", c.fonts.groteskBold, right - dateW - 10 - left, h, -0.04f), h * 0.5f)
        val line1 = h / 2 - size * 0.06f
        val line2 = line1 + size * 0.76f
        c.text(Role.TEXT, f.hours, c.fonts.groteskBold, size, left, line1, tracking = -0.04f)
        val mw = c.text(Role.TEXT, f.minutes, c.fonts.groteskBold, size, left, line2, tracking = -0.04f)
        c.circle(Role.ACCENT, left + mw + size * 0.08f, line2 - size * 0.06f, size * 0.06f)
        dateStack(c, f, right, line1 - size * 0.6f, label, Align.END)
        f.suffix?.let { c.text(Role.DIM, it, c.fonts.mono, label, right, line2, Align.END, tracking = 0.08f) }
        null
    }

    /** 06 · Vertical: Doto hours over minutes, divider, date and weather. */
    val vertical = FacePainter { c, f ->
        val w = c.width
        val h = c.height
        val colW = w * 0.44f
        val em = min(colW / (2 * Doto.DIGIT_ADVANCE), (h - 28) / (2 * 0.7f + 0.25f))
        val x = 14 + (colW - 2 * Doto.DIGIT_ADVANCE * em) / 2
        val line1 = h / 2 - em * 0.12f
        val line2 = line1 + em * 0.95f
        c.text(Role.TEXT, f.hours, c.fonts.doto, em, x, line1)
        c.text(Role.TEXT, f.minutes, c.fonts.doto, em, x, line2)
        val divider = 14 + colW + 12
        c.line(Role.GHOST, divider, 16f, divider, h - 16, 1.2f)
        val tx = divider + 12
        val room = w - tx - 8
        val full = min(labelSize(c), c.fit(f.date, c.fonts.mono, room, 14f, 0.08f))
        if (full >= MIN_LABEL) {
            dateStack(c, f, tx, 18f, full)
            weatherInline(c, f, tx, h - 18, full)
        } else {
            // Narrow: day over day-of-month, and the temperature alone.
            val label = min(labelSize(c), c.fit(f.day, c.fonts.mono, room, 14f, 0.08f)).coerceAtLeast(MIN_LABEL)
            c.text(Role.DIM, f.day, c.fonts.mono, label, tx, 18f + label, tracking = 0.08f)
            c.text(Role.TEXT, f.now.dayOfMonth.toString(), c.fonts.mono, label, tx, 18f + label * 2.4f, tracking = 0.08f)
            f.temperature?.let { c.text(Role.TEXT, it, c.fonts.mono, label, tx, h - 18) }
        }
        null
    }

    /** 12 · Pixel: square-dot read-out, date below, weather in the corner. */
    val pixel = FacePainter { c, f ->
        val w = c.width
        val h = c.height
        val label = labelSize(c)
        val rowW = 4 * Doto.DIGIT_ADVANCE + Doto.COLON_WIDTH
        val em = min((w - 28) / rowW, (h - label * 5) / 0.85f)
        val x = (w - rowW * em) / 2
        val baseline = h / 2 + em * 0.2f
        c.text(Role.TEXT, f.hours, c.fonts.dotoSquare, em, x, baseline)
        dotoColon(c, Role.ACCENT, x + 2 * Doto.DIGIT_ADVANCE * em + 0.14f * em, baseline, em, square = true)
        c.text(Role.TEXT, f.minutes, c.fonts.dotoSquare, em, x + (2 * Doto.DIGIT_ADVANCE + Doto.COLON_WIDTH) * em, baseline)
        c.text(Role.TEXT, "${f.day} ${f.date}", c.fonts.mono, label, x, baseline + label * 2.6f, tracking = 0.2f)
        weatherInline(c, f, w - x, baseline + label * 5f, label, Align.END)
        null
    }

    /** 04 · Modular: time tile, weather tile, battery ring tile and a day bar. */
    val modular = FacePainter { c, f ->
        val w = c.width
        val h = c.height
        val pad = 10f
        val gap = 6f
        val label = labelSize(c)
        val radius = 12f
        val stroke = 1.2f
        val timeH = h * 0.28f
        val barH = h * 0.14f
        val tileTop = pad + timeH + gap
        val tileBottom = h - pad - barH - gap
        val half = (w - pad * 2 - gap) / 2

        // Time, with the date beside it when there's room (small cells drop it).
        c.outline(Role.GHOST, pad, pad, w - pad, pad + timeH, radius, stroke)
        val inset = min(12f, w * 0.06f)
        val tileW = w - pad * 2 - inset * 2
        val dateW = c.measure(f.dayDate, c.fonts.mono, label)
        val withDate = c.fit(f.time, c.fonts.grotesk, tileW - dateW - 6, timeH * 0.6f)
        val showDate = withDate >= timeH * 0.38f
        val timeSize = if (showDate) withDate else c.fit(f.time, c.fonts.grotesk, tileW, timeH * 0.6f)
        c.text(Role.TEXT, f.time, c.fonts.grotesk, timeSize, pad + inset, pad + timeH / 2 + timeSize * 0.35f)
        if (showDate) c.text(Role.TEXT, f.dayDate, c.fonts.mono, label, w - pad - inset, pad + timeH / 2 + label * 0.35f, Align.END)

        // Info tile: weather (or the next alarm without a reading), the next alarm, or the next event.
        val l = pad
        c.outline(Role.GHOST, l, tileTop, l + half, tileBottom, radius, stroke)
        val tileH = tileBottom - tileTop
        val sky = f.sky
        if (f.info == InfoSlot.EVENT) {
            val small = label * 0.8f
            c.text(Role.DIM, "NEXT", c.fonts.mono, small, l + 12, tileTop + 10 + small, tracking = 0.12f)
            val data = f.data
            val event = data?.event
            val (title, whenText) = when {
                data == null -> "—" to ""
                !data.calendarAccess -> "No calendar" to ""
                event == null -> "No events" to "7 DAYS"
                else -> event.title to EventFormat.whenLine(event, data.now, f.now.zone, f.is24, f.locale).text
            }
            // Shrink to fit before trimming, so short titles read whole on a 2x2 tile.
            val titleSize = c.fit(title, c.fonts.grotesk, half - 22, label * 1.1f).coerceAtLeast(label * 0.62f)
            c.text(Role.TEXT, c.ellipsize(title, c.fonts.grotesk, titleSize, half - 22), c.fonts.grotesk, titleSize, l + 12, tileBottom - 12 - small * 1.6f)
            c.text(Role.DIM, c.ellipsize(whenText, c.fonts.mono, small, half - 22), c.fonts.mono, small, l + 12, tileBottom - 10)
        } else if (f.info == InfoSlot.WEATHER && sky != null && f.temperature != null) {
            val small = label * 0.8f
            val tilePad = min(10f, half * 0.1f)
            val temp = c.fit(f.temperature, c.fonts.mono, half - tilePad * 2, label * 1.3f)
            // Room for icon, temperature and condition stacked? Otherwise icon and temperature share a line.
            val stacked = tileH - tilePad * 2 - temp - small * 1.6f >= 14f
            if (stacked) {
                val iconSize = (tileH - tilePad * 2 - temp - small * 1.6f).coerceIn(12f, half * 0.3f)
                c.icon(Role.TEXT, sky.icon, l + tilePad, tileTop + tilePad, iconSize)
                c.text(Role.TEXT, f.temperature, c.fonts.mono, temp, l + tilePad, tileBottom - tilePad - small * 1.5f)
                c.text(Role.DIM, sky.label, c.fonts.mono, min(small, c.fit(sky.label, c.fonts.mono, half - tilePad * 2, small)), l + tilePad, tileBottom - tilePad)
            } else {
                val iconSize = min(tileH * 0.45f, half * 0.35f)
                c.icon(Role.TEXT, sky.icon, l + tilePad, tileTop + (tileH - iconSize) / 2, iconSize)
                val t = c.fit(f.temperature, c.fonts.mono, half - tilePad * 3 - iconSize, label * 1.3f)
                c.text(Role.TEXT, f.temperature, c.fonts.mono, t, l + tilePad * 2 + iconSize, tileTop + tileH / 2 + t * 0.35f)
            }
        } else {
            val tilePad = min(10f, half * 0.1f)
            c.text(Role.DIM, "ALARM", c.fonts.mono, label * 0.85f, l + tilePad, tileTop + tilePad + label * 0.85f, tracking = 0.12f)
            val next = f.data?.nextAlarm?.let {
                TimeText.hm(Instant.ofEpochMilli(it).atZone(f.now.zone), f.is24).first
            } ?: "--:--"
            val size = c.fit(next, c.fonts.mono, half - tilePad * 2, label * 1.3f)
            c.text(Role.TEXT, next, c.fonts.mono, size, l + tilePad, tileBottom - tilePad)
        }

        // Battery ring.
        val r0 = l + half + gap
        c.outline(Role.GHOST, r0, tileTop, w - pad, tileBottom, radius, stroke)
        val ringR = min(half, tileH) / 2 - min(12f, half * 0.12f)
        val rcx = r0 + half / 2
        val rcy = tileTop + tileH / 2
        val battery = f.data?.battery
        val percent = battery?.percent ?: 0
        c.ring(Role.GHOST, rcx, rcy, ringR, 3f)
        val low = battery != null && !battery.charging && percent <= 15
        c.arc(if (low || battery?.charging == true) Role.ACCENT else Role.TEXT, rcx, rcy, ringR, 0f, percent * 3.6f, 3f)
        val pct = if (battery != null) "$percent%" else "--"
        val pctSize = c.fit("100%", c.fonts.mono, ringR * 1.3f, label)
        c.text(Role.TEXT, pct, c.fonts.mono, pctSize, rcx, rcy + pctSize * 0.35f, Align.CENTER)

        // Day bar: one tick per hour.
        val barTop = h - pad - barH
        c.outline(Role.GHOST, pad, barTop, w - pad, h - pad, barH / 2, stroke)
        val inner = w - pad * 2 - barH
        val step = inner / 24f
        val hour = f.now.hour
        for (i in 0 until 24) {
            val x = pad + barH / 2 + step * (i + 0.5f)
            val role = when {
                i == hour -> Role.ACCENT
                i < hour -> Role.TEXT
                else -> Role.GHOST
            }
            c.line(role, x, barTop + barH * 0.3f, x, h - pad - barH * 0.3f, min(step * 0.45f, 2.5f))
        }
        null
    }
}
