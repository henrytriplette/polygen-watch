package it.triplette.polygenwatch.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.util.SizeF
import androidx.core.content.edit
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.settings.WidgetConfig
import kotlin.concurrent.thread

/**
 * Android 15+ lets an app hand the widget picker a real rendering instead of the static
 * previewLayout, which can't show painted faces. The system rate-limits these calls, so each face
 * is published once per app version, and faces refused for now are retried on a later launch.
 */
object WidgetPreviews {
    private const val PREFS = "polygen_watch_previews"

    fun publishOnce(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val version = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pending = ClockFace.entries.filter { !prefs.getBoolean("v${version}_${it.name}", false) }
        if (pending.isEmpty()) return

        val app = context.applicationContext
        thread(name = "pw-previews") {
            val manager = AppWidgetManager.getInstance(app)
            val renderer = FaceRenderer(app)
            val settings = SettingsStore(app).app()
            val data = WidgetUpdater.loadLiveData(app)
            for (face in pending) {
                val size = when {
                    face.large -> SizeF(320f, 320f)
                    face.square -> SizeF(170f, 170f)
                    else -> SizeF(300f, 150f)
                }
                val views = renderer.build(face, WidgetConfig(), settings, size, if (face.live) data else null)
                val ok = runCatching {
                    manager.setWidgetPreview(face.component(app), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, views)
                }.getOrDefault(false)
                if (!ok) break // rate-limited: try the rest next time
                prefs.edit { putBoolean("v${version}_${face.name}", true) }
            }
        }
    }
}
