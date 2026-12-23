package orrery.catalog.reference

import kotlin.test.assertEquals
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
}
