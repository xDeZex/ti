package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.RollType.AntiFighterBarrage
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

private val barrage = setOf(AntiFighterBarrage)

private fun Party.upgraded(type: UnitType) = copy(upgraded = setOf(type))

private fun Fight.standing(side: Side, type: UnitType) =
    squads(side).filter { it.card.type == type }.sumOf { it.standing }

/** The barrage of the attacker alone, with these [faces]. */
private fun Fight.barrage(vararg faces: Int): Fight {
    assertEquals(FightStep.Roll(Attacker, AntiFighterBarrage), step)
    return faces.foldIndexed(roll()) { die, now, face ->
        val by = face - checkNotNull(now.changeable(Attacker)).dice[die].face
        if (by == 0) now else now.play(Play.ChangeDie(Attacker, die, by))
    }
}

/** Every barrage die of [side] hits, or none. */
private fun Fight.sure(side: Side, amount: Int = 10) = play(Play.Bonus(side, amount, rolls = barrage))

class BarrageTest {
    @Test
    fun `check 6, the hits of a barrage destroy fighters and the rest is lost`() {
        val fleet = party(Destroyer to 2).upgraded(Destroyer)
        val start = fight(fleet, party(Dreadnought to 1, Cruiser to 1, Fighter to 3))
        assertEquals(List(6) { 6 }, start.dice(Attacker).map { it.second })
        val after = start.barrage(6, 7, 2, 10, 5, 8)
        assertEquals(4, after.salvo(Attacker, AntiFighterBarrage)?.hits)
        assertNull(after.salvo(Attacker), "no combat roll yet")
        assertEquals(0, after.standing(Defender, Fighter))
        assertEquals(2, after.squads(Defender).filter { it.card.type != Fighter }.sumOf { it.whole })
        assertEquals(FightStep.Roll(Attacker), after.step)
        assertEquals(1, after.round)
        assertEquals(emptyList(), after.directHitOn(Defender))
    }

    @Test
    fun `check 6, with Raid Formation the hit too many damages a ship without Direct Hit`() {
        val fleet = party(Destroyer to 2).of("argent").upgraded(Destroyer)
        val one = fight(fleet, party(Dreadnought to 1, Cruiser to 1, Fighter to 3)).barrage(6, 7, 2, 10, 5, 8)
        assertEquals(FightStep.Roll(Attacker), one.step, "there is only one ship to damage")
        assertEquals(1, one.squads(Defender).first().damaged)
        assertEquals(emptyList(), one.directHitOn(Defender))

        val two = fight(fleet, party(Dreadnought to 2, Cruiser to 1, Fighter to 3)).barrage(6, 7, 2, 10, 5, 8)
        assertEquals(FightStep.Choose(Attacker, Aftermath.Raid, Defender, ships = 1), two.step)
        assertFalse(two.canAnnounce)
        val (first, second) = two.choosable().map { it.id }
        val command = FightCommand.Choose(two.moment, Attacker, Aftermath.Raid, setOf(second))
        assertEquals(two, two.perform(command.copy(side = Defender)))
        val after = two.perform(command)
        assertEquals(after, after.perform(command))
        assertEquals(FightStep.Roll(Attacker), after.step)
        val states = after.squads(Defender).first().ships.associate { it.id to it.state }
        assertEquals(mapOf(first to ShipState.Whole, second to ShipState.Damaged), states)
        // A cancelled hit takes the damage back.
        val back = after.play(Play.CancelHits(Defender, 1))
        assertEquals(2, back.squads(Defender).first().whole)
        assertEquals(FightStep.Roll(Attacker), back.step)
    }

    @Test
    fun `both sides roll from the state before either one's losses`() {
        val fleet = party(Destroyer to 1, Fighter to 2)
        val start = fight(fleet, fleet).sure(Attacker).sure(Defender)
        val half = start.roll()
        assertEquals(FightStep.Roll(Defender, AntiFighterBarrage), half.step)
        assertEquals(2, half.standing(Defender, Fighter))
        val both = half.roll()
        assertEquals(0, both.standing(Attacker, Fighter) + both.standing(Defender, Fighter))
        assertEquals(listOf(AntiFighterBarrage, AntiFighterBarrage), both.salvos.map { it.roll })
    }

