package orrery.game.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.FactionId
import orrery.catalog.GalacticEventId
import orrery.catalog.RulesetConfig
import orrery.game.log.advise
import orrery.game.log.summary
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.Script

private val POK = BASE_GAME.copy(pok = true)

/** Anna plays the Hacan and Ben the Nomad; Cleo has not chosen. */
internal fun factionGame(pok: Boolean = true, ruleset: RulesetConfig = if (pok) POK else BASE_GAME): Script {
    val factions = listOf("hacan", "nomad")
    val seats = defaultSeats(3).map { seat ->
        val faction = factions.getOrNull(seat.id.index)?.let(::FactionId)
        seat.copy(name = listOf("Anna", "Ben", "Cleo")[seat.id.index], faction = faction)
    }
    return Script(createGame(seats, ruleset, ANNA))
}

class LeadersTest {
    private fun Script.statuses() = state.leadersOf(ANNA).map { it.status }

    private fun Script.set(leader: String, status: LeaderStatus) = act { setLeader(ANNA, leader, status) }

    @Test
    fun `an agent starts ready, commander and hero locked`() {
        assertEquals(
            listOf(LeaderStatus.Ready, LeaderStatus.Locked, LeaderStatus.Locked),
            factionGame().statuses(),
        )
    }

    @Test
    fun `the Nomad has three agents`() {
        val kinds = factionGame().state.leadersOf(BEN).map { it.kind }

        assertEquals(3, kinds.count { it == LeaderKind.Agent })
        assertEquals(5, kinds.size)
    }

    @Test
    fun `there are no leaders without Prophecy of Kings`() {
        assertEquals(emptyList(), factionGame(pok = false).state.leadersOf(ANNA))
    }

    @Test
    fun `the next step goes round and a hero ends purged`() {
        val play = factionGame()
        fun step(index: Int) = play.act {
            val entry = leadersOf(ANNA)[index]
            setLeader(ANNA, entry.leader.id, entry.next)
        }

        step(0)
        step(1)
        step(2)
        step(2)

        assertEquals(listOf(LeaderStatus.Exhausted, LeaderStatus.Ready, LeaderStatus.Purged), play.statuses())
    }

    @Test
    fun `a leader set to where it stands, or unknown, leaves no act`() {
        val play = factionGame()
        play.set("hacanagent", LeaderStatus.Ready)
        play.set("nomadhero", LeaderStatus.Ready)

        assertEquals(1, play.log.liveActs.size)
    }

    @Test
    fun `the act names the leader`() {
        val play = factionGame()
        val before = play.state
        play.set("hacanagent", LeaderStatus.Exhausted)

        assertEquals("Anna: Carth of Golden Sands exhausted", summary(before, play.log.liveActs.last()))
    }

    @Test
    fun `going over the faction's commodities or the command tokens is advised`() {
        val state = factionGame().state

        fun codes(counter: Counter, change: Int) =
            advise(state, state.setup.ruleset, state.adjustCounter(ANNA, counter, change)).map { it.code }

        assertEquals(emptyList(), codes(Counter.Commodities, 6))
        assertEquals(listOf("commodities.overCap"), codes(Counter.Commodities, 7))
        assertEquals(emptyList(), codes(Counter.Tactic, 8))
        assertEquals(listOf("tokens.overLimit"), codes(Counter.Tactic, 9))
    }

    @Test
    fun `Age of Commerce lifts the commodity cap and its advice`() {
        val events = setOf(GalacticEventId("age_commerce"))
        val state = factionGame(ruleset = POK.copy(thundersEdge = true, galacticEvents = events)).state

        assertNull(state.commodityCap(ANNA))
        assertNull(state.commodityAdvice(ANNA, 20))
    }
}
