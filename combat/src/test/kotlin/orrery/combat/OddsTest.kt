package orrery.combat

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Pds
import orrery.catalog.UnitType.WarSun

/** Cases worked by hand. For one hit each, a side wins with p(1-q) out of every round that settles it. */
class OddsTest {
    @Test
    fun `one fighter against one`() {
        // A round settles it with 0.36: only the attacker hits 0.16, only the defender 0.16, both 0.04.
        space(party(Fighter to 1), party(Fighter to 1)).assertOdds(0.16 / 0.36, 0.04 / 0.36, 0.16 / 0.36)
    }

    @Test
    fun `there are no odds until both sides have a unit`() {
        assertEquals(null, Matchup(attacker = party(Fighter to 3)).odds(catalog))
        assertEquals(null, Matchup(defender = party(Fighter to 3)).odds(catalog))
    }

    @Test
    fun `a dreadnought sustains one hit`() {
        // The cruiser needs two rounds that only it wins; a draw is such a round and then one where both hit.
        val alone = 0.4 * 0.4 / 0.76
        val both = 0.4 * 0.6 / 0.76
        val odds = space(party(Cruiser to 1), party(Dreadnought to 1))
        odds.assertOdds(alone * alone, alone * both, 1 - alone * alone - alone * both)
    }

    @Test
    fun `barrage comes once, before the first round`() {
        val killed = 1 - 0.8 * 0.8
        val later = 0.16 / 0.36
        val win = killed + (1 - killed) * later
        val draw = (1 - killed) * 0.04 / 0.36
        space(party(Destroyer to 1), party(Fighter to 1)).assertOdds(win, draw, 1 - win - draw)
    }

    @Test
    fun `a simulated battle that is hopeless later still has its first round`() {
        // A fighter hits on 9; Morale Boost makes that 10 with a bonus of -2, and then nothing hits any more.
        val side = party(Fighter to 1).using("mb").copy(bonus = -2)
        val matchup = Matchup(attacker = side, defender = side)
        val exact = checkNotNull(matchup.odds(catalog))
        assertEquals(0.09, exact.win, 1e-9)
        val (attacker, defender) = Side.entries.map { catalog.force(matchup, it) }
        val simulated = odds(Battlefield.Space, attacker, defender, exactLimit = 0)
        assertFalse(simulated.exact)
        assertEquals(exact.win, simulated.win, 0.01)
    }

    @Test
    fun `barrage does not touch other ships`() {
        val plain = 0.2 * 0.6 / (1 - 0.8 * 0.6)
        assertEquals(plain, space(party(Destroyer to 1), party(Cruiser to 1)).win, 1e-9)
    }

    @Test
    fun `space cannon fires at arriving ships`() {
        space(party(Cruiser to 1), party(Pds to 1)).assertOdds(win = 0.5, draw = 0.5, lose = 0.0)
    }

    @Test
    fun `bombardment comes before the landing`() {
        val infantry = 0.3 * 0.7 / 0.51
        val odds = ground(party(Infantry to 1, Dreadnought to 1), party(Infantry to 1))
        assertEquals(0.6 + 0.4 * infantry, odds.win, 1e-9)
    }

    @Test
    fun `a planetary shield stops bombardment and its PDS fires at the landing`() {
        val infantry = 0.3 * 0.7 / 0.51
        val odds = ground(party(Infantry to 1, Dreadnought to 1), party(Infantry to 1, Pds to 1))
        assertEquals(0.5 * infantry, odds.win, 1e-9)
    }

    @Test
    fun `a war sun bombards through the shield`() {
        val missed = 0.2 * 0.2 * 0.2
        val infantry = 0.3 * 0.7 / 0.51
        val odds = ground(party(Infantry to 1, WarSun to 1), party(Infantry to 1, Pds to 1))
        assertEquals(0.5 * (1 - missed + missed * infantry), odds.win, 1e-9)
    }

