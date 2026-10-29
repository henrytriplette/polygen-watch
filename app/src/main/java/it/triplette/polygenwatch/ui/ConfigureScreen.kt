package it.triplette.polygenwatch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.triplette.polygenwatch.settings.AppSettings
import it.triplette.polygenwatch.settings.ThemeMode
import it.triplette.polygenwatch.settings.WidgetConfig
import it.triplette.polygenwatch.settings.WidgetHours
import it.triplette.polygenwatch.ui.components.Caption
import it.triplette.polygenwatch.ui.components.PillButton
import it.triplette.polygenwatch.ui.components.SectionHeader
import it.triplette.polygenwatch.ui.components.Segmented
import it.triplette.polygenwatch.ui.components.SettingRow
import it.triplette.polygenwatch.ui.components.Wordmark
import it.triplette.polygenwatch.ui.components.brackets
import it.triplette.polygenwatch.ui.components.dotGrid
import it.triplette.polygenwatch.ui.components.sansStyle
import it.triplette.polygenwatch.ui.theme.Pw
import it.triplette.polygenwatch.widget.ClockFace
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
            SettingRow("Accent", "Colon, mark and live event") {
                Segmented(
                    listOf(true to "Red", false to "Ink"),
                    config.accent,
                    { onChange(config.copy(accent = it)) },
                )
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
