package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CombatModifierTest {
    private val modifiers = Catalog.load().combatModifiers
    private val byId = modifiers.associateBy { it.id.value }

    private fun modifier(id: String) = byId.getValue(id)

    @Test
    fun `every combat modifier decodes with at least one effect and window`() {
        assertEquals(195, modifiers.size)
        assertTrue(modifiers.all { it.effects.isNotEmpty() && it.windows.isNotEmpty() })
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
    fun `some effects replace those of other modifiers`() {
        val replacing = modifiers.flatMap { it.effects }.filterIsInstance<CombatEffect.ReplaceEffect>()
        assertTrue(replacing.any { it.ids.isNotEmpty() })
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

    @Test
    fun `cards are in the box that printed them`() {
        assertEquals(Box.Base, modifier("upgrade").box)
        assertEquals(Box.Codex1, modifier("greyfire").box)
        assertEquals("Greyfire Mutagen Ω", modifier("greyfire").name)
    }

    @Test
    fun `what changes a fight is offered to the combat screens and what does not is kept for reference`() {
        listOf("decoy", "bastion_mech", "sardakkcommander").forEach {
            assertTrue(modifier(it).inCombatCalculator, it)
        }
        assertFalse(modifier("regulations").inCombatCalculator)
    }

    @Test
    fun `a card with a price says so`() {
        assertEquals(ModifierCost.Exhaust, modifier("saarbt").cost)
        assertEquals(ModifierCost.TwoInfluence, modifier("empyrean_flagship").cost)
    }

    @Test
    fun `cards for one round, for one side and for anybody say so`() {
        fun ids(fits: (CombatModifier) -> Boolean) = modifiers.filter(fits).map { it.id.value }.toSet()
        assertEquals(
            setOf("mb", "f_prototype", "fire_team", "sc", "letnevagent", "solagent"),
            ids { it.spentInFirstRound },
        )
        assertEquals(
            setOf("harrow", "l4", "l1z1xcommander", "disable"),
            ids { it.onlyFor == CombatRole.Attacker },
        )
        assertEquals(setOf("nebula", "bunker"), ids { it.onlyFor == CombatRole.Defender })
        assertEquals(
            setOf("letnevagent", "solagent", "titansagent", "nomadagentthundarian", "yinagent", "bastionagent"),
            ids { it.forAnyPlayer },
        )
    }

    @Test
    fun `Crucible also speeds ships through gravity rifts`() {
        val moves = modifier("crucible").effects.filterIsInstance<CombatEffect.MoveModifier>()
        assertEquals(listOf(Amount.Fixed(1)), moves.map { it.value })
    }
}
