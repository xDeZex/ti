package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Pds
import orrery.catalog.UnitType.WarSun

/** The second bombardment of the L1Z1X, at the end of each round of ground combat. */
class HarrowTest {
    private fun invasion(attacker: Party, defender: Party, seed: Long = 1): Fight =
        assertNotNull(Matchup(Battlefield.Ground, attacker, defender).fight(catalog, seed))

    private val bomb = FightStep.Roll(Side.Attacker, RollType.Bombardment)

    private fun l1z1x(vararg units: Pair<UnitType, Int>) = party(*units).of("l1z1x")

    private fun l1z1x(dreads: Int, infantry: Int) = l1z1x(Dreadnought to dreads, Infantry to infantry)

    private fun Fight.toHarrow() = generateSequence(this) { if (it.step == null) null else it.next() }
        .firstOrNull { it.step == bomb && it.hasBegun }

    @Test
    fun `Harrow is the attacker's only`() {
        val fight = invasion(party(Infantry to 4), l1z1x(Infantry to 4, Dreadnought to 2))
        assertTrue(
            generateSequence(fight) { if (it.step == null) null else it.next() }
                .none { it.step?.let { s -> s is FightStep.Roll && s.roll == RollType.Bombardment } == true },
        )
    }

    /** How many fights of 300 came to a bombardment after round 1 with [shield] standing or gone. */
    private fun harrows(attacker: Party, defender: Party): Pair<Int, Int> {
        var stopped = 0
        var fired = 0
        (1L..100).forEach { seed ->
            generateSequence(invasion(attacker, defender, seed)) { if (it.step == null) null else it.next() }
                .forEach {
                    if (it.step == bomb && it.hasBegun) {
                        if (it.isShielded(Side.Defender)) stopped++ else fired++
                    }
                }
        }
        return stopped to fired
    }

    @Test
    fun `no Harrow through a shield, Harrow once it is gone or lifted`() {
        val (s1, f1) = harrows(l1z1x(Dreadnought to 2, Infantry to 4), party(Infantry to 4, Pds to 1))
        assertEquals(0, s1 + f1, "pds shield")
        val (s2, f2) = harrows(l1z1x(Dreadnought to 2, Infantry to 4, WarSun to 1), party(Infantry to 9, Pds to 1))
        assertTrue(s2 == 0 && f2 > 0, "war sun $s2 $f2")
        val (s3, f3) = harrows(
            l1z1x(Dreadnought to 2, Infantry to 4).using("l1z1xcommander"),
            party(Infantry to 9, Pds to 1),
        )
        assertTrue(s3 == 0 && f3 > 0, "commander $s3 $f3")
        val (s4, f4) = harrows(l1z1x(Dreadnought to 2, Infantry to 4).using("disable"), party(Infantry to 9, Pds to 1))
        assertTrue(s4 == 0 && f4 > 0, "disable $s4 $f4")
    }

    @Test
    fun `Harrow once the shield that fought is destroyed`() {
        var fight = invasion(l1z1x(Dreadnought to 2, Infantry to 8), party(Infantry to 30, Pds to 1).of("titans"))
        val titan = fight.ids(Side.Defender, Pds).single()
        fight = fight.play(Play.Destroy(Side.Defender, setOf(titan)))
        val again = generateSequence(fight) { it.next() }.first { it.step == bomb || it.round > 1 }
        assertEquals(bomb, again.step)
    }

    @Test
    fun `X-89 and Plasma Scoring work on Harrow too`() {
        val fight = invasion(
            l1z1x(Dreadnought to 2, Infantry to 1).using("x89c4", "ps").sure(),
            party(Infantry to 30),
        )
        val again = generateSequence(fight) { it.next() }.first { it.step == bomb && it.hasBegun }
        assertEquals(3, again.toRoll(Side.Attacker, RollType.Bombardment).size)
        val rolled = again.roll()
        val salvo = assertNotNull(rolled.salvo(Side.Attacker, RollType.Bombardment))
        assertEquals(2, salvo.times)
        assertEquals(salvo.hits, rolled.due().single { it.side == Side.Defender }.hits)
    }

    @Test
    fun `Bunker lowers Harrow as well`() {
        val fight = invasion(l1z1x(Dreadnought to 1, Infantry to 9), party(Infantry to 30).using("bunker"))
        val again = generateSequence(fight) { it.next() }.first { it.step == bomb && it.hasBegun }
        assertEquals(listOf(9), again.toRoll(Side.Attacker, RollType.Bombardment).map { it.needs })
    }

    @Test
    fun `Harrow hand computed, one infantry each and a dreadnought above`() {
        // Bombardment first: 0.6 takes the lone defender. Then each round: a = d = 0.3, Harrow 0.6.
        val win = .21 + .49 * .6
        val draw = .09 + .21 * .6
        val lose = .21 * .4
        val again = .49 * .4
        val round = 1 - again
        ground(l1z1x(Dreadnought to 1, Infantry to 1), party(Infantry to 1))
            .assertOdds(.6 + .4 * win / round, .4 * draw / round, .4 * lose / round, within = 1e-6)
    }

