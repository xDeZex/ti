package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import orrery.catalog.CombatWindow
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.catalog.UnitType.Mech
import orrery.catalog.UnitType.WarSun
import orrery.combat.Side.Attacker
import orrery.combat.Side.Defender

private fun Fight.standing(side: Side, type: UnitType) =
    squads(side).filter { it.card.type == type }.sumOf { it.standing }

private fun Fight.needs(side: Side) = dice(side).map { it.second }

/** What the cards in play do by themselves, against the checks of the rules' summary and the odds. */
class EffectsTest {
    @Test
    fun `check 2, cruisers that both hit are both gone`() {
        val cruisers = Matchup(attacker = party(Cruiser to 1), defender = party(Cruiser to 1))
        val rolled = (1L..999).map { checkNotNull(cruisers.fight(catalog, it)).roll().roll() }
            .first { fight -> fight.salvos.all { it.dice.single().face >= 7 } }
        assertEquals(1, rolled.round)
        assertEquals(Ending.BothGone, rolled.playOut().ending)
    }

    @Test
    fun `check 4, hits of the L1Z1X flagship and its dreadnoughts go to other ships before fighters`() {
        val rolled = fight(
            party(Flagship to 1, Dreadnought to 1).of("l1z1x").sure(),
            party(Carrier to 1, Fighter to 3).hopeless(),
        ).roll().roll()
        assertEquals(FightStep.TakeHits(Defender, 3, nonFighter = 3), rolled.step)
        val fighters = Losses(destroyed = rolled.ids(Defender, Fighter).toSet())
        assertEquals(listOf(FightAdvice.FighterTakesShipHit), rolled.advice(fighters))
        val after = rolled.take(rolled.suggestion())
        assertEquals(0, after.standing(Defender, Carrier))
        assertEquals(1, after.standing(Defender, Fighter))
    }

    @Test
    fun `other ships beside the L1Z1X flagship hit whom they like`() {
        val rolled = fight(
            party(Flagship to 1, Cruiser to 2).of("l1z1x").sure(),
            party(Cruiser to 9).hopeless(),
        ).roll().roll()
        assertEquals(FightStep.TakeHits(Defender, 4, nonFighter = 2), rolled.step)
    }

    @Test
    fun `check 5, the Jol-Nar flagship makes two hits more for each natural 9 or 10`() {
        val start = fight(party(Flagship to 1).of("jolnar"), party(Cruiser to 9).hopeless())
        assertEquals(listOf(7, 7), start.needs(Attacker))
        val rolled = start.roll().showing(9, 6)
        assertEquals(3, rolled.salvo(Attacker)?.hits)
        assertEquals(FightStep.TakeHits(Defender, 3), rolled.roll().step)
        val raised = rolled.play(Play.ChangeDie(Attacker, 1, 3))
        assertEquals(4, raised.salvo(Attacker)?.hits, "a natural 6 stays one")
    }

    @Test
    fun `check 12, the Winnu flagship`() {
        val start = fight(party(Flagship to 1).of("winnu"), party(Cruiser to 2, Carrier to 1, Fighter to 4))
        assertEquals(listOf(7, 7, 7), start.needs(Attacker))
    }

    @Test
    fun `check 13, the Yin flagship takes every ship with it`() {
        val yin = party(Flagship to 1, Fighter to 3).of("yin")
        val fleet = party(Dreadnought to 3, Cruiser to 2)
        val rolled = fight(yin.hopeless(), fleet.sure()).roll().roll()
        assertEquals(Ending.BothGone, rolled.take(rolled.suggestion()).ending)
        // Destroyed by a card it does the same, but not when it is only taken off.
        val start = fight(yin, fleet)
        val flagship = start.ids(Attacker, Flagship).toSet()
        val burst = start.play(Play.Destroy(Attacker, flagship))
        assertEquals(Ending.BothGone, burst.ending)
        assertNull(start.play(Play.Remove(Attacker, flagship)).ending)
        // A ship that comes later stays.
        val cruiser = catalog.arrivals(burst, Defender).single { it.type == Cruiser }
        assertEquals(Ending.Won(Defender), burst.play(Play.Add(Defender, cruiser)).ending)
    }

