package orrery.game.frontier

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.GalacticEventId
import orrery.catalog.ObjectiveId
import orrery.catalog.RulesetConfig
import orrery.game.log.advise
import orrery.game.round.activeSeat
import orrery.game.score.toggleScore
import orrery.game.setup.editRuleset
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.EDGE_GAME
import orrery.testkit.EVE
import orrery.testkit.Script
import orrery.testkit.claim
import orrery.testkit.game
import orrery.testkit.rollFracture

private val SLICES =
    listOf("resources", "influence", "trade_goods", "action_cards", "secret_objective", "tech_specialty")

/** The box as a table plays it, from the first claim to the Fracture. */
class ThundersEdgeTest {
    /** Everyone claims a slice as their turn ends, and rolls with [die] when a roll is due. */
    private fun Script.expedition(die: Random) = SLICES.forEach { slice ->
        val seat = checkNotNull(state.activeSeat())
        assertEquals(emptyList(), advise(state, state.setup.ruleset, state.claimSlice(seat, slice(slice))))
        claim(seat, slice)
        if (state.fractureRoller() != null) rollFracture(state.setup.ruleset.fractureDie.random(die))
        endTurn()
    }

    private fun Script.slice(id: String) = state.expedition().map { it.slice.id }.single { it.value == id }

    @Test
    fun `six players claim the six slices, gain their breakthroughs and open the Fracture`() {
        val play = game(seats = 6, ruleset = EDGE_GAME) { expedition(Random(1)) }
        val seats = play.state.setup.seats
        assertEquals(seats, play.state.expedition().map { it.claimant })
        assertTrue(seats.all { play.state.hasBreakthrough(it.id) })
        assertTrue(play.state.isFractureOpen())
        assertNull(play.state.fractureRoller())
        // The sixth player gained a breakthrough with the Fracture open, and had nothing to roll for.
        assertEquals(FractureRoll(EVE, 10), play.state.frontier.lastRoll)
    }

    @Test
    fun `Civilized Society lifts the limit on public objectives`() {
        fun secondPublic(ruleset: RulesetConfig): List<String> {
            val publics = listOf("corner", "develop").map(::ObjectiveId)
            val state = game(seats = 3, ruleset = ruleset) {
                publics.forEach { reveal(it) }
                everyonePasses()
                score(BEN, publics[0])
            }.state
            return advise(state, state.setup.ruleset, state.toggleScore(BEN, publics[1])).map { it.code }
        }
        assertEquals(listOf("public-limit"), secondPublic(EDGE_GAME))
        val civilized = EDGE_GAME.copy(galacticEvents = setOf(GalacticEventId("civilized_society")))
        assertEquals(emptyList(), secondPublic(civilized))
    }

    private fun Script.assertAbsent() {
        assertEquals(emptyList(), state.expedition())
        assertFalse(state.setup.seats.any { state.hasBreakthrough(it.id) })
        assertFalse(state.isFractureOpen())
        assertNull(state.fractureRoller())
        assertEquals(emptyList(), state.setup.ruleset.galacticEventsInPlay())
        assertEquals(emptyList(), state.setBreakthrough(ANNA, owned = true))
        assertEquals(emptyList(), state.giveStyx(ANNA))
    }

    @Test
    fun `nothing of it is there without the box`() = game(seats = 6).assertAbsent()

    @Test
    fun `taking the box out during a game takes all of it away, and undo brings it back`() {
        val events = setOf(GalacticEventId("total_war"))
        val play = game(seats = 6, ruleset = EDGE_GAME.copy(galacticEvents = events)) {
            claim(ANNA, "resources")
            rollFracture(10)
        }
        val before = play.state
        play.act { editRuleset(BASE_GAME) }
        play.assertAbsent()
        play.undo()
        assertEquals(before, play.state)

        val owing = game(seats = 6, ruleset = EDGE_GAME) {
            claim(ANNA, "resources")
            act { editRuleset(BASE_GAME) }
        }
        owing.assertAbsent()
    }
}
