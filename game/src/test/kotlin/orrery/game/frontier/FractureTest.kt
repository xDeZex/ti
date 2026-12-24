package orrery.game.frontier

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.FactionId
import orrery.catalog.GalacticEventId
import orrery.catalog.RulesetConfig
import orrery.game.SeatId
import orrery.game.event.FractureRolled
import orrery.game.log.fold
import orrery.game.log.summary
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.breakthrough
import orrery.testkit.claim
import orrery.testkit.fractureOpen
import orrery.testkit.game
import orrery.testkit.rollFracture

class FractureTest {
    private fun edge(ruleset: RulesetConfig = EDGE_GAME, play: Script.() -> Unit = {}) =
        game(seats = 3, ruleset = ruleset, play = play)

    private val mobilized = EDGE_GAME.copy(galacticEvents = setOf(GalacticEventId("mobilization")))

    private fun Script.lastSummary() =
        log.liveActs.let { acts -> summary(fold(CATALOG, acts.dropLast(1)), acts.last()) }

    @Test
    fun `the first claim brings the breakthrough in the same act, a later one does not bring it back`() {
        val play = edge { claim(BEN, "resources") }
        assertTrue(play.state.hasBreakthrough(BEN))
        assertFalse(play.state.hasBreakthrough(ANNA))
        play.undo()
        assertFalse(play.state.hasBreakthrough(BEN))
        play.redo()

        play.breakthrough(BEN, owned = false)
        play.claim(BEN, "influence")
        assertFalse(play.state.hasBreakthrough(BEN))
    }

    @Test
    fun `the act names the faction's breakthrough`() {
        val seats = defaultSeats(3).map { it.copy(name = "P${it.id.index}", faction = FactionId("argent")) }
        val play = Script(createGame(seats, EDGE_GAME)).apply { breakthrough(ANNA) }
        assertEquals("P0 gained Wing Transfer", play.lastSummary())
    }

    private fun withCrimson(ruleset: RulesetConfig = EDGE_GAME): Script {
        val seats = defaultSeats(3).map { if (it.id == BEN) it.copy(faction = FactionId("crimson")) else it }
        return Script(createGame(seats, ruleset))
    }

    @Test
    fun `the Crimson Rebellion starts with its breakthrough and rolls for it at setup`() {
        val play = withCrimson()
        assertEquals(listOf(false, true, false), listOf(ANNA, BEN, CLEO).map(play.state::hasBreakthrough))
        assertEquals(BEN, play.state.fractureRoller())
        play.rollFracture(4)
        assertNull(play.state.fractureRoller())
        play.breakthrough(ANNA)
        assertEquals(ANNA, play.state.fractureRoller())
    }

    @Test
    fun `the starting roll can be waved off, and Rapid Mobilization has none`() {
        val play = withCrimson()
        play.fractureOpen(false)
        assertNull(play.state.fractureRoller())
        assertNull(withCrimson(mobilized).state.fractureRoller())
    }

    @Test
    fun `a breakthrough owes one roll, and 1 or 10 opens the Fracture`() {
        for (value in 1..10) {
            val play = edge { breakthrough(ANNA) }
            assertEquals(ANNA, play.state.fractureRoller())
            play.rollFracture(value)
            assertEquals(value == 1 || value == 10, play.state.isFractureOpen(), "$value")
            assertNull(play.state.fractureRoller())
        }
    }

    @Test
    fun `two who owe a roll take turns until it opens`() {
        val play = edge {
            breakthrough(ANNA)
            breakthrough(BEN)
            rollFracture(4)
        }
        assertEquals("Anna rolled 4, the Fracture stays closed", play.lastSummary())
        assertEquals(BEN, play.state.fractureRoller())
        play.rollFracture(10)
        assertEquals("Ben rolled 10, the Fracture opens", play.lastSummary())

        play.breakthrough(CLEO)
        assertNull(play.state.fractureRoller())
    }

    @Test
    fun `a repeated tap rolls once, and a die has ten sides`() {
        val play = edge { breakthrough(ANNA) }
        assertEquals(emptyList(), play.state.rollFracture(ANNA, 11))
        assertEquals(emptyList(), play.state.rollFracture(BEN, 1))
        play.act { listOf(FractureRolled(ANNA, 0)) }
        assertEquals(ANNA, play.state.fractureRoller())
        play.rollFracture(5)
        assertEquals(emptyList(), play.state.rollFracture(ANNA, 5))
    }

    @Test
    fun `losing the breakthrough takes the roll with it, and so does saying it stays closed`() {
        val play = edge {
            breakthrough(ANNA)
            breakthrough(ANNA, owned = false)
        }
        assertNull(play.state.fractureRoller())
        play.breakthrough(BEN)
        play.fractureOpen(false)
        assertNull(play.state.fractureRoller())
        assertFalse(play.state.isFractureOpen())
    }

    @Test
    fun `the Fracture is opened and closed by hand`() {
        val play = edge { fractureOpen(true) }
        assertTrue(play.state.isFractureOpen())
        play.fractureOpen(false)
        assertFalse(play.state.isFractureOpen())
        assertEquals(emptyList(), play.state.setFractureOpen(false))
    }

    @Test
    fun `Rapid Mobilization starts with the Fracture open and every breakthrough gained`() {
        val play = edge(mobilized) { claim(ANNA, "resources") }
        assertTrue(play.state.isFractureOpen())
        assertTrue(play.state.setup.seats.all { play.state.hasBreakthrough(it.id) })
        assertNull(play.state.fractureRoller())
        play.fractureOpen(false)
        assertFalse(play.state.isFractureOpen())
    }

    @Test
    fun `without the box a claim brings no breakthrough`() {
        val play = game(seats = 3) {
            claim(ANNA, "resources")
            breakthrough(BEN)
        }
        assertEquals(FrontierState(claims = play.state.frontier.claims), play.state.frontier)
        assertFalse(play.state.hasBreakthrough(SeatId(0)))
    }
}