    @Test
    fun `an explosion waits for the losses of both sides`() {
        val yin = party(Flagship to 1).of("yin").sure()
        val rolled = fight(yin, party(Dreadnought to 2).sure()).roll().roll()
        val half = rolled.take(rolled.suggestion())
        assertEquals(FightStep.TakeHits(Defender, 2), half.step)
        assertEquals(2, half.standing(Defender, Dreadnought))
        assertEquals(Ending.BothGone, half.take(half.suggestion()).ending)
    }

    @Test
    fun `an explosion is undone with the hits that led to it`() {
        val yin = party(Flagship to 1).of("yin").hopeless()
        val rolled = fight(yin, party(Dreadnought to 2).sure()).roll().roll()
        val over = rolled.take(rolled.suggestion())
        assertEquals(Ending.BothGone, over.ending)
        val spared = over.play(Play.CancelHits(Attacker, 1))
        assertNull(spared.ending)
        assertEquals(2, spared.standing(Defender, Dreadnought))
        assertEquals(FightStep.TakeHits(Attacker, 1), spared.step)
    }

    @Test
    fun `check 14, a roll taken back and done again shows the same faces`() {
        val start = fight(party(Flagship to 1).of("letnev").using("munitions", "letnevagent"), party(Cruiser to 5))
        val roll = FightCommand.Roll(0, Attacker)
        assertEquals(start.perform(roll), start.perform(roll))
    }

    @Test
    fun `what a faction, its cards and its ships add to the dice`() {
        val foe = party(Cruiser to 5)
        assertEquals(listOf(8), fight(party(Cruiser to 1).of("jolnar"), foe).needs(Attacker))
        assertEquals(listOf(6), fight(party(Cruiser to 1).of("sardakk"), foe).needs(Attacker))
        val lead = fight(party(Flagship to 1, Cruiser to 1).of("sardakk"), foe).needs(Attacker)
        assertEquals(listOf(5, 5, 5), lead, "the flagship does not help itself")
        assertEquals(listOf(5), fight(party(Cruiser to 1).of("winnu").using("winnucommander"), foe).needs(Attacker))
        val nebula = fight(party(Cruiser to 1).using("nebula"), party(Cruiser to 1).using("nebula"))
        assertEquals(listOf(7), nebula.needs(Attacker))
        assertEquals(listOf(6), nebula.needs(Defender))
        assertEquals(listOf(7, 8), fight(party(Cruiser to 1, Fighter to 1).using("prophecy"), foe).needs(Attacker))
        val mechs = fight(party(Flagship to 1, Mech to 1).of("naaz"), foe)
        assertEquals(3, mechs.dice(Attacker).count { it.first.type == Mech })
    }

    @Test
    fun `a flagship that joins or leaves takes its text along`() {
        val start = fight(party(Cruiser to 1).of("sardakk"), party(Cruiser to 5))
        val flagship = catalog.arrivals(start, Attacker).single { it.type == Flagship }
        val joined = start.play(Play.Add(Attacker, flagship))
        assertEquals(5, joined.needs(Attacker).last())
        val gone = joined.play(Play.Remove(Attacker, joined.ids(Attacker, Flagship).toSet()))
        assertEquals(listOf(6), gone.needs(Attacker))
    }

    @Test
    fun `cards for one round work in the first`() {
        val party = party(Dreadnought to 2, Fighter to 1).of("letnev").using("mb", "f_prototype", "letnevagent")
        val start = fight(party, party(WarSun to 5).hopeless())
        assertEquals(listOf(4, 4, 4, 6), start.needs(Attacker), "the die more is for the best ship")
        val next = generateSequence(start) { it.next() }.first { it.round == 2 }
        assertEquals(listOf(5, 5, 9), next.needs(Attacker))
    }

    @Test
    fun `munitions roll misses again`() {
        val start = fight(party(Fighter to 40).of("letnev").using("munitions"), party(Cruiser to 1))
        val dice = checkNotNull(start.roll().salvo(Attacker)).dice
        assertTrue(dice.any { it.rerolled != null })
        assertTrue(dice.all { it.rerolled != null || it.hits })
    }

