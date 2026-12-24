package orrery.app.ui.players

import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.assertGrouped
import orrery.app.assertScreenRules
import orrery.app.tap
import orrery.app.tapDescribed
import orrery.catalog.FactionId
import orrery.game.log.setEliminated
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.tech

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class PlayersScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private var app by mutableStateOf(device.start(game(seats = 3), Screen.Players))

    private fun see(description: String) = compose.onNodeWithContentDescription(description).assertExists()

    @Test
    fun `trade goods are changed, undone and found again after a restart`() {
        compose.setContent { Shell(app) }
        compose.tap("Ben")
        compose.tapDescribed("Trade goods plus 1")
        compose.tapDescribed("Trade goods plus 1")
        compose.onNodeWithText("Undo: Ben +1 trade goods").performClick()
        compose.onNodeWithText("Redo: Ben +1 trade goods").assertIsDisplayed()

        app = device.start() // the sheet is still the open one
        compose.onNodeWithText("1").assertIsDisplayed()
    }

    private fun close() = compose.onNodeWithContentDescription("Close").performClick()

    /** Back as the system's gesture sends it to an open sheet, which is a window of its own. */
    private fun backFromSheet() {
        compose.waitForIdle()
        compose.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun give(technology: String) {
        compose.tapDescribed("Add technology to Ben")
        compose.tap(technology)
        close()
    }

    @Test
    fun `a technology is given, undone and found again after a restart`() {
        compose.setContent { Shell(app) }
        compose.tap("Ben")
        give("Sarween Tools")
        see("Ben has Sarween Tools")

        compose.onNodeWithText("Undo: Ben gained Sarween Tools").performClick()
        compose.onNodeWithContentDescription("Ben has Sarween Tools").assertDoesNotExist()
        compose.onNodeWithText("Redo: Ben gained Sarween Tools").performClick()

        app = device.start()
        see("Ben has Sarween Tools")
    }

    @Test
    fun `a tap on a technology's name removes nothing, its menu does, and that can be undone`() {
        compose.setContent { Shell(app) }
        compose.tap("Ben")
        give("Sarween Tools")

        compose.onNodeWithText("Sarween Tools").performScrollTo().performTouchInput { click() }
        see("Ben has Sarween Tools")

        compose.tapDescribed("More: Sarween Tools")
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithContentDescription("Ben has Sarween Tools").assertDoesNotExist()
        compose.onNodeWithText("Undo: Ben lost Sarween Tools").performClick()
        see("Ben has Sarween Tools")
    }

    @Test
    fun `the sheet of technologies stays open for more, says what one lacks and finds by name`() {
        compose.setContent { Shell(app) }
        compose.tap("Ben")
        compose.tapDescribed("Add technology to Ben")
        compose.tap("Sarween Tools")
        compose.onNodeWithText("Technology name").performScrollTo().performTextInput("fleet")

        compose.onNodeWithText("Fleet Logistics").assertTextContains("Lacks 2 blue", substring = true)
        compose.onNode(hasText("Sarween Tools") and hasAnyAncestor(isDialog())).assertDoesNotExist()
        compose.assertScreenRules()
    }

    @Test
    fun `the sheet of technologies names Inheritance Systems and a face that is only gained`() {
        val seats = defaultSeats(3).mapIndexed { index, seat ->
            seat.copy(faction = FactionId(listOf("l1z1x", "obsidian", "sol")[index]))
        }
        val play = Script(createGame(seats, EDGE_GAME)).apply { tech(ANNA, "is") }
        app = Device().start(play, Screen.Players)
        compose.setContent { Shell(app) }

        compose.tap("Player 1")
        compose.tapDescribed("Add technology to Player 1")
        compose.onNodeWithText("Technology name").performScrollTo().performTextInput("light")
        compose.onNodeWithText("Light/Wave Deflector")
            .assertTextContains("or 2 resources with Inheritance Systems", substring = true)
        close()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.tap("Player 2")
        compose.tapDescribed("Add technology to Player 2")
        compose.onNodeWithText("Technology name").performScrollTo().performTextInput("parasite")
        compose.onNodeWithText("Neural Parasite").assertTextContains("only gained", substring = true)
    }

    @Test
    fun `back closes the sheet to add from, then the seat's sheet`() {
        compose.setContent { Shell(app) }
        compose.tap("Ben")
        compose.tapDescribed("Add planet to Ben")
        backFromSheet()
        compose.onNodeWithText("Planet name").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").assertExists()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
        compose.onNodeWithText("Cleo").assertExists()
    }

    @Test
    fun `everything on the list and on a sheet stands in a group`() {
        compose.setContent { Shell(app) }
        compose.assertGrouped()
        compose.tap("Ben")
        compose.assertScreenRules()
    }

    @Test
    fun `whose sheet it is stays in sight at its end`() {
        compose.setContent { Shell(app) }
        compose.tap("Ben")
        compose.onNode(hasSetTextAction()).performScrollTo()

        compose.onNode(hasText("Ben") and isHeading()).assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = TABLET)
    fun `a tablet lists every seat beside one sheet, and a row changes whose`() {
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("Add planet to Anna").assertExists()
        compose.onNode(hasText("Anna") and hasClickAction()).assertIsSelected()

        compose.onNode(hasText("Ben") and hasClickAction()).performClick()

        compose.onNodeWithContentDescription("Add planet to Ben").assertExists()
        compose.onNodeWithContentDescription("Add planet to Anna").assertDoesNotExist()
        compose.onNode(hasText("Ben") and hasClickAction()).assertIsSelected()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
        compose.assertGrouped()
    }

    @Test
    fun `the seat to open on is open, and back leads to the list`() {
        compose.setContent { StillTheme { PlayersScreen(game(seats = 3).state, {}, initial = BEN) } }
        compose.onNode(hasText("Ben") and isHeading()).assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Anna").assertExists()
    }

    private fun withoutBen() = device.start(game(seats = 3) { act { setEliminated(BEN, true) } }, Screen.Players)

    @Test
    fun `an eliminated seat is marked in the list and its sheet opens`() {
        app = withoutBen()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Eliminated", substring = true).assertExists()
        compose.tap("Ben")
        see("Trade goods plus 1")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `an eliminated seat is marked in the list beside the sheet`() {
        app = withoutBen()
        compose.setContent { Shell(app) }
        compose.onNode(hasText("Ben") and hasClickAction()).assertTextContains("Eliminated", substring = true)
    }
}
