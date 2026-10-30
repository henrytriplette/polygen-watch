package it.triplette.polygenwatch.clock

import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.settings.ThemeMode
import it.triplette.polygenwatch.settings.WidgetHours
import it.triplette.polygenwatch.settings.orSystem
import it.triplette.polygenwatch.settings.resolveIs24Hour
import it.triplette.polygenwatch.ui.clock.TimeText
import it.triplette.polygenwatch.ui.components.AccentRule
import it.triplette.polygenwatch.ui.components.DotTime
import it.triplette.polygenwatch.ui.components.Kicker
import it.triplette.polygenwatch.ui.components.PillButton
import it.triplette.polygenwatch.ui.components.brackets
import it.triplette.polygenwatch.ui.components.dotGrid
import it.triplette.polygenwatch.ui.components.monoStyle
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

    @Composable
    private fun RingScreen(ringing: Ringing, is24: Boolean) {
        val c = Pw.colors
        val now by rememberNow(1_000)
        val here = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        val (time, suffix) = TimeText.hm(here, is24)
        val alarm = ringing.kind == Ringing.Kind.ALARM
        var solving by remember(ringing.startedAt) { mutableStateOf(false) }
        val dismiss = { RingService.send(this@RingActivity, RingService.ACTION_DISMISS) }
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

                if (solving) {
                    Column(Modifier.fillMaxWidth()) {
                        when (ringing.challenge) {
                            Challenge.MATH -> MathPad(onSolved = dismiss)
                            Challenge.SHAKE -> ShakePad(onDone = dismiss)
                            Challenge.NONE -> Unit
                        }
                        Spacer(Modifier.height(12.dp))
                        PillButton("Back", { solving = false }, Modifier.fillMaxWidth())
                    }
                } else Column(Modifier.fillMaxWidth()) {
                    if (alarm && ringing.alarmId != null) {
                        PillButton(
                            "Snooze ${ringing.snoozeMinutes} min",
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
                        { if (ringing.challenge == Challenge.NONE) dismiss() else solving = true },
                        Modifier.fillMaxWidth(),
                        primary = true,
                        key = "×",
                    )
                }
            }
        }
    }
}

/** Solve a sum to dismiss. A wrong answer gets a fresh problem. */
@Composable
private fun MathPad(onSolved: () -> Unit) {
    val c = Pw.colors
    var problem by remember { mutableStateOf(MathProblem.next()) }
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Kicker(if (wrong) "Not quite — try this one" else "Solve to dismiss", color = c.accent)
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        BasicText("${problem.text} =", style = sansStyle(c.text, 30.sp, bold = true))
        Spacer(Modifier.width(12.dp))
        BasicText(input.ifEmpty { "?" }, style = sansStyle(if (input.isEmpty()) c.textGhost else c.accent, 30.sp, bold = true))
    }
    Spacer(Modifier.height(14.dp))
    listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "✓")).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { key ->
                Box(
                    Modifier
                        .weight(1f)
                        .aspectRatio(2.2f)
                        .border(1.dp, if (key == "✓") c.accent else c.line, CircleShape)
                        .clickable(role = Role.Button) {
                            when (key) {
                                "⌫" -> input = input.dropLast(1)
                                "✓" -> if (problem.check(input)) onSolved() else {
                                    wrong = true
                                    problem = MathProblem.next()
                                    input = ""
                                }
                                else -> if (input.length < 4) input += key
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(key, style = monoStyle(if (key == "✓") c.accent else c.text, 18.sp, bold = true))
                }
            }
        }
    }
}

/** Shake the phone to dismiss; a strip of dots fills as the shakes land. */
@Composable
private fun ShakePad(onDone: () -> Unit) {
    val c = Pw.colors
    val context = LocalContext.current
    val counter = remember { ShakeCounter() }
    var count by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val sensors = context.getSystemService(SensorManager::class.java)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                if (counter.onSample(x, y, z, event.timestamp / 1_000_000)) {
                    count = counter.count
                    if (counter.done) onDone()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose { sensors.unregisterListener(listener) }
    }
    Kicker("Shake to dismiss · $count / ${ShakeCounter.NEEDED}", color = c.accent)
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        repeat(ShakeCounter.NEEDED) { i ->
            Box(Modifier.size(9.dp).background(if (i < count) c.accent else c.textGhost, CircleShape))
        }
    }
}

