package it.triplette.polygenwatch.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Instances

object CalendarRepository {
    private const val WINDOW_MS = 7L * 24 * 60 * 60 * 1000

    private val PROJECTION = arrayOf(
        Instances.EVENT_ID,
        Instances.TITLE,
        Instances.BEGIN,
        Instances.END,
        Instances.ALL_DAY,
        Instances.SELF_ATTENDEE_STATUS,
    )

    fun hasAccess(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Next event in the coming week, or null. Callers check [hasAccess] first. */
    fun nextEvent(context: Context, now: Long = System.currentTimeMillis()): CalendarEvent? {
        if (!hasAccess(context)) return null
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now - WINDOW_MS / 7) // catch events already in progress
            ContentUris.appendId(it, now + WINDOW_MS)
        }.build()

        val events = mutableListOf<CalendarEvent>()
        runCatching {
            context.contentResolver.query(
                uri, PROJECTION, "${Instances.VISIBLE} = 1", null, "${Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    events += CalendarEvent(
                        id = c.getLong(0),
                        title = c.getString(1).orEmpty().ifBlank { "(untitled)" },
                        begin = c.getLong(2),
                        end = c.getLong(3),
                        allDay = c.getInt(4) == 1,
                        declined = c.getInt(5) == Attendees.ATTENDEE_STATUS_DECLINED,
                    )
                }
            }
        }
        return EventPicker.pick(events, now)
    }
}
