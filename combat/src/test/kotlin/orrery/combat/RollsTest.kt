package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.RollType
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Pds
import orrery.combat.Side.Attacker

private fun Fight.assertRolls(type: RollType, ofHits: RollType = type, changeable: RollType = ofHits) {
    assertEquals(type, rollType, "roll")
    assertEquals(ofHits, rollOfHits, "of the hits")
    assertEquals(changeable, changeableRoll, "changeable")
}

class RollsTest {
    @Test
    fun `space cannon opens the battle, may be left out, and holding fire is said`() {
        val start = fight(party(Cruiser to 2, Pds to 1), party(Cruiser to 2))
        start.assertRolls(RollType.SpaceCannon)
        assertTrue(start.isOpening(RollType.SpaceCannon))
        assertTrue(RollType.SpaceCannon.isOptional)
        assertFalse(RollType.Combat.isOptional)
        assertFalse(start.holdsFire(Attacker))
        assertTrue(start.play(Play.HoldFire(Attacker), by = Attacker).holdsFire(Attacker))
    }

    @Test
    fun `cards work on the round at an ambush, and holding it back is not holding fire`() {
        val start = fight(party(Cruiser to 2).of("mentak"), party(Cruiser to 2))
        start.assertRolls(RollType.Ambush, changeable = RollType.Combat)
        assertTrue(RollType.Ambush.isOptional)
        assertFalse(start.isOpening(RollType.Ambush))
        assertFalse(start.play(Play.HoldFire(Attacker), by = Attacker).holdsFire(Attacker))
    }

    @Test
    fun `a side that holds its cannon and then its ambush still holds its fire`() {
        val start = fight(party(Cruiser to 2, Pds to 1).of("mentak"), party(Cruiser to 2))
        val cannon = start.play(Play.HoldFire(Attacker), by = Attacker)
        assertEquals(FightStep.Roll(Attacker, RollType.Ambush), cannon.step)
        assertTrue(cannon.holdsFire(Attacker))
        assertTrue(cannon.play(Play.HoldFire(Attacker), by = Attacker).holdsFire(Attacker))
    }

    @Test
    fun `before a bombardment at the end of a round the hits are still those of the round`() {
        val start = checkNotNull(
            Matchup(Battlefield.Ground, party(Dreadnought to 1, Infantry to 9).of("l1z1x"), party(Infantry to 30))
                .fight(catalog, 1),
        )
        start.assertRolls(RollType.Bombardment)
        assertTrue(start.isOpening(RollType.Bombardment))
        val after = generateSequence(start.roll()) { it.next() }
            .first { it.step == FightStep.Roll(Attacker, RollType.Bombardment) }
        after.assertRolls(RollType.Bombardment, ofHits = RollType.Combat)
        assertFalse(after.isOpening(RollType.Bombardment))
    }

    @Test
    fun `between rounds is before the dice of a round that is not the first`() {
        val start = fight(party(Cruiser to 5), party(Cruiser to 5))
        assertFalse(start.isBetweenRounds)
        val next = start.playOneRound()
        assertTrue(next.isBetweenRounds)
        next.assertRolls(RollType.Combat)
        assertFalse(next.roll().isBetweenRounds)
    }
}
