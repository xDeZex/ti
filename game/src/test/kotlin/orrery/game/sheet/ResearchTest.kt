package orrery.game.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.FactionId
import orrery.catalog.PlanetId
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.catalog.TechColor
import orrery.catalog.TechId
import orrery.game.event.PlanetExhaustedSet
import orrery.game.event.PlanetGained
import orrery.game.event.TechGained
import orrery.game.log.advise
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.CATALOG
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.breakthrough
import orrery.testkit.tech

private val WELLON = PlanetId("wellon")

/** A three-seat game in which the first seat plays [faction]. */
private fun playing(faction: String, ruleset: RulesetConfig = BASE_GAME): Script {
    val seats = defaultSeats(3).map { if (it.id == ANNA) it.copy(faction = FactionId(faction)) else it }
    return Script(createGame(seats, ruleset))
}

private fun Script.option(tech: String): ResearchOption? =
    state.researchOptions(ANNA).find { it.tech.id == TechId(tech) }

private fun Script.advice(tech: String): List<String> =
    advise(state, listOf(TechGained(ANNA, TechId(tech)))).map { it.code }

class ResearchTest {
    @Test
    fun `a ready specialty skips one prerequisite, an exhausted one does not`() {
        val play = playing("letnev")
        assertEquals(mapOf(TechColor.Yellow to 1), play.option("gls")?.missing)
        assertEquals(listOf("prerequisites"), play.advice("gls"))

        play.act { listOf(PlanetGained(ANNA, WELLON)) }
        assertEquals(true, play.option("gls")?.now)
        assertEquals(listOf(WELLON), play.option("gls")?.exhaust?.map { it.id })
        assertEquals(emptyList(), play.advice("gls"))
        // One planet pays one of the two yellow.
        assertEquals(mapOf(TechColor.Yellow to 1), play.option("td")?.missing)

        play.act { listOf(PlanetExhaustedSet(ANNA, WELLON, true)) }
        assertEquals(false, play.option("gls")?.now)
    }

    @Test
    fun `a faction's unit upgrade replaces the generic one and gives no prerequisite`() {
        val play = playing("sol")
        assertEquals(null, play.option("inf2"))
        assertEquals(mapOf(TechColor.Green to 1), play.option("so2")?.missing)

        play.tech(ANNA, "so2")
        assertEquals(mapOf(TechColor.Green to 1), play.option("hm")?.missing)

        play.tech(ANNA, "dxa")
        assertEquals(true, play.option("hm")?.now)
    }

    @Test
    fun `Jol-Nar skips one prerequisite, but none of a unit upgrade`() {
        val play = playing("jolnar")
        // They start with one yellow technology, and Transit Diodes needs two.
        assertEquals(true, play.option("td")?.now)
        assertEquals(emptyList(), play.advice("td"))
        assertEquals(false, play.option("ws")?.now)
    }

    @Test
    fun `a breakthrough's synergy lets one of its colours count as the other`() {
        val play = playing("hacan", EDGE_GAME)
        assertEquals(false, play.option("md")?.now)

        play.breakthrough(ANNA)
        // Their one yellow technology covers one red.
        assertEquals(true, play.option("md")?.now)
        assertEquals(emptyList(), play.advice("md"))
    }

    @Test
    fun `AI Development Algorithm skips one prerequisite of a unit upgrade`() {
        val play = playing("naaz", BASE_GAME.copy(pok = true))
        assertEquals(true, play.option("ff2")?.now)
        assertEquals(emptyList(), play.advice("ff2"))
    }

    @Test
    fun `Psychoarchaeology uses the specialty of an exhausted planet, without exhausting`() {
        val play = playing("naaz", BASE_GAME.copy(pok = true))
        play.act { gainPlanet(ANNA, WELLON) }
        assertEquals(true, play.option("gls")?.now)
        assertEquals(emptyList(), play.option("gls")?.exhaust)
        assertEquals(emptyList(), play.advice("gls"))
    }

    @Test
    fun `Inheritance Systems can research what lacks prerequisites for 2 resources, which is not now`() {
        val play = playing("l1z1x")
        assertEquals(null, play.option("lwd")?.inheritanceCost)

        play.tech(ANNA, "is")
        assertEquals(2, play.option("lwd")?.inheritanceCost)
        assertEquals(false, play.option("lwd")?.now)
        assertTrue("Inheritance Systems" in advise(play.state, listOf(TechGained(ANNA, TechId("lwd")))).single().text)
        // Nothing to say where the prerequisites are met.
        assertEquals(null, play.option("st")?.inheritanceCost)
    }

    @Test
    fun `a face that cannot be researched is offered to add, never as research`() {
        val play = playing("obsidian", EDGE_GAME)

        assertEquals(false, play.option("parasite-obs")?.now)
        assertEquals(emptyList(), play.advice("parasite-obs"))
    }

    @Test
    fun `a double-sided card is offered with the face its faction shows`() {
        val obsidian = playing("obsidian", EDGE_GAME)
        assertEquals(null, obsidian.option("parasite-firm"))

        val firmament = playing("firmament", EDGE_GAME)
        assertTrue(firmament.option("parasite-firm") != null)
        assertEquals(null, firmament.option("parasite-obs"))
    }

    @Test
    fun `Nekro can research nothing and is told so`() {
        val play = playing("nekro")

        assertTrue(play.state.researchOptions(ANNA).isNotEmpty())
        assertFalse(play.state.researchOptions(ANNA).any { it.now })
        assertEquals(listOf("nekro"), play.advice("st"))
    }

    @Test
    fun `Nekro can be given a faction technology it copied from another seat`() {
        val seats = defaultSeats(3).mapIndexed { index, seat ->
            seat.copy(faction = listOf("nekro", "sol").getOrNull(index)?.let(::FactionId))
        }
        val play = Script(createGame(seats, BASE_GAME))

        assertEquals(false, play.option("so2")?.now)
        assertEquals(emptyList(), play.advice("so2"))
        assertEquals(null, play.option("l4"))
    }

    @Test
    fun `Keleres has the older printings without Thunder's Edge`() {
        val play = playing("keleresm", BASE_GAME.copy(pok = true))

        val own = play.state.technologiesFor(ANNA).filter { it.factionId != null }.map { it.id.value }
        assertEquals(setOf("iihq", "asn_c3"), own.toSet())
    }

    @Test
    fun `every starting technology has a name whatever the boxes`() {
        for (pok in listOf(false, true)) {
            for (thundersEdge in listOf(false, true)) {
                val ruleset = Ruleset(BASE_GAME.copy(pok = pok, thundersEdge = thundersEdge), CATALOG)
                val known = ruleset.technologies().map { it.id }.toSet()
                for (faction in ruleset.factions()) {
                    for (tech in faction.startingTech) {
                        assertTrue(tech in known, "${faction.id.value} starts with ${tech.value}, $ruleset")
                    }
                }
            }
        }
    }
}
