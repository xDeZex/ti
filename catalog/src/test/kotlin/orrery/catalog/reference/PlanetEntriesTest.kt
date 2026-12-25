package orrery.catalog.reference

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import orrery.catalog.Catalog
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig

class PlanetEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.planetEntries()
    private val index = ReferenceIndex(entries)

    private fun lines(entry: Entry) = entry.details.flatMap { it.lines }

    @Test
    fun `mecatol finds Mecatol Rex first, the base printing marked older`() {
        val found = index.search("mecatol").take(2)
        assertEquals(listOf("Mecatol Rex", "Mecatol Rex"), found.map { it.title })
        assertEquals(listOf(false, true), found.map { it.older })
        assertTrue("earlier printing" in found.last().subtitle)
    }

    @Test
    fun `a home planet names its faction and tile`() {
        val jord = index.search("jord").first()
        assertTrue("The Federation of Sol" in lines(jord))
        assertTrue("Tile 01." in lines(jord))
    }

    @Test
    fun `a planet printed twice shows the printing of the game, and outside a game both`() {
        fun custodia(ruleset: Ruleset?) = catalog.planetEntries(ruleset).single { it.id == "custodiavigilia" }
        fun game(edge: Boolean) = Ruleset(RulesetConfig(true, edge, 10, emptySet()), catalog)

        val edge = custodia(game(edge = true))
        assertTrue("2 resources, 2 influence" in edge.subtitle)
        assertEquals(listOf("Resources: 2", "Influence: 2"), edge.details.first().lines)
        val codex = custodia(game(edge = false))
        assertTrue("2 resources, 3 influence" in codex.subtitle)
        assertEquals(listOf("Resources: 2", "Influence: 3"), codex.details.first().lines)
        val both = listOf("Resources: 2", "Influence: 3", "In Thunder's Edge: 2 resources, 2 influence")
        assertEquals(both, custodia(null).details.first().lines)
    }

    @Test
    fun `a legendary ability is searchable`() {
        assertEquals("Primor", index.search("atrament").first().title)
    }
}
