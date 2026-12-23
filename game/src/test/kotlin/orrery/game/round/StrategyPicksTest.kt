package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.game.SeatId
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.game

class StrategyPicksTest {
    private fun picking(seats: Int, speaker: SeatId = ANNA, play: Script.() -> Unit = {}) =
        game(seats, speaker = speaker, startIn = Phase.Strategy, play = play)

    private fun Script.goods() = state.setup.ruleset.strategyCards()
        .mapNotNull { card -> state.round.tradeGoods[card.id]?.let { card.initiative to it } }.toMap()

    @Test
    fun `three and four players pick twice, both times from the speaker`() {
        assertEquals(listOf(BEN, CLEO, ANNA, BEN, CLEO, ANNA), picking(3, speaker = BEN).state.picksToCome())
        assertEquals(8, picking(4).state.picksToCome().size)
    }

    @Test
    fun `from five players on everyone picks once`() = (5..8).forEach { seats ->
        assertEquals(List(seats, ::SeatId), picking(seats).state.picksToCome())
    }

    @Test
    fun `the lower of two cards decides the turn order`() {
        val play = picking(3) { pick(8, 4, 2, 1, 5, 3) }
        assertNull(play.state.pickingSeat())
        assertEquals(listOf(ANNA, CLEO, BEN), play.state.initiativeOrder())
        play.startActionPhase()
        assertEquals(ANNA, play.state.activeSeat())
        assertEquals(CLEO, play.state.nextSeat())
    }

    @Test
    fun `a taken card cannot be taken again`() {
        val play = picking(4) { pick(5, 5) }
        assertEquals(BEN, play.state.pickingSeat())
    }

    @Test
    fun `cards left over collect trade goods until they are taken`() {
        val play = picking(3) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
        }
        assertEquals(mapOf(7 to 1, 8 to 1), play.goods())
        play.everyonePasses()
        play.nextRound()
        play.pick(8, 1, 2, 3, 4, 5)
        assertEquals(mapOf(7 to 1), play.goods())
        play.startActionPhase()
        assertEquals(mapOf(6 to 1, 7 to 2), play.goods())
        play.undo()
        assertEquals(mapOf(7 to 1), play.goods())
    }

    @Test
    fun `a table that picks no cards plays clockwise from the speaker`() {
        val play = picking(4, speaker = CLEO) { startActionPhase() }
        assertEquals(CLEO, play.state.activeSeat())
        assertEquals(DAN, play.state.nextSeat())
        assertEquals(emptyMap(), play.goods())
    }
}
