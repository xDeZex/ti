package orrery.app.ui.now

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.catalog.StrategyCardId
import orrery.game.event.GameEvent
import orrery.game.event.NaaluTokenSet
import orrery.game.event.Passed
import orrery.game.event.PhaseEntered
import orrery.game.event.SecondariesClosed
import orrery.game.event.SecondaryAnswered
import orrery.game.event.SpeakerSet
import orrery.game.event.StrategyCardPicked
import orrery.game.event.StrategyCardPlayed
import orrery.game.event.TurnEnded
import orrery.game.round.Phase
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class NowScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val acts = mutableListOf<List<GameEvent>>()

    private fun show(play: Script) = compose.setContent {
        OrreryTheme { Window { NowScreen(play.state, { acts += play.state.it() }, agenda = { Text("agenda slot") }) } }
    }

    @Test
    fun `ending a turn and passing are one tap each`() {
        show(game(seats = 3))
        compose.onNodeWithText("Next: Ben").assertIsDisplayed()
        compose.onNodeWithText("End turn").performClick()
        compose.onNodeWithText("Pass").performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(TurnEnded(ANNA)), listOf(Passed(ANNA))), acts)
    }

    /** Anna has 1 and 8, Ben 2 and 3, Cleo 4 and 5. */
    private fun dealt(play: Script.() -> Unit = {}) = game(seats = 3, startIn = Phase.Strategy) {
        pick(1, 2, 4, 8, 3, 5)
        startActionPhase()
        play()
    }

    @Test
    fun `a pick is one tap`() {
        show(game(seats = 3, startIn = Phase.Strategy))
        compose.onNodeWithText("Anna picks").assertIsDisplayed()
        compose.onNodeWithContentDescription("5 Trade").performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(StrategyCardPicked(ANNA, StrategyCardId("trade")))), acts)
    }

    @Test
    fun `passing with an unplayed card waits for an anyway`() {
        val app = Device().start(dealt(), Screen.Now)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Pass").performClick()
        compose.onNodeWithText("Leadership is still unplayed.").assertIsDisplayed()
        compose.onNodeWithText("Next: Ben").assertIsDisplayed()
        compose.onNodeWithText("Anyway").performClick()
        compose.onNodeWithText("Next: Cleo").assertIsDisplayed()
    }

    @Test
    fun `a strategy card is played and answered`() {
        show(dealt())
        compose.onNodeWithText("Play Imperial").performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(StrategyCardPlayed(ANNA, StrategyCardId("imperial")))), acts)
    }

    @Test
    fun `each follower says done or skip, or everyone is done at once`() {
        show(dealt { play(8) })
        compose.onNodeWithText("Anna plays 8 Imperial").assertIsDisplayed()
        compose.onNodeWithContentDescription("Ben: Done").performClick()
        compose.onNodeWithContentDescription("Cleo: Skip").performClick()
        compose.onNodeWithText("Everyone's done").performClick()
        assertEquals(
            listOf<List<GameEvent>>(
                listOf(SecondaryAnswered(BEN, true)),
                listOf(SecondaryAnswered(CLEO, false)),
                listOf(SecondariesClosed),
            ),
            acts,
        )
    }

    @Test
    fun `Politics asks for the speaker`() {
        show(
            dealt {
                endTurn()
                play(3)
            },
        )
        compose.onNodeWithText("Who is the new speaker?").assertIsDisplayed()
        // Anna is the speaker, so she is not offered; the tile of the follower shows the same name.
        compose.onAllNodesWithText("Cleo").filterToOne(hasClickAction()).performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(SpeakerSet(CLEO))), acts)
    }

    @Test
    fun `the 0 token is given to a seat`() {
        show(game(seats = 3, startIn = Phase.Strategy) { pick(1, 2, 4, 8, 3, 5) })
        compose.onNodeWithText("0 token: nobody").performScrollTo().performClick()
        compose.onAllNodesWithText("Cleo").filterToOne(hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(NaaluTokenSet(CLEO))), acts)
    }

    @Test
    fun `a 0 token given by mistake is put back`() {
        show(
            game(seats = 3, startIn = Phase.Strategy) {
                pick(1, 2, 4, 8, 3, 5)
                act { listOf(NaaluTokenSet(CLEO)) }
            },
        )
        compose.onNodeWithText("0 token: Cleo").performScrollTo().performClick()
        compose.onNodeWithText("Put it back").performScrollTo().performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(NaaluTokenSet(null))), acts)
    }

    @Test
    fun `the last pass leads to the status phase`() {
        show(game(seats = 3) { repeat(3) { pass() } })
        compose.onNodeWithText("Round 1 · Status").assertIsDisplayed()
    }

    @Test
    fun `the agenda phase shows the agenda panel`() {
        show(game(seats = 3) { act { listOf(PhaseEntered(Phase.Agenda)) } })
        compose.onNodeWithText("agenda slot").assertIsDisplayed()
        compose.onNodeWithText("Start round 2").performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(PhaseEntered(Phase.Strategy))), acts)
    }

    @Test
    fun `a game that is over names its winner and offers nothing, whatever the phase`() {
        var phase by mutableStateOf(Phase.Strategy)
        compose.setContent {
            val play = game(seats = 3, startIn = Phase.Strategy) {
                if (phase != Phase.Strategy) act { listOf(PhaseEntered(phase)) }
                endGame(BEN)
            }
            OrreryTheme { Window { NowScreen(play.state, {}, agenda = { Text("agenda slot") }) } }
        }
        Phase.entries.forEach {
            phase = it
            compose.onNodeWithText("Ben has won").assertIsDisplayed()
            compose.onAllNodes(hasClickAction()).assertCountEquals(0)
            compose.onNodeWithText("agenda slot").assertDoesNotExist()
        }
    }
}
