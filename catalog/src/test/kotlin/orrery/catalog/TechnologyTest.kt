package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TechnologyTest {
    private val technologies = Catalog.load().technologies
    private val byId = technologies.associateBy { it.id }

    private fun tech(id: String) = byId.getValue(TechId(id))

    @Test
    fun `technology ids are unique`() {
        assertEquals(technologies.size, byId.size)
    }

    @Test
    fun `War Sun needs three red and one yellow and gives its unit`() {
        val warSun = tech("ws")
        assertEquals(Prerequisites(blue = 0, green = 0, red = 3, yellow = 1), warSun.prerequisites)
        assertEquals(TechColor.UnitUpgrade, warSun.color)
        assertEquals(UnitId("warsun"), warSun.unitId)
        assertNull(warSun.factionId)
    }

    @Test
    fun `unit upgrades are exactly the technologies that give a unit`() {
        technologies.forEach { assertEquals(it.color == TechColor.UnitUpgrade, it.unitId != null, it.id.value) }
    }

    @Test
    fun `no technology needs more than four prerequisites`() {
        technologies.forEach {
            val p = it.prerequisites
            val counts = listOf(p.blue, p.green, p.red, p.yellow)
            assertTrue(counts.all { count -> count >= 0 } && counts.sum() <= 4, it.id.value)
        }
    }

    @Test
    fun `a replaced printing is not current and points at its successor`() {
        assertEquals(TechId("x89c4"), tech("x89").supersededBy)
        technologies.forEach {
            val successor = it.supersededBy ?: return@forEach
            assertFalse(it.current, it.id.value)
            assertNotNull(byId[successor], it.id.value)
        }
    }

    @Test
    fun `references between technologies resolve`() {
        technologies.forEach { tech ->
            listOfNotNull(tech.unitUpgradeOf, tech.flipSideId).forEach { assertNotNull(byId[it], tech.id.value) }
        }
    }

    @Test
    fun `the back of a double-sided card cannot be researched`() {
        val front = tech("parasite-firm")
        val back = byId.getValue(assertNotNull(front.flipSideId))
        assertEquals(front.id, back.flipSideId)
        assertTrue(front.researchable)
        assertFalse(back.researchable)
    }

    @Test
    fun `summaries fit in 200 characters`() {
        technologies.forEach { assertTrue(it.summary.length in 1..200, it.id.value) }
    }
}
