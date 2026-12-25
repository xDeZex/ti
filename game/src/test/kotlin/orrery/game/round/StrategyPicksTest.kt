package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.clock.Decision
import orrery.game.clock.DecisionKind
import orrery.game.clock.deciding
import orrery.game.event.StrategyCardPicked
import orrery.game.log.setEliminated
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.EVE
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.goods
import orrery.testkit.openCard
import orrery.testkit.resolve

class StrategyPicksTest {
    private fun picking(seats: Int, speaker: SeatId = ANNA, play: Script.() -> Unit = {}) =
        game(seats, speaker = speaker, startIn = Phase.Strategy, play = play)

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

    @Test
    fun `under Checks and Balances the next to pick follows whoever picked, not who got the card`() {
        val play = picking(3) {
            openCard("checks")
            resolve(Choice.For)
        }
        val cards = play.state.setup.ruleset.strategyCards().map { it.id }
        val pickers = cards.take(6).zip(listOf(CLEO, ANNA, BEN, CLEO, ANNA, BEN)).map { (card, holder) ->
            play.state.pickingSeat().also { picker -> play.act { listOf(StrategyCardPicked(holder, card, picker)) } }
        }
        assertEquals(listOf<SeatId?>(ANNA, BEN, CLEO, ANNA, BEN, CLEO), pickers)
        assertNull(play.state.pickingSeat())
    }

    @Test
    fun `under Checks and Balances a pick goes to another seat that lacks a card, and to the picker when none does`() {
        val play = picking(3) {
            openCard("checks")
            resolve(Choice.For)
        }
        val cards = play.state.setup.ruleset.strategyCards().map { it.id }
        assertEquals(emptyList(), play.state.pick(cards[0], ANNA, to = ANNA))
        assertEquals(emptyList(), play.state.pick(cards[0], BEN, to = ANNA))
        val takers = cards.take(6).zip(listOf(BEN, ANNA, BEN, CLEO, ANNA, CLEO)).map { (card, holder) ->
            play.state.pickTakers().also { play.act { pick(card, to = holder) } }
        }
        val expected = listOf(
            listOf(BEN, CLEO),
            listOf(ANNA, CLEO),
            listOf(ANNA, BEN),
            listOf(CLEO),
            listOf(ANNA, CLEO),
            listOf(CLEO),
        )
        assertEquals(expected, takers)
        assertEquals(listOf(BEN, ANNA, BEN, CLEO, ANNA, CLEO), cards.take(6).map(play.state.round.picks::get))
    }

    @Test
    fun `a pick that does not say who made it counts for whoever got the card, as in games from before it could`() {
        val law = balanced(3)
        val cards = law.state.setup.ruleset.strategyCards().map { it.id }
        law.act { listOf(StrategyCardPicked(CLEO, cards[0])) }
        assertEquals(listOf(ANNA, BEN, ANNA, BEN, CLEO), law.state.picksToCome())
        law.act { listOf(StrategyCardPicked(ANNA, cards[1])) }
        assertEquals(listOf(BEN, ANNA, BEN, CLEO), law.state.picksToCome())
        assertEquals(Decision(DecisionKind.Pick, BEN, 1, 0), law.state.deciding())

        val given = picking(5) { pick(1) }
        given.act { giveCard(cards[0], BEN) }
        assertEquals(listOf(ANNA, CLEO, DAN, EVE), given.state.picksToCome())
        given.act { giveCard(cards[1], BEN) }
        assertEquals(listOf(ANNA, CLEO, DAN, EVE), given.state.picksToCome())
        assertEquals(Decision(DecisionKind.Pick, ANNA, 1, 0), given.state.deciding())
    }

    @Test
    fun `a pick says who made it only where that is somebody else`() {
        val law = balanced(3)
        val card = law.state.setup.ruleset.strategyCards().first().id
        assertEquals(listOf(StrategyCardPicked(BEN, card, by = ANNA)), law.state.pick(card, to = BEN))
        assertEquals(listOf(StrategyCardPicked(ANNA, card)), picking(3).state.pick(card))
    }

    private fun balanced(seats: Int) = picking(seats) {
        openCard("checks")
        resolve(Choice.For)
    }

    private fun Script.give(initiative: Int, to: SeatId) =
        act { pick(setup.ruleset.strategyCards().first { it.initiative == initiative }.id, to = to) }

    @Test
    fun `under Checks and Balances a card put back is picked again by who picked it`() {
        val play = balanced(5)
        play.give(1, CLEO)
        play.give(2, ANNA)
        play.act { putCardBack(round.picks.keys.first()) }
        assertEquals(listOf(ANNA, CLEO, DAN, EVE), play.state.picksToCome())
        play.give(3, CLEO)
        assertEquals(CLEO, play.state.pickingSeat())
    }

    @Test
    fun `under Checks and Balances a card taken in place of another is the same pick`() {
        val play = balanced(5)
        play.give(1, CLEO)
        play.act {
            val cards = setup.ruleset.strategyCards().map { it.id }
            replaceCard(cards[0], cards[1])
        }
        assertEquals(listOf(BEN, CLEO, DAN, EVE), play.state.picksToCome())
    }

    @Test
    fun `under Checks and Balances an elimination leaves the picks of the others as they are`() {
        val gone = balanced(5)
        gone.give(1, CLEO)
        gone.give(2, DAN)
        gone.act { setEliminated(ANNA, true) }
        assertEquals(listOf(CLEO, DAN), gone.state.picksToCome())

        val held = balanced(5)
        held.give(1, CLEO)
        held.give(2, DAN)
        held.act { setEliminated(CLEO, true) }
        assertEquals(listOf(ANNA, DAN, EVE), held.state.picksToCome())
    }

    @Test
    fun `without the law a pick stays with the picker`() {
        val play = picking(3)
        val card = play.state.setup.ruleset.strategyCards().first().id
        assertEquals(listOf(ANNA), play.state.pickTakers())
        assertEquals(emptyList(), play.state.pick(card, to = BEN))
    }
}
