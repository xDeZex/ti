package orrery.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class TimerTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()

    @Test
    fun `set in setup, it counts the turn down and then the bank`() {
        val app = device.start().apply { navigator.open(Screen.Setup) }
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Turn timer").performScrollTo().performClick()
        compose.onNodeWithContentDescription("A turn: less").performScrollTo().performClick()
        compose.onNodeWithText("Start").performClick()
        compose.onNodeWithText("2:00").assertIsDisplayed()
        compose.onNodeWithText("Start action phase").performScrollTo().performClick()
        compose.onNodeWithText("4:30").assertIsDisplayed()

        device.clock.time += 5 * 60_000
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("9:30").assertIsDisplayed()
        compose.onNodeWithText("From the bank").assertIsDisplayed()
    }
}
