package it.triplette.polygenwatch.ui

import android.util.SizeF
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import it.triplette.polygenwatch.settings.AppSettings
import it.triplette.polygenwatch.settings.WidgetConfig
import it.triplette.polygenwatch.ui.theme.PwShapes
import it.triplette.polygenwatch.widget.ClockFace
import it.triplette.polygenwatch.widget.FaceRenderer
import it.triplette.polygenwatch.widget.LiveData

/**
 * Inflates the real widget RemoteViews inside the app, so previews can't drift from the widget.
 * TextClocks inside keep ticking on their own.
 */
@Composable
fun WidgetPreview(
    face: ClockFace,
    config: WidgetConfig,
    app: AppSettings,
    data: LiveData?,
    modifier: Modifier = Modifier,
    height: Dp = 170.dp,
    maxWidth: Dp = Dp.Unspecified,
    /** Shown behind the widget, e.g. a stand-in wallpaper for clear-background widgets. */
    backdrop: Color? = null,
) {
    val context = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(height)) {
        val width = if (maxWidth == Dp.Unspecified) this.maxWidth else minOf(maxWidth, this.maxWidth)
        val views = remember(face, config, app, data, width, height) {
            FaceRenderer(context).build(face, config, app, SizeF(width.value, height.value), data)
        }
        AndroidView(
            factory = { FrameLayout(it) },
            update = { host ->
                host.removeAllViews()
                host.addView(views.apply(host.context, host))
            },
            modifier = modifier
                .size(width, height)
                .then(if (backdrop != null) Modifier.background(backdrop, PwShapes.Large) else Modifier),
        )
    }
}
