package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.CombatWindow
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Pds
import orrery.catalog.UnitType.WarSun
import orrery.combat.Side.Attacker
import orrery.combat.Side.Defender

/** A bonus this large makes every die hit, or none. */
private fun Party.sure() = copy(bonus = 10)
private fun Party.hopeless() = copy(bonus = -10)

private fun fight(attacker: Party, defender: Party, seed: Long = 1) =
    checkNotNull(Matchup(attacker = attacker, defender = defender).fight(catalog, seed))

private fun Fight.rollBoth() = roll().roll()

private fun Fight.squad(side: Side, type: UnitType) = squads(side).single { it.card.type == type }

class FightTest {
    @Test
    fun `a fight needs ships on both sides of a space battle`() {
        assertNull(Matchup(attacker = party(Cruiser to 1)).fight(catalog, 1))
        assertNull(Matchup(attacker = party(Cruiser to 1), defender = party(Pds to 2)).fight(catalog, 1))
        assertNull(Matchup(attacker = party(Cruiser to 1), defender = party(Cruiser to 0)).fight(catalog, 1))
        assertNull(Matchup(Battlefield.Ground, party(Infantry to 1), party(Infantry to 1)).fight(catalog, 1))
    }

    @Test
    fun `squads are ships only, the heaviest first`() {
        val units = party(Fighter to 2, Pds to 1, Cruiser to 1, WarSun to 1, Dreadnought to 1)
        val fight = fight(units, party(Cruiser to 1))
        assertEquals(listOf(WarSun, Dreadnought, Cruiser, Fighter), fight.attacker.map { it.card.type })
    }

    @Test
    fun `ships that come in damaged cannot sustain, and the odds take them as whole`() {
        val whole = party(Dreadnought to 2, Cruiser to 1)
        val hurt = whole.copy(damaged = mapOf(Dreadnought to 1, Cruiser to 1, WarSun to 1))
        val fight = fight(hurt, party(Cruiser to 1))
        assertEquals(1, fight.squad(Attacker, Dreadnought).damaged)
        assertEquals(3, fight.squad(Attacker, Dreadnought).room)
        assertEquals(0, fight.squad(Attacker, Cruiser).damaged)
        val tooMany = whole.copy(damaged = mapOf(Dreadnought to 5))
        assertEquals(2, fight(tooMany, whole).squad(Attacker, Dreadnought).damaged)
        assertEquals(space(whole, whole), space(hurt, whole))
        assertEquals(2, catalog.mostDamaged(whole, Dreadnought, Battlefield.Space))
        assertEquals(0, catalog.mostDamaged(whole, Cruiser, Battlefield.Space))
    }

    @Test
    fun `both sides roll before anyone takes a hit`() {
        val start = fight(party(Cruiser to 1).sure(), party(Cruiser to 1).sure())
        assertEquals(FightStep.Roll(Attacker), start.step)
        val half = start.roll()
        assertEquals(FightStep.Roll(Defender), half.step)
        assertEquals(1, half.salvo(Attacker)?.hits)
        assertNull(half.salvo(Defender))
        val both = half.roll()
        assertEquals(
            listOf(FightStep.TakeHits(Attacker, 1), FightStep.TakeHits(Defender, 1)),
            both.steps.filterIsInstance<FightStep.TakeHits>(),
        )
    }

    @Test
    fun `hits are capped at what the side can take and a side without hits has no step`() {
        val fight = fight(party(Cruiser to 5).sure(), party(Dreadnought to 1).hopeless()).rollBoth()
        assertEquals(listOf(FightStep.TakeHits(Defender, 2)), fight.steps.filterIsInstance<FightStep.TakeHits>())
    }

    @Test
    fun `a round without any hit goes straight to the next`() {
        // With this seed both fighters miss.
        val seed = (0L..100).first { fight(party(Fighter to 1), party(Fighter to 1), it).rollBoth().round == 2 }
        val next = fight(party(Fighter to 1), party(Fighter to 1), seed).rollBoth()
        assertEquals(FightStep.Roll(Attacker), next.step)
        assertNull(next.salvo(Attacker))
        assertEquals(2, next.salvos.size)
    }

