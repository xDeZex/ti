package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.catalog.UnitType.Pds
import orrery.combat.Side.Attacker
import orrery.combat.Side.Defender

private fun Fight.standing(side: Side, type: UnitType) =
    squads(side).filter { it.card.type == type }.sumOf { it.standing }

private fun Fight.choose(ship: Int): Fight {
    val due = step as FightStep.Choose
    return perform(FightCommand.Choose(moment, due.side, due.effect, setOf(ship)))
}

private fun Fight.lose(side: Side, ship: Int) =
    perform(FightCommand.Take(moment, side, Losses(destroyed = setOf(ship))))

/** The ambush is rolled, and its dice show these [faces]. */
private fun Fight.ambush(vararg faces: Int): Fight {
    val side = (step as FightStep.Roll).side
    val rolled = perform(FightCommand.Roll(moment, side, RollType.Ambush))
    assertEquals(faces.size, rolled.changeable(side)?.dice?.size, "dice")
    return faces.foldIndexed(rolled) { die, now, face ->
        val by = face - checkNotNull(now.changeable(side)).dice[die].face
        if (by == 0) now else now.play(Play.ChangeDie(side, die, by))
    }
}

class OpeningTest {
    @Test
    fun `check 3, Assault Cannon on both sides, the defender's is silent with two ships left`() {
        val fleet = party(Cruiser to 3).using("asc")
        val start = fight(fleet, fleet)
        assertEquals(FightStep.Roll(Attacker), start.step, "ships all alike need no choice")
        assertEquals(3, start.standing(Attacker, Cruiser))
        assertEquals(2, start.standing(Defender, Cruiser))
    }

    @Test
    fun `the victim chooses among its ships, no fighter, and nothing sustains it`() {
        val start = fight(party(Cruiser to 3).using("asc"), party(Dreadnought to 1, Carrier to 1, Fighter to 2))
        assertEquals(FightStep.Choose(Defender, Aftermath.Assault, Defender, 1), start.step)
        val (dreadnought) = start.ids(Defender, Dreadnought)
        val (carrier) = start.ids(Defender, Carrier)
        assertEquals(setOf(dreadnought, carrier), start.choosable().map { it.id }.toSet())
        assertEquals(setOf(carrier), start.suggestedChoice())
        val struck = start.choose(dreadnought)
        assertEquals(0, struck.standing(Defender, Dreadnought))
        assertEquals(1, struck.standing(Defender, Carrier))
        assertEquals(FightStep.Roll(Attacker), struck.step)
    }

    @Test
    fun `Assault Cannon needs three ships that are no fighters when it works`() {
        val foe = party(Dreadnought to 1, Carrier to 1)
        val start = fight(party(Cruiser to 2, Fighter to 3).using("asc"), foe)
        assertEquals(FightStep.Roll(Attacker), start.step)

        val asked = fight(party(Cruiser to 3).using("asc"), foe)
        val fewer = asked.play(Play.Destroy(Attacker, asked.ids(Attacker, Cruiser).take(1).toSet()))
        assertEquals(FightStep.Roll(Attacker), fewer.step, "one is gone before the choice is made")
        assertEquals(1, fewer.standing(Defender, Dreadnought))
        assertEquals(1, fewer.standing(Defender, Carrier))
    }

    @Test
    fun `Direct Hit on a ship that Assault Cannon has counted`() {
        val start = fight(party(Cruiser to 2, Carrier to 1), party(Dreadnought to 1, Cruiser to 2).using("asc"))
        val asked = FightStep.Choose(Attacker, Aftermath.Assault, Attacker, 1)
        assertEquals(asked, start.step)
        val (dreadnought) = start.ids(Defender, Dreadnought)
        val hit = start.play(Play.AddHits(Defender, 1))
        val sustained = hit.perform(FightCommand.Take(hit.moment, Defender, Losses(sustained = setOf(dreadnought))))
        assertEquals(asked, sustained.step)
        val after = sustained.choose(start.ids(Attacker, Carrier).single()).play(Play.DirectHit(Defender, dreadnought))
        assertEquals(1, after.standing(Attacker, Carrier), "two ships are too few")
        assertEquals(FightStep.Roll(Attacker), after.step)
    }

