package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.FactionId
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.event.NaaluTokenSet
import orrery.game.event.SpeakerSet
import orrery.game.round.Phase
import orrery.game.round.finishStatus
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.openCard
import orrery.testkit.resolve

/** Three seats that pick the cards of these initiative numbers, two each. The Naalu seat holds the 0 token. */
private fun picked(vararg cards: Int, speaker: SeatId = ANNA, naalu: SeatId? = null): Script {
    val seats = defaultSeats(3).map { if (it.id == naalu) it.copy(faction = FactionId("naalu")) else it }
    return Script(createGame(seats, BASE_GAME.copy(pok = true), speaker)).apply {
        pick(*cards)
        startActionPhase()
    }
}

/** Anna is speaker, Cleo is first in initiative, and both reach the target in the status phase. */
private fun statusTie() = picked(7, 6, 1, 8, 5, 2).apply {
    points(ANNA, 9)
    points(CLEO, 9)
    everyonePasses()
    points(ANNA, 1)
    points(CLEO, 1)
}

/** Who wins among seats that reach the target together. */
class TieOrderTest {
    @Test
    fun `the lower of two cards decides a status phase, and the 0 token comes before it`() {
        listOf(null to ANNA, BEN to BEN).forEach { (naalu, first) ->
            // Anna holds 7 and 1, Ben 6 and 2, Cleo 5 and 3.
            val play = picked(7, 6, 5, 1, 2, 3, naalu = naalu)
            listOf(CLEO, BEN, ANNA).forEach { play.points(it, 9) }
            play.everyonePasses()
            play.points(CLEO, 1)
            assertEquals(CLEO, play.state.contender())
            play.points(BEN, 1)
            assertEquals(BEN, play.state.contender())
            play.points(ANNA, 1)
            assertEquals(first, play.state.contender())
        }
    }

    @Test
    fun `the winner of a status phase stays when the table moves on`() {
        val play = statusTie()
        assertEquals(CLEO, play.state.contender())
        play.act { finishStatus(Phase.Agenda) }
        assertEquals(CLEO, play.state.contender())
        play.act { listOf(SpeakerSet(BEN)) }
        assertEquals(CLEO, play.state.contender())
        play.nextRound()
        play.pick(1, 2, 3, 4, 5, 6)
        play.startActionPhase()
        assertEquals(CLEO, play.state.contender())
    }

    @Test
    fun `a 0 token corrected in the status phase decides it, also when the table moves on`() {
        val play = statusTie()
        play.points(BEN, 10)
        assertEquals(CLEO, play.state.contender())
        play.act { listOf(NaaluTokenSet(BEN)) }
        assertEquals(BEN, play.state.contender())
        play.act { finishStatus(Phase.Agenda) }
        assertEquals(BEN, play.state.contender())
        play.nextRound()
        assertEquals(BEN, play.state.contender())
    }

    @Test
    fun `the agenda phase goes by the speaker, whatever cards were held, and so it stays`() {
        val play = picked(1, 7, 8, 2, 3, 4, speaker = CLEO, naalu = BEN)
        play.points(ANNA, 9)
        play.points(BEN, 9)
        play.everyonePasses()
        play.agendaPhase()
        play.openCard("seed_empire")
        play.resolve(Choice.For)
        assertEquals(ANNA, play.state.contender())
        play.endGame(ANNA)
        play.undo(2)
        assertNull(play.state.contender())
        play.redo()
        play.redo()
        play.reopen()
        assertEquals(ANNA, play.state.contender())
        play.nextRound()
        play.pick(2, 3, 1, 4, 5, 6)
        play.startActionPhase()
        assertEquals(ANNA, play.state.contender())
    }

    @Test
    fun `one act in the action phase goes by initiative`() {
        val play = picked(7, 6, 5, 8, 2, 3)
        play.points(ANNA, 9)
        play.points(BEN, 9)
        play.act { grants(listOf(ANNA, BEN).map { PointChange(it, 1, VpSource.Manual()) }) }
        assertEquals(BEN, play.state.contender())
    }
}
