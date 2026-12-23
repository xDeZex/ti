package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CombatModifierTest {
    private val modifiers = Catalog.load().combatModifiers
    private val byId = modifiers.associateBy { it.id.value }

    private fun modifier(id: String) = byId.getValue(id)

    @Test
    fun `every combat modifier decodes with at least one effect and window`() {
        assertEquals(189, modifiers.size)
        assertTrue(modifiers.all { it.effects.isNotEmpty() && it.windows.isNotEmpty() })
    }

    @Test
    fun `combat modifier ids are unique`() {
        assertEquals(modifiers.size, byId.size)
    }

    @Test
    fun `summaries are short`() {
        assertEquals(emptyList(), modifiers.filter { it.summary.length > 200 }.map { it.id })
    }

    @Test
    fun `a current printing names no successor`() {
        assertEquals(emptyList(), modifiers.filter { it.current && it.supersededBy != null }.map { it.id })
    }

    @Test
    fun `a successor listed here is current`() {
        val successors = modifiers.mapNotNull { it.supersededBy }.mapNotNull { byId[it.value] }
        assertTrue(successors.isNotEmpty())
        assertTrue(successors.all { it.current })
    }

    @Test
    fun `every replaced effect names a listed modifier`() {
        val named =
            modifiers
                .flatMap { it.effects }
                .filterIsInstance<CombatEffect.ReplaceEffect>()
                .flatMap { it.ids }
        assertTrue(named.isNotEmpty())
        assertEquals(emptyList(), named.filter { it.value !in byId })
    }

    @Test
    fun `dice thresholds and counts are those of a ten sided die`() {
        val effects = modifiers.flatMap { it.effects }
        effects.filterIsInstance<CombatEffect.GrantAbility>().forEach { effect ->
            effect.hitsOn?.let { assertTrue(it in 1..10) }
            effect.dice?.let { assertTrue(it in 1..3) }
        }
        effects.filterIsInstance<CombatEffect.RemoveOnRoll>().forEach { effect ->
            assertTrue(effect.values.all { it in 1..10 })
        }
    }

    @Test
    fun `a card that shifts combat rolls has a signed amount`() {
        val bunker = modifier("bunker").effects.single() as CombatEffect.RollModifier
        assertEquals(Amount.Fixed(-4), bunker.value)
        assertEquals(listOf(RollType.Bombardment), bunker.rolls)
        assertEquals(EffectTarget.Opponent, bunker.target)
    }

    @Test
    fun `an amount that depends on the game is named`() {
        val repair = modifier("emergency").effects.single() as CombatEffect.Repair
        assertEquals(Amount.Variable(AmountRule.All), repair.value)
    }

    @Test
    fun `a modifier can apply in two windows`() {
        assertEquals(
            listOf(CombatWindow.Bombardment, CombatWindow.StartOfGroundRound),
            modifier("proxima").windows,
        )
    }

    @Test
    fun `one ability and several abilities read alike`() {
        val one = modifier("warsun").effects.single() as CombatEffect.RemoveAbility
        val several = modifier("disable").effects.single() as CombatEffect.RemoveAbility
        assertEquals(listOf(UnitAbility.PlanetaryShield), one.ability)
        assertEquals(listOf(UnitAbility.PlanetaryShield, UnitAbility.SpaceCannon), several.ability)
    }

    @Test
    fun `owners are factions or shared holders`() {
        assertEquals(ModifierOwner.OfFaction(FactionId("letnev")), modifier("letnev_flagship").owner)
        assertEquals(ModifierOwner.Defender, modifier("nebula").owner)
        assertEquals(ModifierOwner.Anyone, modifier("mb").owner)
    }

    @Test
    fun `a free passive modifier has no cost`() {
        assertNull(modifier("nebula").cost)
        assertEquals(ModifierCost.Purge, modifier("yinhero").cost)
    }
}
