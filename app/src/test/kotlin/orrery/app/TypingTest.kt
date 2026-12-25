package orrery.app

import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.testkit.agendaPhase
import orrery.testkit.game

/** Typing in a game on a phone: what the keyboard leaves belongs to the field and what it finds. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TypingTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var view: View

    private fun open(screen: Screen.InGame) {
        val app = Device().start(game(seats = 6) { endTurn() }, screen)
        compose.setContent {
            view = LocalView.current
            Shell(app)
        }
    }

    /** [into] is the view the keyboard comes up in: a sheet is a window of its own, with its own. */
    private fun type(field: String, text: String, into: () -> View = { view }) {
        compose.onNodeWithText(field).performScrollTo().performClick()
        compose.runOnIdle { into().typeOnPhone() }
        compose.onNodeWithText(field).performTextInput(text)
    }

    private fun sheetView() = (compose.onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest).view

    @Test
    fun `undo and the destinations make room for the keyboard and come back after it`() {
        open(Screen.Players)
        compose.tap("Anna")
        type("Anything to remember", "Meca")
        compose.onNodeWithText("Redo").assertDoesNotExist()
        compose.onNodeWithText("Tools").assertDoesNotExist()
        compose.onNodeWithContentDescription("Round 1, Action phase").assertIsDisplayed()
        compose.runOnIdle { view.cover() }
        compose.onNodeWithText("Redo").assertIsDisplayed()
        compose.onNodeWithText("Tools").assertIsDisplayed()
    }

    @Test
    fun `the matches of a planet are in sight below the field`() {
        open(Screen.Players)
        compose.tap("Anna")
        compose.onNodeWithContentDescription("Add planet to Anna").performScrollTo().performClick()
        type("Planet name", "Mecatol", into = ::sheetView)
        compose.onNodeWithText("Mecatol").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add Mecatol Rex to Anna").assertIsDisplayed()
        compose.shoot("typing-planet-phone", compose.onNode(isDialog()))
    }

    @Test
    fun `the matches of an objective are in sight below the field`() {
        open(Screen.Score)
        compose.tap("Reveal an objective")
        type("Search objectives", "Corn", into = ::sheetView)
        compose.onNodeWithText("Corn").assertIsDisplayed()
        compose.onNodeWithText("Corner the Market · stage 1").assertIsDisplayed()
        compose.shoot("typing-objective-phone", compose.onNode(isDialog()))
    }

    /** As much of the field as a finger and an eye need is left between the status bar and the keyboard. */
    private fun assertRoomToType(field: String) {
        val node = compose.onNodeWithContentDescription(field).performScrollTo().fetchSemanticsNode()
        val seen = with(node.layoutInfo.density) { node.boundsInRoot.height.toDp() }
        assertTrue(seen >= 48.dp, "$seen of $field")
    }

    private fun typeSideways(field: String) {
        compose.onNodeWithContentDescription(field).performScrollTo().performClick()
        compose.runOnIdle { view.cover(top = 63, keyboard = 550) }
        compose.waitForIdle()
    }

    private fun openOutsideAGame(row: String) {
        val app = Device().start()
        compose.setContent {
            view = LocalView.current
            Shell(app)
        }
        compose.tap(row)
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `on a phone on its side the address of a host is in sight while it is typed`() {
        openOutsideAGame("Join a game")
        typeSideways("Address")
        assertRoomToType("Address")
        compose.onNodeWithText("Join a game").assertDoesNotExist()
        compose.runOnIdle { view.cover() }
        compose.onNodeWithText("Join a game").assertIsDisplayed()
        compose.pinned("Join").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `on a phone on its side a player's name is in sight while it is typed`() {
        openOutsideAGame("New game")
        compose.openSeat(1)
        typeSideways("Name of player 1")
        assertRoomToType("Name of player 1")
        compose.onNodeWithText("New game").assertDoesNotExist()
        compose.runOnIdle { view.cover() }
        compose.pinned("Start").assertIsDisplayed()
    }

    @Test
    fun `Start makes room for the keyboard and comes back after it`() {
        openOutsideAGame("New game")
        compose.openSeat(1)
        compose.onNodeWithContentDescription("Name of player 1").performScrollTo().performClick()
        compose.runOnIdle { view.typeOnPhone() }
        compose.onNodeWithText("Start").assertDoesNotExist()
        compose.onNodeWithText("New game").assertIsDisplayed()
        compose.runOnIdle { view.cover() }
        compose.pinned("Start").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "+keysexposed-qwerty")
    fun `with a hardware keyboard Start stays, whatever the system shows below`() {
        openOutsideAGame("New game")
        compose.openSeat(1)
        compose.onNodeWithContentDescription("Name of player 1").performScrollTo().performClick()
        compose.runOnIdle { view.typeOnPhone() }
        compose.pinned("Start").assertIsDisplayed()
    }

    @Test
    fun `the table view makes room for the keyboard as well`() {
        val app = Device().start(game(seats = 6) { agendaPhase() }, Screen.Table)
        compose.setContent {
            view = LocalView.current
            Shell(app)
        }
        compose.onNodeWithText("Redo").assertIsDisplayed()
        type("Card or name", "Minister")
        compose.onNodeWithText("Redo").assertDoesNotExist()
        compose.runOnIdle { view.cover() }
        compose.onNodeWithText("Redo").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `on a phone on its side a sheet keeps its search in sight while it is typed in`() {
        open(Screen.Score)
        compose.tap("Reveal an objective")
        compose.onNodeWithText("Search objectives").performScrollTo().performClick()
        // As much of it as the keyboard of the emulator's phone takes on its side.
        compose.runOnIdle { sheetView().cover(top = 63, keyboard = 737) }
        compose.onNodeWithText("Search objectives").performTextInput("Corn")
        val field = compose.onNodeWithText("Corn").assertIsDisplayed().fetchSemanticsNode()
        val seen = with(field.layoutInfo.density) { field.boundsInRoot.height.toDp() }
        assertTrue(seen >= 48.dp, "$seen of the field")
        // And the first match can be read and tapped: whole, not a sliver under the field.
        val match = compose.onNodeWithText("Corner the Market · stage 1", useUnmergedTree = false)
            .fetchSemanticsNode()
        with(match.layoutInfo.density) {
            assertTrue(match.boundsInRoot.height.toDp() >= 48.dp, "${match.boundsInRoot.height.toDp()} of the match")
            assertEquals(match.size.height, match.boundsInRoot.height.roundToInt(), "the match is cut")
        }
        compose.shoot("typing-objective-sideways", compose.onNode(isDialog()))
        compose.runOnIdle { sheetView().cover() }
        compose.onNodeWithContentDescription("Close").assertIsDisplayed()
    }
}
