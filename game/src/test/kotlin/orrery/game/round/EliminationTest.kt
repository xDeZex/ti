package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.choices
import orrery.game.agenda.laws
import orrery.game.agenda.nonVoters
import orrery.game.agenda.openAgenda
import orrery.game.agenda.playRider
import orrery.game.agenda.voter
import orrery.game.agenda.votingOrder
import orrery.game.event.ActiveSeatSet
import orrery.game.event.EliminatedSet
import orrery.game.event.SpeakerSet
import orrery.game.log.setActiveSeat
import orrery.game.log.setEliminated
import orrery.game.log.setPassed
import orrery.game.setup.seatsPlaying
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.EVE
import orrery.testkit.FINN
import orrery.testkit.Script
import orrery.testkit.eliminate
import orrery.testkit.game
import orrery.testkit.goods
import orrery.testkit.openCard
import orrery.testkit.removeLaw
import orrery.testkit.resolve
import orrery.testkit.scores

private fun Script.restore(seat: SeatId) = act { setEliminated(seat, false) }

class EliminationTest {
    @Test
    fun `an eliminated seat picks no strategy card`() {
        val play = game(seats = 6, startIn = Phase.Strategy) { eliminate(BEN) }
        assertEquals(listOf(ANNA, CLEO, DAN, EVE, FINN), play.state.picksToCome())
        assertFalse(BEN in play.state.initiativeOrder())
    }

    @Test
    fun `a table that began with five or more still picks one card each when four are left`() {
        val play = game(seats = 5, startIn = Phase.Strategy) { eliminate(BEN) }
        assertEquals(listOf(ANNA, CLEO, DAN, EVE), play.state.picksToCome())
    }

    @Test
    fun `a mark can be taken back`() {
        val play = game(seats = 3) {
            eliminate(BEN)
            restore(BEN)
        }
        assertEquals(3, play.state.seatsPlaying().size)
        assertEquals(listOf(ANNA, BEN, CLEO), play.state.initiativeOrder())
    }

    @Test
    fun `nothing for an unknown seat, no change or a game that is over`() {
        val play = game(seats = 3)
        assertTrue(play.state.setEliminated(SeatId(7), true).isEmpty())
        assertTrue(play.state.setEliminated(ANNA, false).isEmpty())
        play.endGame(ANNA)
        assertTrue(play.state.setEliminated(BEN, true).isEmpty())
    }

    @Test
    fun `turns go round an eliminated seat, also the one after whose turn it stood`() {
        val play = game(seats = 4) {
            endTurn()
            eliminate(BEN)
        }
        assertEquals(CLEO, play.state.activeSeat())
        play.eliminate(ANNA)
        play.endTurn()
        assertEquals(DAN, play.state.activeSeat())
        play.endTurn()
        assertEquals(CLEO, play.state.activeSeat())
    }

