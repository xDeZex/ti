package orrery.catalog.reference

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import orrery.catalog.Catalog

class TechnologyEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.technologyEntries()
    private val index = ReferenceIndex(entries)

    private fun entry(id: String) = entries.single { it.id == id }

    private fun lines(id: String) = entry(id).details.flatMap { it.lines }

    @Test
    fun `X-89 is found with and without its hyphen`() {
        for (query in listOf("x-89", "x89")) {
            assertEquals("X-89 Bacterial Weapon", index.search(query).first().title, query)
        }
    }

    @Test
    fun `printings of one technology are told apart`() {
        assertFalse(entry("x89c4").older)
        assertTrue(entry("x89_base").older)
        assertEquals("Green technology, earlier printing (Base game)", entry("x89_base").subtitle)
    }

    @Test
    fun `details give colour, prerequisites and faction`() {
        assertTrue("3 green" in lines("x89c4"))
        assertTrue("Green" in lines("x89c4"))
        assertTrue("The Council Keleres" in lines("asn"))
        assertTrue(index.search("keleres").any { it.id == "asn" })
    }
}
