package it.triplette.polygenwatch.work

import android.content.Context
import android.provider.CalendarContract
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import it.triplette.polygenwatch.data.CalendarRepository
import it.triplette.polygenwatch.data.EventPicker
import it.triplette.polygenwatch.widget.ClockFace
import it.triplette.polygenwatch.widget.LiveData
import java.util.concurrent.TimeUnit

/**
 * Background refreshes:
 * - every 15 minutes while any widget is placed: battery, day bar and weather, and a watchdog
 *   that redraws every face and re-arms MinuteTicker in case a tick was lost (HyperOS and other
 *   aggressive task killers can drop the process between ticks and block the alarm's restart)
 * - for live faces, when the calendar provider changes
 * - for live faces, at the next event's start or end, so "NOW" flips on and off on time
 */
object WidgetScheduler {
    private const val PERIODIC = "pw-refresh"
    private const val CALENDAR = "pw-calendar-change"
    private const val BOUNDARY = "pw-event-boundary"

    /** Matches the scheduled work to the placed widgets. */
    fun sync(context: Context) {
        if (!hasWidgets(context)) {
            stop(context)
            return
        }
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES).build(),
        )
        if (hasLiveWidgets(context)) {
            watchCalendar(context, ExistingWorkPolicy.KEEP)
        } else {
            listOf(CALENDAR, BOUNDARY).forEach(wm::cancelUniqueWork)
        }
    }

    private fun stop(context: Context) {
        val wm = WorkManager.getInstance(context)
        listOf(PERIODIC, CALENDAR, BOUNDARY).forEach(wm::cancelUniqueWork)
    }

    /** Re-arms the content trigger; content-URI work fires once per enqueue. */
    fun watchCalendar(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE) {
        if (!CalendarRepository.hasAccess(context)) return
        val request = OneTimeWorkRequestBuilder<RefreshWorker>()
            .setConstraints(
                Constraints.Builder()
                    .addContentUriTrigger(CalendarContract.CONTENT_URI, true)
                    .setTriggerContentUpdateDelay(5, TimeUnit.SECONDS)
                    .build(),
            )
            .setInputData(workDataOf(RefreshWorker.KEY_REARM_CALENDAR to true))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(CALENDAR, policy, request)
    }

    fun scheduleEventBoundary(context: Context, data: LiveData) {
        val wm = WorkManager.getInstance(context)
        val at = EventPicker.nextBoundary(data.event, data.now)
        if (at == null) {
            wm.cancelUniqueWork(BOUNDARY)
            return
        }
        val delay = (at - System.currentTimeMillis()).coerceAtLeast(0) + 1_000
        wm.enqueueUniqueWork(
            BOUNDARY,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<RefreshWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build(),
        )
    }

    private fun hasWidgets(context: Context): Boolean =
        ClockFace.entries.any { it.widgetIds(context).isNotEmpty() }

    fun hasLiveWidgets(context: Context): Boolean =
        ClockFace.entries.any { it.live && it.widgetIds(context).isNotEmpty() }
}
