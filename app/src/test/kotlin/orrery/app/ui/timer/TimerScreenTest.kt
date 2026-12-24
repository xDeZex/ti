package orrery.app.ui.timer

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.AppState
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.SharedStill
import orrery.app.Shell
import orrery.app.sees
import orrery.app.tap
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.clock.bank
import orrery.game.log.setEliminated
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

private const val MINUTE = 60_000L

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class TimerScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()
    private lateinit var app: AppState
    private val state get() = checkNotNull(app.session.state.value)
    private val rules get() = state.game.clock.timer.rules

    private fun show(app: AppState) {
        this.app = app
        compose.setContent { Shell(app) }
    }

    private fun bank(seat: SeatId) = state.game.bank(seat, device.clock.time)

    @Test
    fun `Tools says how the timer stands, and leads to its switch, which undo takes back`() {
        show(device.start(game(seats = 3), Screen.Tools))
        compose.sees("Off")
        compose.tap("Timer")
        compose.sees("Counts down turns, picks and votes")
        compose.onNodeWithText("Turn timer").assertIsOff()
        compose.onNodeWithText("Banks").assertDoesNotExist()

        compose.tap("Turn timer")
        compose.runOnIdle { assertEquals(TimerRules.Default, rules) }
        compose.tapAsShown("Tools")
        compose.sees("5:00 a turn, bank 10:00")

        compose.tapAsShown("Undo: ${state.undo}")
        compose.runOnIdle { assertEquals(null, rules) }
    }

    @Test
    fun `a bank is changed by a minute, and everyone's at once`() {
        show(device.start(timed(), Screen.Timer))
        compose.tapDescribed("Ben: one minute less")
        compose.tapDescribed("Cleo: one minute more")
        compose.tap("Everyone +1:00")
        compose.runOnIdle {
            assertEquals(
                listOf(11 * MINUTE, 10 * MINUTE, 12 * MINUTE),
                state.game.setup.seats.map { bank(it.id) },
            )
        }
    }

    @Test
    fun `an empty bank takes nothing off, and a seat that is out has none`() {
        show(device.start(timed(TimerRules.Default.copy(bank = 0)) { act { setEliminated(BEN, true) } }, Screen.Timer))
        compose.onNodeWithContentDescription("Anna: one minute less").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Ben: one minute more").assertDoesNotExist()
    }

    @Test
    fun `the running clock is started again, with what it took from the bank`() {
        show(device.start(timed(), Screen.Timer))
        device.clock.time += 7 * MINUTE
        compose.mainClock.advanceTimeBy(2_000)
        // In the strip and in Anna's row.
        compose.onAllNodesWithText("8:00").assertCountEquals(2)
        compose.tap("Start Anna's clock again")
        compose.runOnIdle { assertEquals(10 * MINUTE, bank(ANNA)) }
    }

    @Test
    fun `a strategy card is followed on the table's clock, which can be started again`() {
        show(device.start(following(), Screen.Timer))
        device.clock.time += MINUTE
        compose.tap("Start the table's clock again")
        compose.runOnIdle { assertEquals("The table's clock started again", state.undo) }
    }

    @Test
    fun `off and on again keeps the rules and the banks`() {
        val custom = TimerRules.Default.copy(turn = 3 * MINUTE, bank = 20 * MINUTE)
        show(device.start(timed(custom), Screen.Timer))
        compose.tapDescribed("Anna: one minute less")
        compose.tap("Turn timer")
        // Not remembered by the screen: the game's log says what there was.
        compose.runOnIdle {
            app.navigator.back()
            app.navigator.open(Screen.Timer)
        }
        compose.tap("Turn timer")
        compose.runOnIdle {
            assertEquals(custom, rules)
            assertEquals(19 * MINUTE, bank(ANNA))
        }
    }

    @Test
    fun `sound and vibration are of this device, not an act of the game`() {
        show(device.start(timed(), Screen.Timer))
        val undo = state.undo
        compose.tap("Sound")
        compose.tap("Vibration")
        compose.runOnIdle {
            assertEquals(false, app.timerSignals.sound)
            assertEquals(false, app.timerSignals.vibration)
            assertEquals(undo, state.undo)
        }
    }

    @Test
    fun `a game that takes no acts is only looked at`() {
        device.start(timed(), Screen.Timer)
        device.damageOpenGame()
        show(device.start())
        compose.onAllNodesWithText("Bank 10:00").assertCountEquals(3)
        compose.onNodeWithText("Everyone +1:00").assertDoesNotExist()
        compose.onNodeWithText("Start Anna's clock again").assertDoesNotExist()
        compose.onNodeWithContentDescription("A turn: less").assertDoesNotExist()
    }

    /** Two taps before the screen is drawn again. */
    private fun tapTwiceAtOnce(description: String) {
        val tap = compose.onNodeWithContentDescription(
            description,
        ).fetchSemanticsNode().config[SemanticsActions.OnClick]
        compose.runOnIdle { repeat(2) { tap.action?.invoke() } }
        compose.waitForIdle()
    }

    @Test
    fun `two quick taps on a time count twice on a device alone`() {
        show(device.start(timed(), Screen.Timer))
        tapTwiceAtOnce("A turn: more")
        compose.runOnIdle { assertEquals(7 * MINUTE, rules?.turn) }
    }

    @Test
    fun `among several devices a tap steps from the time that is shown`() {
        val app = device.start(timed(), Screen.Timer)
        app.session.shared = SharedStill(elsewhere = false)
        show(app)
        tapTwiceAtOnce("A turn: more")
        compose.runOnIdle { assertEquals(6 * MINUTE, rules?.turn) }
        compose.tapDescribed("A turn: more")
        compose.runOnIdle { assertEquals(7 * MINUTE, rules?.turn) }
    }
}
