package orrery.catalog.reference

import kotlin.test.Test
import kotlin.test.assertEquals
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
    fun `a component with two printings shows both, the older one named as such`() {
        assertEquals(
            listOf(
                "Executive Order",
                "I.I.H.Q. Modernization (earlier printing, Codex III)",
                "Agency Supply Network",
                "Agency Supply Network (earlier printing, Codex III)",
            ),
            lines("keleresm", "Faction technologies"),
        )
        assertTrue("Iconoclast Omega (earlier printing, Codex III)" in lines("naalu", "Faction units"))
    }

    @Test
    fun `a printing that no game uses is not shown`() {
        assertEquals(2, lines("muaat", "Faction technologies").size)
    }

    @Test
    fun `the Keleres variants are told apart`() {
        val variants = entries.filter { it.id.startsWith("keleres") }

        assertEquals(3, variants.size)
        assertEquals(3, variants.map { it.title }.toSet().size)
        assertEquals(3, variants.map { it.subtitle }.toSet().size)
    }
}
