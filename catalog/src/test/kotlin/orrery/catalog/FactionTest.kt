package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FactionTest {
    private val factions = Catalog.load().factions
    private val byId = factions.associateBy { it.id }

    private fun faction(id: String) = byId.getValue(FactionId(id))

    @Test
    fun `every faction has its own id`() {
        assertEquals(factions.size, byId.size)
    }

    @Test
    fun `each box brings its factions`() {
        assertEquals(
            mapOf(Box.Base to 17, Box.ProphecyOfKings to 7, Box.Codex3 to 3, Box.ThundersEdge to 6),
            factions.groupingBy { it.box }.eachCount(),
        )
    }

    @Test
    fun `only the Obsidian cannot be chosen at setup`() {
        assertEquals(listOf(FactionId("obsidian")), factions.filterNot { it.selectable }.map { it.id })
    }

    @Test
    fun `the Firmament and the Obsidian flip into each other`() {
        assertEquals(FactionId("obsidian"), faction("firmament").flipsTo)
        assertEquals(FactionId("firmament"), faction("obsidian").flipsFrom)
    }

    @Test
    fun `each Keleres variant takes the home of the faction it excludes`() {
        val variants = factions.filter { it.variantOf == FactionId("keleres") }

        assertEquals(3, variants.size)
        for (variant in variants) {
            val excluded = byId.getValue(checkNotNull(variant.excludesFaction))
            assertEquals(excluded.homeSystemTileId, variant.homeSystemTileId)
            assertEquals(excluded.homePlanets, variant.homePlanets)
            assertEquals(FactionId("keleres"), variant.ruleFactionId)
        }
    }

    @Test
    fun `Sol sets up with its starting fleet`() {
        val sol = faction("sol")

        assertEquals(
            UnitCounts(infantry = 5, fighter = 3, destroyer = 1, carrier = 2, spaceDock = 1),
            sol.startingUnits.counts,
        )
        assertEquals(4, sol.commodities)
    }

    @Test
    fun `the Creuss home system sits off the map behind a gate`() {
        val creuss = faction("ghost")

        assertEquals(TileId("51"), creuss.homeSystemTileId)
        assertEquals(TileId("17"), creuss.mapTileId)
    }

    @Test
    fun `the Nomad has three agents`() {
        assertEquals(2, faction("nomad").leaders.additionalAgents.size)
    }

    @Test
    fun `the Empyrean have a second promissory note`() {
        assertEquals(listOf("blood_pact"), faction("empyrean").additionalPromissoryNotes.map { it.id })
    }

    @Test
    fun `the Argent pick two of three technologies`() {
        val choice = checkNotNull(faction("argent").startingTechChoice)

        assertEquals(2, choice.count)
        assertEquals(listOf(TechId("nm"), TechId("st"), TechId("ps")), choice.options)
    }

    @Test
    fun `a Keleres pick depends on the other players`() {
        assertNull(checkNotNull(faction("keleresm").startingTechChoice).options)
    }

    @Test
    fun `a choice of technologies offers at least as many as it grants`() {
        for (choice in factions.mapNotNull { it.startingTechChoice }) {
            val options = choice.options ?: continue
            assertTrue(options.size >= choice.count, choice.rule)
        }
    }

    @Test
    fun `the Nekro breakthrough has no synergy and the others pair two colours`() {
        assertTrue(faction("nekro").breakthrough.synergy.isEmpty())
        for (other in factions.filter { it.id != FactionId("nekro") }) {
            assertEquals(
                2,
                other.breakthrough.synergy
                    .toSet()
                    .size,
                other.id.value,
            )
        }
    }

    @Test
    fun `commodities and home planets are in range`() {
        for (faction in factions) {
            assertTrue(faction.commodities in 1..6, faction.id.value)
            assertTrue(faction.homePlanets.size in 1..3, faction.id.value)
        }
    }

    @Test
    fun `every faction that can be chosen starts with a space dock`() {
        for (faction in factions.filter { it.selectable }) {
            assertEquals(1, faction.startingUnits.counts.spaceDock, faction.id.value)
        }
        assertFalse(faction("obsidian").startingUnits.counts.spaceDock > 0)
    }

    @Test
    fun `every summary fits in two hundred characters`() {
        for (faction in factions) {
            val leaders = with(faction.leaders) { listOf(agent, commander, hero) + additionalAgents }
            val summaries =
                faction.abilities.map { it.summary } +
                    leaders.map { it.summary } +
                    (faction.additionalPromissoryNotes + faction.promissoryNote).map { it.summary } +
                    faction.breakthrough.summary
            assertTrue(summaries.all { it.length in 1..200 }, faction.id.value)
        }
    }
}
