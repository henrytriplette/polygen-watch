package it.triplette.polygenwatch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.triplette.polygenwatch.clock.City
import it.triplette.polygenwatch.clock.WorldClocks
import it.triplette.polygenwatch.settings.AccentMode
import it.triplette.polygenwatch.settings.AppSettings
import it.triplette.polygenwatch.settings.InfoSlot
import it.triplette.polygenwatch.settings.ThemeMode
import it.triplette.polygenwatch.settings.WidgetConfig
import it.triplette.polygenwatch.settings.WidgetHours
import it.triplette.polygenwatch.ui.components.Caption
import it.triplette.polygenwatch.ui.components.Hairline
import it.triplette.polygenwatch.ui.components.Kicker
import it.triplette.polygenwatch.ui.components.PillButton
import it.triplette.polygenwatch.ui.components.SectionHeader
import it.triplette.polygenwatch.ui.components.Segmented
import it.triplette.polygenwatch.ui.components.SettingRow
import it.triplette.polygenwatch.ui.components.Toggle
import it.triplette.polygenwatch.ui.components.Wordmark
import it.triplette.polygenwatch.ui.components.brackets
import it.triplette.polygenwatch.ui.components.dotGrid
import it.triplette.polygenwatch.ui.components.sansStyle
import it.triplette.polygenwatch.ui.theme.Pw
import it.triplette.polygenwatch.widget.ClockFace
import it.triplette.polygenwatch.widget.HyperOs
import it.triplette.polygenwatch.widget.LiveData

private val WALLPAPER_STAND_IN = Color(0xFF6E737B)

@Composable
fun ConfigureScreen(
    face: ClockFace,
    config: WidgetConfig,
    app: AppSettings,
    data: LiveData?,
    previewWidthDp: Float,
    previewHeightDp: Float,
    onChange: (WidgetConfig) -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit,
) {
    val c = Pw.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .dotGrid(c.dot)
            // Shrink the viewport above the keyboard, so scrolling-into-view accounts for it.
            .imePadding()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            Wordmark("POLYGEN", "WATCH", tag = "Configure", size = 18.sp)
            Spacer(Modifier.height(24.dp))
            SectionHeader("01", "Preview")
            Spacer(Modifier.height(8.dp))
            BasicText(stringResource(face.title), style = sansStyle(c.text, 20.sp, bold = true))
            Spacer(Modifier.height(14.dp))
            WidgetPreview(
                face, config, app, data,
                modifier = Modifier.brackets(c.textGhost, inset = (-6).dp),
                height = previewHeightDp.dp,
                maxWidth = previewWidthDp.dp,
                // A clear widget sits on the wallpaper; preview it on a neutral mid-grey stand-in.
                backdrop = if (config.solidBackground) null else WALLPAPER_STAND_IN,
            )

            Spacer(Modifier.height(28.dp))
            SectionHeader("02", "Widget")
            SettingRow("Theme", "Light / dark ground") {
                Segmented(
                    listOf(ThemeMode.SYSTEM to "Sys", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"),
                    config.theme,
                    { onChange(config.copy(theme = it)) },
                )
            }
            SettingRow("Background", "Panel or bare wallpaper") {
                Segmented(
                    listOf(true to "Solid", false to "Clear"),
                    config.solidBackground,
                    { onChange(config.copy(solidBackground = it)) },
                )
            }
            SettingRow("Hours", "Default follows the app") {
                Segmented(
                    listOf(WidgetHours.DEFAULT to "Def", WidgetHours.H12 to "12h", WidgetHours.H24 to "24h"),
                    config.hours,
                    { onChange(config.copy(hours = it)) },
                )
            }
            SettingRow("Accent", "Red, ink, or from the wallpaper") {
                Segmented(
                    listOf(AccentMode.RED to "Red", AccentMode.INK to "Ink", AccentMode.WALLPAPER to "Wall"),
                    config.accent,
                    { onChange(config.copy(accent = it)) },
                )
            }
            if (face.hasSeconds && !HyperOs.misplacesAnalogHands) {
                SettingRow("Seconds", "Sweeping second hand") {
                    Toggle(config.seconds, { onChange(config.copy(seconds = it)) })
                }
            }
            if (face == ClockFace.MODULAR) {
                SettingRow("Info tile", "Left tile under the time") {
                    Segmented(
                        listOf(InfoSlot.WEATHER to "Wthr", InfoSlot.ALARM to "Alarm", InfoSlot.EVENT to "Event"),
                        config.info,
                        { onChange(config.copy(info = it)) },
                    )
                }
            }
            if (face.hasSecondCity) {
                CityPicker(config.zoneId, onPick = { onChange(config.copy(zoneId = it)) })
            }

            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton("Apply", onApply, primary = true, key = "↵")
                PillButton("Cancel", onCancel)
            }
            Spacer(Modifier.height(12.dp))
            Caption("Changes apply to this widget only.", color = c.textMute)
        }
    }
}

/** Dual Time's second city: the current pick, and a search that opens on Change. */
@Composable
private fun CityPicker(zoneId: String?, onPick: (String?) -> Unit) {
    val c = Pw.colors
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    // Keep the search field in sight above the keyboard as it opens.
    val reveal = remember { BringIntoViewRequester() }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(searching, keyboard) { if (searching) reveal.bringIntoView() }
    SettingRow("Second city", zoneId?.let { City(it).name } ?: "First world-clock city") {
        PillButton(if (searching) "Close" else "Change", { searching = !searching })
    }
    if (!searching) return
    BasicTextField(
        value = query,
        onValueChange = { query = it },
        singleLine = true,
        textStyle = sansStyle(c.text, 16.sp),
        cursorBrush = SolidColor(c.accent),
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(reveal).padding(vertical = 10.dp),
        decorationBox = { field ->
            Column {
                if (query.isEmpty()) BasicText("Search a city", style = sansStyle(c.textGhost, 16.sp))
                field()
            }
        },
    )
    Hairline()
    if (zoneId != null) {
        CityRow("Use first world-clock city", null) { onPick(null); searching = false }
    }
    val results = remember(query) { WorldClocks.search(query).take(20) }
    results.forEach { city ->
        CityRow(city.name, city.region) { onPick(city.zoneId); searching = false; query = "" }
    }
}

@Composable
private fun CityRow(name: String, region: String?, onClick: () -> Unit) {
    val c = Pw.colors
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        BasicText(name, style = sansStyle(c.text, 15.sp))
        if (!region.isNullOrEmpty()) Kicker(region, size = 9.sp)
    }
    Hairline()
}