    @Test
    fun `the Letnev flagship is repaired as a round starts, and Direct Hit still finds it`() {
        val letnev = party(Flagship to 1, Cruiser to 1).of("letnev").hopeless()
        val hurt = fight(letnev.copy(damaged = mapOf(Flagship to 1)), party(Cruiser to 1).sure())
        assertEquals(1, hurt.squads(Attacker).first().whole)
        val rolled = hurt.roll().roll()
        val flagship = rolled.ids(Attacker, Flagship).single()
        val next = rolled.take(Losses(sustained = setOf(flagship)))
        assertEquals(2, next.round)
        assertEquals(1, next.squads(Attacker).first().whole)
        val hit = next.play(Play.DirectHit(Attacker, flagship))
        assertEquals(0, hit.standing(Attacker, Flagship))
        assertEquals(1, hit.standing(Attacker, Cruiser))
    }

    @Test
    fun `one sustain cancels two hits with Non-Euclidean Shielding`() {
        val letnev = party(Dreadnought to 2, Cruiser to 1).of("letnev").using("nes").hopeless()
        val rolled = fight(letnev, party(Cruiser to 3).sure()).roll().roll()
        val (one, two) = rolled.ids(Attacker, Dreadnought)
        val cruiser = rolled.ids(Attacker, Cruiser).single()
        assertEquals(7, rolled.room(Attacker))
        assertEquals(Losses(setOf(one, two)), rolled.suggestion())
        assertTrue(rolled.accepts(Losses(setOf(one), setOf(cruiser))))
        assertFalse(rolled.accepts(Losses(setOf(one))), "a hit is left")
        assertFalse(rolled.accepts(Losses(setOf(one, two), setOf(cruiser))), "one too many")
        val after = rolled.take(Losses(setOf(one), setOf(cruiser)))
        assertEquals(2, after.round)
        // The hits it cancelled stay cancelled.
        val hit = after.play(Play.DirectHit(Attacker, one))
        assertEquals(FightStep.TakeHits(Attacker, 1), hit.step)
        assertEquals(1, hit.standing(Attacker, Cruiser))
        // A sustain cancels hits that are there, and none that comes later.
        val both = rolled.take(rolled.suggestion()).play(Play.AddHits(Attacker, 1))
        assertEquals(listOf(FightStep.TakeHits(Attacker, 1)), both.due())
    }

    @Test
    fun `the Mentak flagship keeps the enemy from sustaining, also in the round it dies in`() {
        val mentak = party(Flagship to 1).of("mentak").sure()
        val rolled = fight(mentak, party(Dreadnought to 3).sure()).roll().roll()
        assertEquals(FightStep.TakeHits(Attacker, 2), rolled.step, "it can sustain itself")
        val lost = rolled.take(rolled.suggestion())
        assertEquals(0, lost.standing(Attacker, Flagship))
        assertEquals(FightStep.TakeHits(Defender, 2), lost.step)
        assertEquals(3, lost.room(Defender))
        assertEquals(emptySet(), lost.suggestion().sustained)
        val anyway = Losses(sustained = lost.ids(Defender, Dreadnought).take(2).toSet())
        assertEquals(listOf(FightAdvice.SustainForbidden), lost.advice(anyway))
        assertTrue(lost.accepts(anyway), "advised against, not blocked")
        // One that joins between the rolls does so as well.
        val half = fight(mentak.copy(counts = mapOf(Cruiser to 1)), party(Dreadnought to 3).sure()).roll()
        val joined = half.play(Play.Add(Attacker, half.arrival(Attacker, Flagship))).roll()
        val gone = joined.take(Losses(destroyed = joined.standing(Attacker).map { it.id }.toSet()))
        assertEquals(3, gone.room(Defender))
    }

