package orrery.game.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.ExpeditionSliceId
import orrery.catalog.FactionId
import orrery.catalog.PlanetId
import orrery.catalog.RelicId
import orrery.catalog.TechId
import orrery.game.frontier.claimSlice
import orrery.game.frontier.claimant
import orrery.game.frontier.fractureRoller
import orrery.game.frontier.giveStyx
import orrery.game.frontier.rollFracture
import orrery.game.frontier.setBreakthrough
import orrery.game.log.GameState
import orrery.game.log.setEliminated
import orrery.game.setup.setFaction
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.EDGE_GAME
import orrery.testkit.game

private val RULES = EDGE_GAME.copy(pok = true)
private val SLICE = ExpeditionSliceId("resources")
private val BEREG = PlanetId("bereg")
private val GRAVITY_DRIVE = TechId("gd")
private val SHARD = RelicId("shard")

private fun GameState.agentOf() = leadersOf(BEN).first().leader.id

/** An eliminated seat's sheet stays, and others may take from it, but nothing is added to it. */
class EliminatedSheetTest {
    @Test
    fun `it gets nothing`() {
        val state = game(seats = 3, ruleset = RULES) {
            act { setFaction(BEN, FactionId("sol")) }
            act { setEliminated(BEN, true) }
        }.state
        val given = listOf(
            state.adjustCounter(BEN, Counter.TradeGoods, 1),
            state.gainTech(BEN, GRAVITY_DRIVE),
            state.gainPlanet(BEN, BEREG),
            state.gainRelic(BEN, SHARD),
            state.setLeader(BEN, state.agentOf(), LeaderStatus.Exhausted),
            state.setPlanetExhausted(BEN, state.planetsOf(BEN).first().planet.id, true),
            state.claimSlice(BEN, SLICE),
            state.setBreakthrough(BEN, true),
            state.giveStyx(BEN),
        )
        assertEquals(emptyList(), given.flatten())
    }

    @Test
    fun `what it has can be lost and taken`() {
        val play = game(seats = 3, ruleset = RULES) {
            act { gainTech(BEN, GRAVITY_DRIVE) }
            act { gainPlanet(BEN, BEREG) }
            act { gainRelic(BEN, SHARD) }
            act { claimSlice(BEN, SLICE) }
            act { setEliminated(BEN, true) }
            act { loseTech(BEN, GRAVITY_DRIVE) }
            act { gainPlanet(ANNA, BEREG) }
            act { gainRelic(ANNA, SHARD) }
            act { adjustCounter(BEN, Counter.Tactic, -1) }
            act { claimSlice(ANNA, SLICE) }
        }
        val state = play.state
        assertTrue(state.ownedTechs(BEN).isEmpty())
        assertEquals(ANNA, state.holderOf(BEREG))
        assertEquals(ANNA, state.relicHolder(SHARD))
        assertEquals(2, state.count(BEN, Counter.Tactic))
        assertEquals(ANNA, state.claimant(SLICE))
    }

    @Test
    fun `nobody waits for its roll for the Fracture`() {
        val play = game(seats = 3, ruleset = RULES) {
            act { setBreakthrough(BEN, true) }
            act { setBreakthrough(ANNA, true) }
        }
        assertEquals(BEN, play.state.fractureRoller())
        play.act { setEliminated(BEN, true) }
        assertEquals(ANNA, play.state.fractureRoller())
        assertEquals(emptyList(), play.state.rollFracture(BEN, 1))
        play.act { rollFracture(ANNA, 2) }
        assertNull(play.state.fractureRoller())
    }
}
