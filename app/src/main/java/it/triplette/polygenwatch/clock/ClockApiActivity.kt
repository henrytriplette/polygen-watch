package it.triplette.polygenwatch.clock

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock
import android.widget.Toast
import it.triplette.polygenwatch.MainActivity
import it.triplette.polygenwatch.R
import it.triplette.polygenwatch.settings.SettingsStore
import it.triplette.polygenwatch.settings.WidgetHours
import it.triplette.polygenwatch.settings.orSystem
import it.triplette.polygenwatch.settings.resolveIs24Hour
import it.triplette.polygenwatch.ui.Tab
import it.triplette.polygenwatch.ui.clock.TimeText
import java.time.DayOfWeek
import java.time.ZoneId

/**
 * Handles the standard AlarmClock requests ("Hey Google, set an alarm for 7"), so assistants and
 * other apps land here. No UI of its own: it acts, confirms with a toast, and opens the right tab
 * unless the caller asked to skip the UI.
 */
class ClockApiActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val skipUi = intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)
        val ringing = RingState.current.value
        when (intent.action) {
            AlarmClock.ACTION_SET_ALARM -> setAlarm(skipUi)
            AlarmClock.ACTION_SET_TIMER -> setTimer(skipUi)
            AlarmClock.ACTION_SHOW_ALARMS -> open(Tab.ALARM)
            AlarmClock.ACTION_SHOW_TIMERS -> open(Tab.TIMER)
            AlarmClock.ACTION_SNOOZE_ALARM ->
                if (ringing?.kind == Ringing.Kind.ALARM) RingService.send(this, RingService.ACTION_SNOOZE) else open(Tab.ALARM)
            AlarmClock.ACTION_DISMISS_ALARM -> when {
                ringing?.kind != Ringing.Kind.ALARM -> open(Tab.ALARM)
                // An alarm with a challenge can only be dismissed by solving it.
                ringing.challenge != Challenge.NONE ->
                    startActivity(Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                else -> RingService.send(this, RingService.ACTION_DISMISS)
            }
            AlarmClock.ACTION_DISMISS_TIMER ->
                if (ringing?.kind == Ringing.Kind.TIMER) RingService.send(this, RingService.ACTION_DISMISS)
                else TimerController.state(this).value?.primary?.let { TimerController.cancel(this, it.id) }
        }
        finish()
    }

    private fun setAlarm(skipUi: Boolean) {
        val hour = intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1)
        if (hour !in 0..23) {
            // No time given: open a new alarm for the user to set.
            startActivity(tabIntent(Tab.ALARM).putExtra(MainActivity.EXTRA_NEW_ALARM, true))
            return
        }
        val minute = intent.getIntExtra(AlarmClock.EXTRA_MINUTES, 0).coerceIn(0, 59)
        val days = ClockApi.days(intent.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS))
        val label = intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty().take(40)
        val vibrate = intent.getBooleanExtra(AlarmClock.EXTRA_VIBRATE, true)

        // Asking twice for the same alarm turns the existing one on rather than adding a copy.
        val existing = AlarmRepository.all(this).firstOrNull {
            it.hour == hour && it.minute == minute && it.days == days && it.label == label
        }
        val alarm = (existing ?: Alarm(AlarmRepository.newId(this), hour, minute, days, label))
            .copy(enabled = true, vibrate = vibrate, skipped = null)
        AlarmRepository.save(this, alarm)

        val now = System.currentTimeMillis()
        val at = AlarmMath.nextTrigger(alarm, now, ZoneId.systemDefault())
        val is24 = resolveIs24Hour(WidgetHours.DEFAULT, SettingsStore(this).app().hours).orSystem(this)
        val (time, suffix) = TimeText.hm(hour, minute, is24)
        toast(getString(R.string.api_alarm_set, time + suffix?.let { " $it" }.orEmpty(), AlarmMath.countdown(at, now).lowercase()))
        if (!skipUi) open(Tab.ALARM)
    }

    private fun setTimer(skipUi: Boolean) {
        val seconds = intent.getIntExtra(AlarmClock.EXTRA_LENGTH, -1)
        if (seconds !in 1..MAX_TIMER_S) {
            open(Tab.TIMER)
            return
        }
        TimerController.start(this, seconds * 1000L, intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty())
        toast(getString(R.string.api_timer_set, formatTimer(seconds * 1000L)))
        if (!skipUi) open(Tab.TIMER)
    }

    private fun open(tab: Tab) = startActivity(tabIntent(tab))

    private fun tabIntent(tab: Tab) = Intent(this, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_TAB, tab.name)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    private fun toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()

    private companion object {
        /** AlarmClock caps timers at 24 hours. */
        const val MAX_TIMER_S = 24 * 60 * 60
    }
}

object ClockApi {
    /** AlarmClock.EXTRA_DAYS uses java.util.Calendar numbering: SUNDAY = 1 … SATURDAY = 7. */
    fun days(calendarDays: List<Int>?): Set<DayOfWeek> =
        calendarDays.orEmpty().filter { it in 1..7 }.map { DayOfWeek.of((it + 5) % 7 + 1) }.toSet()
}
