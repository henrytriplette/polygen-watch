package it.triplette.polygenwatch.clock

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import it.triplette.polygenwatch.R

/**
 * Rings an alarm or a finished timer: alarm-stream audio with a volume ramp, vibration, and a
 * full-screen notification that opens RingActivity over the lock screen. Gives up after
 * [TIMEOUT_MS] and leaves a "missed" notification.
 */
class RingService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var rampStep = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ALARM -> {
                // Started with startForegroundService, so it must reach startForeground even if
                // the alarm was deleted in the meantime: ring it with defaults.
                val alarm = AlarmRepository.get(this, intent.getIntExtra(EXTRA_ALARM_ID, -1))
                ring(
                    Ringing(
                        Ringing.Kind.ALARM, alarm?.id, alarm?.label.orEmpty(), System.currentTimeMillis(),
                        snoozeMinutes = alarm?.snoozeMinutes ?: 10, challenge = alarm?.challenge ?: Challenge.NONE,
                    ),
                    sound = alarm?.sound, vibrate = alarm?.vibrate ?: true,
                )
            }

            ACTION_TIMER -> ring(
                Ringing(Ringing.Kind.TIMER, null, intent.getStringExtra(EXTRA_LABEL).orEmpty(), System.currentTimeMillis()),
                sound = null, vibrate = true,
            )

            ACTION_SNOOZE -> {
                RingState.current.value?.alarmId?.let { AlarmScheduler.snooze(this, it) }
                stop()
            }

            ACTION_ADD_MINUTE -> {
                TimerController.start(this, 60_000, RingState.current.value?.label.orEmpty())
                stop()
            }

            ACTION_DISMISS -> stop()
            else -> if (RingState.current.value == null) stop()
        }
        return START_NOT_STICKY
    }

    private fun ring(ringing: Ringing, sound: String?, vibrate: Boolean) {
        Notifications.ensureChannels(this)
        startForeground(
            Notifications.ID_RINGING,
            notification(ringing),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
        releaseOutputs()
        RingState.mutable.value = ringing
        // With our app on screen a full-screen intent only shows a heads-up; open the ring
        // screen ourselves (allowed while we have a visible window).
        if (AppVisibility.visible) {
            runCatching {
                startActivity(Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        play(sound)
        if (vibrate) vibrate()
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed(::ramp, RAMP_INTERVAL_MS)
        handler.postDelayed({ missed(ringing) }, TIMEOUT_MS)
    }

    private fun notification(ringing: Ringing): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val alarm = ringing.kind == Ringing.Kind.ALARM
        val title = when {
            !alarm -> getString(R.string.timer_done)
            ringing.label.isNotBlank() -> ringing.label
            else -> getString(R.string.alarm_ringing)
        }
        return NotificationCompat.Builder(this, Notifications.CHANNEL_RINGING)
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setContentTitle(title)
            .setContentText(if (!alarm && ringing.label.isNotBlank()) ringing.label else getString(R.string.app_name))
            .setCategory(if (alarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .apply {
                if (alarm) addAction(0, getString(R.string.action_snooze), action(ACTION_SNOOZE))
                else addAction(0, getString(R.string.action_add_minute), action(ACTION_ADD_MINUTE))
                // A challenge is solved on the ring screen; the shade only offers snooze then.
                if (ringing.challenge == Challenge.NONE) {
                    addAction(0, getString(if (alarm) R.string.action_dismiss else R.string.action_stop), action(ACTION_DISMISS))
                }
            }
            .build()
    }

    private fun action(name: String): PendingIntent = PendingIntent.getService(
        this, name.hashCode(),
        Intent(this, RingService::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun play(sound: String?) {
        val uri = sound?.let(Uri::parse)
            ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(this@RingService, uri)
                isLooping = true
                rampStep = 0
                setVolume(RAMP_START, RAMP_START)
                prepare()
                start()
            }
        }.getOrNull()
    }

    /** Fades in over ~20s so the first second isn't a jump scare. */
    private fun ramp() {
        val p = player ?: return
        rampStep++
        val volume = (RAMP_START + (1f - RAMP_START) * rampStep / RAMP_STEPS).coerceAtMost(1f)
        runCatching { p.setVolume(volume, volume) }
        if (rampStep < RAMP_STEPS) handler.postDelayed(::ramp, RAMP_INTERVAL_MS)
    }

    @Suppress("DEPRECATION") // vibrate(effect, AudioAttributes) is the API 31-32 way to use the alarm usage
    private fun vibrate() {
        val vibrator = getSystemService(VibratorManager::class.java).defaultVibrator
        vibrator.vibrate(
            VibrationRamp.effect(vibrator.hasAmplitudeControl()),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
    }

    private fun missed(ringing: Ringing) {
        val text = if (ringing.kind == Ringing.Kind.ALARM) getString(R.string.alarm_missed) else getString(R.string.timer_done)
        val notification = NotificationCompat.Builder(this, Notifications.CHANNEL_MISSED)
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setContentTitle(text)
            .setContentText(ringing.label.ifBlank { getString(R.string.app_name) })
            .setAutoCancel(true)
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(Notifications.ID_MISSED, notification) }
        stop()
    }

    private fun releaseOutputs() {
        player?.runCatching { stop(); release() }
        player = null
        getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
    }

    private fun stop() {
        handler.removeCallbacksAndMessages(null)
        releaseOutputs()
        RingState.mutable.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        releaseOutputs()
        RingState.mutable.value = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_ALARM = "it.triplette.polygenwatch.RING_ALARM"
        const val ACTION_TIMER = "it.triplette.polygenwatch.RING_TIMER"
        const val ACTION_SNOOZE = "it.triplette.polygenwatch.SNOOZE"
        const val ACTION_DISMISS = "it.triplette.polygenwatch.DISMISS"
        const val ACTION_ADD_MINUTE = "it.triplette.polygenwatch.ADD_MINUTE"
        private const val EXTRA_ALARM_ID = "alarm_id"
        private const val EXTRA_LABEL = "label"

        private const val TIMEOUT_MS = 10 * 60_000L
        private const val RAMP_START = 0.15f
        private const val RAMP_STEPS = 20
        private const val RAMP_INTERVAL_MS = 1_000L

        fun alarmIntent(context: Context, alarmId: Int) =
            Intent(context, RingService::class.java).setAction(ACTION_ALARM).putExtra(EXTRA_ALARM_ID, alarmId)

        fun timerIntent(context: Context, label: String) =
            Intent(context, RingService::class.java).setAction(ACTION_TIMER).putExtra(EXTRA_LABEL, label)

        /** From the ring screen (a foreground activity), so a plain startService is allowed. */
        fun send(context: Context, action: String) {
            context.startService(Intent(context, RingService::class.java).setAction(action))
        }
    }
}
