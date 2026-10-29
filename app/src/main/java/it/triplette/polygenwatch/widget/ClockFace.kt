package it.triplette.polygenwatch.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.annotation.StringRes
import it.triplette.polygenwatch.R

enum class ClockFace(
    val provider: Class<out BaseClockWidget>,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
    /** Whether the face shows calendar/battery data and needs background refreshes. */
    val live: Boolean,
) {
    DOT_MATRIX(DotMatrixWidget::class.java, R.string.face_dot_matrix, R.string.face_dot_matrix_desc, live = false),
    DOT_MATRIX_DATE(DotMatrixDateWidget::class.java, R.string.face_dot_matrix_date, R.string.face_dot_matrix_date_desc, live = false),
    MICROGRAPHICS(MicrographicsWidget::class.java, R.string.face_micrographics, R.string.face_micrographics_desc, live = true);

    fun component(context: Context) = ComponentName(context, provider)

    fun widgetIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(component(context))

    companion object {
        fun of(component: ComponentName?): ClockFace? = entries.firstOrNull { it.provider.name == component?.className }
    }
}
