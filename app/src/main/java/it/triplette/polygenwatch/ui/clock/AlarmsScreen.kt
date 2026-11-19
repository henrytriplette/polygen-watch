package it.triplette.polygenwatch.ui.clock

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.triplette.polygenwatch.clock.Alarm
import it.triplette.polygenwatch.clock.AlarmMath
import it.triplette.polygenwatch.clock.Challenge
import it.triplette.polygenwatch.ui.components.AccentRule
import it.triplette.polygenwatch.ui.components.Caption
import it.triplette.polygenwatch.ui.components.DayChip
import it.triplette.polygenwatch.ui.components.DayRow
import it.triplette.polygenwatch.ui.components.DotTime
import it.triplette.polygenwatch.ui.components.Hairline
import it.triplette.polygenwatch.ui.components.Kicker
import it.triplette.polygenwatch.ui.components.Panel
import it.triplette.polygenwatch.ui.components.PillButton
import it.triplette.polygenwatch.ui.components.RepeatButton
import it.triplette.polygenwatch.ui.components.SectionHeader
import it.triplette.polygenwatch.ui.components.Segmented
import it.triplette.polygenwatch.ui.components.SettingRow
import it.triplette.polygenwatch.ui.components.TabPage
import it.triplette.polygenwatch.ui.components.Toggle
import it.triplette.polygenwatch.ui.components.Wordmark
import it.triplette.polygenwatch.ui.components.monoStyle
import it.triplette.polygenwatch.ui.components.rememberNow
import it.triplette.polygenwatch.ui.components.sansStyle
import it.triplette.polygenwatch.ui.theme.Pw
import it.triplette.polygenwatch.ui.theme.PwShapes
import java.time.Instant
import java.time.ZoneId

data class AlarmPermissions(
    val notifications: Boolean,
    val fullScreen: Boolean,
    /** Xiaomi/HyperOS: its own lock-screen and pop-up permissions still need a visit. */
    val xiaomiSetup: Boolean = false,
)

@Composable
fun AlarmsScreen(
    alarms: List<Alarm>,
    snoozes: Map<Int, Long>,
    startNew: Boolean,
    onStartNewHandled: () -> Unit,
    is24: Boolean,
    permissions: AlarmPermissions,
    newId: () -> Int,
    soundName: (String?) -> String,
    onPickSound: (current: String?, done: (String?) -> Unit) -> Unit,
    onGrantNotifications: () -> Unit,
    onGrantFullScreen: () -> Unit,
    onOpenXiaomiPermissions: () -> Unit,
    onSave: (Alarm) -> Unit,
    onDelete: (Int) -> Unit,
) {
    var editing by remember { mutableStateOf<Alarm?>(null) }
    var isNew by remember { mutableStateOf(false) }
    val now by rememberNow(30_000)

    LaunchedEffect(startNew) {
        if (!startNew) return@LaunchedEffect
        isNew = true
        editing = Alarm(id = newId(), hour = 7, minute = 0)
        onStartNewHandled()
    }

    editing?.let { alarm ->
        AlarmEditor(
            alarm = alarm,
            isNew = isNew,
            is24 = is24,
            now = now,
            soundName = soundName,
            onChange = { editing = it },
            onPickSound = { onPickSound(alarm.sound) { uri -> editing = editing?.copy(sound = uri) } },
            onSave = { onSave(it.copy(enabled = true, skipped = null)); editing = null },
            onDelete = { onDelete(alarm.id); editing = null },
            onCancel = { editing = null },
        )
        return
    }

    val c = Pw.colors
    TabPage {
        Wordmark("POLYGEN", "WATCH", size = 18.sp)
        Spacer(Modifier.height(24.dp))
        val next = (alarms.filter { it.enabled }.map { AlarmMath.nextTrigger(it, now, ZoneId.systemDefault()) } + snoozes.values)
            .filter { it > now }.minOrNull()
        SectionHeader("01", "Alarms", note = next?.let { "next in ${AlarmMath.countdown(it, now)}" } ?: "none set")
        Spacer(Modifier.height(12.dp))

        if (!permissions.notifications) {
            Warning("Notifications are off", "Alarms still sound, but the ring screen can't appear.", "Allow", onGrantNotifications)
        } else if (!permissions.fullScreen) {
            Warning("Full-screen alarms are off", "Alarms only show as a notification.", "Open", onGrantFullScreen)
        } else if (permissions.xiaomiSetup) {
            Warning(
                "One more step on HyperOS",
                "Turn on Autostart and set Battery saver to \"No restrictions\", or widgets can stop ticking. In Other permissions, allow \"Show on lock screen\" and \"Display pop-up windows while running in the background\", or alarms only ring as a notification.",
                "Open",
                onOpenXiaomiPermissions,
            )
        }

        if (alarms.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Caption("No alarms yet.", color = c.textGhost)
        }
        alarms.forEach { alarm ->
            AlarmRow(
                alarm = alarm,
                snoozedUntil = snoozes[alarm.id]?.takeIf { it > now },
                is24 = is24,
                now = now,
                onToggle = { onSave(alarm.copy(enabled = it)) },
                onSkip = { skip -> onSave(alarm.copy(skipped = skip)) },
                onClick = { isNew = false; editing = alarm },
            )
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(10.dp))
        PillButton(
            "New alarm",
            {
                isNew = true
                editing = Alarm(id = newId(), hour = 7, minute = 0)
            },
            primary = true,
            key = "+",
        )
    }
}

