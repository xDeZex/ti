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
import orrery.game.setup.editRuleset
import orrery.game.setup.setFaction
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.game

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
    fun `a faction corrected during a turn leaves the turn and what was done in it alone`() {
        val play = table {
            deal()
            startActionPhase()
            play(1)
            follow(BEN)
        }
        val before = play.state.round
        play.act { setFaction(CLEO, FactionId("naalu")) }
        assertEquals(CLEO, play.state.zeroToken())
        assertEquals(ANNA, play.state.activeSeat())
        assertEquals(before.strategicAction, play.state.round.strategicAction)
        assertEquals(before.playedThisTurn, play.state.round.playedThisTurn)
        play.everyonesDone()
        play.endTurn()
        assertEquals(BEN, play.state.activeSeat())
        assertEquals(false, play.state.round.playedThisTurn)
        play.endTurn()
        assertEquals(CLEO, play.state.activeSeat())
    }

    @Test
    fun `taking the Naalu away from the seat on turn leaves it the turn`() {
        val play = table(naalu = CLEO) {
            deal()
            startActionPhase()
            act { setFaction(CLEO, FactionId("sol")) }
        }
        assertEquals(CLEO, play.state.activeSeat())
        play.endTurn()
        assertEquals(ANNA, play.state.activeSeat())
    }

    @Test
    fun `the token and the boxes change the order, and once a turn has ended not whose turn it is`() {
        val play = table {
            deal()
            startActionPhase()
            endTurn()
            act { giveZeroToken(ANNA) }
        }
        val active = play.state.activeSeat()
        play.act { giveZeroToken(CLEO) }
        assertEquals(active, play.state.activeSeat())
        // Anna's only card, Warfare, is another one with Thunder's Edge.
        val boxes = table {
            pick(6, 7, 8)
            startActionPhase()
            act { editRuleset(BASE_GAME.copy(thundersEdge = true)) }
        }
        assertEquals(ANNA, boxes.state.activeSeat())
    }

    @Test
    fun `without cards the first turn is the speaker's, also when the speaker is corrected`() {
        val play = table {
            startActionPhase()
            act { giveSpeaker(BEN) }
        }
        assertEquals(BEN, play.state.activeSeat())
    }

    @Test
    fun `once a turn has ended the speaker token does not move the turn`() {
        // Only Anna has a card; the others follow clockwise from the speaker.
        val play = game(seats = 4, startIn = Phase.Strategy) {
            pick(1)
            startActionPhase()
            endTurn()
        }
        assertEquals(BEN, play.state.activeSeat())

        play.act { giveSpeaker(DAN) }

        assertEquals(DAN, play.state.speaker())
        assertEquals(BEN, play.state.activeSeat())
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

    @Test
    fun `a token given by mistake is taken back`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            act { giveZeroToken(CLEO) }
        }

        play.act { giveZeroToken(null) }

        assertEquals(null, play.state.zeroToken())
        assertEquals(emptyList(), play.state.giveZeroToken(null))
    }

    @Test
    fun `before any turn has ended the first turn follows the 0 token`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            act { giveZeroToken(CLEO) }
        }

        assertEquals(CLEO, play.state.activeSeat())
    }

    @Test
    fun `once a card is played the 0 token no longer moves the turn`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 8, 3, 4, 7)
            startActionPhase()
            play(1)
        }
        play.act { giveZeroToken(CLEO) }
        assertEquals(ANNA, play.state.activeSeat())
    }
}
