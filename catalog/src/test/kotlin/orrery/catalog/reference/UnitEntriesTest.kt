package orrery.catalog.reference

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import orrery.catalog.Catalog

class UnitEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.unitEntries()
    private val index = ReferenceIndex(entries)

    private fun entry(id: String) = entries.single { it.id == id }

    private fun lines(id: String) = entry(id).details.flatMap { it.lines }

    @Test
    fun `generic stats and upgrades are shown`() {
        assertEquals("Generic, carrier", entry("carrier").subtitle)
        assertTrue("Cost: 1 for 2 units" in lines("infantry"))
        assertTrue("Combat: 9, 1 die" in lines("carrier"))
        assertTrue("Upgrades to Carrier II" in lines("carrier"))
        assertTrue("Space Cannon: 6, 1 die" in lines("pds"))
    }

    @Test
    fun `units are found by name, ability and faction`() {
        assertEquals("carrier", index.search("carrier i").first().id)
        assertTrue(index.search("planetary shield").any { it.id == "pds" })
        val keleres = catalog.units.filter { it.factionId?.value == "keleres" }
        assertTrue(keleres.all { entry(it.id.value).subtitle.startsWith("The Council Keleres") })
        val neutral = catalog.units.filter { it.factionId?.value == "neutral" }
        assertTrue(neutral.all { entry(it.id.value).subtitle.startsWith("Neutral") })
    }

    @Test
    fun `no two entries share a title and subtitle`() {
        assertEquals(entries.size, entries.map { it.title to it.subtitle }.distinct().size)
    }

    @Test
    fun `no entry shows a raw id or null`() {
        // Some ids are ordinary words (carrier, fighter), so a whole line is compared, case and all.
        val ids =
            (
                catalog.units.map { it.id.value } + catalog.technologies.map { it.id.value } +
                    catalog.factions.map { it.id.value }
                ).toSet()
        val shown =
            entries.flatMap { entry ->
                listOf(entry.title, entry.subtitle) + entry.details.flatMap { it.lines }
            }
        assertEquals(emptyList(), shown.filter { it in ids || "_" in it || Regex("\\bnull\\b").containsMatchIn(it) })
    }
}
