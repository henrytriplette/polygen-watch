package it.triplette.polygenwatch.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.annotation.StringRes
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.widget.canvas.FacePainter
import it.triplette.polygenwatch.widget.canvas.Painters

enum class ClockFace(
    val provider: Class<out BaseClockWidget>,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
    /** Shows calendar, weather or battery data, so it loads LiveData and gets background refreshes. */
    val live: Boolean,
    /** Canvas faces are painted per minute; null = a classic layout face. */
    val painter: FacePainter? = null,
    /** 2x2 square faces; the rest are 4x2 unless [large]. */
    val square: Boolean = false,
    /** 4x4 faces. */
    val large: Boolean = false,
) {
    DOT_MATRIX(DotMatrixWidget::class.java, R.string.face_dot_matrix, R.string.face_dot_matrix_desc, live = false),
    DOT_MATRIX_DATE(DotMatrixDateWidget::class.java, R.string.face_dot_matrix_date, R.string.face_dot_matrix_date_desc, live = true),
    MICROGRAPHICS(MicrographicsWidget::class.java, R.string.face_micrographics, R.string.face_micrographics_desc, live = true),
    ANALOG_MINIMAL(AnalogMinimalWidget::class.java, R.string.face_analog_minimal, R.string.face_analog_minimal_desc, live = false, Painters.analogMinimal, square = true),
    TYPOGRAPHIC(TypographicWidget::class.java, R.string.face_typographic, R.string.face_typographic_desc, live = false, Painters.typographic, square = true),
    MODULAR(ModularWidget::class.java, R.string.face_modular, R.string.face_modular_desc, live = true, Painters.modular, square = true),
    CIRCULAR_PROGRESS(CircularProgressWidget::class.java, R.string.face_circular_progress, R.string.face_circular_progress_desc, live = false, Painters.circularProgress, square = true),
    VERTICAL(VerticalWidget::class.java, R.string.face_vertical, R.string.face_vertical_desc, live = true, Painters.vertical, square = true),
    ABSTRACT(AbstractWidget::class.java, R.string.face_abstract, R.string.face_abstract_desc, live = false, Painters.abstract, square = true),
    CIRCLE_DOTS(CircleDotsWidget::class.java, R.string.face_circle_dots, R.string.face_circle_dots_desc, live = false, Painters.circleDots, square = true),
    FLIP(FlipWidget::class.java, R.string.face_flip, R.string.face_flip_desc, live = false, Painters.flip, square = true),
    RAIL(RailWidget::class.java, R.string.face_rail, R.string.face_rail_desc, live = true, Painters.rail, square = true),
    ORBITAL(OrbitalWidget::class.java, R.string.face_orbital, R.string.face_orbital_desc, live = false, Painters.orbital, square = true),
    PIXEL(PixelWidget::class.java, R.string.face_pixel, R.string.face_pixel_desc, live = true, Painters.pixel, square = true),
    DUAL_TIME(DualTimeWidget::class.java, R.string.face_dual_time, R.string.face_dual_time_desc, live = false, Painters.dualTime, square = true),
    MICROGRAPHICS_DUAL(MicrographicsDualWidget::class.java, R.string.face_micrographics_dual, R.string.face_micrographics_dual_desc, live = true, Painters.micrographicsDual, square = true, large = true);

    /** Faces with a second city to pick in the configure screen. */
    val hasSecondCity: Boolean get() = this == DUAL_TIME || this == MICROGRAPHICS_DUAL

    /** Faces whose analog hands include a second hand the user can switch off. */
    val hasSeconds: Boolean get() = this == ANALOG_MINIMAL || this == CIRCULAR_PROGRESS

    /** Canvas faces redraw every minute; layout faces only in drawn-digit mode. */
    val ticking: Boolean get() = painter != null

    fun component(context: Context) = ComponentName(context, provider)

    fun widgetIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(component(context))

    companion object {
        fun of(component: ComponentName?): ClockFace? = entries.firstOrNull { it.provider.name == component?.className }
    }
}