    @Test
    fun `a hit taken away and given back kills as many fighters as before`() {
        val rolled = fight(party(Destroyer to 1), party(Fighter to 5, Carrier to 1)).sure(Attacker).roll()
        assertEquals(3, rolled.standing(Defender, Fighter))
        val less = rolled.play(Play.ChangeDie(Attacker, 0, -30))
        assertEquals(4, less.standing(Defender, Fighter))
        assertEquals(3, less.play(Play.ChangeDie(Attacker, 0, 30)).standing(Defender, Fighter))
    }

    @Test
    fun `fighters that join after a barrage are never shot by it`() {
        val rolled = fight(party(Destroyer to 2), party(Fighter to 1, Carrier to 1)).sure(Attacker).roll()
        val fighter = rolled.arrival(Defender, Fighter)
        val joined = rolled.play(Play.Add(Defender, fighter, 3))
        assertEquals(3, joined.standing(Defender, Fighter))
        assertEquals(3, joined.play(Play.CancelHits(Defender, 1)).standing(Defender, Fighter))
        assertEquals(4, joined.play(Play.CancelHits(Defender, 4)).standing(Defender, Fighter))
        val cancelled = rolled.play(Play.CancelHits(Defender, 1))
        assertEquals(3, cancelled.play(Play.Add(Defender, fighter, 3)).standing(Defender, Fighter))
    }

    @Test
    fun `the choice of Raid Formation stands after a card that has nothing to do with it`() {
        val fleet = party(Destroyer to 2).of("argent").upgraded(Destroyer)
        val due = fight(fleet, party(Dreadnought to 3, Fighter to 1)).sure(Attacker).roll()
            .play(Play.CancelHits(Defender, 4))
        val ship = due.choosable().last().id
        val chosen = due.perform(FightCommand.Choose(due.moment, Attacker, Aftermath.Raid, setOf(ship)))
        assertEquals(FightStep.Roll(Attacker), chosen.step)
        val after = chosen.play(Play.Bonus(Attacker, 1))
        assertEquals(FightStep.Roll(Attacker), after.step)
        assertEquals(chosen.defender, after.defender)
    }

    @Test
    fun `a bonus for the barrage fits until its exchange is over`() {
        val start = fight(party(Destroyer to 1), party(Cruiser to 1))
        val bonus = Play.Bonus(Attacker, 1, barrage)
        assertTrue(start.fits(bonus))
        assertTrue(start.roll().fits(bonus))
        assertFalse(start.roll().roll().fits(bonus))
    }

    @Test
    fun `only a side with a barrage rolls one, in the first round alone`() {
        val fleets = party(Cruiser to 3, Fighter to 1) to party(Destroyer to 1, Dreadnought to 2)
        val start = fight(fleets.first, fleets.second)
        assertEquals(FightStep.Roll(Defender, AntiFighterBarrage), start.step)
        assertEquals(listOf(CombatWindow.StartOfSpaceCombat), start.open)
        assertFalse(start.canAnnounce)
        val after = start.roll()
        assertEquals(FightStep.Roll(Attacker), after.step)
        assertTrue(after.canAnnounce)
        assertTrue(CombatWindow.AnnounceRetreats in after.open)
        val next = generateSequence(after) { it.next() }.first { it.round == 2 || it.ending != null }
        assertTrue(next.step == null || next.step == FightStep.Roll(Attacker))
        assertEquals(1, next.salvos.count { it.roll == AntiFighterBarrage })
    }

    @Test
    fun `a second tap on the barrage is no combat roll`() {
        val start = fight(party(Destroyer to 1), party(Cruiser to 1))
        val roll = FightCommand.Roll(0, Attacker, AntiFighterBarrage)
        val rolled = start.perform(roll)
        assertEquals(FightStep.Roll(Attacker), rolled.step)
        assertEquals(rolled, rolled.perform(roll))
        assertEquals(start, start.perform(FightCommand.Roll(0, Attacker)))
    }

