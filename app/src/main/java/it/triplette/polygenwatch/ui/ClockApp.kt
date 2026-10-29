package it.triplette.polygenwatch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import it.triplette.polygenwatch.ui.components.Hairline
import it.triplette.polygenwatch.ui.components.dotGrid
import it.triplette.polygenwatch.ui.components.monoStyle
import it.triplette.polygenwatch.ui.theme.Pw

enum class Tab(val label: String) {
    ALARM("Alarm"),
    WORLD("World"),
    TIMER("Timer"),
    STOPWATCH("Watch"),
    FACES("Faces"),
}

/** Dot-grid ground, the current tab, and a hairline-topped tab bar with a red marker. */
@Composable
fun ClockApp(tab: Tab, onTab: (Tab) -> Unit, content: @Composable (Tab) -> Unit) {
    val c = Pw.colors
    Column(Modifier.fillMaxSize().background(c.bg).dotGrid(c.dot)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            content(tab)
            // Ground behind the status bar, so scrolled content doesn't run under the clock and icons.
            Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(c.bg))
        }
        Hairline()
        Row(
            Modifier
                .fillMaxWidth()
                .background(c.bg)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 8.dp),
        ) {
            Tab.entries.forEach { t ->
                val on = t == tab
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(role = Role.Tab) { onTab(t) }
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(6.dp).background(if (on) c.accent else c.line))
                    Spacer(Modifier.height(7.dp))
                    BasicText(
                        t.label.uppercase(),
                        style = monoStyle(if (on) c.text else c.textMute, 10.sp, bold = true, tracking = 0.14.em),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
