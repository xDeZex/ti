package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.game.SeatId
import orrery.game.event.SpeakerSet
import orrery.game.event.VpGranted
import orrery.game.score.VpSource
import orrery.game.score.nextGrant
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.EVE
import orrery.testkit.FINN
import orrery.testkit.GRETA
import orrery.testkit.HUGO
import orrery.testkit.Script
import orrery.testkit.game

/** Whole rounds as a table plays them, with no correction anywhere. */
class WholeRoundsTest {
    private fun Script.goods() = state.setup.ruleset.strategyCards()
        .mapNotNull { card -> state.round.tradeGoods[card.id]?.let { card.initiative to it } }.toMap()

    private fun Script.assertAt(number: Int, phase: Phase, speaker: SeatId) {
        assertEquals(number, state.round.number)
        assertEquals(phase, state.round.phase)
        assertEquals(speaker, state.speaker())
    }

    /**
     * Every turn plays the seat's lowest unplayed card, which everyone follows, or else passes. Whoever plays
     * Politics gives the speaker token to [newSpeaker]. Returns who was active, turn by turn.
     */
    private fun Script.actionPhase(newSpeaker: SeatId): List<SeatId> {
        val turns = mutableListOf<SeatId>()
        while (state.round.phase == Phase.Action) {
            assertTrue(turns.size < 50, "the action phase does not end")
            val seat = checkNotNull(state.activeSeat())
            turns += seat
            val card = state.unplayedCards(seat).firstOrNull()
            if (card == null) {
                pass()
            } else {
                play(card.initiative)
                if (card.movesSpeaker) act { listOf(SpeakerSet(newSpeaker)) }
                state.followers().forEach { follow(it) }
                assertNull(state.round.strategicAction)
                endTurn()
            }
        }
        return turns
    }

    private fun Script.statusPhase() {
        StatusStep.entries.forEach { step -> act { finishStep(step) } }
        assertEquals(emptyList(), state.stepsToDo())
        finishStatus()
    }

    private fun Script.takeCustodians(seat: SeatId) =
        act { listOf(VpGranted(nextGrant(), seat, VpSource.Custodians, 1)) }

    /** Picks, checks who was asked and what was left over, and starts the action phase. */
    private fun Script.strategyPhase(asked: List<SeatId>, initiatives: List<Int>, goods: Map<Int, Int>) {
        val pickers = initiatives.map { initiative ->
            checkNotNull(state.pickingSeat()).also { pick(initiative) }
        }
        assertEquals(asked, pickers)
        assertNull(state.pickingSeat())
        startActionPhase()
        assertEquals(goods, goods())
    }

    @Test
    fun `three seats play three rounds`() {
        val play = game(seats = 3, startIn = Phase.Strategy)
        play.assertAt(1, Phase.Strategy, ANNA)
        val fromAnna = listOf(ANNA, BEN, CLEO, ANNA, BEN, CLEO)

        play.strategyPhase(fromAnna, listOf(3, 1, 5, 8, 6, 2), mapOf(4 to 1, 7 to 1))
        val first = listOf(BEN, CLEO, ANNA)
        assertEquals(first + first + first, play.actionPhase(newSpeaker = CLEO))
        play.assertAt(1, Phase.Status, CLEO)
        play.statusPhase()
        play.assertAt(2, Phase.Strategy, CLEO)

        val fromCleo = listOf(CLEO, ANNA, BEN, CLEO, ANNA, BEN)
        play.strategyPhase(fromCleo, listOf(4, 7, 3, 1, 2, 5), mapOf(6 to 1, 8 to 1))
        play.takeCustodians(CLEO)
        val second = listOf(CLEO, ANNA, BEN)
        assertEquals(second + second + second, play.actionPhase(newSpeaker = ANNA))
        play.statusPhase()
        play.assertAt(2, Phase.Agenda, ANNA)
        play.nextRound()
        play.assertAt(3, Phase.Strategy, ANNA)

        play.strategyPhase(fromAnna, listOf(6, 8, 1, 2, 3, 4), mapOf(5 to 1, 7 to 1))
        play.assertAt(3, Phase.Action, ANNA)
        assertEquals(CLEO, play.state.activeSeat())
    }

