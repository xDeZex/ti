package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.StrategyCardId
import orrery.game.log.summary
import orrery.game.setup.editRuleset
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.Script
import orrery.testkit.game

/** Thunder's Edge brings its own Construction and Warfare. */
class RulesetCardsTest {
    private val withEdge = BASE_GAME.copy(thundersEdge = true)

    private fun Script.initiatives(cards: Iterable<StrategyCardId>) = cards.map { id ->
        state.setup.ruleset.strategyCards().first { it.id == id }.initiative
    }.sorted()

    @Test
    fun `picks, goods and the card being played survive the change of boxes, both ways`() {
        val table = game(seats = 6, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 7)
            startActionPhase()
            everyonePasses()
            nextRound()
            pick(6, 1, 2, 3, 4, 5)
            startActionPhase()
            endTurn()
            endTurn()
            endTurn()
            endTurn()
            endTurn()
            play(6)
        }
        fun seen() = table.state.run {
            listOf(
                table.initiatives(round.picks.keys),
                table.initiatives(round.tradeGoods.keys),
                table.initiatives(round.played),
                table.initiatives(listOfNotNull(round.strategicAction?.card)),
            )
        }
        val before = seen()

        table.act { editRuleset(withEdge) }
        assertEquals(before, seen())
        assertEquals(ANNA, table.state.activeSeat())

        table.act { editRuleset(BASE_GAME) }
        assertEquals(before, seen())
    }

    @Test
    fun `only cards in use are renamed, and the timeline does not list it`() {
        val state = game(seats = 6).state
        assertEquals(1, state.editRuleset(withEdge).size)

        val table = game(seats = 6, startIn = Phase.Strategy) { pick(4) }
        val before = table.state
        table.act { editRuleset(withEdge) }
        val act = table.log.liveActs.last()

        assertEquals(2, act.events.size)
        assertEquals(summary(before, act.copy(events = act.events.take(1))), summary(before, act))
    }
}
