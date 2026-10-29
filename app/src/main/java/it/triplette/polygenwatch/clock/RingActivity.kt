package it.triplette.polygenwatch.clock

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.settings.ThemeMode
import it.triplette.polygenwatch.settings.orSystem
import it.triplette.polygenwatch.settings.resolveIs24Hour
import it.triplette.polygenwatch.settings.WidgetHours
import it.triplette.polygenwatch.ui.clock.TimeText
import it.triplette.polygenwatch.ui.components.AccentRule
import it.triplette.polygenwatch.ui.components.DotTime
import it.triplette.polygenwatch.ui.components.Kicker
import it.triplette.polygenwatch.ui.components.PillButton
import it.triplette.polygenwatch.ui.components.brackets
import it.triplette.polygenwatch.ui.components.dotGrid
import it.triplette.polygenwatch.ui.components.rememberNow
import it.triplette.polygenwatch.ui.components.sansStyle
import it.triplette.polygenwatch.ui.theme.Pw
import it.triplette.polygenwatch.ui.theme.PwTheme
import java.time.Instant
import java.time.ZoneId

/** Full-screen ring, shown over the lock screen. Always dark: it's usually the middle of the night. */
class RingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        // Back must not silently dismiss a ringing alarm; the buttons decide.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        val app = SettingsStore(this).app()
        val is24 = resolveIs24Hour(WidgetHours.DEFAULT, app.hours).orSystem(this)

        setContent {
            val ringing by RingState.current.collectAsState()
            LaunchedEffect(ringing) { if (ringing == null) finish() }
            val current = ringing ?: return@setContent
            PwTheme(ThemeMode.DARK) { RingScreen(current, is24) }
        }
    }

    @androidx.compose.runtime.Composable
    private fun RingScreen(ringing: Ringing, is24: Boolean) {
        val c = Pw.colors
        val now by rememberNow(1_000)
        val here = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        val (time, suffix) = TimeText.hm(here, is24)
        val alarm = ringing.kind == Ringing.Kind.ALARM
        val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
            initialValue = 1f, targetValue = 0.2f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse",
        )

        Box(
            Modifier
                .fillMaxSize()
                .background(c.bg)
                .dotGrid(c.dot)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
                .brackets(c.lineStrong, inset = 4.dp, length = 22.dp),
        ) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 36.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).alpha(pulse).background(c.accent, CircleShape))
                        Spacer(Modifier.width(10.dp))
                        Kicker(if (alarm) getString(R.string.alarm_ringing) else getString(R.string.timer_done), color = c.accent, size = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Kicker(TimeText.dateKicker(here), color = c.textDim)
                }

                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        DotTime(time, 96.sp)
                        if (suffix != null) {
                            Spacer(Modifier.width(8.dp))
                            Kicker(suffix, Modifier.padding(bottom = 22.dp), size = 14.sp)
                        }
                    }
                    if (ringing.label.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        BasicText(ringing.label, style = sansStyle(c.text, 24.sp, bold = true))
                    }
                    Spacer(Modifier.height(18.dp))
                    AccentRule()
                }

                Column(Modifier.fillMaxWidth()) {
                    if (alarm && ringing.alarmId != null) {
                        PillButton(
                            "Snooze ${AlarmScheduler.SNOOZE_MINUTES} min",
                            { RingService.send(this@RingActivity, RingService.ACTION_SNOOZE) },
                            Modifier.fillMaxWidth(),
                            key = "Z",
                        )
                    } else if (!alarm) {
                        PillButton(
                            getString(R.string.action_add_minute),
                            { RingService.send(this@RingActivity, RingService.ACTION_ADD_MINUTE) },
                            Modifier.fillMaxWidth(),
                            key = "+",
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    PillButton(
                        getString(if (alarm) R.string.action_dismiss else R.string.action_stop),
                        { RingService.send(this@RingActivity, RingService.ACTION_DISMISS) },
                        Modifier.fillMaxWidth(),
                        primary = true,
                        key = "×",
                    )
                }
            }
        }
    }
}
