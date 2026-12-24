package orrery.game.setup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.FactionId
import orrery.catalog.GalacticEventId
import orrery.catalog.Ruleset
import orrery.catalog.UnitType
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.CATALOG
import orrery.testkit.game

/** The expectations are read off factions.json. */
class ChecklistTest {
    private val full = Ruleset(BASE_GAME.copy(pok = true, thundersEdge = true), CATALOG)

    private fun checklist(id: String) = checkNotNull(full.checklist(FactionId(id)))

    private fun FactionChecklist.counts() = units.associate { it.type to it.count }

    @Test
    fun `Sol has given technologies`() {
        val sol = checklist("sol")
        assertEquals(4, sol.commodities)
        assertEquals(listOf("Jord"), sol.homePlanets)
        assertEquals(listOf("Antimass Deflectors", "Neural Motivator"), sol.technologies)
        assertNull(sol.choice)
        assertEquals(
            mapOf(
                UnitType.Carrier to 2,
                UnitType.Destroyer to 1,
                UnitType.Fighter to 3,
                UnitType.Infantry to 5,
                UnitType.SpaceDock to 1,
            ),
            sol.counts(),
        )
    }

    @Test
    fun `Argent picks two of three`() {
        val argent = checklist("argent")
        assertEquals(3, argent.commodities)
        assertEquals(listOf("Valk", "Ylir", "Avar"), argent.homePlanets)
        assertEquals(emptyList(), argent.technologies)
        assertEquals(2, argent.choice?.count)
        assertEquals(listOf("Neural Motivator", "Sarween Tools", "Plasma Scoring"), argent.choice?.options)
        assertEquals(
            mapOf(
                UnitType.Carrier to 1,
                UnitType.Destroyer to 2,
                UnitType.Fighter to 2,
                UnitType.Infantry to 5,
                UnitType.Pds to 1,
                UnitType.SpaceDock to 1,
            ),
            argent.counts(),
        )
    }

    @Test
    fun `a technology choice offers only what is in the game`() {
        fun options(pok: Boolean, faction: String) = Ruleset(
            BASE_GAME.copy(pok = pok, thundersEdge = true),
            CATALOG,
        ).checklist(FactionId(faction))?.choice?.options

        assertEquals(
            listOf("Antimass Deflectors", "Neural Motivator", "Sarween Tools", "Plasma Scoring"),
            options(pok = false, "winnu"),
        )
        assertEquals(listOf("Neural Motivator", "Plasma Scoring"), options(pok = false, "ralnel"))
        assertEquals(8, options(pok = true, "winnu")?.size)
    }

    @Test
    fun `a Keleres pool depends on the game`() {
        val keleres = checklist("keleresm")
        assertEquals(2, keleres.commodities)
        assertEquals(listOf("Moll Primus"), keleres.homePlanets)
        assertEquals("Pick 2 non-faction technologies that other players own.", keleres.choice?.rule)
        assertEquals(emptyList(), keleres.choice?.options)
        assertEquals(
            mapOf(
                UnitType.Carrier to 2,
                UnitType.Cruiser to 1,
                UnitType.Fighter to 2,
                UnitType.Infantry to 2,
                UnitType.SpaceDock to 1,
            ),
            keleres.counts(),
        )
    }

    @Test
    fun `a seat's checklist follows its faction`() {
        val play = game(seats = 3)
        assertNull(play.state.checklist(ANNA))
        play.act { setFaction(ANNA, FactionId("sol")) }
        assertEquals("The Federation of Sol", play.state.checklist(ANNA)?.name)
    }

    @Test
    fun `under Rapid Mobilization every faction starts with its breakthrough`() {
        val config = full.config.copy(galacticEvents = setOf(GalacticEventId("mobilization")))
        val sol = Ruleset(config, CATALOG).checklist(FactionId("sol"))
        assertEquals("Bellum Gloriosum", sol?.startingBreakthrough)
    }
}
