package orrery.app.ui.now

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertInReach
import orrery.app.assertWhole
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.catalog.StrategyCardId
import orrery.game.event.GameEvent
import orrery.game.event.NaaluTokenSet
import orrery.game.event.PhaseEntered
import orrery.game.event.SecondariesClosed
import orrery.game.event.SecondaryAnswered
import orrery.game.event.SpeakerSet
import orrery.game.event.StrategyCardPlayed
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

    /** Anna has 1 and 8, Ben 2 and 3, Cleo 4 and 5. */
    private fun dealt(play: Script.() -> Unit = {}) = game(seats = 3, startIn = Phase.Strategy) {
        pick(1, 2, 4, 8, 3, 5)
        startActionPhase()
        play()
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `a phone on its side says whose turn it is and has every button in reach`() = usableSideways()

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `so it does with the system bars taken off`() = usableSideways()

    private fun usableSideways() {
        val app = Device().start(dealt { endTurn() }, Screen.Now)
        compose.setContent { Shell(app) }
        // The headline comes first, then the seats in their order.
        compose.onAllNodesWithText("Ben").onFirst().assertWhole()
        compose.onNodeWithContentDescription("Ben's turn, then Cleo").assertWhole()
        listOf("Play Diplomacy", "Play Politics", "Pass", "End turn", "Undo: Anna ended turn", "Redo").forEach {
            compose.onNodeWithText(it).assertInReach()
        }
        val ways = listOf(
            "Score" to Screen.Score,
            "Players" to Screen.Players,
            "Tools" to Screen.Tools,
            "Now" to Screen.Now,
        )
        for ((name, screen) in ways) {
            compose.onNode(hasText(name) and isSelectable()).assertInReach().performClick()
            assertEquals(screen, app.navigator.current)
        }
    }

    /** In turn order; the holdings, as the names stand on the score too. */
    private val order = listOf("1 Leadership", "2 Diplomacy", "3 Politics", "4 Construction", "5 Trade", "6 Warfare")

    private fun sixTurns() = game(seats = 6, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
    }

    private fun place(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot()

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet shows all six in turn order, down one column and then the other`() {
        val app = Device().start(sixTurns(), Screen.Now)
        compose.setContent { Shell(app) }
        order.forEach { compose.onNodeWithText(it).assertWhole() }
        order.chunked(3).forEach { column ->
            assertEquals(1, column.map { place(it).left }.distinct().size)
            assertEquals(column, column.sortedBy { place(it).top })
        }
        assertTrue(place(order[2]).right < place(order[3]).left)
        assertEquals(place(order[0]).top, place(order[3]).top)
    }

    @Test
    fun `a phone keeps the turn order in one column`() {
        show(sixTurns())
        assertEquals(1, order.map { place(it).left }.distinct().size)
        assertEquals(order, order.sortedBy { place(it).top })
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
