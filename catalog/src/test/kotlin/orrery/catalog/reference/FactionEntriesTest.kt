package orrery.catalog.reference

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.Catalog

class FactionEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.factionEntries()
    private val index = ReferenceIndex(entries)
    private val byId = entries.associateBy { it.id }

    private fun titles(query: String) = index.search(query).map { it.title }

    private fun lines(id: String, section: String?) = byId
        .getValue(id)
        .details
        .single { it.title == section }
        .lines

    @Test
    fun `every faction has an entry`() {
        assertEquals(catalog.factions.map { it.id.value }, entries.map { it.id })
    }

    @Test
    fun `sard finds Sardakk first`() {
        assertEquals("Sardakk Norr", titles("sard").first())
    }

    @Test
    fun `a faction is found from its planets, technologies, units and leaders`() {
        listOf("quinarra", "valkyrie particle weave", "exotrireme ii", "c'morran").forEach {
            assertEquals("Sardakk Norr", titles(it).first(), it)
        }
        assertEquals(listOf("The Ghosts of Creuss"), titles("sai seravus"))
    }

    @Test
    fun `the home system lists its planets with their values`() {
        assertEquals(
            listOf("System tile 13", "Quinarra: resources 3, influence 1", "Tren'lak: resources 1, influence 0"),
            lines("sardakk", "Home system"),
        )
    }

    @Test
    fun `starting units are counted in words`() {
        assertEquals(
            "2 carriers, 1 cruiser, 5 infantry, 1 space dock, 1 PDS",
            lines("sardakk", "Starting units").first(),
        )
    }

    @Test
    fun `a technology choice names its options`() {
        assertTrue(
            "Choose from: Neural Motivator, Sarween Tools, Plasma Scoring" in lines("argent", "Starting technology"),
        )
    }

    @Test
    fun `the Keleres variants are told apart`() {
        val variants = entries.filter { it.id.startsWith("keleres") }

        assertEquals(3, variants.size)
        assertEquals(3, variants.map { it.title }.toSet().size)
        assertEquals(3, variants.map { it.subtitle }.toSet().size)
    }

    @Test
    fun `no two entries share a title and a subtitle`() {
        assertEquals(entries.size, entries.map { it.title to it.subtitle }.toSet().size)
    }

    @Test
    fun `no entry shows a raw id or null`() {
        val ids =
            (
                catalog.factions.map { it.id.value } +
                    catalog.planets.map { it.id.value } +
                    catalog.technologies.map { it.id.value } +
                    catalog.units.map { it.id.value }
                ).toSet()
        for (entry in entries) {
            val shown = listOf(entry.title, entry.subtitle) + entry.details.flatMap { it.lines }
            for (line in shown) {
                assertFalse(Regex("\\bnull\\b|_").containsMatchIn(line), "${entry.id}: $line")
                assertFalse(line.split(", ").any { it in ids }, "${entry.id}: $line")
            }
        }
    }
}
