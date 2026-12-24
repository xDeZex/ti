package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.StrategyCardId
import orrery.game.SeatId
import orrery.game.event.StrategyCardsSet
import orrery.game.event.TurnKept
import orrery.game.log.setEliminated
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.game

class CardCorrectionsTest {
    private val leadership = StrategyCardId("leadership")
    private val diplomacy = StrategyCardId("diplomacy")

    /** Six seats, speaker Anna: seat n holds card n + 1. */
    private fun dealt(play: Script.() -> Unit = {}) = game(seats = 6, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        play()
    }

    private fun Script.card(initiative: Int) =
        state.setup.ruleset.strategyCards().first { it.initiative == initiative }.id

    private fun Script.give(initiative: Int, seat: SeatId) = act { giveCard(card(initiative), seat) }

    private fun Script.putBack(initiative: Int) = act { putCardBack(card(initiative)) }

    private fun Script.goods() = state.setup.ruleset.strategyCards()
        .associate { it.initiative to (state.round.tradeGoods[it.id] ?: 0) }.filterValues { it > 0 }

    @Test
    fun `a card nobody held takes the place of a wrong one`() {
        val table = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
        }

        table.act { replaceCard(leadership, table.card(7)) }

        assertEquals(ANNA, table.state.round.picks[table.card(7)])
        assertEquals(null, table.state.round.picks[leadership])
        assertEquals(emptyList(), table.state.replaceCard(diplomacy, table.card(7)))
        assertEquals(emptyList(), table.state.replaceCard(leadership, table.card(8)))
    }

    @Test
    fun `before any turn has ended the first turn follows the new cards`() {
        val table = dealt()

        table.act { swapCards(leadership, diplomacy) }

        assertEquals(BEN, table.state.activeSeat())
        assertEquals(listOf(BEN, ANNA), table.state.initiativeOrder().take(2))
    }

    @Test
    fun `once a turn has ended the seat that has the turn keeps it`() {
        val table = dealt { endTurn() }

        val swap = table.state.swapCards(diplomacy, table.card(6))
        assertEquals(TurnKept(BEN), swap.last())
        table.act { swap }

        assertEquals(BEN, table.state.activeSeat())
        table.endTurn()
        assertEquals(ANNA, table.state.activeSeat())
    }

    @Test
    fun `a seat that has played a card keeps the turn and the action stays open`() {
        val table = dealt { play(1) }

        table.act { swapCards(diplomacy, leadership) }

        assertEquals(ANNA, table.state.activeSeat())
        assertEquals(ANNA, table.state.round.strategicAction?.seat)
        assertEquals(true, table.state.round.playedThisTurn)
    }

    @Test
    fun `trade goods come out as if the right card had been picked`() {
        // Round two: 7 and 8 carry one each, and Anna takes 7 although they meant 8.
        val table = dealt {
            everyonePasses()
            nextRound()
            pick(7, 1, 2, 3, 4, 5)
            startActionPhase()
        }
        assertEquals(mapOf(6 to 1, 8 to 2), table.goods())

        table.putBack(7)
        assertEquals(mapOf(6 to 1, 7 to 2, 8 to 2), table.goods())
        table.give(8, ANNA)
        assertEquals(mapOf(6 to 1, 7 to 2), table.goods())
        table.putBack(8)
        assertEquals(mapOf(6 to 1, 7 to 2, 8 to 2), table.goods())
    }

    @Test
    fun `a card moved while picking carries no goods of its own`() {
        val table = game(seats = 6, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            everyonePasses()
            nextRound()
            pick(7)
        }

        table.putBack(7)
        assertEquals(mapOf(7 to 1, 8 to 1), table.goods())
        table.give(8, ANNA)
        assertEquals(mapOf(7 to 1), table.goods())
        assertEquals(BEN, table.state.pickingSeat())
    }

    @Test
    fun `cards can be recorded late where none were picked`() {
        val table = game(seats = 3)

        table.give(5, CLEO)
        assertEquals(CLEO, table.state.activeSeat())
        assertEquals((1..8).filter { it != 5 }.associateWith { 1 }, table.goods())
        table.putBack(5)
        assertEquals(emptyMap(), table.goods())
    }

    @Test
    fun `what changes nothing gives nothing, and so does the agenda phase`() {
        val table = dealt()
        val state = table.state

        assertEquals(emptyList(), state.giveCard(leadership, ANNA))
        assertEquals(emptyList(), state.giveCard(StrategyCardId("none"), ANNA))
        assertEquals(emptyList(), state.giveCard(leadership, SeatId(7)))
        assertEquals(emptyList(), state.putCardBack(table.card(7)))
        assertEquals(emptyList(), state.swapCards(leadership, table.card(7)))

        table.everyonePasses()
        table.act { listOf(orrery.game.event.PhaseEntered(Phase.Agenda)) }
        assertEquals(emptyList(), table.state.giveCard(leadership, DAN))
    }

    @Test
    fun `an eliminated seat takes no card, but its card can be put back`() {
        val table = dealt { act { setEliminated(BEN, true) } }

        assertEquals(emptyList(), table.state.giveCard(table.card(7), BEN))
        assertEquals(emptyList(), table.state.swapCards(leadership, diplomacy))
        table.putBack(2)
        assertEquals(null, table.state.round.picks[diplomacy])
    }

    @Test
    fun `more cards than a seat picks are advised against`() {
        val table = dealt()
        val codes = table.advice { giveCard(leadership, BEN) }

        assertEquals(listOf("too-many-cards"), codes)
        assertEquals(emptyList(), table.advice { swapCards(leadership, diplomacy) })
        assertEquals(listOf(StrategyCardsSet(mapOf(leadership to null))), table.state.putCardBack(leadership))
    }
}
