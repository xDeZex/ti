package orrery.app.platform

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder

@RunWith(RobolectricTestRunner::class)
class LastCrashTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun died(reason: Int, at: Long) {
        val exit = ApplicationExitInfoBuilder.newBuilder()
            .setProcessName(context.packageName)
            .setReason(reason)
            .setTimestamp(at)
            .build()
        shadowOf(context.getSystemService(ActivityManager::class.java)).addApplicationExitInfo(exit)
    }

    @Test
    fun `no process before, no crash`() = assertEquals(0, context.lastCrashAt())

    @Test
    fun `a crash of the last process is told by its time`() {
        val faults = listOf(
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
        )
        faults.forEachIndexed { index, reason ->
            died(reason, at = 100L + index)
            assertEquals(100L + index, context.lastCrashAt(), "reason $reason")
        }
    }

    @Test
    fun `a process that was killed or replaced did not crash`() {
        val kills = listOf(
            ApplicationExitInfo.REASON_LOW_MEMORY,
            ApplicationExitInfo.REASON_SIGNALED,
            ApplicationExitInfo.REASON_USER_REQUESTED,
            ApplicationExitInfo.REASON_PACKAGE_UPDATED,
            ApplicationExitInfo.REASON_OTHER,
        )
        kills.forEachIndexed { index, reason ->
            died(ApplicationExitInfo.REASON_CRASH, at = 100L + 2 * index)
            died(reason, at = 101L + 2 * index)
            assertEquals(0, context.lastCrashAt(), "reason $reason")
        }
    }
}
