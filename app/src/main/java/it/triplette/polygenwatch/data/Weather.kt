package it.triplette.polygenwatch.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.icu.util.LocaleData
import android.icu.util.ULocale
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.annotation.DrawableRes
import androidx.core.content.edit
import it.triplette.polygenwatch.R
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class WeatherSnapshot(
    val tempC: Double,
    /** WMO weather interpretation code, as Open-Meteo reports it. */
    val code: Int,
    val isDay: Boolean,
    val at: Long,
)

enum class Sky(@param:DrawableRes val icon: Int, val label: String) {
    CLEAR(R.drawable.wx_sun, "Clear"),
    CLEAR_NIGHT(R.drawable.wx_moon, "Clear"),
    PARTLY(R.drawable.wx_partly, "Partly cloudy"),
    PARTLY_NIGHT(R.drawable.wx_partly_night, "Partly cloudy"),
    CLOUDY(R.drawable.wx_cloud, "Cloudy"),
    FOG(R.drawable.wx_fog, "Fog"),
    RAIN(R.drawable.wx_rain, "Rain"),
    SNOW(R.drawable.wx_snow, "Snow"),
    STORM(R.drawable.wx_storm, "Storm"),
}

object WeatherFormat {
    fun sky(code: Int, isDay: Boolean): Sky = when (code) {
        0 -> if (isDay) Sky.CLEAR else Sky.CLEAR_NIGHT
        1, 2 -> if (isDay) Sky.PARTLY else Sky.PARTLY_NIGHT
        3 -> Sky.CLOUDY
        45, 48 -> Sky.FOG
        in 51..67, in 80..82 -> Sky.RAIN
        in 71..77, 85, 86 -> Sky.SNOW
        in 95..99 -> Sky.STORM
        else -> Sky.CLOUDY
    }

    /** "16°" in Celsius, or Fahrenheit where the locale measures in US units. */
    fun temperature(tempC: Double, fahrenheit: Boolean): String {
        val value = if (fahrenheit) tempC * 9 / 5 + 32 else tempC
        return "${value.roundToInt()}°"
    }

    fun usesFahrenheit(locale: Locale = Locale.getDefault()): Boolean =
        LocaleData.getMeasurementSystem(ULocale.forLocale(locale)) == LocaleData.MeasurementSystem.US
}

/**
 * Current conditions from Open-Meteo (free, no key). The position is read only while the app is
 * in the foreground (no background-location permission); widgets refresh the forecast for the
 * cached position every [STALE_MS].
 */
object WeatherRepository {
    private const val PREFS = "polygen_watch_weather"
    const val STALE_MS = 30 * 60_000L
    private const val FIX_TIMEOUT_S = 30L

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun cached(context: Context): WeatherSnapshot? = prefs(context).run {
        if (!contains("at")) return null
        WeatherSnapshot(
            tempC = getFloat("temp", 0f).toDouble(),
            code = getInt("code", 3),
            isDay = getBoolean("day", true),
            at = getLong("at", 0),
        )
    }

    /** Foreground only: remembers where the phone is, rounded to ~1 km. */
    fun updateLocation(context: Context) {
        if (!hasPermission(context)) return
        val location = lastLocation(context) ?: currentLocation(context) ?: return
        prefs(context).edit {
            putFloat("lat", (location.latitude * 100).roundToInt() / 100f)
            putFloat("lon", (location.longitude * 100).roundToInt() / 100f)
        }
    }

    /** Forgets the last reading so the next refresh fetches immediately. */
    fun clear(context: Context) = prefs(context).edit { remove("at") }

    /** Network call: run off the main thread. Returns true when a fresh reading was stored. */
    fun refreshIfStale(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        if (!hasPermission(context)) return false
        val last = cached(context)
        if (last != null && now - last.at < STALE_MS) return false
        val p = prefs(context)
        if (!p.contains("lat")) return false
        val lat = p.getFloat("lat", 0f)
        val lon = p.getFloat("lon", 0f)
        val snapshot = runCatching { fetch(lat, lon, now) }.getOrNull() ?: return false
        p.edit {
            putFloat("temp", snapshot.tempC.toFloat())
            putInt("code", snapshot.code)
            putBoolean("day", snapshot.isDay)
            putLong("at", snapshot.at)
        }
        return true
    }

    private fun fetch(lat: Float, lon: Float, now: Long): WeatherSnapshot {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,weather_code,is_day&timezone=auto",
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        try {
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return parse(body, now)
        } finally {
            connection.disconnect()
        }
    }

    fun parse(body: String, now: Long): WeatherSnapshot {
        val current = JSONObject(body).getJSONObject("current")
        return WeatherSnapshot(
            tempC = current.getDouble("temperature_2m"),
            code = current.getInt("weather_code"),
            isDay = current.optInt("is_day", 1) == 1,
            at = now,
        )
    }

    @Suppress("MissingPermission") // guarded by hasPermission()
    private fun lastLocation(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java)
        return listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    @Suppress("MissingPermission") // guarded by hasPermission()
    /**
     * Asks fused first (Wi-Fi/cell, cheap); falls back to GPS when that has nothing, e.g. with
     * Wi-Fi scanning off. With coarse permission the platform blurs a GPS fix to ~2 km.
     */
    private fun currentLocation(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java)
        return listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
            .firstNotNullOfOrNull { currentLocation(manager, it) }
    }

    @Suppress("MissingPermission") // guarded by hasPermission()
    private fun currentLocation(manager: LocationManager, provider: String): Location? {
        // A cold fix can take a while; the platform gives up after ~30s and reports null.
        val latch = CountDownLatch(1)
        var result: Location? = null
        val signal = CancellationSignal()
        runCatching {
            // Deliver on the binder thread: nothing to shut down if the fix lands late.
            manager.getCurrentLocation(provider, signal, Runnable::run) { location ->
                result = location
                latch.countDown()
            }
            if (!latch.await(FIX_TIMEOUT_S, TimeUnit.SECONDS)) signal.cancel()
        }
        return result
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
