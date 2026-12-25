package orrery.app.ui.score

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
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
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertInReach
import orrery.app.tap
import orrery.app.tapAsShown
import orrery.catalog.GalacticEventId
import orrery.game.round.finishStep
import orrery.game.round.stepsToDo
import orrery.game.score.adjustPoints
import orrery.game.sheet.Counter
import orrery.game.sheet.adjustCounter
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class EndGamePromptTest {
    @get:Rule
    val compose = createComposeRule()

    private val question = "Ben has 10. End the game?"

    private fun show(screen: Screen.InGame, play: Script = game(seats = 3) { points(BEN, 10) }): AppState {
        val app = Device().start(play, screen)
        compose.setContent { Shell(app) }
        return app
    }

    /** Where ending a game leads, from wherever it was ended. */
    private fun assertOnNow(app: AppState, winner: String = "Ben") {
        compose.onNodeWithText("$winner has won").assertIsDisplayed()
        compose.onNodeWithText("Game summary").assertInReach()
        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
    }

    private fun endFrom(screen: Screen.InGame) {
        val app = show(screen)
        compose.onNodeWithText(question).assertIsDisplayed()
        compose.tapAsShown("End game")
        compose.onNodeWithText(question).assertDoesNotExist()
        assertOnNow(app)
    }

    @Test
    fun `reaching the target asks, and ending from Score leads to the winner on Now`() = endFrom(Screen.Score)

    @Test
    fun `ending from Players leads to Now`() = endFrom(Screen.Players)

    @Test
    fun `ending from the table view leaves it for Now`() = endFrom(Screen.Table)

    @Test
    @Config(qualifiers = TABLET)
    fun `ending on a tablet leads to Now`() = endFrom(Screen.Score)

    @Test
    fun `after playing on, the row on Score ends the game`() {
        val app = show(Screen.Score)
        compose.tapAsShown("Keep playing")
        compose.tap("End the game: Ben wins")
        assertOnNow(app)
    }

    @Test
    fun `a table that runs out of time names its winner on Score`() {
        val app = show(
            Screen.Score,
            game(seats = 3) {
                points(ANNA, 7)
                points(BEN, 8)
            },
        )
        compose.onNodeWithText("Ben leads with 8").performScrollTo().assertIsDisplayed()
        compose.tap("End the game now")
        compose.onNodeWithText("Who has won?").assertIsDisplayed()
        compose.tapAsShown("Anna wins")
        assertOnNow(app, winner = "Anna")
        // Nothing on Now doubts it, though Ben has more: the tie break is the table's.
        compose.onNodeWithText("Reopen game").assertDoesNotExist()

        compose.tapAsShown("Score")
        compose.tap("Reopen game")
        compose.onNodeWithText("End the game now").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `a reopened game stays where it is`() {
        val app = show(Screen.Score, game(seats = 3) { endGame(BEN) })
        compose.tap("Reopen game")
        compose.onNodeWithText("Reopen game").assertDoesNotExist()
        compose.onNodeWithText("Standings").assertExists()
        compose.runOnIdle { assertEquals(Screen.Score, app.navigator.current) }
    }

    @Test
    fun `taking the end back counts as keeping on playing`() {
        show(
            Screen.Score,
            game(seats = 3) {
                points(BEN, 10)
                endGame(BEN)
            },
        )
        compose.tap("Reopen game")
        compose.onNodeWithText(question).assertDoesNotExist()
        compose.onNodeWithText("End the game: Ben wins").assertExists()
    }

    @Test
    fun `an end taken back for a changed score still asks about the seat that now has the target`() {
        show(
            Screen.Now,
            game(seats = 3) {
                points(BEN, 10)
                endGame(BEN)
                points(ANNA, 10)
                points(BEN, -1)
            },
        )
        compose.tap("Reopen game")
        compose.onNodeWithText("Anna has 10. End the game?").assertIsDisplayed()
    }

    @Test
    fun `after keep playing, a seat earlier in the order that reaches the target is asked about`() {
        // Ben's point is tapped first, though Anna scores first by initiative.
        val app = show(
            Screen.Now,
            game(seats = 3) {
                everyonePasses()
                points(BEN, 10)
            },
        )
        compose.tapAsShown("Keep playing")
        compose.runOnIdle { app.session.perform { adjustPoints(ANNA, 10) } }
        compose.onNodeWithText("Anna has 10. End the game?").assertIsDisplayed()
    }

    @Test
    fun `keep playing is not asked again on another screen`() {
        show(Screen.Now)
        compose.tapAsShown("Keep playing")
        compose.tapAsShown("Score")
        compose.onNodeWithText(question).assertDoesNotExist()
    }

    /** Anna and Ben are level at ten in a game of Civilized Society; Ben has the trade goods. */
    private fun level() = game(
        seats = 3,
        ruleset = BASE_GAME.copy(
            thundersEdge = true,
            galacticEvents = setOf(GalacticEventId("civilized_society")),
        ),
    ) {
        points(ANNA, 10)
        points(BEN, 10)
        act { adjustCounter(BEN, Counter.TradeGoods, 2) }
    }

    @Test
    fun `an event that moves the end to the status phase is not asked about before`() {
        show(Screen.Score, level())
        compose.onNodeWithText(question).assertDoesNotExist()
    }

    /** The [level] game once its status phase is over, which is when its end is asked about. */
    private fun levelAtTheEnd() = level().apply {
        everyonePasses()
        state.stepsToDo().forEach { step -> act { finishStep(step) } }
    }

    @Test
    fun `a tie is explained, and the table may name another winner`() {
        val app = show(Screen.Score, levelAtTheEnd())
        compose.onNodeWithText(question).assertIsDisplayed()
        compose.onNodeWithText("Level on points. Tie break: Ben 2, Anna 0.").assertIsDisplayed()
        compose.tapAsShown("Anna wins instead")
        assertOnNow(app, winner = "Anna")
    }

    @Test
    fun `after playing on through a tie, each level seat has its row`() {
        val app = show(Screen.Score, levelAtTheEnd())
        compose.tapAsShown("Keep playing")
        compose.onNodeWithText("End the game: Ben wins").assertExists()
        compose.tap("End the game: Anna wins")
        assertOnNow(app, winner = "Anna")
    }

    @Test
    fun `keep playing holds after the game was left, and after a restart`() {
        val device = Device()
        var app by mutableStateOf(device.start(game(seats = 3) { points(BEN, 10) }))
        compose.setContent { key(app) { Shell(app) } }
        compose.tapAsShown("Keep playing")
        compose.runOnIdle {
            app.navigator.home()
            app.openGame(app.session.state.value!!.id)
        }
        compose.onNodeWithText(question).assertDoesNotExist()

        compose.runOnIdle { app = device.start() }
        compose.onNodeWithText("Score").assertIsDisplayed()
        compose.onNodeWithText(question).assertDoesNotExist()
    }

    /** A game that Ben has won at ten, which would ask again if its end were taken back. */
    private fun won() = game(seats = 3) {
        points(BEN, 10)
        endGame(BEN)
    }

    @Test
    fun `looking at a finished game leaves another game's keep playing as it was`() {
        val device = Device()
        val finished = device.start(won()).session.state.value!!.id
        device.clock.time += 60_000 // An id is made from the time.
        val app = device.start(game(seats = 3) { points(BEN, 10) })
        val running = app.session.state.value!!.id
        compose.setContent { Shell(app) }
        compose.tapAsShown("Keep playing")
        compose.runOnIdle { app.openGame(finished) }
        compose.onNodeWithText("Ben has won").assertIsDisplayed()
        compose.runOnIdle { app.openGame(running) }
        compose.onNodeWithText("Score").assertIsDisplayed()
        compose.onNodeWithText(question).assertDoesNotExist()
    }

    @Test
    fun `each game has its own keep playing`() {
        val device = Device()
        val app = device.start(game(seats = 3) { points(BEN, 10) })
        val one = app.session.state.value!!.id
        device.clock.time += 60_000 // An id is made from the time.
        compose.setContent { Shell(app) }
        compose.tapAsShown("Keep playing")
        compose.runOnIdle {
            app.navigator.home()
            app.startGame(won().log.liveActs.flatMap { it.events })
            app.navigator.switchTo(Screen.Score)
        }
        compose.tap("Reopen game")
        compose.onNodeWithText("End the game: Ben wins").assertExists()
        compose.runOnIdle { app.openGame(one) }
        compose.onNodeWithText("Score").assertIsDisplayed()
        compose.onNodeWithText(question).assertDoesNotExist()
    }

    @Test
    fun `an end taken back is still not asked about after a restart`() {
        val device = Device()
        var app by mutableStateOf(device.start(won(), Screen.Score))
        compose.setContent { key(app) { Shell(app) } }
        compose.tap("Reopen game")
        compose.onNodeWithText(question).assertDoesNotExist()
        compose.runOnIdle { app = device.start() }
        compose.onNodeWithText("End the game: Ben wins").assertExists()
        compose.onNodeWithText(question).assertDoesNotExist()
    }
}
