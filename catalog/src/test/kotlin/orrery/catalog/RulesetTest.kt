package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RulesetTest {
    private val catalog = Catalog.load()

    private fun ruleset(pok: Boolean, te: Boolean, vararg events: String) =
        Ruleset(RulesetConfig(pok, te, 10, events.map(::GalacticEventId).toSet()), catalog)

    private val base = ruleset(pok = false, te = false)
    private val pok = ruleset(pok = true, te = false)
    private val edge = ruleset(pok = false, te = true)
    private val both = ruleset(pok = true, te = true)

    private fun cards(ruleset: Ruleset) = ruleset.strategyCards().map { it.id.value }

    private fun factions(ruleset: Ruleset, vararg taken: String) =
        ruleset.factions(taken.map(::FactionId).toSet()).map { it.id.value }.toSet()

    @Test
    fun `each box combination has its eight strategy cards`() {
        val old = listOf(
            "leadership",
            "diplomacy",
            "politics",
            "construction-original",
            "trade",
            "warfare-original",
            "technology",
            "imperial",
        )
        val new = listOf(
            "leadership",
            "diplomacy",
            "politics",
            "construction-te",
            "trade",
            "warfare-te",
            "technology",
            "imperial",
        )
        assertEquals(old, cards(base))
        assertEquals(old, cards(pok))
        assertEquals(new, cards(edge))
        assertEquals(new, cards(both))
    }

    @Test
    fun `three and four players pick two cards, five to eight pick one`() {
        assertEquals(listOf(2, 2, 1, 1, 1, 1), (3..8).map(both::picksPerSeat))
    }

    @Test
    fun `factions come with their boxes`() {
        assertEquals(17, factions(base).size)
        assertEquals(24 + 3, factions(pok).size)
        // Without Prophecy of Kings there is no Argent, so no Keleres in Argent's home either.
        assertFalse(factions(edge).any { it in setOf("argent", "mahact", "keleresa") })
        assertTrue(factions(edge).containsAll(setOf("keleresm", "keleresx", "crimson")))
        assertFalse("obsidian" in factions(both))
    }

    @Test
    fun `a Keleres and the faction it borrows from exclude each other`() {
        assertFalse("keleresm" in factions(both, "mentak"))
        assertFalse("mentak" in factions(both, "keleresm"))
        assertFalse("keleresx" in factions(both, "keleresm"))
        assertTrue("xxcha" in factions(both, "keleresm"))
    }

    @Test
    fun `technologies follow the printing on the table`() {
        fun ids(ruleset: Ruleset) = ruleset.technologies().map { it.id.value }.toSet()
        assertTrue(ids(both).containsAll(setOf("executiveorder", "asn", "x89c4")))
        assertFalse("iihq" in ids(both))
        assertTrue(ids(pok).containsAll(setOf("iihq", "asn_c3", "x89c4")))
        assertFalse(ids(pok).any { it in setOf("executiveorder", "asn", "x89_base", "wg_base") })
        assertFalse(ids(base).any { it in setOf("iihq", "asn_c3") })
    }

    @Test
    fun `mechs need Prophecy of Kings and the Naalu mech follows Thunder's Edge`() {
        fun mechs(ruleset: Ruleset) =
            ruleset.units().filter { it.type == UnitType.Mech && it.factionId?.value == "naalu" }.map { it.id.value }
        assertEquals(emptyList(), mechs(edge))
        assertEquals(listOf("naalu_mech_omega"), mechs(pok))
        assertEquals(listOf("naalu_mech_te"), mechs(both))
    }

    @Test
    fun `there is one Mecatol Rex`() {
        listOf(base, pok, edge, both).forEach { ruleset ->
            assertEquals(1, ruleset.planets().count { it.name == "Mecatol Rex" })
        }
    }

    @Test
    fun `Custodia Vigilia has the values of the printing the game uses`() {
        val card = PlanetId("custodiavigilia")
        val printed = listOf(pok to 3, edge to 2, both to 2)
        printed.forEach { (ruleset, influence) ->
            val offered = ruleset.planets().single { it.id == card }
            assertEquals(2 to influence, offered.resources to offered.influence)
            assertEquals(offered, ruleset.planet(card))
        }
    }

    @Test
    fun `a second face and a scenario planet are not on offer and still found by id`() {
        val offered = both.planets().map { it.id.value }.toSet()
        assertTrue("mallice" in offered)
        listOf("lockedmallice", "ordinianc4").forEach {
            assertFalse(it in offered, it)
            assertEquals(it, both.planet(PlanetId(it))?.id?.value)
        }
    }

    @Test
    fun `Codex IV brings its galactic events without Thunder's Edge`() {
        fun events(ruleset: Ruleset) = ruleset.galacticEvents().map { it.id.value }.toSet()
        val codex = setOf("age_commerce", "age_exploration", "minor_factions", "total_war")
        assertEquals(codex, events(pok))
        assertEquals(codex - "age_exploration", events(base))
        assertTrue("age_exploration" in events(edge))
        assertEquals(catalog.galacticEvents.size, events(both).size)
    }

    @Test
    fun `Total War brings its point with or without Thunder's Edge`() {
        fun offered(ruleset: Ruleset) = ruleset.vpSources().any { it.id.value == "ge_total_war" }
        listOf(false, true).forEach { te ->
            assertTrue(offered(ruleset(pok = false, te = te, "total_war")))
            assertFalse(offered(ruleset(pok = false, te = te)))
        }
    }

    @Test
    fun `agendas number fifty with or without Prophecy of Kings`() {
        assertEquals(50, base.agendas().size)
        assertEquals(50, pok.agendas().size)
    }

    @Test
    fun `boxes gate leaders, breakthroughs and relics`() {
        assertFalse(edge.hasLeaders)
        assertTrue(pok.hasLeaders)
        assertEquals(emptyList(), pok.breakthroughs())
        assertEquals(emptyList(), base.relics())
        assertTrue(edge.relics().isNotEmpty())
        assertTrue(edge.relics().none { it.requiresPok })
    }

    @Test
    fun `the Keleres components are in the game when a Keleres can be`() {
        val keleres = FactionId("keleres")
        assertTrue(listOf(edge, both).all { game -> game.breakthroughs().any { it.factionId == keleres } })
        assertTrue(listOf(pok, edge, both).all { game -> game.technologies().any { it.factionId == keleres } })
        assertTrue(listOf(pok, both).all { game -> game.units().any { it.factionId == keleres } })
        assertTrue(base.technologies().none { it.factionId == keleres })
        assertTrue(base.units().none { it.factionId == keleres })
    }

    @Test
    fun `Civilized Society lifts the public objective limit, only with its box`() {
        assertEquals(Limits(1, 1, 3), both.limits())
        assertNull(ruleset(pok = true, te = true, "civilized_society").limits().publicsPerStatus)
        assertEquals(1, ruleset(pok = true, te = false, "civilized_society").limits().publicsPerStatus)
    }

    @Test
    fun `Rapid Mobilization starts the game mobilized, only with its box`() {
        assertFalse(both.startsMobilized)
        assertTrue(ruleset(pok = false, te = true, "mobilization").startsMobilized)
        assertFalse(ruleset(pok = true, te = false, "mobilization").startsMobilized)
    }

    @Test
    fun `Civilized Society opens the publics and moves the end, only with its box`() {
        val event = ruleset(pok = true, te = true, "civilized_society")
        assertTrue(event.publicsOpenFromSetup)
        assertEquals(
            GameEnd.MostPointsAfterStatus(GalacticEvent.TieBreak.PlanetInfluencePlusUnspentTradeGoods),
            event.gameEnd(),
        )
        listOf(both, ruleset(pok = true, te = false, "civilized_society")).forEach {
            assertFalse(it.publicsOpenFromSetup)
            assertEquals(GameEnd.FirstAtTarget, it.gameEnd())
        }
    }

    @Test
    fun `rulesets with the same config are equal`() {
        assertEquals(both, base.with(both.config))
    }

    @Test
    fun `an id is found whatever boxes the game has`() {
        val all = catalog
        all.strategyCards.forEach { assertEquals(it, base.strategyCard(it.id)) }
        all.factions.forEach { assertEquals(it, base.faction(it.id)) }
        all.technologies.forEach { assertEquals(it, base.technology(it.id)) }
        all.units.forEach { assertEquals(it, base.unit(it.id)) }
        all.objectives.forEach { assertEquals(it, base.objective(it.id)) }
        all.planets.forEach { assertEquals(it, base.planet(it.id)) }
        all.agendas.forEach { assertEquals(it, base.agenda(it.id)) }
        all.relics.forEach { assertEquals(it, base.relic(it.id)) }
        all.breakthroughs.forEach { assertEquals(it, base.breakthrough(it.id)) }
        all.galacticEvents.forEach { assertEquals(it, base.galacticEvent(it.id)) }
        all.expeditionSlices.forEach { assertEquals(it, base.expeditionSlice(it.id)) }
        all.vpSources.forEach { assertEquals(it, base.vpSource(it.id)) }
        assertNull(both.objective(ObjectiveId("none")))
    }

    @Test
    fun `a card outside the boxes is found by id and still not on offer`() {
        val outside = catalog.objectives.first { it.box == Box.ProphecyOfKings }
        assertFalse(outside in base.objectives())
        assertEquals(outside, base.objective(outside.id))
    }
}
