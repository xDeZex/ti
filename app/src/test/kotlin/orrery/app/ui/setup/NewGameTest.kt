package orrery.app.ui.setup

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import kotlin.test.assertEquals
import kotlin.test.assertTrue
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
import orrery.app.assertInReach
import orrery.app.assertScreenRules
import orrery.app.assertWhole
import orrery.app.openSeat
import orrery.app.seatRow
import orrery.app.tap
import orrery.app.typeOnPhone
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.BASE_GAME
import orrery.testkit.game

/** The New game screen as people use it: what is in reach, and what can be taken back. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
class NewGameTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private val names = listOf("Ada", "Ben", "Cleo", "Dan", "Eve", "Finn")
    private val group = names.joinToString()
    private lateinit var view: View

    /** The new game screen, after a game of [names] when [played]. */
    private fun open(played: Boolean = false) = device.let {
        if (played) {
            val seats = defaultSeats(names.size).zip(names) { seat, name -> seat.copy(name = name) }
            it.start().startGame(createGame(seats, BASE_GAME))
        }
        val app = it.start()
        app.navigator.home()
        app.navigator.open(Screen.Setup)
        compose.setContent {
            view = LocalView.current
            Shell(app)
        }
        app
    }

    private fun back() {
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private fun field(number: Int) = compose.onNodeWithContentDescription("Name of player $number")

    private fun type(number: Int, name: String, was: String = "Player $number") {
        compose.openSeat(number, was)
        field(number).performScrollTo().performTextReplacement(name)
    }

    private fun startHeadingAndTwoSeats(first: String, second: String) {
        compose.onNodeWithText("Start").assertInReach()
        compose.onNode(hasText("Players") and isHeading()).assertIsDisplayed()
        compose.seatRow(first).assertWhole()
        compose.seatRow(second).assertWhole()
    }

    /** No row ends further down than what one scroll of a whole screen brings up. */
    private fun rowsWithinOneScroll(seats: List<String>) {
        val pane = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot
        seats.forEach {
            val row = compose.seatRow(it).fetchSemanticsNode()
            val bottom = row.positionInRoot.y + row.size.height
            assertTrue(bottom <= pane.bottom + pane.height, "$it ends at $bottom, the pane is $pane")
        }
    }

    @Test
    fun `Start, the Players heading and two seats stand at the top, six rows at most one scroll away`() {
        open()
        startHeadingAndTwoSeats("Player 1", "Player 2")
        rowsWithinOneScroll((1..6).map { "Player $it" })
    }

    @Test
    fun `so they do with last time's players offered`() {
        open(played = true)
        compose.onNodeWithText(group).assertInReach()
        startHeadingAndTwoSeats("Player 1", "Player 2")
        rowsWithinOneScroll((1..6).map { "Player $it" })
    }

    @Test
    fun `applying last time's group can be undone`() {
        open(played = true)
        compose.tap(group)
        compose.seatRow("Ada").assertExists()
        compose.tap("Undo same players")
        compose.seatRow("Player 1").assertExists()
        compose.seatRow("Ada").assertDoesNotExist()
        compose.onNodeWithText("Undo same players").assertDoesNotExist()
    }

    @Test
    fun `undoing last time's group brings back the form typed by hand`() {
        open(played = true)
        compose.onNodeWithContentDescription("4 players").performClick()
        type(1, "Zed")
        compose.tap(group)
        compose.seatRow("Zed").assertDoesNotExist()
        compose.tap("Undo same players")
        compose.seatRow("Zed").assertExists()
        compose.seatRow("Player 4").assertExists()
        compose.seatRow("Player 5").assertDoesNotExist()
    }

    @Test
    fun `the keyboard's Next walks the names, each in sight above the keyboard`() {
        open()
        compose.openSeat(1)
        field(1).performScrollTo().performClick()
        compose.runOnIdle { view.typeOnPhone() }
        for (number in 1..6) {
            field(number).assertIsFocused().assertIsDisplayed()
            field(number).performTextReplacement(names[number - 1])
            field(number).performImeAction()
            compose.waitForIdle()
            if (number < 6) field(number).assertDoesNotExist()
        }
        field(6).assertIsNotFocused()
        names.dropLast(1).forEach { compose.seatRow(it).assertExists() }
    }

    @Test
    fun `back closes an open seat first and stays on setup`() {
        val app = open()
        compose.openSeat(2)
        field(2).assertExists()
        back()
        field(2).assertDoesNotExist()
        compose.runOnIdle { assertEquals(Screen.Setup, app.navigator.current) }
        back()
        compose.runOnIdle { assertEquals(Screen.Home, app.navigator.current) }
    }

    @Test
    fun `an open seat that a lower count took from the table does not hold back`() {
        val app = open()
        compose.openSeat(6)
        compose.onNodeWithContentDescription("3 players").performScrollTo().performClick()
        compose.seatRow("Player 6").assertDoesNotExist() // Also lets the lower count reach the back handler.
        back()
        compose.runOnIdle { assertEquals(Screen.Home, app.navigator.current) }
    }

    @Test
    fun `the draft row leads to the draft, and back keeps the form`() {
        val app = open()
        type(1, "Zed")
        compose.tap("Draft map, factions and seats")
        compose.runOnIdle { assertEquals(Screen.Galaxy, app.navigator.current) }
        compose.onNodeWithText("Start draft").assertExists()
        back()
        compose.runOnIdle { assertEquals(Screen.Setup, app.navigator.current) }
        compose.onNodeWithText("Zed").assertExists()
    }

    @Test
    fun `a new draft takes the form's names, and the row says that it is for six`() {
        val app = open()
        compose.onNodeWithContentDescription("4 players").performClick()
        type(1, "Zed")
        compose.onNodeWithText("For 6 players, not 4").assertExists()
        compose.tap("Draft map, factions and seats")
        compose.waitForDraft()
        compose.onNode(hasSetTextAction() and hasText("Zed")).assertExists()

        // Untouched in the draft, so the form as it is now fills it in again.
        back()
        compose.openSeat(1, "Zed")
        field(1).performScrollTo().performTextReplacement("Ada")
        compose.tap("Draft map, factions and seats")
        compose.waitForDraft()
        compose.onNode(hasSetTextAction() and hasText("Ada")).assertExists()

        // Once a name is typed in the draft it keeps its own.
        compose.onNode(hasSetTextAction() and hasText("Ada")).performTextReplacement("Cleo")
        back()
        compose.tap("Draft map, factions and seats")
        compose.waitForDraft()
        compose.onNode(hasSetTextAction() and hasText("Cleo")).assertExists()
        compose.runOnIdle { assertEquals(Screen.Galaxy, app.navigator.current) }
    }

    private fun ComposeContentTestRule.waitForDraft() =
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Start draft").fetchSemanticsNodes().isNotEmpty() }

    private fun audit() {
        compose.waitForIdle()
        compose.assertScreenRules()
    }

    @Test
    fun `setup, an open seat and the pickers are grouped and have one brass button`() = auditSetup()

    @Test
    @Config(qualifiers = TABLET)
    fun `so they are on a tablet`() = auditSetup()

    private fun auditSetup() {
        open(played = true)
        audit()
        compose.tap("Thunder's Edge")
        compose.openSeat(1)
        audit()
        compose.onNodeWithContentDescription("Faction of player 1: none").performScrollTo().performClick()
        audit()
        compose.tap("The Federation of Sol")
        audit()
        compose.tap("Galactic events: none")
        audit()
    }

    @Test
    fun `seats in the game are grouped and have one brass button`() = auditSeats()

    @Test
    @Config(qualifiers = TABLET)
    fun `so they are on a tablet in the game`() = auditSeats()

    private fun auditSeats() {
        val app = device.start(game(seats = 6), Screen.Seats)
        compose.setContent { Shell(app) }
        audit()
        compose.openSeat(1, "Anna")
        audit()
        compose.onNodeWithContentDescription("Faction of player 1: none").performScrollTo().performClick()
        audit()
        compose.tap("The Federation of Sol")
        compose.tap("Thunder's Edge")
        compose.tap("Galactic events: none")
        audit()
    }
}