    @Test
    fun `eliminating the seat whose turn it is moves the turn on`() {
        val play = game(seats = 4, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6, 7, 8)
            startActionPhase()
            play(1)
            everyonesDone()
            act { giveSpeaker(CLEO) }
            eliminate(ANNA)
        }
        assertEquals(BEN, play.state.activeSeat())
        assertFalse(play.state.round.playedThisTurn)
    }

    @Test
    fun `eliminating the holder of the 0 token leaves the turn with the seat that has it`() {
        // Order Cleo 0, Anna 1, Ben 3; without the token Cleo's 2 puts it between the others.
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 3, 2, 4, 5, 6)
            act { giveZeroToken(CLEO) }
            startActionPhase()
            endTurn()
        }
        assertEquals(ANNA, play.state.activeSeat())

        play.eliminate(CLEO)

        assertEquals(ANNA, play.state.activeSeat())
        play.endTurn()
        assertEquals(BEN, play.state.activeSeat())
    }

    @Test
    fun `eliminating the last seat still to pass leaves the way to the status phase`() {
        val play = game(seats = 3) {
            endTurn()
            pass()
            pass()
            eliminate(ANNA)
        }
        assertNull(play.state.activeSeat())
        assertTrue(play.state.startStatusPhase().isNotEmpty())
    }

    @Test
    fun `an eliminated seat cannot be given the turn, the speaker token or the 0 token`() {
        val play = game(seats = 3) { eliminate(CLEO) }
        assertTrue(play.state.setActiveSeat(CLEO).isEmpty())
        assertTrue(play.state.setPassed(CLEO, true).isEmpty())
        assertTrue(play.state.giveSpeaker(CLEO).isEmpty())
        assertTrue(play.state.giveZeroToken(CLEO).isEmpty())
    }

    @Test
    fun `the speaker token passes to the next seat still playing on the left`() {
        val play = game(seats = 4) {
            eliminate(BEN)
            eliminate(ANNA)
        }
        assertEquals(CLEO, play.state.speaker())
    }

    @Test
    fun `an eliminated seat owes no secondary, and one that was waited for alone ends the action`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(2, 3, 4, 5, 6, 7)
            startActionPhase()
            play(2)
            follow(BEN)
        }
        play.eliminate(CLEO)
        assertNull(play.state.round.strategicAction)
        assertEquals(ANNA, play.state.activeSeat())
    }

    @Test
    fun `eliminating the seat that plays a card ends it and moves the turn on`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(2, 3, 4, 5, 6, 7)
            startActionPhase()
            play(2)
            eliminate(ANNA)
        }
        assertNull(play.state.round.strategicAction)
        assertEquals(BEN, play.state.activeSeat())
    }

    @Test
    fun `a speaker choice still owed by another seat's card is not taken for given`() {
        val play = game(seats = 4, speaker = CLEO, startIn = Phase.Strategy) {
            // Cleo picks first, so Anna, third to pick, takes Politics.
            pick(2, 4, 3, 1, 5, 6, 7, 8)
            startActionPhase()
        }
        while (play.state.activeSeat() != ANNA) play.endTurn()
        play.play(3)
        play.eliminate(CLEO)
        assertEquals(DAN, play.state.speaker())
        assertTrue(play.state.speakerOwed())
        play.act { giveSpeaker(BEN) }
        assertFalse(play.state.speakerOwed())
    }

    @Test
    fun `putting a seat back does not take the turn from the one that has it`() {
        val play = game(seats = 4) {
            endTurn()
            eliminate(BEN)
        }
        assertEquals(CLEO, play.state.activeSeat())
        play.restore(BEN)
        assertEquals(CLEO, play.state.activeSeat())
    }

    /** Order Anna 1, Ben 2, Cleo 3 (Politics), Dan 4. Ben is out, so Cleo plays after Anna. */
    private fun politicsWithoutBen(play: Script.() -> Unit = {}) = game(seats = 4, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6, 7, 8)
        startActionPhase()
        eliminate(BEN)
        endTurn()
        play(3)
        play()
    }

    @Test
    fun `a seat put back leaves an open strategy card and the turn with the seat that has them`() {
        val play = politicsWithoutBen()

        play.restore(BEN)

        assertEquals(CLEO, play.state.activeSeat())
        assertEquals(CLEO, play.state.round.strategicAction?.seat)
        assertTrue(BEN in play.state.secondariesOwed())
        assertTrue(play.state.speakerOwed())
    }

    @Test
    fun `a seat put back does not undo that the turn's card was played`() {
        val play = politicsWithoutBen { everyonesDone() }

        play.restore(BEN)

        assertEquals(CLEO, play.state.activeSeat())
        assertTrue(play.state.round.playedThisTurn)
    }

    /** Ben is eliminated and Cleo has passed, so Anna, who has played her card, has the only turn left. */
    private fun lastTurnPlayed(play: Script.() -> Unit) = game(seats = 3, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        eliminate(BEN)
        act { setPassed(CLEO, true) }
        play(1)
        play()
    }

    @Test
    fun `a seat put back when nobody has the turn gets a fresh one`() {
        val passed = lastTurnPlayed { act { setPassed(ANNA, true) } }
        val eliminated = lastTurnPlayed { eliminate(ANNA) }
        for (play in listOf(passed, eliminated)) {
            assertNull(play.state.activeSeat())

            play.restore(BEN)

            assertEquals(BEN, play.state.activeSeat())
            assertFalse(play.state.round.playedThisTurn)
            assertNull(play.state.round.strategicAction)
        }
    }

    @Test
    fun `the last seat eliminated by mistake comes back to the turn it had`() {
        val play = lastTurnPlayed { eliminate(ANNA) }

        play.restore(ANNA)

        assertEquals(ANNA, play.state.activeSeat())
        assertTrue(play.state.round.playedThisTurn)
    }

    @Test
    fun `an eliminated seat neither votes nor is elected nor plays a rider`() {
        val play = game(seats = 4, startIn = Phase.Agenda) {
            eliminate(BEN)
            act { openAgenda("Someone", AgendaType.Directive, AgendaOutcome.ElectPlayer) }
        }
        val playing = listOf(CLEO, DAN, ANNA)
        assertEquals(playing, play.state.votingOrder())
        assertEquals(CLEO, play.state.voter())
        assertTrue(play.state.nonVoters().isEmpty())
        assertEquals(listOf(ANNA, CLEO, DAN).map { Choice.Player(it) }, play.state.choices())
        assertTrue(play.state.playRider(BEN, Choice.Player(ANNA)).isEmpty())
    }

    @Test
    fun `a speaker whose turn it is leaves with token and turn moved on in one act`() {
        val play = game(seats = 3)
        assertEquals(
            listOf(EliminatedSet(ANNA, true), SpeakerSet(BEN), ActiveSeatSet(BEN)),
            play.state.setEliminated(ANNA, true),
        )
    }

    @Test
    fun `an eliminated seat's strategy card is back on the table`() {
        val play = game(seats = 6, startIn = Phase.Strategy) {
            pick(1)
            eliminate(ANNA)
        }
        assertEquals(emptyMap(), play.state.round.picks)
        play.pick(1)
        assertEquals(listOf(BEN), play.state.round.picks.values.toList())
    }

    @Test
    fun `the trade goods an eliminated seat collected with its card do not come back`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(2, 3, 4, 5, 6, 7)
            startActionPhase()
            everyonePasses()
            finishStatus()
            pick(1)
            eliminate(ANNA)
        }
        assertEquals(mapOf(8 to 1), play.goods().filterKeys { it == 1 || it == 8 })
    }

    @Test
    fun `an eliminated player's laws are discarded`() {
        val play = game(seats = 4) {
            openCard("minister_war")
            resolve(Choice.Player(BEN))
            openCard("minister_peace")
            resolve(Choice.Player(CLEO))
            eliminate(BEN)
        }
        assertEquals(listOf(Choice.Player(CLEO)), play.state.laws().map { it.elected })
    }

    @Test
    fun `a card with a point goes with whoever holds it now`() {
        val play = game(seats = 4) {
            openCard("shard_of_the_throne")
            resolve(Choice.Player(BEN))
        }
        play.transfer(play.state.score.grants.single().id, CLEO)

        play.eliminate(BEN)
        assertEquals(1, play.state.laws().size)
        play.eliminate(CLEO)
        assertEquals(emptyList(), play.state.laws())
    }

    @Test
    fun `a card voted on again is no longer that of whoever has kept its point`() {
        val play = game(seats = 4) {
            openCard("shard_of_the_throne")
            resolve(Choice.Player(BEN))
            removeLaw(state.laws().single().id)
            openCard("shard_of_the_throne")
            resolve(Choice.Player(CLEO))
        }
        assertEquals(listOf(0, 1, 1), play.scores())

        play.eliminate(BEN)
        assertEquals(listOf(Choice.Player(CLEO)), play.state.laws().map { it.elected })
        play.eliminate(CLEO)
        assertEquals(emptyList(), play.state.laws())
    }
}
