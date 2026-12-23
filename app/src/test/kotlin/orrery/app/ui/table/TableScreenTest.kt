package orrery.app.ui.table

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.PHONE_INSET
import orrery.app.PHONE_SIDEWAYS
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertInReach
import orrery.game.clock.timeSinceLastAct
import orrery.game.event.PassedSet
import orrery.game.round.Phase
import orrery.game.round.endTurn
import orrery.store.TableLook
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.game

/** The table view has no frame around it, so it shows the undo bar and the file's problem itself. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class TableScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()

    @Test
    fun `an act is undone and redone from the table view`() {
        val app = device.start(game(seats = 3) { endTurn() }, Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Undo: Anna ended turn").performClick()
        compose.onNodeWithText("Redo: Anna ended turn").performClick()
        compose.onNodeWithText("Undo: Anna ended turn").assertIsDisplayed()
    }

    @Test
    fun `next gives the turn on and shows whose it is`() {
        val app = device.start(game(seats = 3), Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Next: Ben").performClick()
        compose.onNodeWithText("Next: Cleo").assertIsDisplayed()
        compose.onNodeWithText("Undo: Anna ended turn").assertIsDisplayed()
    }

    @Test
    fun `a whole round is played without leaving the table view`() {
        val app = device.start(game(seats = 3, startIn = Phase.Strategy) { pick(1, 2, 3, 4, 5, 6) }, Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Start action phase").performClick()
        compose.onNodeWithText("Play Leadership").performClick()
        compose.onNodeWithText("Everyone's done").performClick()
        compose.onNodeWithText("Next: Ben").performClick()
        app.session.perform { listOf(ANNA, BEN, CLEO).map { PassedSet(it, passed = true) } }
        compose.onNodeWithText("Status phase").performClick()
        compose.onNodeWithText("Undo: Status phase").assertIsDisplayed()
    }

    /** Two on each long edge and one on each short one, so every direction has its turn. */
    @Test
    fun `in the flat view every player ends their own turn, whichever way their tile is turned`() {
        val app = device.start(game(seats = 8), Screen.Table)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Flat").performClick()

        val names = listOf("Anna", "Ben", "Cleo", "Dan", "Eve", "Finn", "Greta", "Hugo")
        names.forEach { name ->
            compose.onNodeWithText("Next").performClick()
            compose.onNodeWithText("Undo: $name ended turn").assertIsDisplayed()
        }
    }

    /** Eight seats take all four edges of a tablet. */
    @Test
    @Config(qualifiers = TABLET)
    fun `in the flat view the card to play faces the active player, whose turn moves round the table`() {
        val app = device.start(eightToPlay(), Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app) }

        val faced = (1..8).map {
            val player = passButton().quarterTurns()
            assertEquals(player, playButton().quarterTurns())
            compose.onNodeWithText("Next:", substring = true).performClick()
            player
        }
        assertEquals(listOf(2, 2, 2, 3, 0, 0, 0, 1), faced)
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `the middle turned by hand stays so until the turn moves on`() {
        val app = device.start(eightToPlay(), Screen.Table)
        app.chooseTable(TableLook(flat = true, turn = 3))
        compose.setContent { Shell(app) }
        assertEquals(2, playButton().quarterTurns())

        compose.onNodeWithContentDescription("Turn the middle").performClick()
        assertEquals(3, playButton().quarterTurns())

        compose.onNodeWithText("Next: Ben").performClick()
        assertEquals(2, playButton().quarterTurns())
    }

    private fun eightToPlay() = game(seats = 8, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6, 7, 8)
        startActionPhase()
    }

    private fun playButton() = compose.onNode(hasText("Play ", substring = true) and hasClickAction())

    private fun passButton() = compose.onNodeWithText("Pass")

    /** How far the node is turned clockwise on the screen, from where its own left to right points. */
    private fun SemanticsNodeInteraction.quarterTurns(): Int {
        val coordinates = fetchSemanticsNode().layoutInfo.coordinates
        val along = coordinates.localToRoot(Offset(100f, 0f)) - coordinates.localToRoot(Offset.Zero)
        return (atan2(along.y, along.x) / (PI.toFloat() / 2)).roundToInt().mod(4)
    }

    @Test
    fun `the way the table view lies is still there after a restart`() {
        val app = device.start(game(seats = 5), Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Flat").performClick()
        repeat(2) { compose.onNodeWithContentDescription("Turn the middle").performClick() }
        compose.onNodeWithContentDescription("Shift the seats").performClick()

        assertEquals(TableLook(flat = true, shift = 1, turn = 2), device.start().table)
    }

    @Test
    fun `in the flat view on a phone the way out and undo are in reach whichever way the middle is turned`() =
        flatControlsInReach()

    @Test
    @Config(qualifiers = PHONE_INSET)
    fun `the system bars take nothing of the flat view's controls`() = flatControlsInReach()

    @Test
    @Config(qualifiers = TABLET)
    fun `in the flat view on a tablet the way out and undo are in reach, too`() = flatControlsInReach()

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
    fun `in the flat view on a phone the longest card to play breaks between words only`() {
        val state = game(seats = 5, startIn = Phase.Strategy) {
            pick(4, 5, 6, 7, 8)
            startActionPhase()
        }
        val app = device.start(state, Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app) }
        val layout = compose.onNodeWithText("Play Construction", useUnmergedTree = true).textLayout()
        assertEquals(listOf("Play ", "Construction"), layout.lines())
    }

    private fun TextLayoutResult.lines() =
        (0 until lineCount).map { layoutInput.text.text.substring(getLineStart(it), getLineEnd(it)) }

    private fun flatControlsInReach() {
        var app by mutableStateOf(device.start())
        compose.setContent { Shell(app) }
        for (seats in listOf(6, 8)) {
            app = Device().start(midRound(seats), Screen.Table)
            app.chooseTable(TableLook(flat = true))
            repeat(4) { turn ->
                compose.waitForIdle()
                assertEquals(turn, app.table.turn)
                listOf("Back", "Stand", "Shift the seats", "Turn the middle").forEach {
                    compose.onNodeWithContentDescription(it).assertInReach()
                }
                compose.onNodeWithText("Undo: Ben passed").assertInReach()
                compose.onNodeWithText("Redo").assertInReach()
                compose.onNodeWithContentDescription("Turn the middle").performClick()
            }
        }
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `a phone on its side stands, and lies again when it is turned back`() = standsWithoutRoom()

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `the system bars take nothing of a standing phone's buttons`() = standsWithoutRoom()

    private fun standsWithoutRoom() {
        val app = device.start(midRound(6), Screen.Table)
        val lying = TableLook(flat = true, shift = 1, turn = 1)
        app.chooseTable(lying)
        compose.setContent { Shell(app) }

        assertFalse(compose.onAllNodesWithText("Cleo").onFirst().textLayout().hasVisualOverflow, "the name is cut")
        listOf("Back", "Pause", "Day", "Play Politics", "Pass", "Next: Dan", "Undo: Ben passed", "Redo").forEach {
            compose.onNodeWithText(it).assertInReach()
        }
        listOf("Flat", "Stand", "Turn", "Shift").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.onNodeWithText("Pause").performClick()
        compose.onNodeWithText("Resume").assertInReach()
        compose.onNodeWithText("Back").performClick()
        assertEquals(Screen.Now, app.navigator.current)
        assertEquals(lying, app.table)
    }

    private fun SemanticsNodeInteraction.textLayout() = mutableListOf<TextLayoutResult>().also { results ->
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
    }.single()

    @Test
    fun `the clock runs for whoever has the turn and stands still while paused`() {
        val app = device.start(game(seats = 3), Screen.Table)
        compose.setContent { Shell(app) }

        minutes(12)
        compose.onNodeWithText("Next: Ben").performClick()
        minutes(65)
        compose.onNodeWithText("Pause").performClick()
        minutes(30)
        compose.onNodeWithText("Paused").assertIsDisplayed()
        compose.onNodeWithText("Resume").performClick()
        minutes(1)
        compose.onAllNodesWithText("12 min").assertCountEquals(1)
        compose.onAllNodesWithText("1 h 06").assertCountEquals(2)
        compose.onNodeWithText("Action 1 h 18").assertIsDisplayed()
    }

    @Test
    fun `a pause is over once the game goes on elsewhere`() {
        val app = device.start(game(seats = 3), Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Pause").performClick()
        app.session.perform { endTurn() }
        compose.onNodeWithText("Next: Cleo").assertIsDisplayed()
    }

    @Test
    fun `time away is left out when the table says so, and asked for once`() {
        device.start(game(seats = 3), Screen.Table)
        device.clock.time += 8 * 60 * 60_000L
        val app = device.start()
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Away for 8 h 00. Count that time?").assertIsDisplayed()
        compose.onNodeWithText("Leave it out").performClick()
        compose.onNodeWithText("Action 0 min").assertIsDisplayed()
        compose.onNodeWithText("Undo: Left out 480 min").assertIsDisplayed()
        assertEquals(0, app.session.state.value!!.game.timeSinceLastAct(device.clock.time))
    }

    @Test
    fun `counting the time away writes nothing`() {
        device.start(game(seats = 3), Screen.Table)
        device.clock.time += 8 * 60 * 60_000L
        val app = device.start()
        compose.setContent { Shell(app) }
        val before = app.session.state.value!!.log

        compose.onNodeWithText("Count it").performClick()
        compose.onNodeWithText("Count it").assertDoesNotExist()
        assertEquals(before, app.session.state.value!!.log)
        assertEquals(8 * 60 * 60_000L, app.session.state.value!!.game.timeSinceLastAct(device.clock.time))
    }

    @Test
    fun `a long turn with the game in sight is not asked about`() {
        val app = device.start(game(seats = 3), Screen.Table)
        compose.setContent { Shell(app) }

        minutes(25)
        compose.onAllNodesWithText("Count that time", substring = true).assertCountEquals(0)
    }

    /** Both clocks: the one the game is timed by and the one the screen looks again by. */
    private fun minutes(count: Int) {
        device.clock.time += count * 60_000L
        compose.mainClock.advanceTimeBy(10_000)
    }

    @Test
    fun `a game that cannot be changed says why on the table view`() {
        device.start(game(seats = 3), Screen.Table)
        device.damageOpenGame()
        val app = device.start()
        compose.setContent { Shell(app) }

        compose.onNodeWithText("cannot be changed", substring = true).assertIsDisplayed()
    }
}
