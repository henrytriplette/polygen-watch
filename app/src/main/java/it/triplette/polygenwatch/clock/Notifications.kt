package it.triplette.polygenwatch.clock

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import it.triplette.polygenwatch.R

object Notifications {
    const val CHANNEL_RINGING = "ringing"
    const val CHANNEL_TIMER = "timer"
    const val CHANNEL_MISSED = "missed"

    const val ID_RINGING = 1
    const val ID_TIMER = 2
    const val ID_MISSED = 3

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                // RingService plays its own sound on the alarm stream; the channel stays silent.
                NotificationChannel(CHANNEL_RINGING, context.getString(R.string.channel_ringing), NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setBypassDnd(true)
                },
                NotificationChannel(CHANNEL_TIMER, context.getString(R.string.channel_timer), NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(CHANNEL_MISSED, context.getString(R.string.channel_missed), NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }
}