    @Test
    fun `the battle is over at once when Assault Cannon takes the last ship`() {
        val start = fight(party(Cruiser to 3).using("asc"), party(Cruiser to 1))
        assertEquals(Ending.Won(Attacker), start.ending)
        assertEquals(emptyList(), start.salvos)
    }

    @Test
    fun `Assault Cannon counts what space cannon have left`() {
        val start = fight(party(Cruiser to 3).using("asc"), party(Dreadnought to 1, Carrier to 1, Pds to 1), seed = 1)
        val fired = start.roll()
        val by = 10 - checkNotNull(fired.changeable(Defender)).dice.single().face
        val hit = if (by == 0) fired else fired.play(Play.ChangeDie(Defender, 0, by))
        val after = hit.lose(Attacker, hit.ids(Attacker, Cruiser).first())
        assertEquals(FightStep.Roll(Attacker), after.step)
        assertEquals(2, after.standing(Defender, Dreadnought) + after.standing(Defender, Carrier))
    }

    @Test
    fun `check 8, an ambush has no modifiers, and a destroyer lost to it makes no barrage`() {
        val start = fight(party(Cruiser to 2).of("mentak").using("mb"), party(Destroyer to 1, Carrier to 1))
        assertEquals(FightStep.Roll(Attacker, RollType.Ambush), start.step)
        assertEquals(listOf(7, 7), start.dice(Attacker).map { it.second })
        val hit = start.ambush(6, 7)
        assertEquals(FightStep.TakeHits(Defender, 1), hit.step)
        assertEquals(listOf(CombatWindow.StartOfSpaceCombat), hit.open)
        val after = hit.lose(Defender, hit.ids(Defender, Destroyer).single())
        assertEquals(FightStep.Roll(Attacker), after.step)
        assertEquals(listOf(6, 6), after.dice(Attacker).map { it.second }, "they roll again, now with the card")
    }

    @Test
    fun `the two that hit best make the ambush, and hits can be sustained`() {
        val start = fight(party(Cruiser to 1, Destroyer to 3).of("mentak"), party(Dreadnought to 1, Carrier to 1))
        assertEquals(listOf(7, 9), start.dice(Attacker).map { it.second })
        val hit = start.ambush(10, 1)
        val (dreadnought) = hit.ids(Defender, Dreadnought)
        val after = hit.perform(FightCommand.Take(hit.moment, Defender, Losses(sustained = setOf(dreadnought))))
        assertEquals(ShipState.Damaged, after.standing(Defender).single { it.id == dreadnought }.state)
        assertEquals(FightStep.Roll(Attacker, RollType.AntiFighterBarrage), after.step)
    }

    @Test
    fun `nobody has to make an ambush, and a late change of its dice is owed`() {
        val start = fight(party(Cruiser to 2).of("mentak"), party(Cruiser to 2))
        val held = start.play(Play.HoldFire(Attacker), by = Attacker)
        assertEquals(FightStep.Roll(Attacker), held.step)
        assertEquals(emptyList(), held.salvos)
        assertTrue(held.canAnnounce)
        assertFalse(start.fits(Play.HoldFire(Defender)))

        val missed = start.ambush(1, 1)
        assertEquals(FightStep.Roll(Attacker), missed.step)
        assertEquals(FightStep.TakeHits(Defender, 1), missed.play(Play.ChangeDie(Attacker, 0, 9)).step)
    }

    @Test
    fun `a flagship that repairs itself does so after the ambush, on either side`() {
        val raiders = party(Cruiser to 1).of("mentak")
        val letnev = party(Flagship to 1).of("letnev")
        for ((start, side) in listOf(fight(raiders, letnev) to Defender, fight(letnev, raiders) to Attacker)) {
            val hit = start.ambush(10)
            val flagship = hit.ids(side, Flagship).toSet()
            val after = hit.perform(FightCommand.Take(hit.moment, side, Losses(sustained = flagship)))
            assertEquals(FightStep.Roll(Attacker), after.step)
            assertEquals(ShipState.Whole, after.standing(side).single().state)
        }
    }

