package orrery.game.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.FactionId
import orrery.catalog.GalacticEventId
import orrery.catalog.PlanetId
import orrery.catalog.RulesetConfig
import orrery.game.log.summary
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.counter
import orrery.testkit.game

class CountersTest {
    @Test
    fun `a counter moves for one seat only, and undoes`() {
        val play = game { counter(BEN, Counter.TradeGoods, 3) }

        assertEquals(3, play.state.count(BEN, Counter.TradeGoods))
        assertEquals(0, play.state.count(ANNA, Counter.TradeGoods))
        play.undo()
        assertEquals(0, play.state.count(BEN, Counter.TradeGoods))
    }

    @Test
    fun `command pools start at three, three and two`() {
        val state = game().state

        assertEquals(
            listOf(3, 3, 2),
            listOf(Counter.Tactic, Counter.Fleet, Counter.Strategy).map {
                state.count(ANNA, it)
            },
        )
    }

    @Test
    fun `a counter does not go below zero and an empty tap leaves no act`() {
        val play = game { counter(ANNA, Counter.TradeGoods, -1) }

        assertEquals(1, play.log.liveActs.size)
    }

    @Test
    fun `each space station held raises the commodity limit by one`() {
        val play = sheets(EDGE_GAME)
        assertEquals(6, play.state.commodityCap(BEN))
        play.act { gainPlanet(BEN, PlanetId("oluzstation")) }
        assertEquals(7, play.state.commodityCap(BEN))
        assertNull(play.state.commodityAdvice(BEN, 7))
        assertEquals("commodities.overCap", play.state.commodityAdvice(BEN, 8)?.code)
    }

    @Test
    fun `Age of Commerce has no commodity limit`() {
        val state = sheets(EDGE_GAME.copy(galacticEvents = setOf(GalacticEventId("age_commerce")))).state
        assertNull(state.commodityCap(BEN))
        assertNull(state.commodityAdvice(BEN, 99))
    }

    /** Anna plays Sol, Ben plays Hacan. */
    private fun sheets(ruleset: RulesetConfig): Script {
        val factions = listOf("sol", "hacan")
        val seats = defaultSeats(3).mapIndexed { index, seat ->
            seat.copy(faction = factions.getOrNull(index)?.let(::FactionId))
        }
        return Script(createGame(seats, ruleset))
    }

    @Test
    fun `the act says what moved`() {
        val play = game { counter(BEN, Counter.TradeGoods, 1) }
        val before = game().state

        assertEquals("Ben +1 trade goods", summary(before, play.log.liveActs.last()))
    }
}
