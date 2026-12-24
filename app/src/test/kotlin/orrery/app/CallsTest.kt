package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.playing
import orrery.combat.Play
import orrery.combat.Side
import orrery.game.GameId
import orrery.game.SeatId
import orrery.game.round.Phase
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda

class CallsTest {
    /** A device for the players of [mine], from the moment the game stands as [script] has it. */
    private class Device(private val script: Script, private val mine: Set<SeatId>) {
        private var before = script.state
        var call: Call? = null
            private set

        fun sees(here: Boolean = false, change: Script.() -> Unit): Call? {
            script.change()
            call = callAfter(call, before, script.state, mine, here, script.log.records.size)
            before = script.state
            return call
        }

        fun opens(): Call? = callAfter(null, null, script.state, mine, here = false, moment = 1)
    }

    @Test
    fun `a turn calls when it comes, and until it is over`() {
        val ben = Device(game(seats = 3), setOf(BEN))
        assertEquals("Ben: your turn", ben.sees { endTurn() }?.words)
        val first = assertNotNull(ben.call)
        assertEquals(first, ben.sees { points(CLEO, 1) }, "something else is no new call")
        assertNull(ben.sees { endTurn() })
        assertNotEquals(first.key, ben.sees { repeat(2) { endTurn() } }?.key)
    }

    @Test
    fun `nobody is called for others, nor on the shared table`() {
        val table = Device(game(seats = 3), emptySet())
        assertNull(table.sees { endTurn() })
        assertNull(table.opens())
        assertNull(Device(game(seats = 3), setOf(CLEO)).sees { endTurn() })
    }

    @Test
    fun `what is done on this very device does not call`() {
        val both = Device(game(seats = 3), setOf(ANNA, BEN))
        assertNull(both.sees(here = true) { endTurn() })
        assertNull(both.sees { points(CLEO, 1) }, "and not later either")
    }

    @Test
    fun `an undo ends a call, and one that brings the turn back calls anew`() {
        val ben = Device(game(seats = 3), setOf(BEN))
        val first = assertNotNull(ben.sees { endTurn() })
        assertNull(ben.sees { undo() })
        assertNotEquals(first.key, assertNotNull(ben.sees { redo() }).key)
        assertNull(ben.sees { endTurn() })
        assertNotNull(ben.sees { undo() })
    }

    @Test
    fun `an opened game calls for what it waits for now`() {
        assertEquals("Anna: your turn", Device(game(seats = 3), setOf(ANNA)).opens()?.words)
        assertNull(Device(game(seats = 3), setOf(BEN)).opens())
    }

    @Test
    fun `a pick calls each time it comes round`() {
        val ben = Device(game(seats = 3, startIn = Phase.Strategy), setOf(BEN))
        val first = assertNotNull(ben.sees { pick(1) })
        assertEquals("Ben: pick a strategy card", first.words)
        assertNull(ben.sees { pick(2) })
        assertNotEquals(first.key, assertNotNull(ben.sees { pick(3, 4) }).key)
    }

    @Test
    fun `a secondary calls all of this device until each has answered`() {
        val device = Device(holding(4, 1, 2, 3, 4, 5, 6, 7, 8), setOf(BEN, DAN))
        val both = assertNotNull(device.sees { play(1) })
        assertEquals("Ben, Dan: the secondary of Leadership", both.words)
        assertEquals(Call(both.key, "Dan: the secondary of Leadership"), device.sees(here = true) { follow(BEN) })
        assertNull(device.sees { skip(DAN) })
    }

    @Test
    fun `whoever played a card is not called while others answer it, but once somebody else has closed it`() {
        val anna = Device(holding(3, 1, 2, 3, 4, 5, 6), setOf(ANNA))
        assertNull(anna.sees(here = true) { play(1) })
        assertNull(anna.sees { follow(BEN) })
        assertEquals("Anna: your turn", anna.sees { everyonesDone() }?.words)
        val alone = Device(holding(3, 1, 2, 3, 4, 5, 6) { play(1) }, setOf(ANNA))
        assertNull(alone.sees(here = true) { everyonesDone() })
    }