    @Test
    fun `the attacker's ambush comes before the defender's Assault Cannon`() {
        val start = fight(party(Cruiser to 2).of("mentak"), party(Cruiser to 3).using("asc"))
        assertEquals(FightStep.Roll(Attacker, RollType.Ambush), start.step)
        assertEquals(2, start.standing(Attacker, Cruiser))

        val missed = start.ambush(1, 1)
        assertEquals(1, missed.standing(Attacker, Cruiser))
        assertEquals(FightStep.Roll(Attacker), missed.step)

        val hit = start.ambush(10, 1)
        val after = hit.lose(Defender, hit.ids(Defender, Cruiser).first())
        assertEquals(2, after.standing(Attacker, Cruiser), "two ships are too few for the cannon")
    }

    @Test
    fun `Assault Cannon after an ambush still leads to a stalemate`() {
        val start = fight(party(Cruiser to 2).of("mentak").hopeless(), party(Cruiser to 3).using("asc").hopeless())
        assertEquals(Ending.Stalemate, start.ambush(1, 1).ending)
    }

    @Test
    fun `an ambush that takes the last ship ends the battle`() {
        val hit = fight(party(Cruiser to 1).of("mentak"), party(Cruiser to 1)).ambush(10)
        assertEquals(Ending.Won(Attacker), hit.lose(Defender, hit.ids(Defender, Cruiser).single()).ending)
    }

    @Test
    fun `an ambush comes before anyone says that nobody can win`() {
        val start = fight(party(Cruiser to 1).of("mentak").hopeless(), party(Cruiser to 1).hopeless())
        assertEquals(FightStep.Roll(Attacker, RollType.Ambush), start.step)
        assertEquals(Ending.Stalemate, start.ambush(1).ending)
    }

    // By hand: abilities that are a ship given up, a hit, or both.

    @Test
    fun `Impulse Core and Dimensional Splicer are plays before the first roll`() {
        val start = fight(party(Cruiser to 2).of("yin"), party(Carrier to 1, Fighter to 2))
        val given = start.play(Play.Destroy(Attacker, setOf(start.ids(Attacker, Cruiser).first())))
        assertEquals(FightStep.Roll(Attacker), given.step)
        val hit = given.play(Play.AddHits(Defender, 1, nonFighterFirst = true))
        assertEquals(FightStep.TakeHits(Defender, 1, nonFighter = 1), hit.step)
        val after = hit.lose(Defender, hit.ids(Defender, Carrier).single())
        assertEquals(FightStep.Roll(Attacker), after.step)
        assertEquals(1, after.round)
    }

    @Test
    fun `Devotion between two rounds, also with the last ship`() {
        val foe = party(Cruiser to 1).copy(bonus = -3)
        val second = (1L..20).map { fight(party(Cruiser to 1).of("yin").hopeless(), foe, it).playOneRound() }
            .first { it.round == 2 }
        val own = Play.Destroy(Attacker, second.ids(Attacker, Cruiser).toSet())
        val hit = Play.AddHits(Defender, 1)
        for (order in listOf(listOf(own, hit), listOf(hit, own))) {
            val due = order.fold(second) { now, play -> now.play(play, by = Attacker) }
            assertEquals(FightStep.TakeHits(Defender, 1), due.step, "$order")
            assertEquals(Ending.BothGone, due.lose(Defender, due.ids(Defender, Cruiser).single()).ending, "$order")
        }
    }

    @Test
    fun `Exotrireme II takes itself and two ships between two rounds`() {
        val start = fight(
            party(Dreadnought to 2).of("sardakk").upgraded(Dreadnought).hopeless(),
            party(Dreadnought to 3).copy(bonus = -4),
        )
        val second = generateSequence(start) { it.next() }.first { it.round == 2 }
        val own = second.play(Play.Destroy(Attacker, second.ids(Attacker, Dreadnought).take(1).toSet()))
        val after = own.play(Play.Destroy(Defender, own.ids(Defender, Dreadnought).take(2).toSet()))
        assertEquals(1, after.standing(Defender, Dreadnought))
        assertEquals(1, after.standing(Attacker, Dreadnought))
        assertEquals(FightStep.Roll(Attacker), after.step)
        assertEquals(2, after.round)
    }

