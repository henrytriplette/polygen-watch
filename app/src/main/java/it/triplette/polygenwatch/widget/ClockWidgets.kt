package it.triplette.polygenwatch.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.work.WidgetScheduler
import kotlin.concurrent.thread

/**
 * Shared provider. The clocks tick on their own (TextClock), so updates only happen when a widget
 * is added, resized or reconfigured, and for Micrographics when its calendar/battery data changes.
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
    }

    /** Micrographics reads the calendar provider, so keep it off the main thread. */
    private fun updateAsync(context: Context, ids: IntArray) {
        val pending = goAsync()
        thread(name = "pw-widget-update") {
            try {
                WidgetUpdater.update(context, face, ids)
                MinuteTicker.sync(context)
            } finally {
                pending.finish()
            }
        }
    }
}

class DotMatrixWidget : BaseClockWidget(ClockFace.DOT_MATRIX)

class DotMatrixDateWidget : BaseClockWidget(ClockFace.DOT_MATRIX_DATE)

class MicrographicsWidget : BaseClockWidget(ClockFace.MICROGRAPHICS) {
    override fun onEnabled(context: Context) {
        WidgetScheduler.start(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetScheduler.stop(context)
    }
}
