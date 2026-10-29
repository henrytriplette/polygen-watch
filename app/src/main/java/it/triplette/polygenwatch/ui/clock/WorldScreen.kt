package it.triplette.polygenwatch.ui.clock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.triplette.polygenwatch.clock.City
import it.triplette.polygenwatch.clock.WorldClocks
import it.triplette.polygenwatch.clock.WorldMath
import it.triplette.polygenwatch.ui.components.AccentRule
import it.triplette.polygenwatch.ui.components.Caption
import it.triplette.polygenwatch.ui.components.DotTime
import it.triplette.polygenwatch.ui.components.Hairline
import it.triplette.polygenwatch.ui.components.Kicker
import it.triplette.polygenwatch.ui.components.PillButton
import it.triplette.polygenwatch.ui.components.SectionHeader
import it.triplette.polygenwatch.ui.components.TabPage
import it.triplette.polygenwatch.ui.components.Wordmark
import it.triplette.polygenwatch.ui.components.monoStyle
import it.triplette.polygenwatch.ui.components.rememberNow
import it.triplette.polygenwatch.ui.components.sansStyle
import it.triplette.polygenwatch.ui.theme.Pw
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

@Composable
fun WorldScreen(
    cities: List<City>,
    is24: Boolean,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    if (searching) {
        CitySearch(onPick = { onAdd(it); searching = false }, onCancel = { searching = false })
        return
    }

    val c = Pw.colors
    val now by rememberNow(1_000)
    val local = ZoneId.systemDefault()
    val here = Instant.ofEpochMilli(now).atZone(local)

    TabPage {
        Wordmark("POLYGEN", "WATCH", size = 18.sp)
        Spacer(Modifier.height(24.dp))
        SectionHeader("02", "World", note = City(local.id).name)
        Spacer(Modifier.height(20.dp))

        Kicker(TimeText.dateKicker(here), color = c.textDim)
        Spacer(Modifier.height(6.dp))
        val (time, suffix) = TimeText.hm(here, is24)
        Row(verticalAlignment = Alignment.Bottom) {
            DotTime(time, 64.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.padding(bottom = 14.dp)) {
                if (suffix != null) Kicker(suffix)
                BasicText("%02d".format(Locale.ROOT, here.second), style = monoStyle(c.accent, 14.sp, bold = true))
            }
        }
        Spacer(Modifier.height(18.dp))
        AccentRule()
        Spacer(Modifier.height(8.dp))

        if (cities.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Caption("No cities yet.", color = c.textGhost)
        }
        cities.forEach { city ->
            CityRow(city, now, local, is24, onRemove = { onRemove(city.zoneId) })
        }
        Spacer(Modifier.height(20.dp))
        PillButton("Add city", { searching = true }, primary = true, key = "+")
    }
}

@Composable
private fun CityRow(city: City, now: Long, local: ZoneId, is24: Boolean, onRemove: () -> Unit) {
    val c = Pw.colors
    val zone = ZoneId.of(city.zoneId)
    val there = Instant.ofEpochMilli(now).atZone(zone)
    var confirm by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { confirm = !confirm }.padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(city.name, style = sansStyle(c.text, 17.sp), maxLines = 1)
            Spacer(Modifier.height(3.dp))
            Kicker(WorldMath.describe(zone, local, now), size = 9.sp)
        }
        if (confirm) {
            PillButton("Remove", onRemove)
        } else {
            val (time, suffix) = TimeText.hm(there, is24)
            DotTime(time, 28.sp, separatorColor = c.textDim)
            if (suffix != null) {
                Spacer(Modifier.width(6.dp))
                Kicker(suffix, size = 9.sp)
            }
        }
    }
    Hairline()
}

@Composable
private fun CitySearch(onPick: (String) -> Unit, onCancel: () -> Unit) {
    val c = Pw.colors
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query) { WorldClocks.search(query).take(60) }
    TabPage {
        Wordmark("POLYGEN", "WATCH", size = 18.sp)
        Spacer(Modifier.height(24.dp))
        SectionHeader("02", "Add city")
        Spacer(Modifier.height(14.dp))
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = sansStyle(c.text, 18.sp),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            decorationBox = { field ->
                Column {
                    if (query.isEmpty()) BasicText("Search a city", style = sansStyle(c.textGhost, 18.sp))
                    field()
                }
            },
        )
        AccentRule()
        Spacer(Modifier.height(4.dp))
        results.forEach { city ->
            Column(Modifier.fillMaxWidth().clickable { onPick(city.zoneId) }.padding(vertical = 12.dp)) {
                BasicText(city.name, style = sansStyle(c.text, 15.sp))
                if (city.region.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Kicker(city.region, size = 9.sp)
                }
            }
            Hairline()
        }
        Spacer(Modifier.height(16.dp))
        PillButton("Cancel", onCancel)
    }
}
