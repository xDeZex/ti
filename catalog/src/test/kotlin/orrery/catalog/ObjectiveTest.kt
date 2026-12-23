package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ObjectiveTest {
    private val objectives = Catalog.load().objectives
    private val byId = objectives.associateBy { it.id.value }

    @Test
    fun `objective ids are unique`() {
        val ids = objectives.map { it.id }
        assertEquals(ids.distinct(), ids)
    }

    @Test
    fun `there are twenty publics of each stage and forty secrets`() {
        val counts = objectives.groupingBy { it.type to it.stage }.eachCount()
        assertEquals(20, counts[Objective.Type.Public to 1])
        assertEquals(20, counts[Objective.Type.Public to 2])
        assertEquals(40, counts[Objective.Type.Secret to null])
    }

    @Test
    fun `a stage two public is worth two points and every other objective one`() {
        objectives.forEach { assertEquals(if (it.stage == 2) 2 else 1, it.vp, it.id.value) }
    }

    @Test
    fun `publics are scored in the status phase`() {
        val publics = objectives.filter { it.type == Objective.Type.Public }
        assertTrue(publics.all { it.phase == Objective.ScoringPhase.Status })
    }

    @Test
    fun `an objective fits in a short line`() {
        objectives.forEach { assertTrue(it.condition.length <= 200, it.id.value) }
    }

    @Test
    fun `a spending objective says what is paid`() {
        assertEquals(
            ObjectiveCheck.Spend(ObjectiveCheck.Currency.Resources, 8),
            byId.getValue("monument").check,
        )
        assertEquals(ObjectiveCheck.SpendAll(3, 3, 3), byId.getValue("amass_wealth").check)
    }

    @Test
    fun `a board objective names the systems that count`() {
        val check =
            ObjectiveCheck.SystemsOccupied(
                count = 2,
                where = listOf(ObjectiveCheck.SystemTag.AdjacentMecatol),
                units = ObjectiveCheck.Presence.Ships,
            )
        assertEquals(check, byId.getValue("intimidate").check)
    }

    @Test
    fun `a combat moment may leave the kind of combat open`() {
        val flagship = byId.getValue("uf").check as ObjectiveCheck.EventWinCombat
        val anomaly = byId.getValue("btv").check as ObjectiveCheck.EventWinCombat
        assertEquals(ObjectiveCheck.Combat.Space, flagship.combat)
        assertNull(anomaly.combat)
    }

    @Test
    fun `a reworded objective names the box that reworded it`() {
        assertEquals(Box.Codex3, byId.getValue("mew").revised)
        assertNull(byId.getValue("corner").revised)
    }
}