    @Test
    fun `stopping after a round leaves both standing`() {
        space(party(Fighter to 1), party(Fighter to 1), rounds = 1).assertOdds(0.16, 0.04, 0.16, undecided = 0.64)
    }

    @Test
    fun `a bonus and a reroll change the chance to hit`() {
        val better = space(party(Fighter to 1).copy(bonus = 1), party(Fighter to 1))
        assertEquals(0.3 * 0.8 / (1 - 0.7 * 0.8), better.win, 1e-9)
        val again = space(party(Fighter to 1).copy(reroll = true), party(Fighter to 1))
        assertEquals(0.36 * 0.8 / (1 - 0.64 * 0.8), again.win, 1e-9)
    }

    @Test
    fun `an upgrade is used`() {
        val odds = space(party(Fighter to 1).copy(upgraded = setOf(Fighter)), party(Fighter to 1))
        assertEquals(0.3 * 0.8 / (1 - 0.7 * 0.8), odds.win, 1e-9)
    }

    @Test
    fun `sides that cannot hit are undecided`() {
        val hopeless = party(Fighter to 1).copy(bonus = -5)
        space(hopeless, hopeless).assertOdds(0.0, 0.0, 0.0, undecided = 1.0)
    }

    @Test
    fun `units left are averages over all endings`() {
        val odds = space(party(Fighter to 1), party(Fighter to 1))
        assertEquals(odds.win, odds.attackersLeft.values.single(), 1e-9)
        assertEquals(odds.lose, odds.defendersLeft.values.single(), 1e-9)
    }

    private val mixed = party(Dreadnought to 2, Cruiser to 2, Carrier to 1, Destroyer to 1, Fighter to 4)
    private val other = party(WarSun to 1, Cruiser to 1, Destroyer to 2, Fighter to 3)

    @Test
    fun `swapping sides mirrors the odds`() {
        val matchup = Matchup(attacker = mixed, defender = other)
        val odds = checkNotNull(matchup.odds(catalog))
        val mirrored = checkNotNull(matchup.swapped().odds(catalog))
        mirrored.assertOdds(odds.lose, odds.draw, odds.win)
        assertEquals(odds.attackersLeft.keys, mirrored.defendersLeft.keys)
    }

    @Test
    fun `playing combats agrees with the exact odds`() {
        val attacker = catalog.force(Matchup(attacker = mixed, defender = other), Side.Attacker)
        val defender = catalog.force(Matchup(attacker = mixed, defender = other), Side.Defender)
        val exact = odds(Battlefield.Space, attacker, defender)
        val played = odds(Battlefield.Space, attacker, defender, exactLimit = 0, random = Random(1))
        assertTrue(exact.exact)
        assertFalse(played.exact)
        played.assertOdds(exact.win, exact.draw, exact.lose, within = 0.01)
        exact.attackersLeft.forEach { (card, left) -> assertEquals(left, played.attackersLeft.getValue(card), 0.03) }
    }

    @Test
    fun `twenty mixed ships a side take less than a second`() {
        val fleet = party(WarSun to 1, Dreadnought to 3, Cruiser to 4, Carrier to 2, Destroyer to 4, Fighter to 6)
        space(party(Fighter to 2), party(Fighter to 2))
        val (odds, time) = measureTimedValue { space(fleet, fleet) }
        println("20 v 20: $time, exact ${odds.exact}")
        assertTrue(time < 1.seconds, "$time")
        assertEquals(1.0, odds.win + odds.draw + odds.lose + odds.undecided, 1e-9)
        assertEquals(odds.win, odds.lose, 0.01)
    }

    @Test
    fun `structures that nobody can take still stand`() {
        // Each of the two hits half the time, and one hit is enough.
        ground(party(Infantry to 1), party(Pds to 2)).assertOdds(win = 0.25, draw = 0.0, lose = 0.75)
    }
}