    @Test
    fun `Duranium Armor waits only when there is more than one ship to choose from`() {
        val foe = party(Cruiser to 1).sure()
        val armour = party(Dreadnought to 3).hopeless().using("da")
        // One damaged before; the one that sustains now is out of the question.
        val single = fight(armour.copy(damaged = mapOf(Dreadnought to 1)), foe).playOneRound()
        assertEquals(2, single.round)
        assertEquals(1, single.squads(Attacker).single().damaged)

        val rolled = fight(armour.copy(damaged = mapOf(Dreadnought to 2)), foe).roll().roll()
        val due = rolled.take(rolled.suggestion())
        assertEquals(FightStep.Choose(Attacker, Aftermath.Repair, Attacker, ships = 1), due.step)
        assertEquals(1, due.round)
        val (one, two) = due.choosable().map { it.id }
        assertFalse(due.acceptsChoice(setOf(one, two)))
        assertFalse(due.acceptsChoice(emptySet()))
        val command = FightCommand.Choose(due.moment, Attacker, Aftermath.Repair, setOf(two))
        val sent = Json.decodeFromString<FightCommand>(Json.encodeToString<FightCommand>(command))
        val after = due.perform(sent)
        assertEquals(2, after.round)
        assertEquals(after, after.perform(command), "a second tap")
        assertEquals(after, Json.decodeFromString(Json.encodeToString(after)))
        assertEquals(ShipState.Whole, after.attacker.single().ships.single { it.id == two }.state)
        // Hits that come after it leave the repair alone.
        val more = after.play(Play.AddHits(Attacker, 1))
        assertEquals(FightStep.TakeHits(Attacker, 1), more.step)
        assertEquals(2, more.round)
        assertEquals(after.attacker, more.attacker)
        // One hit less in the round itself, and the choice is open again.
        val back = after.play(Play.CancelHits(Attacker, 1))
        assertEquals(FightStep.Choose(Attacker, Aftermath.Repair, Attacker, ships = 1), back.step)
        assertEquals(1, back.round)
        // A play that leaves one to choose from chooses it.
        assertEquals(2, due.play(Play.Repair(Attacker, setOf(one))).round)
    }

    @Test
    fun `Duranium Armor repairs no ship that sustained in the round, whichever roll it was`() {
        val start = fight(party(Cruiser to 2).hopeless(), party(Dreadnought to 1).sure().using("da"))
            .play(Play.AddHits(Defender, 1))
        val next = start.take(start.suggestion()).playOneRound()
        assertEquals(2, next.round)
        assertEquals(1, next.defender.single().damaged)
    }

    @Test
    fun `a ship that Duranium Armor repaired can sustain a hit that comes after`() {
        val fleet = party(Dreadnought to 1, Fighter to 1).hopeless().using("da").copy(damaged = mapOf(Dreadnought to 1))
        val rolled = fight(fleet, party(Cruiser to 1).sure()).roll().roll()
        val next = rolled.take(Losses(destroyed = rolled.ids(Attacker, Fighter).toSet()))
        assertEquals(2, next.round)
        assertEquals(1, next.attacker.first().whole)
        val hit = next.play(Play.AddHits(Attacker, 1))
        assertEquals(hit.ids(Attacker, Dreadnought), hit.sustainable(Attacker).map { it.id })
    }

    @Test
    fun `the round is finished when a card removes the last enemy ship between the rolls`() {
        val armour = party(Dreadnought to 1).using("da").copy(damaged = mapOf(Dreadnought to 1))
        val half = fight(armour, party(Cruiser to 1)).roll()
        assertEquals(FightStep.Roll(Defender), half.step)
        val won = half.play(Play.Destroy(Defender, half.ids(Defender, Cruiser).toSet()))
        assertEquals(Ending.Won(Attacker), won.ending)
        assertEquals(1, won.attacker.single().whole)
        assertTrue(CombatWindow.EndOfSpaceRound in won.open)
        val back = won.play(Play.Add(Defender, won.arrival(Defender, Cruiser)))
        assertEquals(FightStep.Roll(Defender), back.step)
        assertEquals(half.attacker, back.attacker)
    }

    @Test
    fun `an answer against the Mentak flagship leaves the hits it did not take`() {
        val rolled = fight(
            party(Flagship to 1, Cruiser to 1).of("mentak").sure(),
            party(Dreadnought to 1, Fighter to 1).hopeless(),
        ).roll().roll()
        val ship = rolled.ids(Defender, Dreadnought).single()
        val fighter = rolled.ids(Defender, Fighter).single()
        val part = rolled.take(Losses(setOf(ship), setOf(fighter)))
        assertEquals(FightStep.TakeHits(Defender, 1), part.step)
        assertEquals(Ending.Won(Attacker), part.take(part.suggestion()).ending)
        val whole = Losses(setOf(ship), setOf(ship, fighter))
        assertTrue(rolled.accepts(whole))
        assertEquals(Ending.Won(Attacker), rolled.take(whole).ending)
    }

