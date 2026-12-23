package orrery.galaxy

import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import orrery.catalog.Catalog

class DraftResultTest {
    private val atlas = Atlas(Catalog.load())

    private fun finished(settings: DraftSettings, random: Random = Random(settings.seed)): Draft {
        var draft = checkNotNull(atlas.draft(settings))
        while (!draft.complete) draft = draft.pick(draft.legal().random(random))
        return draft
    }

    @Test
    fun `there is no board before the last pick`() {
        val draft = finished(DraftSettings(seed = 3))
        assertNotNull(draft.result(atlas))
        assertNull(draft.undo().result(atlas))
    }

    @Test
    fun `each slice and home sits at its position and the map string reads back`() {
        listOf(Boxes(true, true), Boxes(true, false), Boxes(false, true), Boxes(false, false)).forEach { boxes ->
            repeat(100) { seed ->
                val draft = finished(DraftSettings(seed.toLong(), boxes, poolSize = 6 + seed % 5))
                val result = checkNotNull(draft.result(atlas))
                val map = atlas.parseMapString(result.mapString)

                assertEquals(37, map.spaces.size)
                assertEquals(if (boxes.thundersEdge) "112" else "18", map.spaces[0].tile)
                // The centre is written the usual way: braced, or left out when it is tile 18.
                val tokens = result.mapString.split(" ")
                assertEquals(map.spaces.drop(1).map { it.tile }, tokens.takeLast(36))
                assertEquals(if (boxes.thundersEdge) listOf("{112}") else emptyList(), tokens.dropLast(36))
                assertEquals(boxes.pok, "82a" in result.aside)
                (0..5).map(draft::hand).forEach { hand ->
                    val seat = checkNotNull(hand.position)
                    val home = map.spaces.single { map.seatAt(it.index, atlas) == seat }
                    assertEquals(draft.homeOf(checkNotNull(hand.faction))?.homeTile, home.tile)
                    val placed = atlas.layout.slicePlaces[seat - 1].map { map.spaces[it].tile }
                    assertEquals(draft.slices[checkNotNull(hand.slice)].tiles, placed)
                }
                assertTrue(map.spaces.all { it.tile != null }, "$boxes seed $seed leaves a place empty")
                assertEquals(emptyList(), map.pullList(atlas, result.aside).unknown)
                assertEquals(37 + result.aside.size, map.pullList(atlas, result.aside).count)
            }
        }
    }

    @Test
    fun `factions with two home tiles leave one beside the board, a borrower takes a free home`() {
        val byId = atlas.factions.associateBy { it.id }
        assertEquals("17" to "51", byId.getValue("ghost").let { it.homeTile to it.asideTile })
        assertEquals("94" to "118", byId.getValue("crimson").let { it.homeTile to it.asideTile })
        assertEquals("96a", byId.getValue("firmament").homeTile)
        assertNull(byId["obsidian"])
        assertNull(byId.getValue("keleres").homeTile)

        var draft = checkNotNull(atlas.draft(DraftSettings(seed = 1, poolSize = 99)))
        draft = draft.pick(FactionPick("keleres", "xxcha"))
        listOf("ghost", "crimson", "mentak", "sol", "hacan").forEach { draft = draft.pick(FactionPick(it)) }
        while (!draft.complete) draft = draft.pick(draft.legal().first())

        val result = checkNotNull(draft.result(atlas))
        assertEquals(setOf("82a", "51", "118"), result.aside.toSet())
        val placed = result.mapString.split(" ")
        assertTrue(placed.containsAll(listOf("14", "17", "94", "02")), result.mapString)
    }
}
