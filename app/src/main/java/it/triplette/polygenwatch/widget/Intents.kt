package it.triplette.polygenwatch.widget

import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import it.triplette.polygenwatch.MainActivity
import it.triplette.polygenwatch.data.CalendarEvent
import it.triplette.polygenwatch.ui.Tab

/** Tap targets on the widgets. */
object Intents {
    const val EXTRA_REQUEST_CALENDAR = "request_calendar"

    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    /** Tapping the clock opens this app's alarms. */
    fun alarms(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 1,
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_TAB, Tab.ALARM.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        FLAGS,
    )

    fun event(context: Context, event: CalendarEvent): PendingIntent = PendingIntent.getActivity(
        context, 2,
        Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        FLAGS,
    )

    fun calendar(context: Context, now: Long): PendingIntent {
        val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").also {
            ContentUris.appendId(it, now)
        }.build()
        return PendingIntent.getActivity(
            context, 3,
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            FLAGS,
        )
    }

    fun requestCalendar(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 4,
        Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_REQUEST_CALENDAR, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        FLAGS,
    )
}
