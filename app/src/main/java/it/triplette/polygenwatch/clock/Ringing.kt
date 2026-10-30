package it.triplette.polygenwatch.clock

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What is ringing right now, if anything. RingService owns it; RingActivity mirrors it. */
data class Ringing(
    val kind: Kind,
    val alarmId: Int?,
    val label: String,
    val startedAt: Long,
    val snoozeMinutes: Int = 10,
    val challenge: Challenge = Challenge.NONE,
) {
    enum class Kind { ALARM, TIMER }
}

/** Whether one of our screens is on display, so a ring can take over directly. */
object AppVisibility {
    @Volatile
    var visible = false
}

object RingState {
    internal val mutable = MutableStateFlow<Ringing?>(null)
    val current: StateFlow<Ringing?> = mutable
}
