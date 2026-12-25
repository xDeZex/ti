package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.StrategyCardId
import orrery.catalog.VpSourceId
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.clock.setTimer
import orrery.game.clock.timerAt
import orrery.game.event.SecondaryAnswered
import orrery.game.event.SpeakerSet
import orrery.game.log.gameSummary
import orrery.game.score.addPoints
import orrery.game.score.hasImperialPoint
import orrery.game.score.scoreImperial
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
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
    fun `an answer can be changed until the last one is in`() {
        val table = dealt {
            play(1)
            follow(BEN)
            skip(BEN)
        }
        assertEquals(mapOf(BEN to false), table.state.round.strategicAction?.answers)
        assertEquals(listOf(CLEO, DAN), table.state.secondariesOwed())
        table.undo()
        assertEquals(mapOf(BEN to true), table.state.round.strategicAction?.answers)
    }

    /** What lets a later answer replace an earlier one: an app that keeps the first shows the same game. */
    @Test
    fun `whichever answer stands, score, turn, timer and statistics are the same`() {
        fun played(answers: Script.() -> Unit) = game(seats = 4, startIn = Phase.Strategy) {
            act { setTimer(TimerRules(60_000, 60_000, 60_000, 600_000, 0)) }
            pick(1, 2, 3, 4, 5, 6, 7, 8)
            startActionPhase()
            play(1)
            now += 90_000
            follow(BEN)
            now += 40_000
            answers()
        }

        fun Script.apartFromTheMark() = state.let {
            it.copy(round = it.round.copy(strategicAction = it.round.strategicAction?.copy(answers = emptyMap())))
        }

        /** The table changes Ben's answer, which an app from before that reads as the same answer again. */
        val changed: Script.() -> Unit = { act { listOf(SecondaryAnswered(BEN, used = false)) } }
        val repeated: Script.() -> Unit = { act { listOf(SecondaryAnswered(BEN, used = true)) } }
        val new = played(changed)
        val old = played(repeated)
        assertEquals(BEN to false, new.state.round.strategicAction?.answers?.entries?.single()?.toPair())
        assertEquals(BEN to true, old.state.round.strategicAction?.answers?.entries?.single()?.toPair())
        assertEquals(old.apartFromTheMark(), new.apartFromTheMark())
        listOf(old, new).forEach { table ->
            table.follow(CLEO)
            table.skip(DAN)
            table.now += 30_000
            table.endTurn()
        }
        assertEquals(old.state, new.state)
        assertEquals(old.state.timerAt(old.now), new.state.timerAt(new.now))
        assertEquals(gameSummary(CATALOG, old.log, old.now), gameSummary(CATALOG, new.log, new.now))
    }

    @Test
    fun `an answer is not changed over one the screen had not seen`() {
        val table = dealt {
            play(1)
            follow(BEN)
        }
        assertEquals(emptyList(), table.state.answerSecondary(BEN, used = false, was = null))
    }

    @Test
    fun `Imperial gives its point once, and it is the one the score gives`() {
        val table = dealt { repeat(3) { endTurn() } }
        assertEquals(emptyList(), table.state.scoreImperial(DAN))
        table.play(8)
        assertEquals(table.state.addPoints(DAN, VpSourceId("imperial")), table.state.scoreImperial(DAN))
        assertEquals(emptyList(), table.state.scoreImperial(ANNA))
        table.act { scoreImperial(DAN) }
        assertTrue(table.state.hasImperialPoint(DAN))
        assertEquals(emptyList(), table.state.scoreImperial(DAN))
        table.undo()
        assertEquals(1, table.state.scoreImperial(DAN).size)
        table.addPoints(DAN, "imperial")
        assertEquals(emptyList(), table.state.scoreImperial(DAN))
    }

    @Test
    fun `another card gives no point`() {
        assertEquals(emptyList(), dealt { play(1) }.state.scoreImperial(ANNA))
    }

    @Test
    fun `the same answer twice is one, and the active seat has none`() {
        val table = dealt {
            play(1)
            follow(BEN)
        }
        val records = table.log.records.size
        table.follow(BEN)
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

        assertEquals(listOf("speaker-unchosen"), play.advice { closeSecondaries() })
        assertEquals(listOf("speaker-unchosen"), play.advice { endTurn() })
        assertTrue("speaker-unchosen" in play.advice { pass() })

        play.speakerTo(BEN)
        assertEquals(emptyList(), play.advice { closeSecondaries() })
        assertEquals(emptyList(), play.advice { endTurn() })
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
        fun codes() = play.advice { play(StrategyCardId("construction-original")) }
        assertEquals(listOf("second-action"), codes())
        repeat(3) { play.endTurn() }
        assertEquals(emptyList(), codes())
    }
}
