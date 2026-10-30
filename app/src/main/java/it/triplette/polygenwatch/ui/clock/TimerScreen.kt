package it.triplette.polygenwatch.ui.clock

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.triplette.polygenwatch.clock.TimerState
import it.triplette.polygenwatch.clock.Timers
import it.triplette.polygenwatch.clock.formatTimer
import it.triplette.polygenwatch.ui.components.AccentRule
import it.triplette.polygenwatch.ui.components.DotTime
import it.triplette.polygenwatch.ui.components.Hairline
import it.triplette.polygenwatch.ui.components.Kicker
import it.triplette.polygenwatch.ui.components.Panel
import it.triplette.polygenwatch.ui.components.PillButton
import it.triplette.polygenwatch.ui.components.SectionHeader
import it.triplette.polygenwatch.ui.components.TabPage
import it.triplette.polygenwatch.ui.components.Wordmark
import it.triplette.polygenwatch.ui.components.monoStyle
import it.triplette.polygenwatch.ui.components.sansStyle
import it.triplette.polygenwatch.ui.theme.Pw
import it.triplette.polygenwatch.ui.theme.PwShapes
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TimerScreen(
    state: Timers,
    onStart: (duration: Long, label: String) -> Unit,
    onPause: (Int) -> Unit,
    onResume: (Int) -> Unit,
    onCancel: (Int) -> Unit,
    onAddMinute: (Int) -> Unit,
    onAddPreset: (Long) -> Unit,
    onRemovePreset: (Long) -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val timers = state.timers
    TabPage {
        Wordmark("POLYGEN", "WATCH", size = 18.sp)
        Spacer(Modifier.height(24.dp))
        val running = timers.count { it.running }
        SectionHeader("03", "Timer", note = when {
            timers.isEmpty() || adding -> "set a duration"
            running == timers.size -> "$running running"
            else -> "$running running · ${timers.size - running} paused"
        })
        Spacer(Modifier.height(20.dp))
        when {
            timers.isEmpty() || adding -> Entry(
                presets = state.presets,
                lastDuration = state.lastDuration,
                onStart = { duration, label -> onStart(duration, label); adding = false },
                onAddPreset = onAddPreset,
                onRemovePreset = onRemovePreset,
                onBack = if (timers.isNotEmpty()) ({ adding = false }) else null,
            )

            timers.size == 1 -> {
                val t = timers.single()
                Running(t, { onPause(t.id) }, { onResume(t.id) }, { onCancel(t.id) }, { onAddMinute(t.id) })
                Spacer(Modifier.height(18.dp))
                PillButton("New timer", { adding = true }, key = "+")
            }

            else -> {
                timers.sortedBy { it.id }.forEach { t ->
                    TimerCard(t, { onPause(t.id) }, { onResume(t.id) }, { onCancel(t.id) }, { onAddMinute(t.id) })
                    Spacer(Modifier.height(10.dp))
                }
                Spacer(Modifier.height(8.dp))
                PillButton("New timer", { adding = true }, primary = true, key = "+")
            }
        }
    }
}

/** "5M", "1H", "1H30M". */
private fun presetLabel(ms: Long): String {
    val minutes = ms / 60_000
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0L -> "${m}M"
        m == 0L -> "${h}H"
        else -> "${h}H${m}M"
    }
}

/**
 * Keypad entry, digits shift in from the right like a microwave: 1 → 00:00:01, 15 → 00:00:15.
 * Presets start straight away; long-press one to remove it, or save the current entry as one.
 */
