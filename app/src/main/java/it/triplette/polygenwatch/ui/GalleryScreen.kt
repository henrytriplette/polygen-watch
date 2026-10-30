package it.triplette.polygenwatch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.em
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.triplette.polygenwatch.R
import androidx.compose.ui.platform.LocalContext
import it.triplette.polygenwatch.settings.AppSettings
import it.triplette.polygenwatch.settings.NightMode
import it.triplette.polygenwatch.settings.TempUnit
import it.triplette.polygenwatch.standby.StandbyFaces
import it.triplette.polygenwatch.settings.DigitMode
import it.triplette.polygenwatch.settings.HourFormat
import it.triplette.polygenwatch.settings.ThemeMode
import it.triplette.polygenwatch.settings.WidgetConfig
import it.triplette.polygenwatch.ui.components.AccentRule
import it.triplette.polygenwatch.ui.components.Caption
import it.triplette.polygenwatch.ui.components.Kicker
import it.triplette.polygenwatch.ui.components.Panel
import it.triplette.polygenwatch.ui.components.PillButton
import it.triplette.polygenwatch.ui.components.SectionHeader
import it.triplette.polygenwatch.ui.components.Segmented
import it.triplette.polygenwatch.ui.components.SettingRow
import it.triplette.polygenwatch.ui.components.Tag
import it.triplette.polygenwatch.ui.components.Wordmark
import it.triplette.polygenwatch.ui.components.dotGrid
import it.triplette.polygenwatch.ui.components.monoStyle
import it.triplette.polygenwatch.ui.components.sansStyle
import it.triplette.polygenwatch.ui.theme.Pw
import it.triplette.polygenwatch.ui.theme.PwShapes
import it.triplette.polygenwatch.widget.ClockFace
import it.triplette.polygenwatch.widget.LiveData
import java.util.Locale

data class GalleryState(
    val settings: AppSettings,
    val calendarGranted: Boolean,
    val weatherGranted: Boolean,
    val pinSupported: Boolean,
    val installed: Map<ClockFace, Int>,
    val live: LiveData?,
    val notice: String?,
)

@Composable
fun GalleryScreen(
    state: GalleryState,
    onSettings: (AppSettings) -> Unit,
    onGrantCalendar: () -> Unit,
    onGrantWeather: () -> Unit,
    onPin: (ClockFace) -> Unit,
    onStartStandby: () -> Unit,
    onOpenScreensaver: () -> Unit,
) {
    val c = Pw.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .dotGrid(c.dot)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            Wordmark("POLYGEN", "WATCH", tag = "Widgets")
            Spacer(Modifier.height(14.dp))
            Caption("Clock faces for the home screen, after Nothing OS 5.0. Add one below or from your launcher's widget picker; long-press a placed widget to reconfigure it.")
            if (state.notice != null) {
                Spacer(Modifier.height(12.dp))
                BasicText(state.notice, style = monoStyle(c.accent, 11.sp))
            }

            Spacer(Modifier.height(28.dp))
            SectionHeader("01", "Faces", note = "live previews")
            Spacer(Modifier.height(12.dp))

            // Previews follow the app theme so the page reads as one surface.
            val previewConfig = WidgetConfig(theme = if (c.isDark) ThemeMode.DARK else ThemeMode.LIGHT)
            ClockFace.entries.forEachIndexed { i, face ->
                FaceCard(
                    index = i + 1,
                    face = face,
                    installed = state.installed[face] ?: 0,
                    preview = {
                        val data = if (face.live) state.live else null
                        if (face.large) WidgetPreview(face, previewConfig, state.settings, data, height = 300.dp, maxWidth = 300.dp)
                        else if (face.square) WidgetPreview(face, previewConfig, state.settings, data, height = 190.dp, maxWidth = 190.dp)
                        else WidgetPreview(face, previewConfig, state.settings, data)
                    },
                    onPin = { onPin(face) },
                )
                Spacer(Modifier.height(14.dp))
            }

            Spacer(Modifier.height(14.dp))
            SectionHeader("02", "Settings")
            Spacer(Modifier.height(4.dp))
            SettingRow("Theme", "App surface") {
                Segmented(
                    listOf(ThemeMode.SYSTEM to "Sys", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"),
                    state.settings.theme,
                    { onSettings(state.settings.copy(theme = it)) },
                )
            }
            SettingRow("Clock", "Widgets on default") {
                Segmented(
                    listOf(HourFormat.SYSTEM to "Sys", HourFormat.H12 to "12h", HourFormat.H24 to "24h"),
                    state.settings.hours,
                    { onSettings(state.settings.copy(hours = it)) },
                )
            }
            SettingRow("Digits", if (state.settings.digits == DigitMode.DRAWN) "Redrawn each minute" else "Battery-free, launcher font") {
                Segmented(
                    listOf(DigitMode.DRAWN to "Drawn", DigitMode.FONT to "Font"),
                    state.settings.digits,
                    { onSettings(state.settings.copy(digits = it)) },
                )
            }
            SettingRow("Weather", "Coarse location, read in the app") {
                if (state.weatherGranted) {
                    Tag("Granted", accent = false)
                } else {
                    PillButton("Grant", onGrantWeather, primary = true)
                }
            }
            SettingRow("Temperature", "Auto follows your region") {
                Segmented(
                    listOf(TempUnit.AUTO to "Auto", TempUnit.CELSIUS to "°C", TempUnit.FAHRENHEIT to "°F"),
                    state.settings.units,
                    { onSettings(state.settings.copy(units = it)) },
                )
            }
            SettingRow("Calendar", "Next event on Micrographics") {
                if (state.calendarGranted) {
                    Tag("Granted", accent = false)
                } else {
                    PillButton("Grant", onGrantCalendar, primary = true)
                }
            }
            if (!state.pinSupported) {
                SettingRow("Add from app", "Launcher can't pin widgets") {
                    Tag("Use picker", accent = false)
                }
            }

            Spacer(Modifier.height(28.dp))
            Standby(state.settings, onSettings, onStartStandby, onOpenScreensaver)

            Spacer(Modifier.height(28.dp))
            Licenses()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun FaceCard(
    index: Int,
    face: ClockFace,
    installed: Int,
    preview: @Composable () -> Unit,
    onPin: () -> Unit,
) {
    val c = Pw.colors
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Kicker("Face · %02d".format(Locale.ROOT, index), color = c.accent)
                Spacer(Modifier.weight(1f))
                if (installed > 0) Kicker("$installed placed")
            }
            Spacer(Modifier.height(6.dp))
            BasicText(stringResource(face.title), style = sansStyle(c.text, 20.sp, bold = true))
            Spacer(Modifier.height(4.dp))
            Caption(stringResource(face.description))
            Spacer(Modifier.height(14.dp))
            preview()
            Spacer(Modifier.height(14.dp))
            AccentRule()
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Add to home", onPin, primary = true, key = "+")
                Kicker(
                    when {
                        face.large -> "4×4 · resizable"
                        face.square -> "2×2 · resizable"
                        else -> "4×2 · resizable"
                    },
                )
            }
        }
    }
}

