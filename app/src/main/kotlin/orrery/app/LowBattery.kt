package orrery.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext

/** Below this charge, in percent, the battery counts as low. */
private const val LOW = 25

/** The charge in percent while it is below [LOW] and not charging, else null. */
@Composable
fun lowBattery(): Int? {
    val context = LocalContext.current
    val charge by produceState<Int?>(null, context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                value = lowCharge(intent)
            }
        }
        // The system keeps the last report and hands it back at once.
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.let { value = lowCharge(it) }
        awaitDispose { context.unregisterReceiver(receiver) }
    }
    return charge
}

/** Null also for a report without a charge. */
private fun lowCharge(report: Intent): Int? {
    val level = report.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = report.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val status = report.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    if (level < 0 || scale <= 0 || charging) return null
    return (level * 100 / scale).takeIf { it < LOW }
}
