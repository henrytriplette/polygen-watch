package it.triplette.polygenwatch.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.settings.WidgetConfig
import it.triplette.polygenwatch.ui.ConfigureScreen
import it.triplette.polygenwatch.ui.theme.PwTheme
import it.triplette.polygenwatch.ui.theme.isDark
import kotlin.concurrent.thread

/** Per-widget settings, opened on placement (if the launcher asks) and on long-press → reconfigure. */
class ConfigureActivity : ComponentActivity() {

    private var config by mutableStateOf(WidgetConfig())
    private var live by mutableStateOf<LiveData?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val manager = AppWidgetManager.getInstance(this)
        val face = ClockFace.of(manager.getAppWidgetInfo(id)?.provider)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || face == null) {
            finish()
            return
        }
        // Backing out keeps the widget with its current settings rather than removing it.
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))

        val store = SettingsStore(this)
        val app = store.app()
        config = store.widget(id)
        val size = WidgetUpdater.sizesOf(manager.getAppWidgetOptions(id)).first()

        if (face.live) {
            thread(name = "pw-live-data") {
                val data = WidgetUpdater.loadLiveData(applicationContext)
                runOnUiThread { live = data }
            }
        }

        setContent {
            val dark = isDark(app.theme)
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            PwTheme(app.theme) {
                ConfigureScreen(
                    face = face,
                    config = config,
                    app = app,
                    data = live,
                    previewWidthDp = size.width,
                    previewHeightDp = size.height,
                    onChange = { config = it },
                    onApply = {
                        store.saveWidget(id, config)
                        thread(name = "pw-configure") { WidgetUpdater.update(applicationContext, face, intArrayOf(id)) }
                        finish()
                    },
                    onCancel = ::finish,
                )
            }
        }
    }
}