    @Test
    fun `the same state always rolls the same and the next roll has a new seed`() {
        val fight = fight(party(Cruiser to 5), party(Cruiser to 5), seed = 7)
        val rolled = fight.roll()
        assertEquals(rolled, fight.roll())
        assertNotEquals(fight.seed, rolled.seed)
        val faces = (0L..20).map { fight.copy(seed = it).roll().salvo(Attacker)?.dice?.map(RolledDie::face) }
        assertTrue(faces.distinct().size > 1)
        assertTrue(faces.all { dice -> checkNotNull(dice).all { it in 1..10 } })
    }

    @Test
    fun `each ship has its dice and the bonus lowers what they need`() {
        val fight = fight(party(WarSun to 1, Fighter to 2).copy(bonus = 1), party(Cruiser to 1))
        assertEquals(listOf(2, 2, 2, 8, 8), fight.dice(Attacker).map { it.second })
        assertEquals(listOf(7), fight.dice(Defender).map { it.second })
        assertEquals(fight.dice(Attacker), fight.roll().salvo(Attacker)?.dice?.map { it.card to it.needs })
        // Not clamped to the faces of the die.
        val certain = fight(party(Cruiser to 1).sure(), party(Cruiser to 1))
        assertEquals(listOf(-3), certain.dice(Attacker).map { it.second })
    }

    @Test
    fun `an upgrade changes the card`() {
        val upgraded = party(Cruiser to 1).copy(upgraded = setOf(Cruiser))
        assertEquals(listOf(6), fight(upgraded, party(Cruiser to 1)).dice(Attacker).map { it.second })
    }

    @Test
    fun `every miss is rolled once more and the first face is kept`() {
        val dice = checkNotNull(
            fight(party(Fighter to 40).copy(reroll = true), party(Cruiser to 1)).roll().salvo(Attacker),
        ).dice
        val (again, first) = dice.partition { it.rerolled != null }
        assertTrue(again.isNotEmpty() && first.isNotEmpty())
        assertTrue(again.all { checkNotNull(it.rerolled) < it.needs })
        assertTrue(first.all { it.hits })
    }

    @Test
    fun `the Winnu flagship has a die for each enemy ship that is not a fighter`() {
        val fight = fight(party(Flagship to 1).of("winnu"), party(Cruiser to 2, Dreadnought to 1, Fighter to 4))
        assertEquals(3, fight.dice(Attacker).size)
        assertEquals(0, fight(party(Flagship to 1).of("winnu"), party(Fighter to 4)).dice(Attacker).size)
    }

    /** What [side] is to take, with nothing before it. */
    private fun Fight.due(side: Side, hits: Int) = copy(steps = listOf(FightStep.TakeHits(side, hits)))

    private fun Fight.ids(side: Side, type: UnitType) = squad(side, type).ships.map { it.id }

    @Test
    fun `the suggestion sustains with the best ships and then loses the cheapest`() {
        val units = party(Fighter to 2, Cruiser to 1, Dreadnought to 1, WarSun to 1)
        val fight = fight(units, party(Cruiser to 6))
        val (sun, dreadnought) = listOf(WarSun, Dreadnought).map { fight.ids(Attacker, it).single() }
        assertEquals(Losses(setOf(sun)), fight.due(Attacker, 1).suggestion())
        assertEquals(
            Losses(setOf(sun, dreadnought), (fight.ids(Attacker, Fighter) + fight.ids(Attacker, Cruiser)).toSet()),
            fight.due(Attacker, 5).suggestion(),
        )
        for (hits in 1..7) {
            val step = fight.due(Attacker, hits)
            assertTrue(step.accepts(step.suggestion()), "$hits hits")
        }
    }

    @Test
    fun `the owner may lose a fighter to keep a ship whole`() {
        val fight = fight(party(Dreadnought to 1, Fighter to 1), party(Cruiser to 1)).due(Attacker, 1)
        val fighter = fight.ids(Attacker, Fighter).single()
        val after = fight.take(Losses(destroyed = setOf(fighter)))
        assertEquals(1, after.squad(Attacker, Dreadnought).whole)
        assertEquals(1, after.squad(Attacker, Fighter).lost)
    }

