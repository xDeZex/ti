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

    @Test
    fun `no two entries share a title and subtitle`() {
        assertEquals(entries.size, entries.map { it.title to it.subtitle }.distinct().size)
    }

    @Test
    fun `no entry shows a raw id or null`() {
        // Some ids are ordinary words (carrier, fighter), so a whole line is compared, case and all.
        val ids =
            (
                catalog.technologies.map { it.id.value } + catalog.units.map { it.id.value } +
                    catalog.factions.map { it.id.value }
                ).toSet()
        val shown =
            entries.flatMap { entry ->
                listOf(entry.title, entry.subtitle) + entry.details.flatMap { it.lines }
            }
        assertEquals(emptyList(), shown.filter { it in ids || "_" in it || Regex("\\bnull\\b").containsMatchIn(it) })
    }
}