@Composable
private fun Warning(title: String, caption: String, action: String, onClick: () -> Unit) {
    val c = Pw.colors
    Row(
        Modifier
            .fillMaxWidth()
            .border(1.dp, c.accent, PwShapes.Card)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Kicker(title, color = c.accent)
            Spacer(Modifier.height(4.dp))
            Caption(caption)
        }
        Spacer(Modifier.width(12.dp))
        PillButton(action, onClick, primary = true)
    }
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun AlarmRow(
    alarm: Alarm,
    snoozedUntil: Long?,
    is24: Boolean,
    now: Long,
    onToggle: (Boolean) -> Unit,
    onSkip: (Long?) -> Unit,
    onClick: () -> Unit,
) {
    val c = Pw.colors
    val (time, suffix) = TimeText.hm(alarm.hour, alarm.minute, is24)
    val on = alarm.enabled || snoozedUntil != null
    val ink = if (on) c.text else c.textGhost
    Panel(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    DotTime(time, 40.sp, color = ink, separatorColor = if (on) c.accent else c.textGhost)
                    if (suffix != null) {
                        Spacer(Modifier.width(8.dp))
                        Kicker(suffix, Modifier.padding(bottom = 10.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                val status = when {
                    snoozedUntil != null -> {
                        val (at, atSuffix) = TimeText.hm(Instant.ofEpochMilli(snoozedUntil).atZone(ZoneId.systemDefault()), is24)
                        "SNOOZED · UNTIL $at${atSuffix?.let { " $it" }.orEmpty()}"
                    }
                    alarm.enabled ->
                        "${TimeText.days(alarm.days)} · IN ${AlarmMath.countdown(AlarmMath.nextTrigger(alarm, now, ZoneId.systemDefault()), now)}"
                    else -> "${TimeText.days(alarm.days)} · OFF"
                }
                Kicker(
                    status,
                    color = when {
                        snoozedUntil != null -> c.accent
                        alarm.enabled -> c.textDim
                        else -> c.textGhost
                    },
                )
                if (alarm.label.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    BasicText(alarm.label, style = sansStyle(ink, 14.sp), maxLines = 1)
                }
                if (alarm.repeating && alarm.enabled && snoozedUntil == null) {
                    SkipLine(alarm, is24, now, onSkip)
                }
            }
            Toggle(on, onToggle)
        }
    }
}

/** "Skip Fri 07:00" for the next occurrence, or "Skipping … · Undo" once one is skipped. */
@Composable
private fun SkipLine(alarm: Alarm, is24: Boolean, now: Long, onSkip: (Long?) -> Unit) {
    val c = Pw.colors
    val zone = ZoneId.systemDefault()
    val skipping = alarm.skipped?.takeIf { it > now }
    val target = skipping ?: AlarmMath.nextOccurrence(alarm, now, zone)
    val at = Instant.ofEpochMilli(target).atZone(zone)
    val (time, suffix) = TimeText.hm(at, is24)
    val day = TimeText.dayShort(at.dayOfWeek)
    val occurrence = "$day $time${suffix?.let { " $it" }.orEmpty()}"
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (skipping != null) {
            Kicker("Skipping $occurrence", color = c.accent, size = 9.sp)
            Spacer(Modifier.width(10.dp))
        }
        BasicText(
            if (skipping != null) "UNDO" else "SKIP $occurrence",
            Modifier
                .border(1.dp, c.line, PwShapes.Small)
                .clickable { onSkip(if (skipping != null) null else target) }
                .padding(horizontal = 8.dp, vertical = 5.dp),
            style = monoStyle(c.textDim, 9.sp, bold = true),
        )
    }
}

