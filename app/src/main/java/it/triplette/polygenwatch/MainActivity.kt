package it.triplette.polygenwatch

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import it.triplette.polygenwatch.data.CalendarRepository
import it.triplette.polygenwatch.settings.AppSettings
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.ui.GalleryScreen
import it.triplette.polygenwatch.ui.GalleryState
import it.triplette.polygenwatch.ui.theme.PwTheme
import it.triplette.polygenwatch.ui.theme.isDark
import it.triplette.polygenwatch.widget.ClockFace
import it.triplette.polygenwatch.widget.Intents
import it.triplette.polygenwatch.widget.MinuteTicker
import it.triplette.polygenwatch.widget.WidgetUpdater
import it.triplette.polygenwatch.work.WidgetScheduler
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {

    private lateinit var store: SettingsStore
    private var state by mutableStateOf<GalleryState?>(null)

    /** Set after a denial the system won't prompt for again; the next tap opens app settings. */
    private var calendarBlocked = false

    private val calendarPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            calendarBlocked = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)
            if (granted) refreshWidgets()
            refresh()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SettingsStore(this)
        refresh()

        setContent {
            val current = state ?: return@setContent
            val dark = isDark(current.settings.theme)
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            PwTheme(current.settings.theme) {
                GalleryScreen(
                    state = current,
                    onSettings = ::saveSettings,
                    onGrantCalendar = ::requestCalendar,
                    onPin = ::pin,
                )
            }
        }

        if (intent.getBooleanExtra(Intents.EXTRA_REQUEST_CALENDAR, false)) requestCalendar()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(Intents.EXTRA_REQUEST_CALENDAR, false)) requestCalendar()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh(notice: String? = state?.notice) {
        val manager = AppWidgetManager.getInstance(this)
        state = GalleryState(
            settings = store.app(),
            calendarGranted = CalendarRepository.hasAccess(this),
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
    }

    private fun requestCalendar() {
        when {
            CalendarRepository.hasAccess(this) -> refresh()
            calendarBlocked -> startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
            )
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

    private fun refreshWidgets() {
        thread(name = "pw-refresh-widgets") {
            WidgetUpdater.updateAll(applicationContext)
            if (WidgetScheduler.hasLiveWidgets(applicationContext)) WidgetScheduler.start(applicationContext)
            MinuteTicker.sync(applicationContext)
        }
    }
}
