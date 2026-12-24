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
import orrery.app.tap
import orrery.app.tapAsShown

/** The way to the Expedition screen from a new game, by the switches a table uses. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class FrontierAppTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = Device().start()

    @Test
    fun `a game set up with the box has the expedition and the chosen event`() {
        compose.setContent { Shell(app) }
        compose.tapAsShown("New game")
        compose.tap("Thunder's Edge")
        compose.tap("Galactic events: none")
        compose.tap("Total War")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.tapAsShown("Start")
        compose.tapAsShown("Tools")
        compose.tap("Expedition")
        compose.onNodeWithText("Resources").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Total War").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `an event chosen without the box has its own row in Tools`() {
        compose.setContent { Shell(app) }
        compose.tapAsShown("New game")
        compose.tap("Galactic events: none")
        compose.tap("Total War")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.tapAsShown("Start")
        compose.tapAsShown("Tools")
        compose.onNodeWithText("Expedition").assertDoesNotExist()
        compose.tap("Galactic events")
        compose.onNodeWithText("Total War").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Resources").assertDoesNotExist()
    }

    @Test
    fun `a game set up without the box has no way there until the box is added`() {
        compose.setContent { Shell(app) }
        compose.tapAsShown("New game")
        compose.tapAsShown("Start")
        compose.tapAsShown("Tools")
        compose.onNodeWithText("Expedition").assertDoesNotExist()

        compose.tap("Seats")
        compose.tap("Thunder's Edge")
        compose.tapAsShown("Tools")
        compose.onNodeWithText("Expedition").performScrollTo().assertIsDisplayed()

        compose.tap("Seats")
        compose.tap("Thunder's Edge")
        compose.tapAsShown("Tools")
        compose.onNodeWithText("Expedition").assertDoesNotExist()
    }
}
