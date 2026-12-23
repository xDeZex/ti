package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.FactionId
import orrery.game.SeatId
import orrery.game.event.NaaluTokenSet
import orrery.game.event.PhaseEntered
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script

class InitiativeTest {
    /** Three seats in the strategy phase, speaker Anna; [naalu] plays the faction that owns the 0 token. */
    private fun table(naalu: SeatId? = null, play: Script.() -> Unit = {}): Script {
        val seats = defaultSeats(3).map { if (it.id == naalu) it.copy(faction = FactionId("naalu")) else it }
        return Script(createGame(seats, BASE_GAME)).apply(play)
    }

    /** Anna holds 1 and 3, Ben 2 and 4, Cleo 8 and 7. */
    private fun Script.deal() = pick(1, 2, 8, 3, 4, 7)

    private fun Script.giveToken(seat: SeatId?) = act { listOf(NaaluTokenSet(seat)) }

    @Test
    fun `without the token the lowest card decides`() {
        val play = table { deal() }
        assertNull(play.state.zeroToken())
        assertEquals(listOf(1, 2, 7), listOf(ANNA, BEN, CLEO).map { play.state.initiative(it) })
    }

    @Test
    fun `the Naalu seat goes first with initiative 0 whatever its two cards are`() {
        val play = table(naalu = CLEO) {
            deal()
            startActionPhase()
        }
        assertEquals(CLEO, play.state.zeroToken())
        assertEquals(0, play.state.initiative(CLEO))
        assertEquals(listOf(CLEO, ANNA, BEN), play.state.initiativeOrder())
        assertEquals(CLEO, play.state.activeSeat())
    }

    @Test
    fun `a token given by hand puts its holder first`() {
        val play = table {
            deal()
            startActionPhase()
            giveToken(BEN)
        }
        assertEquals(0, play.state.initiative(BEN))
        assertEquals(listOf(BEN, ANNA, CLEO), play.state.initiativeOrder())
    }

    @Test
    fun `a borrowed token counts for the borrower and not for its owner`() {
        val play = table(naalu = CLEO) {
            deal()
            giveToken(BEN)
            startActionPhase()
        }
        assertEquals(7, play.state.initiative(CLEO))
        assertEquals(listOf(BEN, ANNA, CLEO), play.state.initiativeOrder())
    }

    @Test
    fun `a borrowed token returns to its owner's faction with the next round`() {
        val play = table(naalu = CLEO) {
            giveToken(BEN)
            startActionPhase()
            everyonePasses()
            nextRound()
        }
        assertEquals(2, play.state.round.number)
        assertEquals(CLEO, play.state.zeroToken())
        play.undo()
        assertEquals(BEN, play.state.zeroToken())
    }

    @Test
    fun `a token set by hand stays when nobody plays its faction`() {
        val play = table {
            giveToken(BEN)
            startActionPhase()
            everyonePasses()
            nextRound()
            startActionPhase()
            everyonePasses()
            nextRound()
        }
        assertEquals(3, play.state.round.number)
        assertEquals(BEN, play.state.zeroToken())
    }

    @Test
    fun `putting the token back returns it to its owner, or to nobody`() {
        val owned = table(naalu = CLEO) {
            giveToken(ANNA)
            giveToken(null)
        }
        assertEquals(CLEO, owned.state.zeroToken())
        val unowned = table {
            giveToken(ANNA)
            giveToken(null)
        }
        assertNull(unowned.state.zeroToken())
    }

    @Test
    fun `the token orders nobody once the strategy cards are returned for the agenda phase`() {
        val play = table(naalu = CLEO) {
            deal()
            startActionPhase()
            act { listOf(PhaseEntered(Phase.Agenda)) }
        }
        assertEquals(listOf(ANNA, BEN, CLEO), play.state.initiativeOrder())
    }
}
