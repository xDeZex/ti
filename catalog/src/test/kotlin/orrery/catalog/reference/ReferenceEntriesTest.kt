package orrery.catalog.reference

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.Catalog
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig

/** What the reference keeps to for every kind of entry. A new [EntryKind] does not compile until it is listed here. */
class ReferenceEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.referenceEntries()

    private val records: Map<EntryKind, List<String>> = EntryKind.entries.associateWith { kind ->
        when (kind) {
            EntryKind.StrategyCard -> catalog.strategyCards.map { it.id.value }
            EntryKind.Faction -> catalog.factions.map { it.id.value }
            EntryKind.Technology -> catalog.technologies.map { it.id.value }
            EntryKind.Unit -> catalog.units.map { it.id.value }
            EntryKind.Objective -> catalog.objectives.map { it.id.value }
            EntryKind.Planet -> catalog.planets.map { it.id.value }
            EntryKind.Agenda -> catalog.agendas.map { it.id.value }
            EntryKind.Relic -> catalog.relics.map { it.id.value }
            EntryKind.Breakthrough -> catalog.breakthroughs.map { it.id.value }
            EntryKind.GalacticEvent -> catalog.galacticEvents.map { it.id.value }
        }
    }

    @Test
    fun `every record has exactly one entry`() {
        records.forEach { (kind, ids) ->
            val shown = entries.filter { it.kind == kind }.map { it.id }
            val wrong = (ids + shown).distinct().filter { id -> id !in ids || shown.count { it == id } != 1 }
            assertEquals(emptyList(), wrong, "$kind: not exactly one entry for one record")
            assertEquals(ids, shown, "$kind: entries out of the data's order")
        }
    }

    @Test
    fun `a game holds both faces of a planet card and no scenario planet`() {
        fun keys(pok: Boolean) = Ruleset(RulesetConfig(pok, false, 10, emptySet()), catalog).referenceKeys()
        val faces = listOf("mallice", "lockedmallice").map { EntryKey(EntryKind.Planet, it) }
        assertTrue(keys(pok = true).containsAll(faces))
        assertFalse(faces.any { it in keys(pok = false) })
        assertFalse(EntryKey(EntryKind.Planet, "ordinianc4") in keys(pok = true))
    }

    @Test
    fun `title and subtitle tell the entries of a kind apart`() {
        val alike = entries
            .groupBy { Triple(it.kind, it.title, it.subtitle) }
            .filterValues { it.size > 1 }
            .map { (shared, same) -> "$shared: ${same.map { it.id }}" }
        assertEquals(emptyList(), alike)
    }

    @Test
    fun `no entry shows a raw id or null`() {
        // Some ids are ordinary words (carrier, fighter), so a whole line is compared, case and all.
        val ids = records.values.flatten().toSet()
        val forbidden = listOf("_", "null", "see notes", "fracture")
        val raw = entries.flatMap { entry ->
            val lines = listOf(entry.title, entry.subtitle) + entry.details.flatMap { it.lines }
            lines
                .filter { line -> forbidden.any { it in line } || comparedParts(entry.kind, line).any { it in ids } }
                .map { "${entry.kind} ${entry.id}: $it" }
        }
        assertEquals(emptyList(), raw)
    }

    /**
     * A faction's lines are also read item by item. Other kinds cannot be: a unit's subtitle ("Generic, carrier")
     * and a galactic event's areas list ordinary words that are ids too.
     */
    private fun comparedParts(kind: EntryKind, line: String): List<String> =
        if (kind == EntryKind.Faction) line.split(", ") else listOf(line)
}
