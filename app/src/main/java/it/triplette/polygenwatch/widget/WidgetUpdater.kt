package it.triplette.polygenwatch.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import androidx.core.os.BundleCompat
import it.triplette.polygenwatch.data.Battery
import it.triplette.polygenwatch.data.CalendarRepository
import it.triplette.polygenwatch.data.WeatherFormat
import it.triplette.polygenwatch.data.WeatherRepository
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.settings.TempUnit
import it.triplette.polygenwatch.work.WidgetScheduler

object WidgetUpdater {
    private const val TAG = "WidgetUpdater"

    /** Last calendar read, reused by minute ticks so they don't query the provider every minute. */
    @Volatile
    private var calendarCache: Pair<Long, LiveData>? = null
    private const val CALENDAR_CACHE_MS = 5 * 60_000L

    /** Past this, a reading is too old to show as current conditions. */
    private const val WEATHER_MAX_AGE_MS = 3 * 60 * 60_000L

    /** [tick]: a minute redraw; reuses the cached calendar read and skips rescheduling. */
    fun updateAll(context: Context, tick: Boolean = false) {
        ClockFace.entries.forEach { update(context, it, tick = tick) }
    }

    fun update(context: Context, face: ClockFace, ids: IntArray = face.widgetIds(context), tick: Boolean = false) {
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context)
        val store = SettingsStore(context)
        val app = store.app()
        val now = System.currentTimeMillis()
        val data = if (face.live) loadLiveData(context, now, cached = tick) else null
        val renderer = FaceRenderer(context)

        ids.forEach { id ->
            // One widget the host rejects (bitmap budget, a dead binder) shouldn't freeze the rest.
            runCatching {
                val sizes = sizesOf(manager.getAppWidgetOptions(id))
                manager.updateAppWidget(id, renderer.responsive(face, store.widget(id), app, sizes, data, now))
            }.onFailure { Log.w(TAG, "update failed: ${face.name} #$id", it) }
        }
        if (data != null && !tick) WidgetScheduler.scheduleEventBoundary(context, data)
    }

    fun loadLiveData(context: Context, now: Long = System.currentTimeMillis(), cached: Boolean = false): LiveData {
        val hit = calendarCache?.takeIf { (at, data) ->
            cached && now - at < CALENDAR_CACHE_MS && (data.event?.end ?: Long.MAX_VALUE) > now
        }?.second
        val access = hit?.calendarAccess ?: CalendarRepository.hasAccess(context)
        val event = if (hit != null) hit.event else if (access) CalendarRepository.nextEvent(context, now) else null
        val data = LiveData(
            now = now,
            calendarAccess = access,
            event = event,
            battery = Battery.read(context),
            nextAlarm = context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime,
            weather = WeatherRepository.cached(context)?.takeIf { now - it.at < WEATHER_MAX_AGE_MS },
            fahrenheit = when (SettingsStore(context).app().units) {
                TempUnit.AUTO -> WeatherFormat.usesFahrenheit()
                TempUnit.CELSIUS -> false
                TempUnit.FAHRENHEIT -> true
            },
        )
        if (hit == null) calendarCache = now to data
        return data
    }

    /**
     * The sizes the launcher may show this widget at (portrait and landscape). Launchers that
     * don't report OPTION_APPWIDGET_SIZES still give min/max bounds; fall back to those.
     */
    fun sizesOf(options: Bundle?): List<SizeF> {
        if (options != null) {
            val sizes = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
            if (!sizes.isNullOrEmpty()) return sizes

            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            if (minW > 0 && maxH > 0) {
                return listOf(SizeF(minW.toFloat(), maxH.toFloat()), SizeF(maxW.toFloat(), minH.toFloat()))
            }
        }
        return listOf(DEFAULT_SIZE)
    }

    val DEFAULT_SIZE = SizeF(300f, 150f)
}