    @Test
    fun `a die more after losses is rolled as the ships stood`() {
        val l1z1x = fight(
            party(Flagship to 1, Dreadnought to 1).of("l1z1x").sure(),
            party(Carrier to 3, Fighter to 3).sure(),
        ).roll().roll()
        val ships = (l1z1x.ids(Attacker, Flagship) + l1z1x.ids(Attacker, Dreadnought)).toSet()
        val heavy = l1z1x.take(Losses(ships, ships)).play(Play.ExtraDie(Attacker, ships.last()))
        assertTrue(checkNotNull(heavy.changeable(Attacker)).dice.all { it.nonFighterFirst })

        val sardakk = fight(party(Flagship to 1, Cruiser to 1).of("sardakk"), party(Cruiser to 9)).roll()
        val cruiser = sardakk.ids(Attacker, Cruiser).single()
        val alone = sardakk.play(Play.Destroy(Attacker, sardakk.ids(Attacker, Flagship).toSet()))
            .play(Play.ExtraDie(Attacker, cruiser))
        val needs = checkNotNull(alone.changeable(Attacker)).dice.filter { it.ship == cruiser }.map { it.needs }
        assertEquals(2, needs.size)
        assertEquals(1, needs.distinct().size)
    }

    @Test
    fun `dice that hit only by a natural 9 or 10 are no stalemate`() {
        val jolnar = party(Flagship to 1).of("jolnar").copy(bonus = -4)
        assertNull(fight(jolnar, party(Fighter to 1).hopeless()).ending)
    }

    @Test
    fun `the winner's Duranium Armor still works`() {
        val armour = party(Dreadnought to 2).sure().using("da").copy(damaged = mapOf(Dreadnought to 1))
        val won = fight(armour, party(Fighter to 1).hopeless()).playOneRound()
        assertEquals(Ending.Won(Attacker), won.ending)
        assertEquals(2, won.attacker.single().whole)
    }

    @Test
    fun `check 15, each effect agrees with the odds`() {
        val foe = party(Cruiser to 2, Fighter to 2)
        val matchups = mapOf(
            "Fragile" to (party(Dreadnought to 1, Cruiser to 2).of("jolnar") to foe),
            "Jol-Nar flagship" to (party(Flagship to 1).of("jolnar") to party(Cruiser to 3, Fighter to 2)),
            "Unrelenting" to (party(Cruiser to 2).of("sardakk") to foe),
            "Sardakk flagship" to
                (party(Flagship to 1, Cruiser to 1).of("sardakk") to party(Dreadnought to 1, Cruiser to 2)),
            "L1Z1X flagship" to
                (
                    party(Flagship to 1, Dreadnought to 1).of("l1z1x") to
                        party(Dreadnought to 1, Carrier to 2, Fighter to 3)
                    ),
            "Letnev flagship" to (party(Flagship to 1).of("letnev") to party(Cruiser to 4)),
            "Letnev cards" to
                (party(Dreadnought to 2).of("letnev").using("nes", "munitions", "letnevagent") to party(Cruiser to 5)),
            "Mentak flagship" to
                (party(Flagship to 1, Carrier to 1).of("mentak") to party(Dreadnought to 2, Carrier to 1)),
            "Yin flagship" to (party(Flagship to 1, Fighter to 1).of("yin") to party(Cruiser to 3)),
            "Winnu commander" to (party(Flagship to 1).of("winnu").using("winnucommander") to party(Cruiser to 3)),
            "Naaz-Rokha flagship" to (party(Flagship to 1, Mech to 1).of("naaz").using("sc") to party(Cruiser to 4)),
            "Duranium Armor" to (party(Dreadnought to 3).using("da") to party(Dreadnought to 2, Cruiser to 1)),
            "nebula" to (party(Cruiser to 3) to party(Cruiser to 2, Fighter to 1).using("nebula")),
            "prophecy" to (party(Carrier to 1, Fighter to 4).using("prophecy") to foe),
            "cards of the first round" to (party(Cruiser to 1, Fighter to 3).using("mb", "f_prototype") to foe),
        )
        for ((name, sides) in matchups) {
            val matchup = Matchup(attacker = sides.first, defender = sides.second)
            assertAgrees(name, matchup)
            assertAgrees("$name, defending", matchup.swapped().takeIf { name != "nebula" } ?: matchup)
            assertEquals(emptyList(), catalog.notPlayed(matchup) - "Ambush", name)
        }
    }
}
