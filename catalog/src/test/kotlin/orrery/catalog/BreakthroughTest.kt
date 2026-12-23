package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BreakthroughTest {
    private val catalog = Catalog.load()
    private val breakthroughs = catalog.breakthroughs
    private val byId = breakthroughs.associateBy { it.id.value }

    @Test
    fun `breakthrough ids are unique`() {
        assertEquals(breakthroughs.size, breakthroughs.map { it.id }.distinct().size)
        assertEquals(31, breakthroughs.size)
    }

    @Test
    fun `every faction sheet agrees with its breakthrough`() {
        catalog.factions.forEach { faction ->
            val card = byId.getValue(faction.breakthrough.id.value)
            assertTrue(faction.id == card.factionId || faction.id in card.factionIds, faction.id.value)
            assertEquals(card.name, faction.breakthrough.name)
            assertEquals(card.synergy, faction.breakthrough.synergy)
        }
    }

    @Test
    fun `synergy links two colours, or none for Nekro`() {
        assertEquals(listOf("nekrobt"), breakthroughs.filter { it.synergy.isEmpty() }.map { it.id.value })
        assertTrue(breakthroughs.all { it.synergy.isEmpty() || it.synergy.distinct().size == 2 })
    }

    @Test
    fun `the Firmament card flips to the Obsidian one and back`() {
        assertEquals(BreakthroughId("obsidianbt"), byId.getValue("firmamentbt").flipsTo)
        assertEquals(BreakthroughId("firmamentbt"), byId.getValue("obsidianbt").flipsFrom)
    }

    @Test
    fun `only Crimson starts with its breakthrough`() {
        assertEquals(listOf("crimsonbt"), breakthroughs.filter { it.startsUnlocked }.map { it.id.value })
    }

    @Test
    fun `summaries are one short line`() {
        assertTrue(breakthroughs.all { it.summary.isNotBlank() && it.summary.length <= 200 && '\n' !in it.summary })
    }
}