@Composable
private fun Entry(
    presets: List<Long>,
    lastDuration: Long,
    onStart: (Long, String) -> Unit,
    onAddPreset: (Long) -> Unit,
    onRemovePreset: (Long) -> Unit,
    onBack: (() -> Unit)?,
) {
    val c = Pw.colors
    var digits by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }
    val padded = digits.padStart(6, '0')
    val h = padded.substring(0, 2).toInt()
    val m = padded.substring(2, 4).toInt()
    val s = padded.substring(4, 6).toInt()
    val total = (h * 3600L + m * 60L + s) * 1000

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        DotTime(
            "${padded.substring(0, 2)}:${padded.substring(2, 4)}:${padded.substring(4, 6)}",
            48.sp,
            color = if (digits.isEmpty()) c.textGhost else c.text,
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(70.dp)) {
            listOf("H", "M", "S").forEach { Kicker(it, size = 9.sp) }
        }
        Spacer(Modifier.height(14.dp))
        BasicTextField(
            value = label,
            onValueChange = { label = it.take(30) },
            singleLine = true,
            textStyle = sansStyle(c.text, 15.sp).copy(textAlign = TextAlign.Center),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth().padding(vertical = 6.dp),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.Center) {
                    if (label.isEmpty()) BasicText("Label (optional)", style = sansStyle(c.textGhost, 15.sp))
                    field()
                }
            },
        )
        Hairline(Modifier.widthIn(max = 300.dp))
        Spacer(Modifier.height(16.dp))

        Column(Modifier.widthIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", "⌫")).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { key ->
                        Key(key, Modifier.weight(1f)) {
                            digits = when (key) {
                                "⌫" -> digits.dropLast(1)
                                else -> (digits + key).trimStart('0').take(6)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            presets.forEach { preset ->
                BasicText(
                    presetLabel(preset),
                    Modifier
                        .border(1.dp, c.line, PwShapes.Small)
                        .combinedClickable(onLongClick = { onRemovePreset(preset) }) { onStart(preset, label); label = "" }
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    style = monoStyle(c.textDim, 10.sp, bold = true),
                )
            }
            if (total >= 60_000 && total % 60_000 == 0L && total !in presets) {
                BasicText(
                    "+ SAVE ${presetLabel(total)}",
                    Modifier
                        .border(1.dp, c.accent, PwShapes.Small)
                        .clickable { onAddPreset(total) }
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    style = monoStyle(c.accent, 10.sp, bold = true),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Kicker("Long-press a preset to remove it", size = 8.sp, color = c.textGhost)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton("Start", { onStart(total, label); digits = ""; label = "" }, primary = true, key = "▶", enabled = total > 0)
            if (digits.isEmpty() && lastDuration > 0 && onBack == null) {
                PillButton("Again ${formatTimer(lastDuration)}", { onStart(lastDuration, label); label = "" })
            }
            if (onBack != null) PillButton("Back", onBack)
        }
    }
}

/** Compact row for one of several timers. */
@Composable
private fun TimerCard(
    timer: TimerState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onAddMinute: () -> Unit,
) {
    val c = Pw.colors
    val left by produceState(timer.remainingAt(SystemClock.elapsedRealtime()), timer) {
        while (true) {
            value = timer.remainingAt(SystemClock.elapsedRealtime())
            if (!timer.running) break
            delay(200)
        }
    }
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Kicker(timer.label.ifBlank { "Timer ${timer.id}" }, color = if (timer.running) c.accent else c.textDim)
                Spacer(Modifier.weight(1f))
                Kicker("of ${formatTimer(timer.duration)}")
            }
            Spacer(Modifier.height(6.dp))
            DotTime(formatTimer(left), 36.sp, color = if (timer.running) c.text else c.textDim)
            Spacer(Modifier.height(8.dp))
            // Remaining time as a hairline bar with the red head.
            val fraction = if (timer.duration > 0) (left.toFloat() / timer.duration).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().height(2.dp).background(c.line)) {
                Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(if (timer.running) c.accent else c.textGhost))
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (timer.running) PillButton("Pause", onPause, primary = true)
                else PillButton("Resume", onResume, primary = true)
                PillButton("+1 min", onAddMinute)
                PillButton("Cancel", onCancel)
            }
        }
    }
}

@Composable
private fun Key(label: String, modifier: Modifier, onClick: () -> Unit) {
    val c = Pw.colors
    Box(
        modifier
            .aspectRatio(1.6f)
            .border(1.dp, c.line, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = monoStyle(c.text, 20.sp, bold = true))
    }
}

@Composable
private fun Running(
    state: TimerState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onAddMinute: () -> Unit,
) {
    val c = Pw.colors
    val left by produceState(state.remainingAt(SystemClock.elapsedRealtime()), state) {
        while (true) {
            value = state.remainingAt(SystemClock.elapsedRealtime())
            if (!state.running) break
            delay(100)
        }
    }
    val fraction = if (state.duration > 0) left.toFloat() / state.duration else 0f

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().widthIn(max = 320.dp).aspectRatio(1f), contentAlignment = Alignment.Center) {
            DotRing(fraction)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                DotTime(formatTimer(left), 44.sp, color = if (state.running) c.text else c.textDim)
                Spacer(Modifier.height(6.dp))
                Kicker(listOfNotNull(state.label.ifBlank { null }, "of ${formatTimer(state.duration)}").joinToString(" · "))
            }
        }
        Spacer(Modifier.height(20.dp))
        AccentRule()
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.running) PillButton("Pause", onPause, primary = true, key = "Ⅱ")
            else PillButton("Resume", onResume, primary = true, key = "▶")
            PillButton("+1 min", onAddMinute)
            PillButton("Cancel", onCancel)
        }
    }
}

/** 60 dots around a ring: lit for time left, the leading dot red. */
@Composable
private fun DotRing(fraction: Float) {
    val c = Pw.colors
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
        val count = 60
        val lit = (fraction * count).toInt().coerceIn(0, count)
        val radius = size.minDimension / 2 * 0.9f
        val dot = size.minDimension * 0.012f
        for (i in 0 until count) {
            val angle = -PI / 2 + 2 * PI * i / count
            val center = Offset(
                (size.width / 2 + radius * cos(angle)).toFloat(),
                (size.height / 2 + radius * sin(angle)).toFloat(),
            )
            val color = when {
                i == lit - 1 -> c.accent
                i < lit -> c.text
                else -> c.textGhost
            }
            drawCircle(color, if (i % 5 == 0) dot * 1.4f else dot, center)
        }
    }
}
