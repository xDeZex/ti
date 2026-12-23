package orrery.app.platform

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context

/** The ways of dying that are this app's fault. A kill for memory, by the user or for an update is none. */
private val CRASHES = setOf(
    ApplicationExitInfo.REASON_CRASH,
    ApplicationExitInfo.REASON_CRASH_NATIVE,
    ApplicationExitInfo.REASON_ANR,
    ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
)

/**
 * When the process before this one died of a crash, in epoch milliseconds; 0 when it did not. Android keeps the record,
 * also for what no handler in the app would see: a native crash or a hang.
 */
fun Context.lastCrashAt(): Long {
    val exit = getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 1).firstOrNull()
    return exit?.takeIf { it.reason in CRASHES }?.timestamp ?: 0
}