    @Test
    fun `the survivor of the last round can still repair`() {
        val won = fight(
            party(Dreadnought to 1).sure().copy(damaged = mapOf(Dreadnought to 1)),
            party(Fighter to 1).hopeless(),
        )
            .playOneRound()
        assertEquals(Ending.Won(Attacker), won.ending)
        val repaired = won.play(Play.Repair(Attacker, won.ids(Attacker, Dreadnought).toSet()), by = Attacker)
        assertEquals(Ending.Won(Attacker), repaired.ending)
        assertEquals(ShipState.Whole, repaired.standing(Attacker).single().state)
    }

    @Test
    fun `a free roll shows its dice and changes nothing else`() {
        val start = fight(party(Cruiser to 1), party(Cruiser to 1))
        val rolled = start.play(Play.FreeRoll(Attacker, dice = 3, hitsOn = 6), by = Attacker)
        val more = rolled.play(Play.FreeRoll(Attacker, dice = 2, hitsOn = 6), by = Attacker)
        assertEquals(start, more.copy(plays = emptyList(), moment = start.moment))
        assertEquals(3, more.freeRoll(0)?.size)
        assertEquals(rolled.freeRoll(0), more.freeRoll(0))
        // Five at once have the faces of three and two.
        val five = start.play(Play.FreeRoll(Attacker, dice = 5, hitsOn = 6), by = Attacker).freeRoll(0)
        assertEquals(five, more.freeRoll(0).orEmpty() + more.freeRoll(1).orEmpty())
        assertTrue(five.orEmpty().all { it in 1..10 })
        assertNull(more.freeRoll(2))
        assertFalse(start.fits(Play.FreeRoll(Attacker, dice = 0, hitsOn = 6)))
        assertFalse(start.fits(Play.FreeRoll(Attacker, dice = 1, hitsOn = 11)))
    }

    @Test
    fun `check 15, the start of combat agrees with the odds`() {
        val matchups = mapOf(
            "Assault Cannon" to (party(Cruiser to 3).using("asc") to party(Dreadnought to 1, Cruiser to 2)),
            "Assault Cannon on both sides" to
                (party(Cruiser to 3, Fighter to 1).using("asc") to party(Cruiser to 2, Carrier to 2).using("asc")),
            "Assault Cannon at a Yin flagship" to
                (party(Cruiser to 4).using("asc") to party(Flagship to 1, Fighter to 2).of("yin")),
            "Assault Cannon after space cannon" to
                (party(Cruiser to 3).using("asc") to party(Dreadnought to 1, Cruiser to 1, Pds to 2)),
            "Ambush" to (party(Cruiser to 1, Destroyer to 2).of("mentak") to party(Dreadnought to 1, Cruiser to 1)),
            "Ambush at the Letnev flagship" to
                (party(Cruiser to 3).of("mentak") to party(Flagship to 1).of("letnev")),
            "Ambush at Duranium Armor" to
                (party(Cruiser to 2, Fighter to 1).of("mentak") to party(Dreadnought to 2).using("da")),
            "Ambush against Assault Cannon" to
                (party(Cruiser to 2).of("mentak") to party(Cruiser to 3).using("asc")),
            "Ambush and Assault Cannon" to
                (
                    party(Cruiser to 2, Destroyer to 1).of("mentak").using("asc", "mb") to
                        party(Destroyer to 2, Dreadnought to 1, Fighter to 2).using("asc", "da")
                    ),
        )
        for ((name, sides) in matchups) {
            val matchup = Matchup(attacker = sides.first, defender = sides.second)
            assertAgrees(name, matchup)
            assertAgrees("$name, defending", matchup.swapped())
        }
    }
}
