package orrery.app.ui.players

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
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
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.game.log.setEliminated
import orrery.testkit.BEN
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class PlayersScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()
    private var app by mutableStateOf(device.start(game(seats = 3), Screen.Players))

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun press(description: String) =
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()

    private fun see(description: String) = compose.onNodeWithContentDescription(description).assertExists()

    @Test
    fun `trade goods are changed, undone and found again after a restart`() {
        compose.setContent { Shell(app) }
        tap("Ben")
        press("Trade goods plus 1")
        press("Trade goods plus 1")
        compose.onNodeWithText("Undo: Ben +1 trade goods").performClick()
        compose.onNodeWithText("Redo: Ben +1 trade goods").assertIsDisplayed()

        app = device.start()
        tap("Ben")
        compose.onNodeWithText("1").assertIsDisplayed()
    }

    @Test
    fun `a technology is given, undone and found again after a restart`() {
        compose.setContent { Shell(app) }
        tap("Ben")
        tap("Add technology")
        tap("Sarween Tools")
        see("Ben has Sarween Tools")

        compose.onNodeWithText("Undo: Ben gained Sarween Tools").performClick()
        compose.onNodeWithContentDescription("Ben has Sarween Tools").assertDoesNotExist()
        compose.onNodeWithText("Redo: Ben gained Sarween Tools").performClick()

        app = device.start()
        tap("Ben")
        see("Ben has Sarween Tools")
    }

    private fun withoutBen() = device.start(game(seats = 3) { act { setEliminated(BEN, true) } }, Screen.Players)

    @Test
    fun `an eliminated seat is marked in the list and its sheet opens`() {
        app = withoutBen()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Eliminated").assertExists()
        tap("Ben")
        see("Trade goods plus 1")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `an eliminated seat is marked in the seat switcher`() {
        app = withoutBen()
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("Left: Ben").assertTextContains("Ben · eliminated")
        compose.onNodeWithContentDescription("Left: Anna").assertTextContains("Anna")
    }
}