@Composable
private fun AlarmEditor(
    alarm: Alarm,
    isNew: Boolean,
    is24: Boolean,
    now: Long,
    soundName: (String?) -> String,
    onChange: (Alarm) -> Unit,
    onPickSound: () -> Unit,
    onSave: (Alarm) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    val c = Pw.colors
    TabPage {
        Wordmark("POLYGEN", "WATCH", size = 18.sp)
        Spacer(Modifier.height(24.dp))
        SectionHeader("01", if (isNew) "New alarm" else "Edit alarm")
        Spacer(Modifier.height(18.dp))

        val (time, suffix) = TimeText.hm(alarm.hour, alarm.minute, is24)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RepeatButton("+", { onChange(alarm.copy(hour = (alarm.hour + 1) % 24)) })
                    Spacer(Modifier.height(4.dp))
                    Kicker("Hour", size = 9.sp)
                    Spacer(Modifier.height(4.dp))
                    RepeatButton("−", { onChange(alarm.copy(hour = (alarm.hour + 23) % 24)) })
                }
                DotTime(time, 64.sp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RepeatButton("+", { onChange(alarm.copy(minute = (alarm.minute + 1) % 60)) })
                    Spacer(Modifier.height(4.dp))
                    Kicker("Min", size = 9.sp)
                    Spacer(Modifier.height(4.dp))
                    RepeatButton("−", { onChange(alarm.copy(minute = (alarm.minute + 59) % 60)) })
                }
            }
            if (suffix != null) {
                Spacer(Modifier.height(10.dp))
                Segmented(
                    listOf("AM" to "AM", "PM" to "PM"),
                    suffix,
                    { pick -> if (pick != suffix) onChange(alarm.copy(hour = (alarm.hour + 12) % 24)) },
                )
            }
            Spacer(Modifier.height(12.dp))
            val at = AlarmMath.nextTrigger(alarm, now, ZoneId.systemDefault())
            Kicker("Rings in ${AlarmMath.countdown(at, now)}", color = c.accent)
        }

        Spacer(Modifier.height(20.dp))
        AccentRule()
        Spacer(Modifier.height(16.dp))

        Kicker("Repeat")
        Spacer(Modifier.height(10.dp))
        DayRow {
            TimeText.week().forEach { day ->
                val on = day in alarm.days
                DayChip(TimeText.dayLetter(day), on, {
                    onChange(alarm.copy(days = if (on) alarm.days - day else alarm.days + day))
                })
            }
        }
        Spacer(Modifier.height(8.dp))
        Kicker(TimeText.days(alarm.days), size = 9.sp, color = c.textDim)

        Spacer(Modifier.height(20.dp))
        Kicker("Label")
        Spacer(Modifier.height(8.dp))
        BasicTextField(
            value = alarm.label,
            onValueChange = { onChange(alarm.copy(label = it.take(40))) },
            singleLine = true,
            textStyle = sansStyle(c.text, 16.sp),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            decorationBox = { field ->
                Column {
                    if (alarm.label.isEmpty()) BasicText("Wake up", style = sansStyle(c.textGhost, 16.sp))
                    field()
                }
            },
        )
        Hairline()

        SettingRow("Vibrate", "With the sound") {
            Toggle(alarm.vibrate, { onChange(alarm.copy(vibrate = it)) })
        }
        SettingRow("Sound", soundName(alarm.sound)) {
            PillButton("Change", onPickSound)
        }
        SettingRow("Snooze", "Minutes per snooze") {
            Segmented(
                listOf(5 to "5", 10 to "10", 15 to "15", 20 to "20"),
                alarm.snoozeMinutes,
                { onChange(alarm.copy(snoozeMinutes = it)) },
            )
        }
        SettingRow("To dismiss", "For heavy sleepers") {
            Segmented(
                listOf(Challenge.NONE to "Tap", Challenge.MATH to "Math", Challenge.SHAKE to "Shake"),
                alarm.challenge,
                { onChange(alarm.copy(challenge = it)) },
            )
        }

        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton("Save", { onSave(alarm) }, primary = true, key = "↵")
            PillButton("Cancel", onCancel)
            if (!isNew) {
                Spacer(Modifier.weight(1f))
                BasicText(
                    "DELETE",
                    Modifier.clickable(onClick = onDelete).padding(8.dp),
                    style = monoStyle(c.accent, 11.sp, bold = true),
                )
            }
        }
    }
}
