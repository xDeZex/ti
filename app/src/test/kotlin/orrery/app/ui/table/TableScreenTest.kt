package orrery.app.ui.table

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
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