    @Test
    fun `an answer gives every hit to a ship that can take it`() {
        val fight = fight(party(Dreadnought to 1, Carrier to 2), party(Cruiser to 1)).due(Attacker, 2)
        val dreadnought = fight.ids(Attacker, Dreadnought).single()
        val (one, two) = fight.ids(Attacker, Carrier)
        assertTrue(fight.accepts(Losses(destroyed = setOf(one, two))))
        assertTrue(fight.accepts(Losses(setOf(dreadnought), setOf(one))))
        assertTrue(fight.accepts(Losses(setOf(dreadnought), setOf(dreadnought))))
        assertFalse(fight.accepts(Losses(destroyed = setOf(one))), "a hit is left")
        assertFalse(fight.accepts(Losses(setOf(dreadnought), setOf(one, two))), "a hit too many")
        assertFalse(fight.accepts(Losses(setOf(one), setOf(two))), "a carrier cannot sustain")
        assertFalse(fight.accepts(Losses(destroyed = setOf(one, 99))), "no such ship")
        val same = fight.take(Losses(destroyed = setOf(one)))
        assertEquals(fight, same)
        val damaged = fight.take(Losses(setOf(dreadnought), setOf(one))).due(Attacker, 1)
        assertFalse(damaged.accepts(Losses(setOf(dreadnought))), "it has sustained already")
        assertFalse(damaged.accepts(Losses(destroyed = setOf(one))), "it is gone already")
    }

    @Test
    fun `hits are left over when all is lost without sustaining`() {
        val fight = fight(party(Dreadnought to 1), party(Cruiser to 1)).due(Attacker, 2)
        val after = fight.take(Losses(destroyed = fight.ids(Attacker, Dreadnought).toSet()))
        assertEquals(1, after.squad(Attacker, Dreadnought).lost)
    }

    @Test
    fun `the moments for a card open without being waited for and close with the next act`() {
        val start = fight(party(Dreadnought to 1, Fighter to 1).sure(), party(Dreadnought to 2).sure())
        assertEquals(FightStep.Roll(Attacker), start.step)
        assertEquals(
            listOf(CombatWindow.StartOfSpaceCombat, CombatWindow.AnnounceRetreats, CombatWindow.BeforeSpaceRoll),
            start.open,
        )
        assertEquals(emptyList(), start.roll().open)
        val rolled = start.rollBoth()
        assertEquals(FightStep.TakeHits(Attacker, 2), rolled.step)
        assertEquals(listOf(CombatWindow.AfterSpaceRoll), rolled.open)
        val hurt = rolled.take(rolled.suggestion())
        assertEquals(FightStep.TakeHits(Defender, 2), hurt.step)
        assertEquals(listOf(CombatWindow.AfterSustain, CombatWindow.AfterShipDestroyed), hurt.open)
        val next = hurt.take(hurt.suggestion())
        assertEquals(FightStep.Roll(Attacker), next.step)
        assertEquals(
            listOf(
                CombatWindow.AfterSustain,
                CombatWindow.EndOfSpaceRound,
                CombatWindow.StartOfSpaceRound,
                CombatWindow.AnnounceRetreats,
                CombatWindow.BeforeSpaceRoll,
            ),
            next.open,
        )
    }

    @Test
    fun `the fight is won or both are gone when a side has no ships left`() {
        val won = fight(party(Cruiser to 1).sure(), party(Cruiser to 1).hopeless()).playOut()
        assertEquals(Ending.Won(Attacker), won.ending)
        assertEquals(emptyList(), won.steps)
        assertEquals(Ending.BothGone, fight(party(Cruiser to 1).sure(), party(Cruiser to 1).sure()).playOut().ending)
    }

    @Test
    fun `a retreat ends the fight after the round`() {
        val fight = fight(party(Dreadnought to 1).sure(), party(Dreadnought to 1).sure()).announce(Attacker)
        val after = fight.playOneRound()
        assertEquals(Ending.Retreated(Attacker), after.ending)
        assertEquals(1, after.round)
    }

    @Test
    fun `a retreat is nothing once a side has no ships left`() {
        val fight = fight(party(Cruiser to 1).sure(), party(Cruiser to 1).hopeless()).announce(Defender)
        assertEquals(Ending.Won(Attacker), fight.playOut().ending)
    }

    @Test
    fun `retreats are announced before the first roll of a round`() {
        val start = fight(party(Dreadnought to 2).sure(), party(Dreadnought to 2).sure())
        assertTrue(start.canAnnounce)
        val rolled = start.roll()
        assertFalse(rolled.canAnnounce)
        assertEquals(rolled, rolled.announce(Attacker))
        assertTrue(start.playOneRound().canAnnounce)
    }

