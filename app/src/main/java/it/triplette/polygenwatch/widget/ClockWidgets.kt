package it.triplette.polygenwatch.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.work.WidgetScheduler
import kotlin.concurrent.thread

/**
 * Shared provider. Updates happen when a widget is added, resized or reconfigured; on top of that
 * MinuteTicker redraws canvas faces each minute and WidgetScheduler refreshes live-data faces.
 */
abstract class BaseClockWidget(private val face: ClockFace) : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateAsync(context, ids)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        updateAsync(context, intArrayOf(id))
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val store = SettingsStore(context)
        ids.forEach(store::deleteWidget)
    }

    override fun onDisabled(context: Context) {
        MinuteTicker.sync(context)
        if (!WidgetScheduler.hasLiveWidgets(context)) WidgetScheduler.stop(context)
    }

    /** Live faces read the calendar provider, so keep it off the main thread. */
    private fun updateAsync(context: Context, ids: IntArray) {
        val pending = goAsync()
        thread(name = "pw-widget-update") {
            try {
                WidgetUpdater.update(context, face, ids)
                MinuteTicker.sync(context)
                if (face.live) WidgetScheduler.start(context)
            } finally {
                pending.finish()
            }
        }
    }
}

class DotMatrixWidget : BaseClockWidget(ClockFace.DOT_MATRIX)

class DotMatrixDateWidget : BaseClockWidget(ClockFace.DOT_MATRIX_DATE)

class AnalogMinimalWidget : BaseClockWidget(ClockFace.ANALOG_MINIMAL)

class TypographicWidget : BaseClockWidget(ClockFace.TYPOGRAPHIC)

class ModularWidget : BaseClockWidget(ClockFace.MODULAR)

class CircularProgressWidget : BaseClockWidget(ClockFace.CIRCULAR_PROGRESS)

class VerticalWidget : BaseClockWidget(ClockFace.VERTICAL)

class AbstractWidget : BaseClockWidget(ClockFace.ABSTRACT)

class CircleDotsWidget : BaseClockWidget(ClockFace.CIRCLE_DOTS)

class FlipWidget : BaseClockWidget(ClockFace.FLIP)

class RailWidget : BaseClockWidget(ClockFace.RAIL)

class OrbitalWidget : BaseClockWidget(ClockFace.ORBITAL)

class PixelWidget : BaseClockWidget(ClockFace.PIXEL)

class DualTimeWidget : BaseClockWidget(ClockFace.DUAL_TIME)

class MicrographicsDualWidget : BaseClockWidget(ClockFace.MICROGRAPHICS_DUAL)

class MicrographicsWidget : BaseClockWidget(ClockFace.MICROGRAPHICS)
