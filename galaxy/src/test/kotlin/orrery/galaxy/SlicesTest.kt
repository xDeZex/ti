package orrery.galaxy

import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Test
import orrery.catalog.Catalog
import orrery.catalog.SystemType

private val boxCombinations = listOf(false, true).flatMap { pok -> listOf(false, true).map { Boxes(pok, it) } }

class SlicesTest {
    private val atlas = Atlas(Catalog.load())

    @Test
    fun `every seed and box combination gives six slices within the band from the chosen boxes`() {
        boxCombinations.forEach { boxes ->
            repeat(500) { seed ->
                val slices = atlas.slices(boxes, Random(seed))
                val ids = slices.flatMap { it.tiles }
                assertEquals(6, slices.size)
                assertEquals(30, ids.toSet().size, "$boxes seed $seed repeats a tile")
                slices.forEach { slice ->
                    val inside = slice.tiles.map { checkNotNull(atlas[it]) }
                    assertEquals(3, inside.count { it.type == SystemType.Blue })
                    assertEquals(2, inside.count { it.type == SystemType.Red })
                    assertTrue(inside.all { boxes.ruleset(atlas.catalog).has(it.box) }, "$boxes seed $seed")
                    assertEquals(inside.flatMap { it.planets }.sumOf { it.resources }, slice.resources)
                    assertEquals(inside.flatMap { it.planets }.sumOf { it.influence }, slice.influence)
                    assertTrue(slice.resources in SliceBand.resources, "$boxes seed $seed: $slice")
                    assertTrue(slice.influence in SliceBand.influence, "$boxes seed $seed: $slice")
                    assertTrue(slice.total in SliceBand.total, "$boxes seed $seed: $slice")
                }
            }
        }
    }

    @Test
    fun `the same seed and boxes give the same slices`() {
        boxCombinations.forEach { boxes ->
            repeat(50) { seed ->
                assertEquals(atlas.slices(boxes, Random(seed)), atlas.slices(boxes, Random(seed)))
            }
        }
        assertNotEquals(atlas.slices(Boxes(), Random(1)), atlas.slices(Boxes(), Random(2)))
    }
}
