package it.triplette.polygenwatch.design

import android.app.WallpaperManager
import android.content.Context
import it.triplette.polygenwatch.settings.AccentMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The light and dark palettes a widget paints with, after its accent choice. */
data class ThemePair(val light: Palette, val dark: Palette)

object WidgetPalettes {

    fun forAccent(context: Context, accent: AccentMode): ThemePair = when (accent) {
        AccentMode.RED -> ThemePair(Palettes.Light, Palettes.Dark)
        AccentMode.INK -> ThemePair(
            Palettes.Light.copy(accent = Palettes.Light.text),
            Palettes.Dark.copy(accent = Palettes.Dark.text),
        )
        AccentMode.WALLPAPER -> WallpaperAccent.current(context)
            ?.let { (light, dark) -> ThemePair(Palettes.Light.copy(accent = light), Palettes.Dark.copy(accent = dark)) }
            ?: ThemePair(Palettes.Light, Palettes.Dark)
    }
}

/**
 * Nothing OS 5 tints clock faces to the wallpaper; this picks the wallpaper's most colourful
 * colour and tunes its lightness so it reads on each ground. A grey wallpaper keeps the red.
 */
object WallpaperAccent {
    private const val CACHE_MS = 60_000L

    @Volatile private var cached: Pair<Long, Pair<Int, Int>?>? = null

    fun current(context: Context, now: Long = System.currentTimeMillis()): Pair<Int, Int>? {
        cached?.let { (at, value) -> if (now - at < CACHE_MS) return value }
        val colors = runCatching {
            WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        }.getOrNull()
        val value = colors?.let {
            derive(listOfNotNull(it.primaryColor.toArgb(), it.secondaryColor?.toArgb(), it.tertiaryColor?.toArgb()))
        }
        cached = now to value
        return value
    }

    /** (accent on light ground, accent on dark ground), or null when nothing is colourful enough. */
    fun derive(colors: List<Int>): Pair<Int, Int>? {
        val best = colors.map { toHsl(it) }.maxByOrNull { (_, s, l) -> s * (1 - abs(2 * l - 1)) } ?: return null
        val (h, s, l) = best
        val chroma = s * (1 - abs(2 * l - 1))
        if (chroma < MIN_CHROMA) return null
        val sat = max(s, 0.55f)
        return fromHsl(h, sat, min(l, 0.40f)) to fromHsl(h, sat, max(l, 0.62f))
    }

    private const val MIN_CHROMA = 0.12f

    /** ARGB → (hue 0..360, saturation 0..1, lightness 0..1). */
    fun toHsl(argb: Int): Triple<Float, Float, Float> {
        val r = (argb shr 16 and 0xFF) / 255f
        val g = (argb shr 8 and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val l = (mx + mn) / 2
        val d = mx - mn
        if (d == 0f) return Triple(0f, 0f, l)
        val s = d / (1 - abs(2 * l - 1))
        val h = when (mx) {
            r -> 60 * (((g - b) / d) % 6)
            g -> 60 * ((b - r) / d + 2)
            else -> 60 * ((r - g) / d + 4)
        }.let { if (it < 0) it + 360 else it }
        return Triple(h, s.coerceIn(0f, 1f), l)
    }

    fun fromHsl(h: Float, s: Float, l: Float): Int {
        val c = (1 - abs(2 * l - 1)) * s
        val x = c * (1 - abs((h / 60) % 2 - 1))
        val m = l - c / 2
        val (r, g, b) = when {
            h < 60 -> Triple(c, x, 0f)
            h < 120 -> Triple(x, c, 0f)
            h < 180 -> Triple(0f, c, x)
            h < 240 -> Triple(0f, x, c)
            h < 300 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun ch(v: Float) = ((v + m) * 255).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }
}
