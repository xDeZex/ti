package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RelicTest {
    private val relics = Catalog.load().relics
    private val byId = relics.associateBy { it.id.value }

    @Test
    fun `relic ids are unique`() {
        assertEquals(relics.size, relics.map { it.id }.distinct().size)
    }

    @Test
    fun `each box brings its relics`() {
        assertEquals(
            mapOf(Box.ProphecyOfKings to 10, Box.Codex2 to 3, Box.Codex4 to 3, Box.ThundersEdge to 7),
            relics.groupingBy { it.box }.eachCount(),
        )
    }

    @Test
    fun `ten relics are playable without Prophecy of Kings`() {
        val without = relics.filterNot { it.requiresPok }
        assertEquals(10, without.size)
        assertTrue(without.all { it.box == Box.Codex4 || it.box == Box.ThundersEdge })
    }

    @Test
    fun `the Shard's point moves with the card`() {
        assertEquals(listOf("shard"), relics.filter { it.vpMovable }.map { it.id.value })
        assertEquals(VpSourceId("shard"), byId.getValue("shard").vpSourceId)
    }

    @Test
    fun `every relic that grants points names its source`() {
        assertTrue(relics.filter { it.grantsVp }.all { it.vpSourceId != null })
    }

    @Test
    fun `combat relics name their modifier`() {
        assertTrue(relics.filter { it.affectsCombat }.all { it.combatModifierId != null })
        assertNull(byId.getValue("codex").combatModifierId)
    }

    @Test
    fun `no relic is replaced`() {
        assertTrue(relics.all { it.current && it.supersededBy == null })
    }

    @Test
    fun `summaries are one short line`() {
        assertTrue(relics.all { it.summary.isNotBlank() && it.summary.length <= 200 && '\n' !in it.summary })
    }
}