    @Test
    fun `a barrage that leaves no ship ends the battle`() {
        val over = fight(party(Destroyer to 1), party(Fighter to 2)).sure(Attacker).roll()
        assertEquals(Ending.Won(Attacker), over.ending)
        assertFalse(CombatWindow.AnnounceRetreats in over.open)
        val back = over.play(Play.CancelHits(Defender, 1))
        assertNull(back.ending)
        assertEquals(1, back.standing(Defender, Fighter))
        assertEquals(FightStep.Roll(Attacker), back.step)
    }

    @Test
    fun `plays for a barrage change its dice before and after the roll`() {
        val start = fight(party(Destroyer to 2), party(Fighter to 6, Carrier to 1))
        val ship = start.ids(Attacker, Destroyer).first()
        val more = start.play(Play.ExtraDie(Attacker, ship, AntiFighterBarrage))
        assertEquals(5, more.dice(Attacker).size)
        val rolled = more.sure(Attacker, -20).roll()
        assertEquals(6, rolled.standing(Defender, Fighter))
        val better = rolled.sure(Attacker, 40)
        assertEquals(1, better.standing(Defender, Fighter))
        assertEquals(FightStep.Roll(Attacker), better.step)
        val again = better.play(Play.ExtraDie(Attacker, ship, AntiFighterBarrage))
        assertEquals(0, again.standing(Defender, Fighter))
        assertEquals(2, again.dice(Attacker).size, "the combat dice are as they were")
        val reroll = better.play(Play.Reroll(Attacker, setOf(0)))
        assertEquals(1, reroll.standing(Defender, Fighter))
        // Once somebody has rolled for the round it is too late.
        assertFalse(again.roll().fits(Play.ExtraDie(Attacker, ship, AntiFighterBarrage)))
    }

    @Test
    fun `a combat bonus is none for a barrage, and hits by hand are for any ship`() {
        val start = fight(party(Destroyer to 1).copy(bonus = 5), party(Fighter to 2, Carrier to 1))
        assertEquals(listOf(9, 9), start.dice(Attacker).map { it.second })
        val rolled = start.sure(Attacker, -20).roll()
        val hit = rolled.play(Play.AddHits(Defender, 1))
        assertEquals(FightStep.TakeHits(Defender, 1), hit.step)
        val after = hit.take(Losses(destroyed = hit.ids(Defender, Carrier).toSet()))
        assertEquals(0, after.standing(Defender, Carrier))
        assertEquals(FightStep.Roll(Attacker), after.step)
    }

    @Test
    fun `a destroyer that joins before the first roll brings its barrage`() {
        val start = fight(party(Cruiser to 1), party(Fighter to 2))
        assertEquals(FightStep.Roll(Attacker), start.step)
        val destroyer = catalog.arrivals(start, Attacker).single { it.type == Destroyer }
        val joined = start.play(Play.Add(Attacker, destroyer))
        assertEquals(FightStep.Roll(Attacker, AntiFighterBarrage), joined.step)
        assertEquals(listOf(CombatWindow.StartOfSpaceCombat), joined.open)
        // Hits that are owed at the time do not cost it.
        val owed = start.play(Play.AddHits(Defender, 1))
        val during = owed.play(Play.Add(Attacker, destroyer))
        assertEquals(FightStep.Roll(Attacker, AntiFighterBarrage), during.take(during.suggestion()).step)
        val after = owed.take(owed.suggestion()).play(Play.Add(Attacker, destroyer))
        assertEquals(FightStep.Roll(Attacker, AntiFighterBarrage), after.step)
        val more = after.play(Play.AddHits(Defender, 1))
        assertEquals(Ending.Won(Attacker), more.take(more.suggestion()).ending)
        val late = start.roll().play(Play.Add(Attacker, destroyer))
        assertEquals(FightStep.Roll(Defender), late.step, "after a roll it is too late")
    }

