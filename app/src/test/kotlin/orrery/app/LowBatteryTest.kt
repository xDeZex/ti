package orrery.app

import android.content.Intent
import android.os.BatteryManager
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
class LowBatteryTest {
    @get:Rule
    val compose = createComposeRule()

    private var shown: Int? = null

    private fun report(level: Int, status: Int = BatteryManager.BATTERY_STATUS_DISCHARGING, scale: Int = 100) {
        val intent = Intent(Intent.ACTION_BATTERY_CHANGED)
            .putExtra(BatteryManager.EXTRA_LEVEL, level)
            .putExtra(BatteryManager.EXTRA_SCALE, scale)
            .putExtra(BatteryManager.EXTRA_STATUS, status)
        @Suppress("DEPRECATION") // Only the system sends this one, sticky as here.
        RuntimeEnvironment.getApplication().sendStickyBroadcast(intent)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun shows(expected: Int?) = compose.runOnIdle { assertEquals(expected, shown) }

    private fun watch() = compose.setContent { shown = lowBattery() }

    @Test
    fun `a low battery already reported is shown at once`() {
        report(24)
        watch()
        shows(24)
    }

    @Test
    fun `the charge is shown only below 25 percent and while not charging`() {
        watch()
        shows(null)
        report(25)
        shows(null)
        report(24)
        shows(24)
        report(24, BatteryManager.BATTERY_STATUS_CHARGING)
        shows(null)
        report(9, BatteryManager.BATTERY_STATUS_NOT_CHARGING)
        shows(9)
        report(40, scale = 200)
        shows(20)
        report(100, BatteryManager.BATTERY_STATUS_FULL)
        shows(null)
    }

    @Test
    fun `a report without a charge shows nothing`() {
        watch()
        report(-1)
        shows(null)
    }

    @Test
    fun `a paused table view still shows it`() {
        report(9)
        val app = Device().start(game(seats = 3), Screen.Table)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Pause").performClick()
        compose.onNodeWithText("Paused · Battery 9 %").assertIsDisplayed()
    }
}
