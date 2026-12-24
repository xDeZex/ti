package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.RollType.AntiFighterBarrage
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.catalog.UnitType.Infantry
import orrery.combat.Side.Attacker
import orrery.combat.Side.Defender

private val barrage = setOf(AntiFighterBarrage)

private fun Fight.lose(side: Side) = play(Play.Destroy(side, standing(side).map { it.id }.toSet()))

private fun Fight.infantry(side: Side) = cargo(side).filter { it.card.type == Infantry }.sumOf { it.standing }

/** Hits and cards that come when others have been answered already, and what the end makes of them. */
class LateHitsTest {
    @Test
    fun `a card cancels the hits that are due, and what it could do beyond them is lost`() {
        val rolled = fight(party(Cruiser to 2).sure(), party(Cruiser to 5).hopeless()).roll().roll()
        val due = rolled.take(rolled.suggestion()).play(Play.AddHits(Defender, 1))
        assertEquals(2, due.round)
        val after = due.play(Play.CancelHits(Defender, 2))
        assertEquals(2, after.round)
        assertEquals(FightStep.Roll(Attacker), after.step)
        assertEquals(3, after.squads(Defender).single().standing)
        assertEquals(after.open.distinct(), after.open)
        // With nothing due it reaches back to what was taken.
        val back = after.play(Play.CancelHits(Defender, 1))
        assertEquals(1, back.round)
        // Each card has cancelled one hit of three, whatever the owner chooses anew.
        assertEquals(listOf(FightStep.TakeHits(Defender, 1)), back.due())
    }

    @Test
    fun `a hit that is due is cancelled before those of the barrage`() {
        val shot = fight(party(Destroyer to 1), party(Cruiser to 2, Fighter to 1))
            .play(Play.Bonus(Attacker, 10, barrage)).roll()
        val after = shot.play(Play.AddHits(Defender, 1)).play(Play.CancelHits(Defender, 1))
        assertEquals(FightStep.Roll(Attacker), after.step)
        assertEquals(0, after.squads(Defender).single { it.card.type == Fighter }.standing)
    }

    @Test
    fun `a Mentak flagship bars sustaining in the round it is lost in, and no longer`() {
        val fleet = party(Flagship to 1, Cruiser to 1).of("mentak")
        val rolled = fight(fleet.hopeless(), party(Dreadnought to 2).sure()).roll().roll()
        val flagship = rolled.ids(Attacker, Flagship).toSet()
        val lost = rolled.take(Losses(flagship, flagship))
        assertEquals(2, lost.round)
        assertEquals(2, lost.play(Play.AddHits(Defender, 1)).sustainable(Defender).size)
    }

    @Test
    fun `a hit on the one who is left between two barrages is asked for`() {
        val half = fight(party(Destroyer to 1, Cruiser to 1), party(Destroyer to 1)).roll()
        assertEquals(FightStep.Roll(Defender, AntiFighterBarrage), half.step)
        val won = half.lose(Defender)
        assertEquals(Ending.Won(Attacker), won.ending)
        val hit = won.play(Play.AddHits(Attacker, 1))
        assertEquals(FightStep.TakeHits(Attacker, 1), hit.step)
        assertEquals(Ending.Won(Attacker), hit.take(hit.suggestion()).ending)
        // A ship that comes after all still has its barrage.
        val back = won.play(Play.Add(Defender, won.arrival(Defender, Destroyer)))
        assertEquals(FightStep.Roll(Defender, AntiFighterBarrage), back.step)
    }

    @Test
    fun `a barrage that was rolled shoots though the side that rolled is gone since`() {
        val half = fight(party(Destroyer to 1), party(Destroyer to 1, Fighter to 3))
            .play(Play.Bonus(Attacker, 10, barrage)).roll()
        val over = half.lose(Attacker)
        assertEquals(Ending.Won(Defender), over.ending)
        assertEquals(1, over.squads(Defender).single { it.card.type == Fighter }.standing)
    }

