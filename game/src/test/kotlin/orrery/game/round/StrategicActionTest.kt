package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.StrategyCardId
import orrery.game.SeatId
import orrery.game.event.SpeakerSet
import orrery.game.log.Command
import orrery.game.log.advise
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.game

class StrategicActionTest {
    /** Four seats, speaker Anna: Anna holds 1 and 5, Ben 2 and 6, Cleo 3 (Politics) and 7, Dan 4 and 8. */
    private fun dealt(play: Script.() -> Unit = {}) = game(seats = 4, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6, 7, 8)
        startActionPhase()
        play()
    }

    private fun Script.speakerTo(seat: SeatId) = act { listOf(SpeakerSet(seat)) }

    private fun Script.playedInitiatives() = state.setup.ruleset.strategyCards()
        .filter { it.id in state.round.played }.map { it.initiative }

    /** Anna and Ben end their turns, then Cleo plays Politics. */
    private fun politics() = dealt {
        endTurn()
        endTurn()
        play(3)
    }

    @Test
    fun `playing a card opens a strategic action and uses the card up`() {
        val table = dealt { play(1) }
        val action = assertNotNull(table.state.round.strategicAction)
        assertEquals(ANNA, action.seat)
        assertEquals(listOf(1), table.playedInitiatives())
        assertEquals(listOf(5), table.state.unplayedCards(ANNA).map { it.initiative })
        assertEquals(ANNA, table.state.activeSeat())
    }

    @Test
    fun `followers go clockwise from the active seat's left`() {
        val table = dealt {
            endTurn()
            endTurn()
            play(3)
        }
        assertEquals(listOf(DAN, ANNA, BEN), table.state.followers())
        assertEquals(listOf(DAN, ANNA, BEN), table.state.secondariesOwed())
    }

    @Test
    fun `a seat that has passed still follows`() {
        val table = dealt {
            pass()
            play(2)
        }
        assertEquals(listOf(CLEO, DAN, ANNA), table.state.followers())
        table.follow(ANNA)
        assertEquals(listOf(CLEO, DAN), table.state.secondariesOwed())
    }

    @Test
    fun `answers may come in any order and the last one closes the action`() {
        val table = dealt {
            play(1)
            follow(DAN)
            skip(BEN)
        }
        assertEquals(listOf(CLEO), table.state.secondariesOwed())
        assertEquals(mapOf(DAN to true, BEN to false), table.state.round.strategicAction?.answers)
        table.follow(CLEO)
        assertNull(table.state.round.strategicAction)
        assertEquals(ANNA, table.state.activeSeat())
    }

    @Test
    fun `a seat answers once and the active seat not at all`() {
        val table = dealt {
            play(1)
            follow(BEN)
        }
        val records = table.log.records.size
        table.skip(BEN)
        table.follow(ANNA)
        assertEquals(records, table.log.records.size)
        assertEquals(mapOf(BEN to true), table.state.round.strategicAction?.answers)
    }

    @Test
    fun `everyone's done closes the action`() {
        val table = dealt {
            play(1)
            follow(BEN)
            everyonesDone()
        }
        assertNull(table.state.round.strategicAction)
        assertEquals(emptyList(), table.state.secondariesOwed())
        assertEquals(listOf(1), table.playedInitiatives())
    }

    @Test
    fun `ending the turn closes the action`() {
        val table = dealt {
            play(1)
            endTurn()
        }
        assertNull(table.state.round.strategicAction)
        assertEquals(BEN, table.state.activeSeat())
        assertEquals(listOf(1), table.playedInitiatives())
    }

    @Test
    fun `Politics stays open until the speaker is given`() {
        val table = politics()
        listOf(DAN, ANNA, BEN).forEach { table.follow(it) }
        assertNotNull(table.state.round.strategicAction)
        assertTrue(table.state.speakerOwed())
        table.speakerTo(DAN)
        assertNull(table.state.round.strategicAction)
        assertEquals(DAN, table.state.speaker())
    }

    @Test
    fun `Politics with the speaker given first closes on the last answer`() {
        val table = politics()
        table.speakerTo(BEN)
        assertEquals(BEN, table.state.speaker())
        assertEquals(listOf(DAN, ANNA, BEN), table.state.secondariesOwed())
        listOf(DAN, ANNA, BEN).forEach { table.follow(it) }
        assertNull(table.state.round.strategicAction)
    }

    @Test
    fun `a card that does not move the speaker owes no speaker`() {
        val table = dealt { play(1) }
        assertEquals(false, table.state.speakerOwed())
    }

    @Test
    fun `the speaker given with Politics picks first in the next round`() {
        val table = politics()
        table.speakerTo(DAN)
        table.everyonesDone()
        table.everyonePasses()
        table.nextRound()
        assertEquals(DAN, table.state.speaker())
        assertEquals(DAN, table.state.pickingSeat())
        table.startActionPhase()
        table.everyonePasses()
        table.nextRound()
        assertEquals(DAN, table.state.speaker())
    }

    @Test
    fun `a card cannot be played twice`() {
        val table = dealt {
            play(1)
            everyonesDone()
            endTurn()
            endTurn()
            endTurn()
            endTurn()
        }
        assertEquals(ANNA, table.state.activeSeat())
        table.play(1)
        assertNull(table.state.round.strategicAction)
        assertEquals(listOf(1), table.playedInitiatives())
    }

    @Test
    fun `a card held by another seat, or by nobody, cannot be played`() {
        val table = dealt { play(2) }
        assertNull(table.state.round.strategicAction)
        assertEquals(emptyList(), table.playedInitiatives())

        val bare = game(seats = 6) { play(1) }
        assertNull(bare.state.round.strategicAction)
        assertEquals(emptyList(), bare.playedInitiatives())
    }

    @Test
    fun `ending Politics while the speaker choice is owed is advised against`() {
        val play = politics()
        fun codes(command: Command) = advise(play.state, play.state.setup.ruleset, play.state.command()).map { it.code }

        assertEquals(listOf("speaker-unchosen"), codes { closeSecondaries() })
        assertEquals(listOf("speaker-unchosen"), codes { endTurn() })
        assertTrue("speaker-unchosen" in codes { pass() })

        play.speakerTo(BEN)
        assertEquals(emptyList(), codes { closeSecondaries() })
        assertEquals(emptyList(), codes { endTurn() })
    }

    @Test
    fun `cards are unplayed again in the next round`() {
        val table = dealt {
            play(1)
            everyonesDone()
        }
        table.everyonePasses()
        table.nextRound()
        assertEquals(Phase.Strategy, table.state.round.phase)
        assertEquals(emptyList(), table.playedInitiatives())
    }

    @Test
    fun `a second strategy card in one turn gets advice, one in the next turn does not`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            play(1)
            everyonesDone()
        }
        fun codes() = play.state.run {
            advise(this, setup.ruleset, play(StrategyCardId("construction-original"))).map { it.code }
        }
        assertEquals(listOf("second-action"), codes())
        repeat(3) { play.endTurn() }
        assertEquals(emptyList(), codes())
    }
}
