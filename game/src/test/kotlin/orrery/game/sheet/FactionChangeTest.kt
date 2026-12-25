package orrery.game.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.FactionId
import orrery.catalog.PlanetId
import orrery.catalog.TechId
import orrery.game.SeatId
import orrery.game.event.SeatEdited
import orrery.game.log.timeline
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.setup.setFaction
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.Script

private val JORD = PlanetId("jord")

/** A seat whose faction was tapped wrong starts over as the right one, keeping what it took from the table. */
class FactionChangeTest {
    private fun play(vararg factions: String): Script {
        val seats = defaultSeats(3).mapIndexed { index, seat ->
            seat.copy(faction = factions.getOrNull(index)?.let(::FactionId))
        }
        return Script(createGame(seats, BASE_GAME.copy(pok = true)))
    }

    private fun Script.faction(seat: SeatId, id: String) = act { setFaction(seat, FactionId(id)) }

    private fun Script.held(seat: SeatId) = state.planetsOf(seat).map { it.planet.id.value }

    @Test
    fun `none of the old home stays behind, and what was taken does`() {
        val play = play("sol", "hacan")
        play.act { setPlanetExhausted(ANNA, JORD, true) }
        play.act { gainPlanet(ANNA, PlanetId("bereg")) }
        play.faction(ANNA, "letnev")
        assertEquals(listOf("arcprime", "wrenterra", "bereg"), play.held(ANNA))

        play.faction(BEN, "sol")
        assertEquals(listOf("jord"), play.held(BEN))
    }

    @Test
    fun `an old home planet another seat took stays theirs`() {
        val play = play("sol", "hacan")
        play.act { gainPlanet(CLEO, JORD) }
        play.faction(ANNA, "letnev")
        play.faction(BEN, "sol")
        assertEquals(listOf("jord") to emptyList(), play.held(CLEO) to play.held(BEN))
    }

    @Test
    fun `technologies and leaders of the old faction do not carry over`() {
        val play = play("jolnar")
        play.act { loseTech(ANNA, TechId("st")) }
        play.act { gainTech(ANNA, TechId("ers")) }
        play.act { gainTech(ANNA, TechId("gd")) }
        play.act { setLeader(ANNA, leadersOf(ANNA).first().leader.id, LeaderStatus.Exhausted) }
        play.faction(ANNA, "hacan")
        assertEquals(listOf("st", "amd", "gd"), play.state.ownedTechs(ANNA).map { it.value })

        play.faction(ANNA, "jolnar")
        assertEquals(LeaderStatus.Ready, play.state.leadersOf(ANNA).first().status)
    }

    private fun firmament(): Script {
        val seats = defaultSeats(3).mapIndexed { index, seat ->
            seat.copy(faction = FactionId("firmament").takeIf { index == 0 })
        }
        return Script(createGame(seats, BASE_GAME.copy(thundersEdge = true)))
    }

    private fun Script.exhausted(seat: SeatId) =
        state.planetsOf(seat).filter { it.exhausted }.map { it.planet.id.value }

    @Test
    fun `the Firmament flipping to the Obsidian keeps its technologies, turned over, and its losses`() {
        val play = firmament()
        play.act { gainTech(ANNA, TechId("parasite-firm")) }
        play.act { losePlanet(ANNA, PlanetId("cronos")) }
        play.faction(ANNA, "obsidian")
        assertEquals(listOf("parasite-obs"), play.state.ownedTechs(ANNA).map { it.value })
        assertEquals(listOf("tallinhollow"), play.held(ANNA))
    }

    @Test
    fun `the Firmament flipping to the Obsidian readies its home planets, and no others`() {
        val play = firmament()
        play.act { setPlanetExhausted(ANNA, PlanetId("cronos"), true) }
        play.act { setPlanetExhausted(ANNA, PlanetId("tallin"), true) }
        play.act { gainPlanet(ANNA, PlanetId("bereg")) }
        play.faction(ANNA, "obsidian")
        assertEquals(listOf("cronoshollow", "tallinhollow", "bereg"), play.held(ANNA))
        assertEquals(listOf("bereg"), play.exhausted(ANNA))
        assertEquals("Player 1 plays The Obsidian", timeline(CATALOG, play.log.liveActs).first().text)

        play.undo()
        assertEquals(listOf("cronos", "tallin", "bereg"), play.exhausted(ANNA))
    }

    @Test
    fun `a home planet another seat holds stays exhausted there when the Firmament flips`() {
        val play = firmament()
        play.act { gainPlanet(BEN, PlanetId("cronos")) }
        play.faction(ANNA, "obsidian")
        assertEquals(listOf("cronos"), play.exhausted(BEN))
        assertEquals(listOf("tallinhollow"), play.held(ANNA))
    }

    @Test
    fun `a saved flip that readied nothing still reads as it did`() {
        val play = firmament()
        play.act { setPlanetExhausted(ANNA, PlanetId("cronos"), true) }
        play.act { setFaction(ANNA, FactionId("obsidian")).filterIsInstance<SeatEdited>() }
        assertEquals(listOf("cronoshollow"), play.exhausted(ANNA))
    }

    @Test
    fun `a first choice of faction keeps what was tapped before it`() {
        val play = play()
        play.act { gainTech(ANNA, TechId("gd")) }
        play.act { gainPlanet(ANNA, JORD) }
        play.faction(ANNA, "sol")
        assertEquals(listOf("jord"), play.held(ANNA))
        assertEquals(true, TechId("gd") in play.state.ownedTechs(ANNA))
    }
}