    @Test
    fun `the defender's retreat bars the attacker's`() {
        val start = fight(party(Cruiser to 1), party(Cruiser to 1))
        assertEquals(Defender, start.announce(Attacker).announce(Defender).retreating)
        assertEquals(Defender, start.announce(Defender).announce(Attacker).retreating)
        assertEquals(Attacker, start.announce(Defender).announce(null).announce(Attacker).retreating)
    }

    @Test
    fun `a fight no die can decide is a stalemate from the start`() {
        val fight = fight(party(Cruiser to 1).hopeless(), party(Cruiser to 1).hopeless())
        assertEquals(Ending.Stalemate, fight.ending)
        assertNull(fight.step)
        assertFalse(fight.canAnnounce)
        assertEquals(fight, fight.playOut())
    }

    @Test
    fun `a fight turns into a stalemate when the last ship that can hit is gone`() {
        // Only the attacker's war sun can still hit at -4.
        val attacker = party(WarSun to 1, Fighter to 1).copy(bonus = -4)
        val fight = fight(attacker, party(Cruiser to 9).hopeless())
        assertNull(fight.ending)
        val spent = fight.copy(
            attacker = fight.attacker.map {
                if (it.card.type ==
                    WarSun
                ) {
                    it.copy(ships = listOf(Ship(0, ShipState.Lost)))
                } else {
                    it
                }
            },
            steps = listOf(FightStep.TakeHits(Defender, 1)),
        )
        assertEquals(Ending.Stalemate, spent.take(spent.suggestion()).ending)
    }

    @Test
    fun `what is left out is named once`() {
        val attacker = party(Destroyer to 2, Flagship to 1).of("jolnar")
        val defender = party(Pds to 1, Destroyer to 1).of("jolnar").using("amd")
        assertEquals(
            listOf("Space cannon", "Anti-fighter barrage", "Antimass Deflectors", "Fragile", "J.N.S. Hylarim"),
            catalog.notPlayed(Matchup(attacker = attacker, defender = defender)),
        )
        val plain = Matchup(attacker = party(Cruiser to 1, WarSun to 1), defender = party(Dreadnought to 1))
        assertEquals(emptyList(), catalog.notPlayed(plain))
    }

    @Test
    fun `played out many times it agrees with the odds`() {
        val matchups = mapOf(
            "cruisers and fighters" to (party(Cruiser to 2, Fighter to 3) to party(Carrier to 2, Fighter to 4)),
            "sustain damage" to (party(Dreadnought to 2, Fighter to 1) to party(Cruiser to 3, Fighter to 2)),
            "war sun" to (party(WarSun to 1) to party(Dreadnought to 2, Cruiser to 1)),
            "bonus and reroll" to (party(Cruiser to 2).copy(reroll = true) to party(Dreadnought to 2).copy(bonus = -1)),
            "Winnu flagship" to (party(Flagship to 1).of("winnu") to party(Cruiser to 3, Fighter to 2)),
        )
        val trials = 6000
        for ((name, sides) in matchups) {
            val matchup = Matchup(attacker = sides.first, defender = sides.second)
            val endings = (1L..trials).map { seed -> checkNotNull(matchup.fight(catalog, seed)).playOut().ending }
                .groupingBy { it }.eachCount()
            fun share(ending: Ending) = (endings[ending] ?: 0).toDouble() / trials
            val win = share(Ending.Won(Attacker))
            val draw = share(Ending.BothGone)
            val lose = share(Ending.Won(Defender))
            val odds = checkNotNull(matchup.odds(catalog))
            val measured = "$name: played $win $draw $lose, odds ${odds.win} ${odds.draw} ${odds.lose}"
            println(measured)
            assertTrue(odds.exact, name)
            assertEquals(odds.win, win, 0.025, measured)
            assertEquals(odds.draw, draw, 0.025, measured)
            assertEquals(odds.lose, lose, 0.025, measured)
        }
    }
}

private fun Fight.playOneRound(): Fight {
    var now = rollBoth()
    while (now.ending == null && now.step is FightStep.TakeHits) now = now.take(now.suggestion())
    return now
}

private fun Fight.playOut(): Fight {
    var now = this
    while (now.ending == null) now = if (now.step is FightStep.Roll) now.roll() else now.take(now.suggestion())
    return now
}