    @Test
    fun `four seats play two rounds`() {
        val play = game(seats = 4, speaker = BEN, startIn = Phase.Strategy)

        val fromBen = listOf(BEN, CLEO, DAN, ANNA, BEN, CLEO, DAN, ANNA)
        play.strategyPhase(fromBen, listOf(8, 7, 6, 5, 4, 3, 2, 1), emptyMap())
        val first = listOf(ANNA, DAN, CLEO, BEN)
        assertEquals(first + first + first, play.actionPhase(newSpeaker = DAN))
        play.statusPhase()
        play.assertAt(2, Phase.Strategy, DAN)

        val fromDan = listOf(DAN, ANNA, BEN, CLEO, DAN, ANNA, BEN, CLEO)
        play.strategyPhase(fromDan, listOf(1, 3, 2, 4, 8, 5, 7, 6), emptyMap())
        val second = listOf(DAN, BEN, ANNA, CLEO)
        assertEquals(second + second + second, play.actionPhase(newSpeaker = BEN))
        play.statusPhase()
        play.assertAt(3, Phase.Strategy, BEN)
        assertEquals(BEN, play.state.pickingSeat())
    }

    @Test
    fun `six seats play two rounds`() {
        val play = game(seats = 6, speaker = CLEO, startIn = Phase.Strategy)

        val fromCleo = listOf(CLEO, DAN, EVE, FINN, ANNA, BEN)
        play.strategyPhase(fromCleo, listOf(6, 3, 8, 1, 4, 7), mapOf(2 to 1, 5 to 1))
        val first = listOf(FINN, DAN, ANNA, CLEO, BEN, EVE)
        assertEquals(first + first, play.actionPhase(newSpeaker = EVE))
        play.takeCustodians(FINN)
        play.statusPhase()
        play.assertAt(1, Phase.Agenda, EVE)
        play.nextRound()
        play.assertAt(2, Phase.Strategy, EVE)
        assertEquals(mapOf(2 to 1, 5 to 1), play.goods())

        val fromEve = listOf(EVE, FINN, ANNA, BEN, CLEO, DAN)
        play.strategyPhase(fromEve, listOf(5, 2, 3, 1, 8, 4), mapOf(6 to 1, 7 to 1))
        val second = listOf(BEN, FINN, ANNA, DAN, EVE, CLEO)
        assertEquals(second + second, play.actionPhase(newSpeaker = ANNA))
        play.statusPhase()
        play.assertAt(2, Phase.Agenda, ANNA)
        play.nextRound()
        play.assertAt(3, Phase.Strategy, ANNA)
    }

    @Test
    fun `eight seats play two rounds`() {
        val play = game(seats = 8, speaker = HUGO, startIn = Phase.Strategy)

        val fromHugo = listOf(HUGO, ANNA, BEN, CLEO, DAN, EVE, FINN, GRETA)
        play.strategyPhase(fromHugo, listOf(2, 4, 6, 8, 1, 3, 5, 7), emptyMap())
        val first = listOf(DAN, HUGO, EVE, ANNA, FINN, BEN, GRETA, CLEO)
        assertEquals(first + first, play.actionPhase(newSpeaker = BEN))
        play.statusPhase()
        play.assertAt(2, Phase.Strategy, BEN)

        val fromBen = listOf(BEN, CLEO, DAN, EVE, FINN, GRETA, HUGO, ANNA)
        play.strategyPhase(fromBen, listOf(8, 7, 6, 5, 4, 3, 2, 1), emptyMap())
        val second = listOf(ANNA, HUGO, GRETA, FINN, EVE, DAN, CLEO, BEN)
        assertEquals(second + second, play.actionPhase(newSpeaker = FINN))
        play.statusPhase()
        play.assertAt(3, Phase.Strategy, FINN)
    }
}