    @Test
    fun `a hit that Direct Hit answered stays taken when a roll that was passed over comes after all`() {
        val half = fight(party(Dreadnought to 1, Cruiser to 2), party(Cruiser to 1).hopeless()).roll()
        val hit = half.lose(Defender).play(Play.AddHits(Attacker, 1))
        val ship = hit.ids(Attacker, Dreadnought).single()
        val answered = hit.take(Losses(setOf(ship))).play(Play.DirectHit(Attacker, ship))
        val rolled = answered.play(Play.Add(Defender, hit.arrival(Defender, Cruiser))).roll()
        assertEquals(emptyList(), rolled.due().filter { it.side == Attacker })
        assertEquals(2, rolled.standing(Attacker).size)
    }

    @Test
    fun `what was given up at the end is not asked again unless the question changes`() {
        val fleet = party(Dreadnought to 1, Cruiser to 1, Fighter to 2)
            .copy(cargo = Cargo(infantry = 1), damaged = mapOf(Dreadnought to 1))
        val due = fight(fleet, party(Cruiser to 1).copy(cargo = Cargo())).lose(Defender)
        val given = due.ids(Attacker, Fighter).toSet()
        val over = due.perform(FightCommand.Choose(due.moment, Attacker, Aftermath.Capacity, given))
        assertNull(over.step)
        val repaired = over.play(Play.Repair(Attacker, over.ids(Attacker, Dreadnought).toSet()))
        assertNull(repaired.step)
        assertEquals(1, repaired.infantry(Attacker))
        val fewer = over.play(Play.Destroy(Attacker, over.ids(Attacker, Dreadnought).toSet()))
        assertEquals(0, fewer.infantry(Attacker))
        // Once the battle has gone on it is another question, even when the same units are left.
        val more = over.play(Play.Add(Defender, over.arrival(Defender, Cruiser)))
        assertNull(more.ending)
        assertTrue(more.lose(Defender).step is FightStep.Choose)
    }

    @Test
    fun `whether a floating dock is left is the same on either side`() {
        fun kept(saar: Side): Int {
            val dock = party(Cruiser to 1).of("saar").copy(cargo = Cargo(infantry = 3, spaceDock = true))
            val swarm = party(Carrier to 1, Fighter to 2).copy(cargo = Cargo())
            val start = if (saar == Attacker) fight(dock, swarm) else fight(swarm, dock)
            val carrier = start.ids(saar.enemy, Carrier).toSet()
            return start.play(Play.Destroy(saar.enemy, carrier)).lose(saar).infantry(saar)
        }
        assertEquals(listOf(0, 0), listOf(kept(Attacker), kept(Defender)))
    }

    @Test
    fun `a floating dock is left when the enemy has retreated`() {
        val dock = party(Cruiser to 1, Fighter to 1).of("saar").hopeless()
            .copy(cargo = Cargo(infantry = 4, spaceDock = true))
        val foe = party(Cruiser to 3).copy(cargo = Cargo())
        val hit = (1L..200).map { fight(dock, foe, it).play(Play.Retreat(Defender, true)).roll().roll() }
            .first { it.openHits(Attacker) == 1 }
        val over = hit.take(Losses(destroyed = hit.ids(Attacker, Cruiser).toSet()))
        assertEquals(Ending.Retreated(Defender), over.ending)
        val fighter = over.ids(Attacker, Fighter).toSet()
        val after = over.perform(FightCommand.Choose(over.moment, Attacker, Aftermath.Capacity, fighter))
        assertNull(after.step)
        assertEquals(4, after.infantry(Attacker))
    }

    @Test
    fun `another ship in the place of the only one takes its hits when it is added first`() {
        val rolled = fight(party(Cruiser to 2).sure(), party(Cruiser to 1).hopeless()).roll().roll()
        val wrong = Play.Remove(Defender, rolled.ids(Defender, Cruiser).toSet())
        val right = Play.Add(Defender, rolled.arrival(Defender, Dreadnought))
        assertEquals(listOf(FightStep.TakeHits(Defender, 2)), rolled.play(right).play(wrong).due())
        assertEquals(emptyList(), rolled.play(wrong).play(right).due())
    }
}
