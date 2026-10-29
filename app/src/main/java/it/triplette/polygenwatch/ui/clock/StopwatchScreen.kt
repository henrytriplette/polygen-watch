package it.triplette.polygenwatch.ui.clock

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.triplette.polygenwatch.clock.StopwatchFormat
import it.triplette.polygenwatch.clock.StopwatchState
import it.triplette.polygenwatch.ui.components.AccentRule
import it.triplette.polygenwatch.ui.components.Caption
import it.triplette.polygenwatch.ui.components.DotTime
import it.triplette.polygenwatch.ui.components.Hairline
import it.triplette.polygenwatch.ui.components.Kicker
import it.triplette.polygenwatch.ui.components.PillButton
import it.triplette.polygenwatch.ui.components.SectionHeader
import it.triplette.polygenwatch.ui.components.TabPage
import it.triplette.polygenwatch.ui.components.Tag
import it.triplette.polygenwatch.ui.components.Wordmark
import it.triplette.polygenwatch.ui.components.monoStyle
import it.triplette.polygenwatch.ui.theme.Pw
import androidx.compose.runtime.withFrameMillis
import java.util.Locale

@Composable
fun StopwatchScreen(
    state: StopwatchState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
) {
    val c = Pw.colors
    val elapsed by produceState(state.elapsed(SystemClock.elapsedRealtime()), state) {
        while (true) {
            value = state.elapsed(SystemClock.elapsedRealtime())
            if (!state.running) break
            withFrameMillis { }
        }
    }

    TabPage {
        Wordmark("POLYGEN", "WATCH", size = 18.sp)
        Spacer(Modifier.height(24.dp))
        SectionHeader("04", "Stopwatch", note = if (state.running) "running" else if (state.idle) "ready" else "paused")
        Spacer(Modifier.height(28.dp))

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            DotTime(StopwatchFormat.format(elapsed), 52.sp, color = if (state.running || state.idle) c.text else c.textDim)
            Spacer(Modifier.height(6.dp))
            Kicker(if (state.laps.isEmpty()) "min · sec · 1/100" else "lap ${state.laps.size + 1}")
        }
        Spacer(Modifier.height(24.dp))
        AccentRule()
        Spacer(Modifier.height(18.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.running) {
                PillButton("Pause", onPause, primary = true, key = "Ⅱ")
                PillButton("Lap", onLap, key = "L")
            } else {
                PillButton(if (state.idle) "Start" else "Resume", onStart, primary = true, key = "▶")
                if (!state.idle) PillButton("Reset", onReset, key = "R")
            }
        }

        Spacer(Modifier.height(28.dp))
        if (state.laps.isNotEmpty()) Laps(state.laps)
        else Caption("Laps appear here.", color = c.textGhost)
    }
}

@Composable
private fun Laps(splits: List<Long>) {
    val c = Pw.colors
    val durations = StopwatchFormat.lapDurations(splits)
    val best = if (durations.size > 1) durations.min() else null
    val worst = if (durations.size > 1) durations.max() else null

    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Kicker("Lap", Modifier.width(64.dp))
        Kicker("Time", Modifier.weight(1f))
        Kicker("Total")
    }
    Hairline()
    durations.indices.reversed().forEach { i ->
        val d = durations[i]
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("%02d".format(Locale.ROOT, i + 1), Modifier.width(64.dp), style = monoStyle(c.textMute, 12.sp, bold = true))
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                BasicText(StopwatchFormat.format(d), style = monoStyle(c.text, 14.sp, bold = true))
                when (d) {
                    best -> { Spacer(Modifier.width(8.dp)); Tag("Best") }
                    worst -> { Spacer(Modifier.width(8.dp)); Tag("Slow", accent = false) }
                }
            }
            BasicText(StopwatchFormat.format(splits[i]), style = monoStyle(c.textDim, 12.sp))
        }
        Hairline()
    }
}
