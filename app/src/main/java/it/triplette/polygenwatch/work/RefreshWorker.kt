package it.triplette.polygenwatch.work

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import it.triplette.polygenwatch.data.WeatherRepository
import it.triplette.polygenwatch.widget.MinuteTicker
import it.triplette.polygenwatch.widget.WidgetUpdater

class RefreshWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        // Re-arm before the network call, which can take a while or fail.
        MinuteTicker.sync(applicationContext)
        WeatherRepository.refreshIfStale(applicationContext)
        WidgetUpdater.updateAll(applicationContext)
        if (inputData.getBoolean(KEY_REARM_CALENDAR, false) && WidgetScheduler.hasLiveWidgets(applicationContext)) {
            WidgetScheduler.watchCalendar(applicationContext)
        }
        return Result.success()
    }

    companion object {
        const val KEY_REARM_CALENDAR = "rearm_calendar"
    }
}
