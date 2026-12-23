package orrery.app.ui.frontier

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
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell

/** The way to the Expedition screen from a new game, by the switches a table uses. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class FrontierAppTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = Device().start()

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()
    private fun scrollAndTap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    @Test
    fun `a game set up with the box has the expedition and the chosen event`() {
        compose.setContent { Shell(app) }
        tap("New game")
        scrollAndTap("Thunder's Edge")
        scrollAndTap("Galactic events: none")
        scrollAndTap("Total War")
        compose.onNodeWithContentDescription("Back").performClick()
        tap("Start")
        tap("Tools")
        scrollAndTap("Expedition")
        compose.onNodeWithText("Resources").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Total War").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `a game set up without the box has no way there until the box is added`() {
        compose.setContent { Shell(app) }
        tap("New game")
        tap("Start")
        tap("Tools")
        compose.onNodeWithText("Expedition").assertDoesNotExist()

        scrollAndTap("Seats")
        scrollAndTap("Thunder's Edge")
        tap("Tools")
        compose.onNodeWithText("Expedition").performScrollTo().assertIsDisplayed()

        scrollAndTap("Seats")
        scrollAndTap("Thunder's Edge")
        tap("Tools")
        compose.onNodeWithText("Expedition").assertDoesNotExist()
    }
}
