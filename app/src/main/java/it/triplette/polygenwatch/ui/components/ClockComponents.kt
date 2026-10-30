package it.triplette.polygenwatch.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import it.triplette.polygenwatch.design.Doto
import it.triplette.polygenwatch.ui.theme.Pw
import it.triplette.polygenwatch.ui.theme.PwFonts
import kotlinx.coroutines.delay

/**
 * A Doto read-out ("07:30", "00:12.34"). Separators are drawn as dots on the digit grid,
 * the same way the widgets do it, so ':' and '.' land on the right rows and can carry the accent.
 */
@Composable
fun DotTime(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = Pw.colors.text,
    separatorColor: Color = Pw.colors.accent,
) {
    val style = TextStyle(
        fontFamily = PwFonts.Display,
        fontWeight = FontWeight.Black,
        fontSize = size,
        lineHeight = (size.value * Doto.LINE_HEIGHT).sp,
        color = color,
    )
    val em = with(LocalDensity.current) { size.toDp() }
    val tokens = remember(text) { splitSeparators(text) }
    Row(modifier.semantics { contentDescription = text }, verticalAlignment = Alignment.Top) {
        tokens.forEach { token ->
            if (token == ":" || token == ".") Separator(token[0], em, separatorColor)
            else BasicText(token, style = style)
        }
    }
}

/** "00:12.34" → ["00", ":", "12", ".", "34"]. */
private fun splitSeparators(text: String): List<String> {
    val out = mutableListOf<String>()
    val run = StringBuilder()
    text.forEach { ch ->
        if (ch == ':' || ch == '.') {
            if (run.isNotEmpty()) out += run.toString().also { run.clear() }
            out += ch.toString()
        } else {
            run.append(ch)
        }
    }
    if (run.isNotEmpty()) out += run.toString()
    return out
}

@Composable
private fun Separator(kind: Char, em: Dp, color: Color) {
    // Geometry in em, matching res/drawable/colon.xml: dots on rows 2 and 4, or the baseline row.
    Canvas(Modifier.size(em * Doto.COLON_WIDTH, em * Doto.LINE_HEIGHT)) {
        val unit = size.height / Doto.LINE_HEIGHT
        val r = 0.045f * unit
        val x = 0.14f * unit
        if (kind == ':') {
            drawCircle(color, r, Offset(x, 0.50f * unit))
            drawCircle(color, r, Offset(x, 0.70f * unit))
        } else {
            drawCircle(color, r, Offset(x, 0.90f * unit))
        }
    }
}

/** Current wall-clock time, refreshed every [intervalMs] and aligned to that boundary. */
@Composable
fun rememberNow(intervalMs: Long = 1_000): State<Long> = produceState(System.currentTimeMillis(), intervalMs) {
    while (true) {
        val now = System.currentTimeMillis()
        value = now
        delay(intervalMs - now % intervalMs)
    }
}

/** Pill switch: red when on. */
@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = Pw.colors
    Box(
        modifier
            .size(44.dp, 24.dp)
            .background(if (checked) c.accent else Color.Transparent, CircleShape)
            .border(1.dp, if (checked) c.accent else c.lineStrong, CircleShape)
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(4.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(16.dp).background(if (checked) c.onAccent else c.textDim, CircleShape))
    }
}

/**
 * Round outline button: a tap steps once, holding repeats with acceleration. The tap goes through
 * onClick because inside a scrolling page Compose reports a quick tap's press and release in the
 * same frame, so the pressed state alone would miss it.
 */
@Composable
fun RepeatButton(label: String, onStep: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val c = Pw.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        repeated = false
        delay(400)
        repeated = true
        var gap = 120L
        while (true) {
            step()
            delay(gap)
            gap = (gap * 0.85).toLong().coerceAtLeast(40)
        }
    }
    Box(
        modifier
            .size(size)
            .background(if (pressed) c.hover else Color.Transparent, CircleShape)
            .border(1.dp, c.lineStrong, CircleShape)
            .clickable(interaction, indication = null, role = Role.Button) {
                // A hold already stepped while repeating; its release shouldn't add one more.
                if (!repeated) step()
                repeated = false
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = monoStyle(c.text, 16.sp, bold = true))
    }
}

/** Scrolling tab page: status-bar inset, 16dp gutter, 640dp max width. */
@Composable
fun TabPage(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            // Shrink the viewport above the keyboard, so focused fields scroll into view.
            .imePadding()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) { content() }
    }
}

/** Day-of-week letter chips; active days carry the accent. */
@Composable
fun DayChip(label: String, active: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val c = Pw.colors
    val base = modifier
        .size(34.dp)
        .background(if (active) c.accentSoft else Color.Transparent, CircleShape)
        .border(1.dp, if (active) c.accent else c.line, CircleShape)
    Box(
        if (onClick != null) base.clickable(role = Role.Checkbox, onClick = onClick) else base,
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label.uppercase(), style = monoStyle(if (active) c.text else c.textMute, 11.sp, bold = true, tracking = 0.em))
    }
}

@Composable
fun DayRow(content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}
