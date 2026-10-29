package it.triplette.polygenwatch.design

/**
 * The triplet·design token sheets (antigrav-style `src/tokens.css`) as ARGB ints.
 *
 * Widgets and the Compose UI both read colour from here, so a re-skin stays a one-file change.
 * Red is the only non-identity colour: action, selection, live. Nothing else earns it.
 */
data class Palette(
    val bg: Int,
    val panel: Int,
    val panel2: Int,
    val panel3: Int,
    val well: Int,
    val line: Int,
    val lineStrong: Int,
    val text: Int,
    val textBright: Int,
    val textDim: Int,
    val textMute: Int,
    val textGhost: Int,
    val accent: Int,
    val accentSoft: Int,
    val dot: Int,
    val hover: Int,
)

object Palettes {
    val Dark = Palette(
        bg = 0xFF000000.toInt(),
        panel = 0xFF0C0C0C.toInt(),
        panel2 = 0xFF141414.toInt(),
        panel3 = 0xFF1E1E1E.toInt(),
        well = 0xFF0A0A0A.toInt(),
        line = 0xFF232323.toInt(),
        lineStrong = 0xFF383838.toInt(),
        text = 0xFFF4F4F4.toInt(),
        textBright = 0xFFFFFFFF.toInt(),
        textDim = 0xFF9A9A9A.toInt(),
        textMute = 0xFF7D7D7D.toInt(),
        textGhost = 0xFF4C4C4C.toInt(),
        accent = 0xFFFF2B32.toInt(),
        accentSoft = 0x24FF2B32,
        dot = 0x14F4F4F4,
        hover = 0x0FFFFFFF,
    )

    val Light = Palette(
        bg = 0xFFFFFFFF.toInt(),
        panel = 0xFFFFFFFF.toInt(),
        panel2 = 0xFFF2F2F2.toInt(),
        panel3 = 0xFFE6E6E6.toInt(),
        well = 0xFFF4F4F4.toInt(),
        line = 0xFFE2E2E2.toInt(),
        lineStrong = 0xFFCFCFCF.toInt(),
        text = 0xFF0A0A0A.toInt(),
        textBright = 0xFF000000.toInt(),
        textDim = 0xFF616161.toInt(),
        textMute = 0xFF767676.toInt(),
        textGhost = 0xFFC4C4C4.toInt(),
        accent = 0xFFD71921.toInt(),
        accentSoft = 0x1AD71921,
        dot = 0x140A0A0A,
        hover = 0x0D000000,
    )
}

/** Doto face metrics, in em. Digits sit on a 5×7 grid with a 0.1em pitch and a 0.6em advance. */
object Doto {
    const val DIGIT_ADVANCE = 0.6f
    /** Line box with `includeFontPadding=false`: hhea ascent 0.95 + descent 0.25. */
    const val LINE_HEIGHT = 1.2f
    /** Baseline offset from the top of the line box. */
    const val ASCENT = 0.95f
    /** Width of the colon drawable (see res/drawable/colon.xml). */
    const val COLON_WIDTH = 0.38f
    const val TIME_ROW_WIDTH = 4 * DIGIT_ADVANCE + COLON_WIDTH
    /** Empty band above and below the digits inside the line box; safe to overlap with neighbours. */
    const val BOX_SLACK = 0.25f
}
