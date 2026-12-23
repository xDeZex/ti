package orrery.game.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.log.summary
import orrery.testkit.ANNA
import orrery.testkit.BEN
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
    fun `the act says what moved`() {
        val play = game { counter(BEN, Counter.TradeGoods, 1) }
        val before = game().state

        assertEquals("Ben +1 trade goods", summary(before, play.log.liveActs.last()))
    }
}