    @Test
    fun `Harrow comes when the unit with the shield dies in the round`() {
        val start = invasion(l1z1x(2, 9).sure(), party(Infantry to 30, Pds to 1).of("titans").hopeless())
        val hit = generateSequence(start) { if (it.step == null) null else it.next() }
            .first { f -> f.due().any { it.side == Side.Defender } }
        val due = hit.due().first { it.side == Side.Defender }
        assertEquals(1, hit.round)
        val titan = hit.ids(Side.Defender, Pds).single()
        val infantry = hit.ids(Side.Defender, Infantry).take(due.hits - 1)
        assertTrue(hit.isShielded(Side.Defender))
        val taken = hit.take(Losses(destroyed = (infantry + titan).toSet()))
        assertEquals(bomb, taken.step)
    }

    @Test
    fun `Harrow hits beyond the units left are lost`() {
        val attacker = l1z1x(8, 1).hopeless()
        val fight = (1L..100).map { invasion(attacker, party(Infantry to 8).hopeless(), it) }
            .mapNotNull { if (it.roll().due().isEmpty()) null else it.roll().next().toHarrow() }
            .first { it.squads(Side.Defender).sumOf { s -> s.standing } in 1..3 }
        val standing = fight.squads(Side.Defender).sumOf { it.standing }
        val rolled = fight.roll()
        val hits = assertNotNull(rolled.salvo(Side.Attacker, RollType.Bombardment)).hits
        assertTrue(hits > standing, "$hits on $standing")
        assertEquals(standing, rolled.due().single().hits)
        val end = rolled.next()
        assertEquals(Ending.Won(Side.Attacker), end.ending)
        assertTrue(end.due().isEmpty())
    }

    private fun atHarrow() = (1L..100).firstNotNullOf {
        invasion(l1z1x(2, 4), party(Infantry to 12), it).toHarrow()?.takeIf { f -> f.round == 1 }
    }

    @Test
    fun `a declined second bombardment leads on to round 2 and is offered again after it`() {
        val before = atHarrow()
        val declined = before.play(Play.HoldFire(Side.Attacker), Side.Attacker)
        assertEquals(2, declined.round)
        assertEquals(FightStep.Roll(Side.Attacker), declined.step)
        assertTrue(CombatWindow.StartOfGroundRound in declined.open)
        val again = assertNotNull(declined.next().toHarrow())
        assertEquals(2, again.round)
        assertTrue(again.toRoll(Side.Attacker, RollType.Bombardment).size == 2)
    }

    @Test
    fun `cards at the start of the round after a second bombardment work`() {
        var next = atHarrow().roll()
        if (next.due().isNotEmpty()) next = next.next()
        assertEquals(2, next.round)
        assertEquals(FightStep.Roll(Side.Attacker), next.step)
        assertTrue(CombatWindow.StartOfGroundRound in next.open)
        // A bonus for the round.
        val bonus = next.play(Play.Bonus(Side.Attacker, 1), Side.Attacker)
        assertTrue(bonus.toRoll(Side.Attacker).all { it.needs == 7 })
        // A hit.
        val hit = next.play(Play.AddHits(Side.Defender, 1))
        assertEquals(listOf(FightStep.TakeHits(Side.Defender, 1)), hit.due())
        val after = hit.next()
        assertEquals(2, after.round)
        assertEquals(FightStep.Roll(Side.Attacker), after.step)
    }

    @Test
    fun `a reroll of the second bombardment from the next round asks for the hits anew`() {
        var checked = 0
        (1L..100).forEach { seed ->
            val before = invasion(l1z1x(2, 4), party(Infantry to 12), seed).toHarrow() ?: return@forEach
            var next = before.roll()
            if (next.due().isNotEmpty()) next = next.next()
            if (next.ending != null || next.round != 2) return@forEach
            val old = next.changeable(Side.Attacker) ?: return@forEach
            if (old.roll != RollType.Bombardment) return@forEach
            val rerolled = next.play(Play.Reroll(Side.Attacker, old.dice.indices.toSet()), Side.Attacker)
            val new = assertNotNull(rerolled.changeable(Side.Attacker))
            val settled = generateSequence(rerolled) { if (it.step is FightStep.TakeHits) it.next() else null }.last()
            val standing = before.squads(Side.Defender).sumOf { it.standing }
            assertEquals(
                standing - minOf(new.hits, standing),
                settled.squads(Side.Defender).sumOf { it.standing },
                "seed $seed: ${old.hits} then ${new.hits}",
            )
            if (settled.ending == null) {
                assertEquals(2, settled.round)
                assertEquals(FightStep.Roll(Side.Attacker), settled.step)
            }
            checked++
        }
        assertTrue(checked > 25, "$checked")
    }
}
