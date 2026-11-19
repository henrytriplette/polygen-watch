package it.triplette.polygenwatch

import android.Manifest
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import it.triplette.polygenwatch.clock.AlarmRepository
import it.triplette.polygenwatch.clock.AppVisibility
import it.triplette.polygenwatch.clock.Notifications
import it.triplette.polygenwatch.clock.Stopwatch
import it.triplette.polygenwatch.clock.StopwatchTileService
import it.triplette.polygenwatch.clock.StopwatchState
import it.triplette.polygenwatch.clock.TimerController
import it.triplette.polygenwatch.clock.Timers
import it.triplette.polygenwatch.clock.WorldClocks
import it.triplette.polygenwatch.data.CalendarRepository
import it.triplette.polygenwatch.data.WeatherRepository
import it.triplette.polygenwatch.settings.AppSettings
import it.triplette.polygenwatch.standby.Bedtime
import it.triplette.polygenwatch.standby.StandbyActivity
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.settings.WidgetHours
import it.triplette.polygenwatch.settings.orSystem
import it.triplette.polygenwatch.settings.resolveIs24Hour
import it.triplette.polygenwatch.ui.ClockApp
import it.triplette.polygenwatch.ui.GalleryScreen
import it.triplette.polygenwatch.ui.GalleryState
import it.triplette.polygenwatch.ui.Tab
import it.triplette.polygenwatch.ui.clock.AlarmPermissions
import it.triplette.polygenwatch.ui.clock.AlarmsScreen
import it.triplette.polygenwatch.ui.clock.StopwatchScreen
import it.triplette.polygenwatch.ui.clock.TimerScreen
import it.triplette.polygenwatch.ui.clock.WorldScreen
import it.triplette.polygenwatch.ui.theme.PwTheme
import it.triplette.polygenwatch.ui.theme.isDark
import it.triplette.polygenwatch.widget.ClockFace
import it.triplette.polygenwatch.widget.Intents
import it.triplette.polygenwatch.widget.MinuteTicker
import it.triplette.polygenwatch.widget.WidgetPreviews
import it.triplette.polygenwatch.widget.WidgetUpdater
import it.triplette.polygenwatch.work.WidgetScheduler
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {

    private lateinit var store: SettingsStore
    private var state by mutableStateOf<GalleryState?>(null)
    private var tab by mutableStateOf(Tab.ALARM)
    /** A "set an alarm" request without a time: open the editor on a new alarm. */
    private var newAlarmRequested by mutableStateOf(false)
    private var permissions by mutableStateOf(AlarmPermissions(notifications = true, fullScreen = true))

    /** Set after a denial the system won't prompt for again; the next tap opens app settings. */
    private var calendarBlocked = false
    private var pendingSound: ((String?) -> Unit)? = null

    private val calendarPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            calendarBlocked = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)
            if (granted) refreshWidgets()
            refresh()
        }

    private val locationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) refreshWeather(force = true)
            refresh()
        }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshPermissions() }

    private val soundPicker =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = pendingSound ?: return@registerForActivityResult
            pendingSound = null
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val uri = result.data?.let {
                IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            callback(uri?.toString())
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SettingsStore(this)
        Notifications.ensureChannels(this)
        tab = tabFrom(intent) ?: savedTab()
        newAlarmRequested = intent.getBooleanExtra(EXTRA_NEW_ALARM, false)
        refresh()
        WidgetPreviews.publishOnce(this)

        val alarmsFlow = AlarmRepository.alarms(this)
        val snoozesFlow = AlarmRepository.snoozes(this)
        val timerFlow = TimerController.state(this)
        val stopwatchFlow = Stopwatch.state(this)
        val citiesFlow = WorldClocks.cities(this)

        setContent {
            val current = state ?: return@setContent
            val dark = isDark(current.settings.theme)
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            val alarms by alarmsFlow.collectAsState()
            val snoozes by snoozesFlow.collectAsState()
            val timer by timerFlow.collectAsState()
            val stopwatch by stopwatchFlow.collectAsState()
            val cities by citiesFlow.collectAsState()
            val is24 = resolveIs24Hour(WidgetHours.DEFAULT, current.settings.hours).orSystem(this)

            PwTheme(current.settings.theme) {
                ClockApp(tab, onTab = ::selectTab) { page ->
                    when (page) {
                        Tab.ALARM -> AlarmsScreen(
                            alarms = alarms.orEmpty(),
                            snoozes = snoozes.orEmpty(),
                            startNew = newAlarmRequested,
                            onStartNewHandled = { newAlarmRequested = false },
                            is24 = is24,
                            permissions = permissions,
                            newId = { AlarmRepository.newId(this) },
                            soundName = ::soundName,
                            onPickSound = ::pickSound,
                            onGrantNotifications = ::requestNotifications,
                            onGrantFullScreen = ::openFullScreenSettings,
                            onOpenXiaomiPermissions = ::openXiaomiPermissions,
                            onSave = { alarm ->
                                AlarmRepository.save(this, alarm)
                                if (!permissions.notifications) requestNotifications()
                                refreshWidgets()
                            },
                            onDelete = { id ->
                                AlarmRepository.delete(this, id)
                                refreshWidgets()
                            },
                        )

                        Tab.WORLD -> WorldScreen(
                            cities = cities.orEmpty(),
                            is24 = is24,
                            onAdd = { WorldClocks.add(this, it) },
                            onRemove = { WorldClocks.remove(this, it) },
                        )

                        Tab.TIMER -> TimerScreen(
                            state = timer ?: Timers(),
                            onStart = { duration, label ->
                                TimerController.start(this, duration, label)
                                if (!permissions.notifications) requestNotifications()
                            },
                            onPause = { TimerController.pause(this, it) },
                            onResume = { TimerController.resume(this, it) },
                            onCancel = { TimerController.cancel(this, it) },
                            onAddMinute = { TimerController.addMinute(this, it) },
                            onAddPreset = { TimerController.addPreset(this, it) },
                            onRemovePreset = { TimerController.removePreset(this, it) },
                        )

                        Tab.STOPWATCH -> StopwatchScreen(
                            state = stopwatch ?: StopwatchState(),
                            onStart = { Stopwatch.start(this) },
                            onPause = { Stopwatch.pause(this) },
                            onLap = { Stopwatch.lap(this) },
                            onReset = { Stopwatch.reset(this) },
                        )

                        Tab.FACES -> GalleryScreen(
                            state = current,
                            onSettings = ::saveSettings,
                            onGrantCalendar = ::requestCalendar,
                            onGrantWeather = { locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                            onPin = ::pin,
                            onStartStandby = { startActivity(Intent(this, StandbyActivity::class.java)) },
                            onOpenScreensaver = ::openScreensaverSettings,
                        )
                    }
                }
            }
        }

        if (intent.getBooleanExtra(Intents.EXTRA_REQUEST_CALENDAR, false)) requestCalendar()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        tabFrom(intent)?.let(::selectTab)
        if (intent.getBooleanExtra(EXTRA_NEW_ALARM, false)) newAlarmRequested = true
        if (intent.getBooleanExtra(Intents.EXTRA_REQUEST_CALENDAR, false)) requestCalendar()
    }

    override fun onStart() {
        super.onStart()
        AppVisibility.visible = true
    }

    override fun onStop() {
        AppVisibility.visible = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refresh()
        refreshPermissions()
        refreshWeather()
    }

    // --- tabs ---------------------------------------------------------------------------------

    private fun selectTab(next: Tab) {
        tab = next
        getPreferences(MODE_PRIVATE).edit { putString(KEY_TAB, next.name) }
    }

    private fun savedTab(): Tab =
        getPreferences(MODE_PRIVATE).getString(KEY_TAB, null)?.let { name -> Tab.entries.firstOrNull { it.name == name } }
            ?: Tab.ALARM

    private fun tabFrom(intent: Intent?): Tab? {
        intent ?: return null
        if (intent.action == TileService.ACTION_QS_TILE_PREFERENCES) {
            val tile = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_COMPONENT_NAME, ComponentName::class.java)
            return if (tile?.className == StopwatchTileService::class.java.name) Tab.STOPWATCH else Tab.TIMER
        }
        return intent.getStringExtra(EXTRA_TAB)?.let { name -> Tab.entries.firstOrNull { it.name == name } }
            ?: if (intent.getBooleanExtra(Intents.EXTRA_REQUEST_CALENDAR, false)) Tab.FACES else null
    }

    // --- faces --------------------------------------------------------------------------------

    private fun refresh(notice: String? = state?.notice) {
        val manager = AppWidgetManager.getInstance(this)
        state = GalleryState(
            settings = store.app(),
            calendarGranted = CalendarRepository.hasAccess(this),
            weatherGranted = WeatherRepository.hasPermission(this),
            pinSupported = manager.isRequestPinAppWidgetSupported,
            installed = ClockFace.entries.associateWith { it.widgetIds(this).size },
            live = state?.live,
            notice = notice,
        )
        thread(name = "pw-live-data") {
            val live = WidgetUpdater.loadLiveData(applicationContext)
            runOnUiThread { state = state?.copy(live = live) }
        }
    }

    private fun saveSettings(settings: AppSettings) {
        store.saveApp(settings)
        state = state?.copy(settings = settings)
        refreshWidgets()
        Bedtime.reschedule(this)
    }

    private fun requestCalendar() {
        when {
            CalendarRepository.hasAccess(this) -> refresh()
            calendarBlocked -> openAppSettings()
            else -> calendarPermission.launch(Manifest.permission.READ_CALENDAR)
        }
    }

    private fun pin(face: ClockFace) {
        val manager = AppWidgetManager.getInstance(this)
        val asked = manager.isRequestPinAppWidgetSupported &&
            runCatching { manager.requestPinAppWidget(face.component(this), null, null) }.getOrDefault(false)
        refresh(
            notice = if (asked) null
            else "This launcher won't add widgets from apps. Long-press the home screen → Widgets → polygen·watch.",
        )
    }

    /** Foreground is the only time we read the position; widgets reuse it for later forecasts. */
    private fun refreshWeather(force: Boolean = false) {
        if (!WeatherRepository.hasPermission(this)) return
        thread(name = "pw-weather") {
            WeatherRepository.updateLocation(applicationContext)
            if (force) WeatherRepository.clear(applicationContext)
            if (WeatherRepository.refreshIfStale(applicationContext)) {
                refreshWidgets()
                runOnUiThread { refresh() }
            }
        }
    }

    private fun refreshWidgets() {
        thread(name = "pw-refresh-widgets") {
            WidgetUpdater.updateAll(applicationContext)
            WidgetScheduler.sync(applicationContext)
            MinuteTicker.sync(applicationContext)
        }
    }

    // --- clock permissions and sounds ---------------------------------------------------------

    private fun refreshPermissions() {
        val notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val fullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        val xiaomi = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) &&
            !getPreferences(MODE_PRIVATE).getBoolean(KEY_XIAOMI_DONE, false)
        permissions = AlarmPermissions(notifications, fullScreen, xiaomi)
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) ||
            !getPreferences(MODE_PRIVATE).getBoolean(KEY_ASKED_NOTIFICATIONS, false)
        ) {
            getPreferences(MODE_PRIVATE).edit { putBoolean(KEY_ASKED_NOTIFICATIONS, true) }
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openAppSettings()
        }
    }

    private fun openFullScreenSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.fromParts("package", packageName, null)))
    }

    private fun openScreensaverSettings() {
        val opened = runCatching { startActivity(Intent(Settings.ACTION_DREAM_SETTINGS)) }.isSuccess
        if (!opened) refresh(notice = "This phone has no screen saver setting. Use Start stand-by instead.")
    }

    /**
     * HyperOS keeps Autostart, its battery saver, and "Show on lock screen" and background pop-ups
     * (under Other permissions) on App info. Without Autostart it can refuse to restart a killed
     * process for the minute tick, and the widgets freeze until something else wakes the app. (Its own permission editor closes itself when another app opens it.) Opening
     * the page counts as done: the app can't read those switches back.
     */
    private fun openXiaomiPermissions() {
        getPreferences(MODE_PRIVATE).edit { putBoolean(KEY_XIAOMI_DONE, true) }
        openAppSettings()
        refreshPermissions()
    }

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    private fun pickSound(current: String?, done: (String?) -> Unit) {
        pendingSound = done
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current?.let(Uri::parse))
        runCatching { soundPicker.launch(intent) }.onFailure { pendingSound = null }
    }

    private val soundNames = mutableMapOf<String?, String>()

    private fun soundName(uri: String?): String = soundNames.getOrPut(uri) {
        if (uri == null) return@getOrPut "Default alarm"
        runCatching { RingtoneManager.getRingtone(this, Uri.parse(uri))?.getTitle(this) }.getOrNull() ?: "Custom sound"
    }

    companion object {
        const val EXTRA_TAB = "tab"
        const val EXTRA_NEW_ALARM = "new_alarm"
        private const val KEY_TAB = "last_tab"
        private const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
        /** v2 added Autostart and battery to the card, so it shows once more for earlier installs. */
        private const val KEY_XIAOMI_DONE = "xiaomi_permissions_opened_v2"
    }
}
