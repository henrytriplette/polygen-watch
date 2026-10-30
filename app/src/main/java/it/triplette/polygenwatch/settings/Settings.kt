package it.triplette.polygenwatch.settings

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import androidx.core.content.edit

enum class ThemeMode { SYSTEM, DARK, LIGHT }

/** App-wide hour format. Widgets set to [WidgetHours.DEFAULT] follow it. */
enum class HourFormat { SYSTEM, H12, H24 }

enum class WidgetHours { DEFAULT, H12, H24 }

/**
 * How widget digits are produced. FONT is a self-ticking TextClock in Doto: no alarms, but some
 * launchers swap the font. DRAWN renders the digits ourselves and redraws them every minute.
 */
enum class DigitMode { DRAWN, FONT }

/** Stand-by night look: dim, red-only. AUTO switches it on late at night or in a dark room. */
enum class NightMode { OFF, AUTO, ALWAYS }

/** AUTO follows the region (Fahrenheit in the US and a few others). */
enum class TempUnit { AUTO, CELSIUS, FAHRENHEIT }

/** What carries the accent: the system red, plain ink, or a colour taken from the wallpaper. */
enum class AccentMode { RED, INK, WALLPAPER }

/** Modular's info tile. Weather falls back to the next alarm when there's no reading. */
enum class InfoSlot { WEATHER, ALARM, EVENT }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.DARK,
    val hours: HourFormat = HourFormat.SYSTEM,
    val digits: DigitMode = DigitMode.DRAWN,
    /** ClockFace name shown in stand-by. */
    val standbyFace: String = "DOT_MATRIX",
    val night: NightMode = NightMode.AUTO,
    /** Sleep goal for the wind-down reminder, in minutes; 0 = reminder off. */
    val sleepGoalMinutes: Int = 0,
    val units: TempUnit = TempUnit.AUTO,
)

data class WidgetConfig(
    val theme: ThemeMode = ThemeMode.DARK,
    val solidBackground: Boolean = true,
    val hours: WidgetHours = WidgetHours.DEFAULT,
    val accent: AccentMode = AccentMode.RED,
    /** Analog faces: show the sweeping second hand. */
    val seconds: Boolean = true,
    /** Modular: what the info tile shows. */
    val info: InfoSlot = InfoSlot.WEATHER,
    /** Dual Time: the second city's zone; null = the first saved world-clock city. */
    val zoneId: String? = null,
)

/** null = let TextClock follow the system setting. */
fun resolveIs24Hour(widget: WidgetHours, app: HourFormat): Boolean? = when (widget) {
    WidgetHours.H12 -> false
    WidgetHours.H24 -> true
    WidgetHours.DEFAULT -> when (app) {
        HourFormat.SYSTEM -> null
        HourFormat.H12 -> false
        HourFormat.H24 -> true
    }
}

fun Boolean?.orSystem(context: Context): Boolean = this ?: DateFormat.is24HourFormat(context)

/** Plain SharedPreferences: a handful of enums, read on every widget update. */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("polygen_watch", Context.MODE_PRIVATE)

    fun app(): AppSettings = AppSettings(
        theme = prefs.enum("app_theme", ThemeMode.DARK),
        hours = prefs.enum("app_hours", HourFormat.SYSTEM),
        digits = prefs.enum("app_digits", DigitMode.DRAWN),
        standbyFace = prefs.getString("standby_face", null) ?: "DOT_MATRIX",
        night = prefs.enum("standby_night", NightMode.AUTO),
        sleepGoalMinutes = prefs.getInt("sleep_goal", 0),
        units = prefs.enum("temp_unit", TempUnit.AUTO),
    )

    fun saveApp(settings: AppSettings) {
        prefs.edit {
            putString("app_theme", settings.theme.name)
            putString("app_hours", settings.hours.name)
            putString("app_digits", settings.digits.name)
            putString("standby_face", settings.standbyFace)
            putString("standby_night", settings.night.name)
            putInt("sleep_goal", settings.sleepGoalMinutes)
            putString("temp_unit", settings.units.name)
        }
    }

    fun widget(id: Int): WidgetConfig = WidgetConfig(
        theme = prefs.enum("w${id}_theme", ThemeMode.DARK),
        solidBackground = prefs.getBoolean("w${id}_solid", true),
        hours = prefs.enum("w${id}_hours", WidgetHours.DEFAULT),
        // Older installs stored the accent as on/off.
        accent = prefs.getString("w${id}_accent_mode", null)
            ?.let { name -> AccentMode.entries.firstOrNull { it.name == name } }
            ?: if (prefs.getBoolean("w${id}_accent", true)) AccentMode.RED else AccentMode.INK,
        seconds = prefs.getBoolean("w${id}_seconds", true),
        info = prefs.enum("w${id}_info", InfoSlot.WEATHER),
        zoneId = prefs.getString("w${id}_zone", null),
    )

    fun saveWidget(id: Int, config: WidgetConfig) {
        prefs.edit {
            putString("w${id}_theme", config.theme.name)
            putBoolean("w${id}_solid", config.solidBackground)
            putString("w${id}_hours", config.hours.name)
            putString("w${id}_accent_mode", config.accent.name)
            putBoolean("w${id}_seconds", config.seconds)
            putString("w${id}_info", config.info.name)
            putString("w${id}_zone", config.zoneId)
        }
    }

    fun deleteWidget(id: Int) {
        prefs.edit {
            listOf("theme", "solid", "hours", "accent", "accent_mode", "seconds", "info", "zone").forEach { remove("w${id}_$it") }
        }
    }

    private inline fun <reified T : Enum<T>> SharedPreferences.enum(key: String, default: T): T =
        getString(key, null)?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
}
