package it.triplette.polygenwatch.data

import android.content.Context
import android.os.BatteryManager

data class BatteryState(val percent: Int, val charging: Boolean)

object Battery {
    fun read(context: Context): BatteryState {
        val bm = context.getSystemService(BatteryManager::class.java)
        return BatteryState(
            percent = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100),
            charging = bm.isCharging,
        )
    }
}