/** Stand-by: which face, the night look, the wind-down reminder, and the ways in. */
@Composable
private fun Standby(
    settings: AppSettings,
    onSettings: (AppSettings) -> Unit,
    onStart: () -> Unit,
    onScreensaver: () -> Unit,
) {
    val c = Pw.colors
    SectionHeader("03", "Stand-by", note = "bedside clock")
    Spacer(Modifier.height(10.dp))
    Caption("A full-screen face for the nightstand. Starts from here, the launcher icon's long-press menu, or as the screen saver while charging.")
    Spacer(Modifier.height(14.dp))
    Kicker("Face")
    Spacer(Modifier.height(8.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        StandbyFaces.choices.forEach { face ->
            val on = face.name == settings.standbyFace
            BasicText(
                stringResource(face.title).uppercase(),
                Modifier
                    .clip(PwShapes.Small)
                    .background(if (on) c.accentSoft else Color.Transparent)
                    .border(1.dp, if (on) c.accent else c.line, PwShapes.Small)
                    .clickable(role = Role.RadioButton) { onSettings(settings.copy(standbyFace = face.name)) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                style = monoStyle(if (on) c.text else c.textDim, 10.sp, bold = true, tracking = 0.12.em),
                maxLines = 1,
            )
        }
    }
    Spacer(Modifier.height(4.dp))
    SettingRow("Night", "Dim red · auto 22–07 or in the dark") {
        Segmented(
            listOf(NightMode.OFF to "Off", NightMode.AUTO to "Auto", NightMode.ALWAYS to "On"),
            settings.night,
            { onSettings(settings.copy(night = it)) },
        )
    }
    SettingRow("Wind-down", "Sleep goal before next alarm") {
        Segmented(
            listOf(0 to "Off", 420 to "7h", 480 to "8h", 540 to "9h"),
            settings.sleepGoalMinutes,
            { onSettings(settings.copy(sleepGoalMinutes = it)) },
        )
    }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PillButton("Start stand-by", onStart, primary = true, key = "▶")
        PillButton("Screen saver", onScreensaver)
    }
}

@Composable
private fun Licenses() {
    val c = Pw.colors
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    SectionHeader("04", "Credits")
    Spacer(Modifier.height(10.dp))
    Caption("Style: triplet·design (antigrav-style). Type: Doto, Space Mono and Space Grotesk, all SIL Open Font License 1.1. Not affiliated with Nothing.")
    Spacer(Modifier.height(12.dp))
    PillButton(if (open) "Hide licenses" else "Font licenses", { open = !open })
    if (open) {
        Spacer(Modifier.height(12.dp))
        val text = remember { context.resources.openRawResource(R.raw.licenses).bufferedReader().use { it.readText() } }
        BasicText(text, style = monoStyle(c.textMute, 10.sp).copy(lineHeight = 15.sp))
    }
}
