package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.Catalog
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.RollType
import orrery.catalog.UnitType

private val CATALOG = Catalog.load()

class TableTest {
    private fun at(vararg events: String, laws: Set<String> = emptySet()) = CATALOG.under(events.toSet(), laws)

    private fun Catalog.unit(type: UnitType, faction: String? = null, field: Battlefield = Battlefield.Space) =
        card(Party(faction = faction?.let(::FactionId)), type, field)

    private val nebula = Matchup(
        attacker = Party(counts = mapOf(UnitType.Cruiser to 1)),
        defender = Party(counts = mapOf(UnitType.Cruiser to 1), modifiers = setOf(CombatModifierId("nebula"))),
    )

    private fun Catalog.defenderNeeds() = checkNotNull(nebula.fight(this, seed = 1)).dice(Side.Defender).single().second

    @Test
    fun `the nebula is stronger under Cosmic Phenomenae, and says so`() {
        assertEquals(6, CATALOG.defenderNeeds())
        assertEquals(6, at().defenderNeeds())
        assertEquals(4, at("cosmic_phenomenae").defenderNeeds())
        val choice = at("cosmic_phenomenae").choices(Battlefield.Space, Side.Defender, faction = null)
            .single { it.id.value == "nebula" }
        assertEquals("Nebula +3", choice.name)
    }

    @Test
    fun `war suns cannot sustain once their schematics are public`() {
        val party = Party(counts = mapOf(UnitType.WarSun to 1))

        assertEquals(1, at().mostDamaged(party, UnitType.WarSun, Battlefield.Space))
        assertEquals(0, at(laws = setOf("schematics")).mostDamaged(party, UnitType.WarSun, Battlefield.Space))
    }

    @Test
    fun `under Articles of War mechs keep only Sustain Damage`() {
        val table = at(laws = setOf("articles_war"))
        val xxcha = checkNotNull(table.unit(UnitType.Mech, "xxcha", Battlefield.Ground))
        val naaz = checkNotNull(table.unit(UnitType.Mech, "naaz"))

        assertNull(xxcha.abilities.spaceCannon)
        assertTrue(xxcha.abilities.sustainDamage)
        assertFalse(naaz.isShip)
        assertTrue(table.combatModifiers.none { it.id.value == "sardakk_mech" })
    }

    @Test
    fun `in the age of fighters every fighter is the upgraded one`() {
        val table = at("age_fighters")

        for (faction in listOf(null, "naalu")) {
            val party = Party(faction = faction?.let(::FactionId))
            val upgraded = CATALOG.card(
                party.copy(upgraded = setOf(UnitType.Fighter)),
                UnitType.Fighter,
                Battlefield.Space,
            )
            assertEquals(upgraded?.combat, table.card(party, UnitType.Fighter, Battlefield.Space)?.combat)
            assertFalse(table.canUpgrade(party, UnitType.Fighter, Battlefield.Space))
        }
    }

    @Test
    fun `with Conventions of War abandoned a bombardment hit counts three times`() {
        val invasion = Matchup(
            field = Battlefield.Ground,
            attacker = Party(counts = mapOf(UnitType.Dreadnought to 1, UnitType.Infantry to 1)),
            defender = Party(counts = mapOf(UnitType.Infantry to 4)),
        )
        fun times(table: Catalog): Int {
            val fight = checkNotNull(invasion.fight(table, seed = 1))
            val step = assertNotNull(fight.step as? FightStep.Roll)
            assertEquals(RollType.Bombardment, step.roll)
            return fight.perform(FightCommand.Roll(fight.moment, step.side, step.roll)).salvos.single().times
        }

        assertEquals(1, times(at()))
        assertEquals(3, times(at("cowabunga")))
    }

    @Test
    fun `the Wild, Wild Galaxy makes Morale Boost stronger`() {
        val boosted = nebula.copy(defender = nebula.defender.copy(modifiers = setOf(CombatModifierId("mb"))))
        fun needs(table: Catalog) = checkNotNull(boosted.fight(table, seed = 1)).dice(Side.Defender).single().second

        assertEquals(needs(at()) - 1, needs(at("wild_wild_galaxy")))
    }

    @Test
    fun `what is not counted names only what is in play`() {
        val ground = Matchup(field = Battlefield.Ground)
        fun listed(table: Catalog, matchup: Matchup) = table.notModelled(matchup).map { it.id.value }.toSet()

        assertFalse("conventions" in listed(at(), ground))
        assertTrue("conventions" in listed(at(laws = setOf("conventions")), ground))
        assertFalse("cosmic_phenomenae" in listed(at(), Matchup()))
        assertTrue("cosmic_phenomenae" in listed(at("cosmic_phenomenae"), Matchup()))
        assertFalse("cowabunga" in listed(at("cowabunga"), ground))
    }
}
