package orrery.app.ui.players

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.game.log.setEliminated
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.Script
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
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = TABLET)
    fun `every seat's tab is in sight in both columns, with eight at the table`() {
        val names = listOf("Alexandra", "Ben", "Christopher", "Dana", "Elisabeth", "Frederick", "Gabriella", "Henry")
        val seats = defaultSeats(names.size).mapIndexed { index, seat -> seat.copy(name = names[index]) }
        app = device.start(Script(createGame(seats, BASE_GAME, ANNA)), Screen.Players)
        compose.setContent { Shell(app) }

        for (side in listOf("Left", "Right")) {
            names.forEach { compose.onNodeWithContentDescription("$side: $it").assertIsDisplayed() }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `what a technology lacks stands right under its own button`() {
        compose.setContent { Shell(app) }
        tap("Ben")
        tap("Add technology")

        val button = compose.onNodeWithText("Fleet Logistics").getUnclippedBoundsInRoot()
        val notes = compose.onAllNodesWithText("Lacks 2 blue")
        val gaps = notes.fetchSemanticsNodes().indices.map { notes[it].getUnclippedBoundsInRoot().top - button.bottom }
        assertTrue("$gaps", gaps.any { it >= 0.dp && it < 8.dp })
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
