package orrery.app.ui.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import orrery.catalog.Catalog
import orrery.catalog.UnitType
import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.combat.fight
import orrery.testkit.CATALOG

class CourseTest {
    private val fleets = Matchup(
        attacker = Party(counts = mapOf(UnitType.Dreadnought to 2, UnitType.Fighter to 2)),
        defender = Party(counts = mapOf(UnitType.Cruiser to 4)),
    )
    private val start: Fight = checkNotNull(fleets.fight(CATALOG, seed = 3))

    private fun Course.next(): Course = when (val step = checkNotNull(now.step)) {
        is FightStep.Roll -> act(FightCommand.Roll(now.moment, step.side))
        is FightStep.TakeHits -> act(FightCommand.Take(now.moment, step.side, now.suggestion()))
        is FightStep.Choose, is FightStep.Settle, is FightStep.Window -> error("this battle never waits for it")
    }

    private fun Course.written(): JsonObject = courseJson.encodeToJsonElement(saved()).jsonObject

    private fun JsonObject.with(field: String, value: JsonElement) = JsonObject(this + (field to value))

    private fun JsonObject.read(): Course =
        courseJson.decodeFromString<SavedCourse>(courseJson.encodeToString(this)).course()

    /** Every state from here back to the first. */
    private fun Course.past(): List<Fight> =
        generateSequence(this) { course -> course.stepBack().takeIf { course.canStepBack } }.map { it.now }.toList()

    @Test
    fun `a course is read as it was written at every step, with all its past`() {
        var course = Course(start).copy(fast = true)
        while (course.now.ending == null) {
            course = course.next()
            val read = course.written().read()
            assertEquals(course.past(), read.past())
            assertTrue(read.fast)
        }
        val again = course.again(seed = 5).next()
        assertEquals(again.past(), again.written().read().past())
        assertEquals(course.past(), again.written().read().stepBack().stepBack().past())
    }

    @Test
    fun `dice that lay on the table do not tumble again after a restart`() {
        assertFalse(Course(start).next().written().read().forward)
    }

    @Test
    fun `dice that tumble go on when the same roll comes back from another device`() {
        val rolled = Course(start).next()
        assertTrue(rolled.seenAfter(rolled).forward)
        val restored = rolled.written().read()
        assertFalse(rolled.seenAfter(restored).forward)
    }

    @Test
    fun `an act that changes nothing is no step`() {
        val rolled = Course(start).next()
        assertEquals(rolled, rolled.act(FightCommand.Roll(moment = 9, side = Side.Attacker)))
    }

    /** What is left of [course] when its acts are lost: no past, but it is fought on, and that is kept again. */
    private fun assertGoesOn(course: Course, read: Course) {
        assertEquals(listOf(course.now), read.past())
        val next = read.next()
        assertEquals(listOf(course.next().now, course.now), next.past())
        assertEquals(next.past(), next.written().read().past())
        // The same fleets again are the whole ones, not those of the state it went on from.
        assertEquals(start.copy(seed = 8), next.written().read().again(seed = 8).now)
    }

    @Test
    fun `acts that this version cannot read cost the steps back, not the battle`() {
        val course = Course(start).next().next()
        val unknown = courseJson.parseToJsonElement("""[{"type":"commands","commands":[{"type":"wormhole"}]}]""")
        assertGoesOn(course, course.written().with("acts", unknown).read())
        assertGoesOn(course, course.written().with("acts", JsonPrimitive("nonsense")).read())
    }

    @Test
    fun `acts that now lead elsewhere cost the steps back, not the battle`() {
        val course = Course(start).next().next()
        val other = course.written().with("start", courseJson.encodeToJsonElement(start.copy(seed = 4)))
        assertEquals(listOf(course.now), other.read().past())

        val fewer = course.written().with("acts", course.stepBack().written().getValue("acts"))
        assertGoesOn(course, fewer.read())
    }

    @Test
    fun `a field this version does not know is passed over`() {
        val course = Course(start).next()
        assertEquals(course.past(), course.written().with("weather", JsonPrimitive("ion storm")).read().past())
    }

    @Test
    fun `a state that no screen can show is refused`() {
        val stuck = start.copy(steps = emptyList())
        assertFails { Course(start).written().with("now", courseJson.encodeToJsonElement(stuck)).read() }
    }

    @Test
    fun `a device with other dice values does not take a shared battle for the same`() {
        val other = Catalog(
            factions = CATALOG.factions,
            combatModifiers = CATALOG.combatModifiers,
            units = CATALOG.units.map { unit ->
                if (unit.type == UnitType.Cruiser) unit.copy(combat = unit.combat?.copy(hitsOn = 1)) else unit
            },
        )
        // A first roll in which a cruiser of the defender misses, which on the other device hits.
        val course = (1L..100L).firstNotNullOf { seed ->
            Course(checkNotNull(fleets.fight(CATALOG, seed))).next().next()
                .takeIf { rolled -> rolled.salvo(Side.Defender)?.dice.orEmpty().any { it.worth == 0 } }
        }
        val shared = checkNotNull(course.shared())
        assertEquals(course.now, shared.course(CATALOG, null).now)
        assertFailsWith<IllegalArgumentException> { shared.course(other, null) }
    }
}