    @Test
    fun `commanders help a barrage`() {
        val argent = party(Destroyer to 1).of("argent").using("argentcommander")
        assertEquals(3, fight(argent, party(Fighter to 1)).dice(Attacker).size)
        val jolnar = party(Destroyer to 20).of("jolnar").using("jolnarcommander")
        val dice = checkNotNull(fight(jolnar, party(Carrier to 1)).roll().salvo(Attacker, AntiFighterBarrage)).dice
        assertTrue(dice.all { it.hits || it.rerolled != null })
    }

    @Test
    fun `check 10, a defender who leaves bars the attacker and still rolls`() {
        val start = fight(party(Cruiser to 1), party(Dreadnought to 1))
        val leaving = start.perform(FightCommand.Announce(0, Defender, leaves = true))
        assertEquals(leaving, leaving.perform(FightCommand.Announce(leaving.moment, Attacker, leaves = true)))
        assertEquals(1, leaving.roll().roll().salvo(Defender)?.dice?.size)
    }

    // The next two are of steps that a battle does not have yet: the dice and rules it will read, as the odds have them.

    @Test
    fun `check 3, the dice of the odds, Assault Cannon on both sides leaves the defender's silent`() {
        val fleet = party(Cruiser to 3).using("asc")
        val matchup = Matchup(attacker = fleet, defender = fleet)
        val (a, d) = Side.entries.map { catalog.force(matchup, it) }
        val battle = battle(Battlefield.Space, a, d)
        val none = Hits(0)
        val after = battle.opening.fold(battle.start) { now, step -> step.settle(now, none, none) }
        assertEquals(3, battle.attacker.bigShips(after.attacker))
        assertEquals(2, battle.defender.bigShips(after.defender))
    }

    @Test
    fun `check 7, two PDS II with Plasma Scoring against Antimass Deflectors hit on 6 with three dice`() {
        val matchup = Matchup(
            attacker = party(Cruiser to 1).using("amd"),
            defender = party(Pds to 2).upgraded(Pds).using("ps"),
        )
        val (own, enemy) = catalog.force(matchup, Defender) to catalog.force(matchup, Attacker)
        val gunnery = Gunnery(Battlefield.Space, own.powers, enemy.powers, combatBonus = 0, combatReroll = false)
        val shot = checkNotNull(gunnery.ability(own.units.keys.single(), RollType.SpaceCannon))
        assertEquals(3, 2 * shot.dice + gunnery.extraDice(RollType.SpaceCannon, firstRound = true))
        assertEquals(2, listOf(5, 6, 10).count { it >= shot.needs })
    }

    @Test
    fun `check 15, barrages agree with the odds`() {
        val destroyers = party(Destroyer to 2, Fighter to 1)
        val swarm = party(Carrier to 1, Fighter to 5)
        val matchups = mapOf(
            "barrage" to (destroyers to swarm),
            "both barrages" to (party(Destroyer to 2, Fighter to 3) to party(Destroyer to 1, Fighter to 4)),
            "Raid Formation" to
                (party(Destroyer to 3).of("argent").upgraded(Destroyer) to party(Dreadnought to 2, Fighter to 1)),
            "Argent commander" to (destroyers.of("argent").using("argentcommander") to swarm),
            "Jol-Nar commander" to (destroyers.of("jolnar").using("jolnarcommander") to swarm),
            "Saar flagship" to (party(Flagship to 1).of("saar") to party(Cruiser to 1, Fighter to 6)),
            "Nomad flagship" to (party(Flagship to 1).of("nomad") to party(Cruiser to 1, Fighter to 5)),
        )
        for ((name, sides) in matchups) {
            val matchup = Matchup(attacker = sides.first, defender = sides.second)
            assertAgrees(name, matchup)
            assertAgrees("$name, defending", matchup.swapped())
            assertEquals(emptyList(), catalog.notPlayed(matchup), name)
        }
    }
}
