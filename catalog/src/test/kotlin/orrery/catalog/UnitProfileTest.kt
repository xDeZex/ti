package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class UnitProfileTest {
    private val units = Catalog.load().units
    private val byId = units.associateBy { it.id }

    private fun unit(id: String) = byId.getValue(UnitId(id))

    @Test
    fun `unit ids are unique`() {
        assertEquals(units.size, byId.size)
    }

    @Test
    fun `a dreadnought bombards and sustains`() {
        val dreadnought = unit("dreadnought")
        assertEquals(4, dreadnought.cost)
        assertEquals(CombatRoll(hitsOn = 5, dice = Dice.Fixed(1)), dreadnought.combat)
        assertEquals(AbilityRoll(hitsOn = 5, dice = 1), dreadnought.abilities.bombardment)
        assertTrue(dreadnought.abilities.sustainDamage)
        assertEquals(UnitId("dreadnought2"), dreadnought.upgradedBy)
    }

    @Test
    fun `upgraded PDS reaches adjacent systems`() {
        assertEquals(AbilityRoll(hitsOn = 5, dice = 1, deepRange = true), unit("pds2").abilities.spaceCannon)
        assertNull(unit("pds").combat)
    }

    @Test
    fun `the Winnu flagship rolls a die per opposing non-fighter ship`() {
        assertEquals(Dice.PerOpponentNonFighterShip, unit("winnu_flagship").combat?.dice)
    }

    @Test
    fun `a space dock produces its planet's resources plus a bonus`() {
        assertEquals(Production.ResourcesPlus(2), unit("spacedock").production)
        assertEquals(Production.ResourcesPlus(4), unit("spacedock2").production)
        assertEquals(Production.Fixed(5), unit("saar_spacedock").production)
    }

    @Test
    fun `dice and production keep their JSON form`() {
        listOf("3", "\"opponentNonFighterShips\"").forEach {
            assertEquals(it, Json.encodeToString(Json.decodeFromString<Dice>(it)))
        }
        listOf("5", "\"resources+2\"").forEach {
            assertEquals(it, Json.encodeToString(Json.decodeFromString<Production>(it)))
        }
    }

    @Test
    fun `unknown dice and production are refused`() {
        listOf("\"allShips\"", "\"3\"").forEach {
            assertFailsWith<SerializationException> { Json.decodeFromString<Dice>(it) }
            assertFailsWith<SerializationException> { Json.decodeFromString<Production>(it) }
        }
    }

    @Test
    fun `combat values are within a ten-sided die`() {
        units.forEach { unit ->
            val abilities = unit.abilities
            val rolls = listOfNotNull(abilities.spaceCannon, abilities.antiFighterBarrage, abilities.bombardment)
            val hitsOn = rolls.map { it.hitsOn } + listOfNotNull(unit.combat?.hitsOn)
            assertTrue(hitsOn.all { it in 1..10 } && rolls.all { it.dice > 0 }, unit.id.value)
        }
    }

    @Test
    fun `references between units resolve`() {
        units.forEach { unit ->
            listOfNotNull(unit.upgradedBy, unit.upgradesFrom, unit.supersededBy)
                .forEach { assertNotNull(byId[it], unit.id.value) }
        }
    }

    @Test
    fun `an upgraded profile names the profile and technology it comes from`() {
        units.forEach { unit ->
            val upgrade = unit.upgradedBy?.let { byId.getValue(it) } ?: return@forEach
            assertEquals(unit.id, upgrade.upgradesFrom, unit.id.value)
            assertNotNull(upgrade.techId, upgrade.id.value)
            assertEquals(unit.type, upgrade.type, unit.id.value)
        }
    }

    @Test
    fun `units and their upgrade technologies point at each other`() {
        val catalog = Catalog.load()
        val technologies = catalog.technologies.associateBy { it.id }
        units.forEach { unit ->
            val tech = unit.techId ?: return@forEach
            assertEquals(unit.id, technologies.getValue(tech).unitId, unit.id.value)
        }
        catalog.technologies.forEach { tech ->
            val unit = tech.unitId ?: return@forEach
            assertEquals(tech.id, byId.getValue(unit).techId, tech.id.value)
        }
    }
}