    @Test
    fun `a vote calls, by the name of the agenda if it has one`() {
        val device = Device(game(seats = 3) { agendaPhase() }, setOf(BEN, CLEO))
        val first = assertNotNull(device.sees { openAgenda("Test motion") })
        assertEquals("Ben: your vote on Test motion", first.words)
        val second = assertNotNull(device.sees { abstain() })
        assertEquals("Cleo: your vote on Test motion", second.words)
        assertNotEquals(first.key, second.key)
        assertNull(Device(game(seats = 3) { agendaPhase() }, setOf(ANNA)).sees { openAgenda() })
    }

    @Test
    fun `a finished game calls nobody`() {
        val ben = Device(game(seats = 3), setOf(BEN))
        assertNotNull(ben.sees { endTurn() })
        assertNull(ben.sees { endGame(ANNA) })
    }

    private fun shown(course: Course?, id: String, here: Boolean = false, kept: Boolean = false) =
        SharedBattles.Shown(GameId("one"), id, course, unreadable = false, here, kept)

    @Test
    fun `the battle calls whoever has to place hits, once, and nobody for a roll`() {
        val game = gameOfFactions().state
        val begun = AnnaOnBen.rolledUntil { it.salvos.isEmpty() }
        val hit = AnnaOnBen.rolledUntil { it.waitsForHits(Side.Defender) }
        val more = hit.act(hit.now.playing(Side.Attacker, Play.AddHits(Side.Defender, 1)))
        val ben = setOf(BEN)
        assertNull(battleCallAfter(null, null, shown(begun, "a"), game, setOf(ANNA, BEN)))
        val call = assertNotNull(battleCallAfter(null, shown(begun, "a"), shown(hit, "b"), game, ben))
        val still = assertNotNull(battleCallAfter(call, shown(hit, "b"), shown(more, "c"), game, ben))
        assertEquals(call.key, still.key, "one more hit is no new call")
        assertNotEquals(call.words, still.words)
        assertNull(battleCallAfter(call, shown(hit, "b"), shown(null, "c"), game, ben))
        assertNull(battleCallAfter(null, shown(begun, "a"), shown(hit, "b"), game, setOf(ANNA)))
        assertNull(battleCallAfter(null, shown(begun, "a"), shown(hit, "b", here = true), game, ben))
        assertNotNull(battleCallAfter(null, null, shown(hit, "b"), game, ben), "what came while this one was away")
        assertNull(battleCallAfter(null, null, shown(hit, "b", kept = true), game, ben), "it called before the restart")
        val again = assertNotNull(battleCallAfter(null, shown(begun, "a"), shown(hit, "d"), game, ben))
        assertNotEquals(call.key, again.key, "after a step back it is another one")
    }

    @Test
    fun `a turn that was felt is not felt again when a battle in it has called`() {
        val turn = Call("turn", "Ben: your turn")
        val battle = Call("battle", "Ben: 1 hit to place in the battle")
        val first = oneCall(null, null, null, turn, null)
        assertEquals(turn, first)
        val second = oneCall(first, turn, null, turn, battle)
        assertEquals(battle, second)
        val third = oneCall(second, turn, battle, turn, null)
        assertEquals(Call(battle.key, turn.words), third)
        assertNull(oneCall(third, turn, null, null, null))
        val next = Call("next", "Ben: your turn")
        assertEquals(next, oneCall(battle, null, battle, next, battle))
    }

    /** In the action phase with these cards picked, the first of them by Anna. */
    private fun holding(seats: Int, vararg cards: Int, then: Script.() -> Unit = {}) =
        game(seats, startIn = Phase.Strategy) {
            pick(*cards)
            startActionPhase()
            then()
        }
}
