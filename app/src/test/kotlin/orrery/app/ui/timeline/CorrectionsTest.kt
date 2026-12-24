package orrery.app.ui.timeline

import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import orrery.app.PHONE
import orrery.app.tap
import orrery.app.tapDescribed
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.ScrollingPane
import orrery.catalog.StrategyCardId
import orrery.game.GrantId
import orrery.game.event.ActiveSeatSet
import orrery.game.event.CounterSet
import orrery.game.event.GameEvent
import orrery.game.event.NaaluTokenSet
import orrery.game.event.PassedSet
import orrery.game.event.PhaseEntered
import orrery.game.event.SpeakerSet
import orrery.game.event.StrategyCardUnplayed
import orrery.game.event.StrategyCardsSet
import orrery.game.event.VpGranted
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.game.score.VpSource
import orrery.game.sheet.Counter
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class CorrectionsTest {
    @get:Rule
    val compose = createComposeRule()

    private val sent = mutableListOf<List<GameEvent>>()

    private fun show(play: Script) {
        val state = play.state
        compose.setContent {
            OrreryTheme { ScrollingPane { Corrections(state) { command -> sent += state.command() } } }
        }
    }

    private fun close() = compose.tapDescribed("Close")

    @Test
    fun `each correction sends its own events`() {
        show(game(seats = 3))

        compose.tap("Points")
        compose.tapDescribed("Ben VP plus 1")
        close()
        compose.tap("Speaker")
        compose.tapDescribed("Speaker Ben")
        close()
        compose.tap("Turn and passing")
        compose.tapDescribed("Turn to Ben")
        compose.tapDescribed("Anna passed")
        close()
        compose.tap("Counters")
        compose.tapDescribed("Counters of Ben")
        compose.tapDescribed("Trade goods plus 1")

        assertEquals(
            listOf(
                listOf(VpGranted(GrantId(1), BEN, VpSource.Manual(), 1, capped = true)),
                listOf(SpeakerSet(BEN)),
                listOf(ActiveSeatSet(BEN)),
                listOf(PassedSet(ANNA, true)),
                listOf(CounterSet(BEN, Counter.TradeGoods, 1)),
            ),
            sent,
        )
    }

    @Test
    fun `a strategy card is given, swapped and put back`() {
        show(
            game(seats = 6, startIn = Phase.Strategy) {
                pick(1, 2, 3, 4, 5, 6)
                startActionPhase()
            },
        )
        val leadership = StrategyCardId("leadership")
        val diplomacy = StrategyCardId("diplomacy")

        compose.tap("Strategy cards")
        compose.tapDescribed("Card Leadership")
        compose.tapDescribed("Leadership to Ben")
        compose.tapDescribed("Swap Leadership with Diplomacy")
        compose.onNodeWithText("Put Leadership back").performScrollTo().performClick()

        assertEquals(
            listOf<List<GameEvent>>(
                listOf(StrategyCardsSet(mapOf(leadership to BEN))),
                listOf(StrategyCardsSet(mapOf(leadership to BEN, diplomacy to ANNA))),
                listOf(StrategyCardsSet(mapOf(leadership to null))),
            ),
            sent,
        )
    }

    @Test
    fun `strategy cards name the round they are of`() {
        show(
            game(seats = 3) {
                everyonePasses()
                nextRound()
            },
        )
        compose.tap("Strategy cards")
        compose.onNodeWithText("Strategy cards, round 2").assertExists()
        compose.onNodeWithText("Earlier rounds stay as recorded.").assertExists()
    }

    @Test
    fun `a wrong card is put right in one tap, the one it replaces going back`() {
        show(
            game(seats = 3, startIn = Phase.Strategy) {
                pick(1, 2, 3, 4, 5, 6)
                startActionPhase()
            },
        )
        compose.tap("Strategy cards")
        compose.tapDescribed("Card Technology")
        compose.tapDescribed("Technology in place of Leadership")

        assertEquals(
            listOf<List<GameEvent>>(
                listOf(
                    StrategyCardsSet(mapOf(StrategyCardId("technology") to ANNA, StrategyCardId("leadership") to null)),
                ),
            ),
            sent,
        )
    }

    @Test
    fun `the points form says how to move a point with its reason`() {
        show(game(seats = 3))

        compose.tap("Points")
        compose.onNodeWithText("tap the player", substring = true).assertExists()
    }

    @Test
    fun `outside the action phase turns are explained instead of offered`() {
        show(game(seats = 3, startIn = Phase.Strategy))

        compose.tap("Turn and passing")
        compose.onNodeWithText("Turns and passing can be corrected in the action phase only.").assertExists()
        compose.onNodeWithContentDescription("Turn to Ben").assertDoesNotExist()
        compose.onNodeWithContentDescription("Anna passed").assertDoesNotExist()
    }

    @Test
    fun `after the last pass a seat is put back in with one tap`() {
        show(game(seats = 3) { everyonePasses() })

        compose.tap("Turn and passing")
        compose.tapDescribed("Ben back in")

        assertEquals(
            listOf<List<GameEvent>>(listOf(PhaseEntered(Phase.Action), PassedSet(ANNA, true), PassedSet(CLEO, true))),
            sent,
        )
    }

    @Test
    fun `once a status step is done nobody is offered to come back`() {
        show(
            game(seats = 3) {
                everyonePasses()
                act { finishStep(StatusStep.DrawActionCards) }
            },
        )

        compose.tap("Turn and passing")
        compose.onNodeWithContentDescription("Ben back in").assertDoesNotExist()
        compose.onNodeWithText("To put a seat back in, first undo", substring = true).assertExists()
    }

    @Test
    fun `the 0 token is given by correction`() {
        show(game(seats = 3))

        compose.tap("0 token")
        compose.tapDescribed("0 token to Cleo")

        assertEquals(listOf<List<GameEvent>>(listOf(NaaluTokenSet(CLEO))), sent)
    }

    @Test
    fun `a card tapped by mistake is marked unused`() {
        show(
            game(seats = 6, startIn = Phase.Strategy) {
                pick(1, 2, 3, 4, 5, 6)
                startActionPhase()
                play(1)
                endTurn()
            },
        )

        compose.tap("Strategy cards")
        compose.tapDescribed("Card Leadership")
        compose.tap("Mark Leadership unused")

        assertEquals(
            listOf<List<GameEvent>>(listOf(StrategyCardUnplayed(StrategyCardId("leadership")))),
            sent,
        )
    }
}
