package it.triplette.polygenwatch.standby

import android.app.Activity
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import it.triplette.polygenwatch.settings.NightMode
import it.triplette.polygenwatch.settings.SettingsStore
import java.time.LocalTime

/**
 * Drives [StandbyView.night] from the settings, the clock and (in AUTO) the light sensor, and
 * dims the window to match. Shared by the screensaver and the stand-by screen.
 */
class NightController(
    private val context: Context,
    private val view: StandbyView,
    private val onNight: (Boolean) -> Unit,
) : SensorEventListener {

    private val mode = SettingsStore(context).app().night
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var lux: Float? = null

    private val recheck = object : Runnable {
        override fun run() {
            apply()
            handler.postDelayed(this, 60_000)
        }
    }

    fun start() {
        if (mode == NightMode.AUTO) {
            sensors.getDefaultSensor(Sensor.TYPE_LIGHT)?.let {
                sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
        handler.post(recheck)
    }

    fun stop() {
        sensors.unregisterListener(this)
        handler.removeCallbacksAndMessages(null)
    }

    private var applied: Boolean? = null

    private fun apply() {
        val night = NightRule.isNight(mode, LocalTime.now(), lux)
        if (night == applied) return
        applied = night
        view.night = night
        onNight(night)
    }

    override fun onSensorChanged(event: SensorEvent) {
        lux = event.values.firstOrNull()
        apply()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

/** Android's screensaver (Settings → Display → Screen saver), shown while charging or docked. */
class StandbyDream : DreamService() {
    private var night: NightController? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        val view = StandbyView(this).apply { face = StandbyFaces.of(SettingsStore(context).app().standbyFace) }
        setContentView(view)
        night = NightController(this, view) { isNight -> isScreenBright = !isNight }.also { it.start() }
    }

    override fun onDetachedFromWindow() {
        night?.stop()
        super.onDetachedFromWindow()
    }
}

/**
 * The same face as a screen you open yourself, for phones without a screensaver setting
 * (HyperOS among them). Keeps the screen on and shows over the lock screen; tap to leave.
 */
class StandbyActivity : Activity() {
    private var night: NightController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val view = StandbyView(this).apply {
            face = StandbyFaces.of(SettingsStore(context).app().standbyFace)
            setOnClickListener { finish() }
        }
        setContentView(view)
        window.insetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        night = NightController(this, view) { isNight ->
            window.attributes = window.attributes.apply {
                screenBrightness = if (isNight) NIGHT_BRIGHTNESS else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }

    override fun onStart() {
        super.onStart()
        night?.start()
    }

    override fun onStop() {
        night?.stop()
        super.onStop()
    }

    private companion object {
        /** Lowest comfortable panel brightness; the red-on-black palette does the rest. */
        const val NIGHT_BRIGHTNESS = 0.02f
    }
}
