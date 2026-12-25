package orrery.combat

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.RollType
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Flagship
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Mech
import orrery.catalog.UnitType.Pds
import orrery.catalog.UnitType.WarSun

class GroundFightTest {
    private fun invasion(attacker: Party, defender: Party, seed: Long = 1): Fight =
        assertNotNull(Matchup(Battlefield.Ground, attacker, defender).fight(catalog, seed))

    private fun agrees(name: String, attacker: Party, defender: Party) =
        assertAgrees(name, Matchup(Battlefield.Ground, attacker, defender))

    @Test
    fun `infantry alone goes straight to the first round`() {
        val fight = invasion(party(Infantry to 3), party(Infantry to 2))
        assertEquals(FightStep.Roll(Side.Attacker), fight.step)
        assertEquals(3, fight.toRoll(Side.Attacker).size)
        assertFalse(fight.canAnnounce, "nobody retreats from a planet")
        assertFalse(fight.fits(Play.Retreat(Side.Attacker, leaves = true)))
    }

    @Test
    fun `bombardment comes first, then space cannon defence, then combat`() {
        val start = invasion(party(Dreadnought to 1, Infantry to 2).sure(), party(Infantry to 3, Pds to 1))
        // A PDS shields its planet.
        assertEquals(FightStep.Roll(Side.Defender, RollType.SpaceCannon), start.step)
        val open = invasion(party(WarSun to 1, Infantry to 2), party(Infantry to 5, Pds to 1))
        assertEquals(FightStep.Roll(Side.Attacker, RollType.Bombardment), open.step)
        assertEquals(3, open.toRoll(Side.Attacker, RollType.Bombardment).size)
        val bombed = open.roll()
        val hits = checkNotNull(bombed.salvo(Side.Attacker, RollType.Bombardment)).hits
        assertEquals(hits, bombed.due().sumOf { it.hits })
        val taken = if (hits > 0) bombed.next() else bombed
        assertEquals(FightStep.Roll(Side.Defender, RollType.SpaceCannon), taken.step)
        assertTrue(taken.fits(Play.HoldFire(Side.Defender)))
        assertEquals(FightStep.Roll(Side.Attacker), taken.play(Play.HoldFire(Side.Defender)).step)
    }

    @Test
    fun `a bombardment that leaves nobody leaves no combat`() {
        val fight = (1L..200).map { invasion(party(WarSun to 1, Infantry to 1), party(Infantry to 1), it) }
            .first { it.roll().due().isNotEmpty() }
        assertEquals(Ending.NoCombat(Side.Attacker), fight.roll().next().ending)
    }

    @Test
    fun `an empty planet is no battle, one with a cannon is`() {
        fun fight(defender: Party) =
            Matchup(Battlefield.Ground, party(Infantry to 1), defender).fight(catalog, seed = 1)
        assertNull(fight(party()))
        assertEquals(FightStep.Roll(Side.Defender, RollType.SpaceCannon), fight(party(Pds to 1))?.step)
    }

    @Test
    fun `the mech of the N'orr hits back when it sustains`() {
        val fight = invasion(party(Infantry to 2).sure(), party(Mech to 1).of("sardakk").hopeless())
        val rolled = fight.roll().roll()
        assertEquals(listOf(Side.Defender), rolled.due().map { it.side })
        val mech = rolled.ids(Side.Defender, Mech).single()
        val taken = rolled.take(Losses(sustained = setOf(mech), destroyed = setOf(mech)))
        assertEquals(FightStep.TakeHits(Side.Attacker, 1), taken.step)
    }

    @Test
    fun `the mech of the N'orr hits back for a hit at the start of combat, before anybody has rolled`() {
        val fight = invasion(party(Infantry to 3), party(Mech to 1, Infantry to 1).of("sardakk"))
        val mech = fight.ids(Side.Defender, Mech).toSet()
        val taken = fight.play(Play.AddHits(Side.Defender, 1)).take(Losses(sustained = mech))
        assertEquals(listOf(FightStep.TakeHits(Side.Attacker, 1)), taken.due())
        assertEquals(1, taken.hitsThrownBack(Side.Defender))
        val cannon = invasion(party(Mech to 1, Infantry to 1).of("sardakk"), party(Infantry to 3, Pds to 1))
        val landing = cannon.play(Play.AddHits(Side.Attacker, 1))
        val before = landing.take(Losses(sustained = landing.ids(Side.Attacker, Mech).toSet()))
        assertEquals(emptyList(), before.due(), "not before combat")
    }

    /** The attacker sustains first. A sustain cancels hits that are there, and none that comes later. */
    @Test
    fun `Non-Euclidean Shielding also cancels a hit thrown back before it is used`() {
        val letnev = party(Mech to 1).of("letnev").using("nes").sure()
        val norr = party(Mech to 1).of("sardakk").sure()
        fun Fight.exchange() = generateSequence(roll().roll()) { it.next() }.first { it.due().isEmpty() }
        val defending = invasion(norr, letnev).exchange()
        assertEquals(1, defending.squads(Side.Defender).single().standing)
        val attacking = invasion(letnev, norr).exchange()
        assertEquals(0, attacking.squads(Side.Attacker).single().standing)
    }

    @Test
    fun `structures of an attacker stay at home`() {
        val titans = party(Infantry to 3, Pds to 2).of("titans")
        val fight = invasion(titans, party(Infantry to 3))
        assertEquals(listOf(Infantry), fight.squads(Side.Attacker).map { it.card.type })
        assertFalse(catalog.arrivals(fight, Side.Attacker).any { it.isStructure })
        val holding = invasion(party(Infantry to 3), titans)
        assertEquals(setOf(Infantry, Pds), holding.squads(Side.Defender).map { it.card.type }.toSet())
        assertTrue(catalog.arrivals(holding, Side.Defender).any { it.isStructure })
    }

    @Test
    fun `only who lands is offered cards against space cannon`() {
        fun offered(field: Battlefield, side: Side) =
            catalog.choices(field, side, faction = null).map { it.id.value }.filter { it == "amd" || it == "mjets" }
        assertEquals(listOf("amd", "mjets"), offered(Battlefield.Ground, Side.Attacker))
        assertEquals(emptyList(), offered(Battlefield.Ground, Side.Defender))
        Side.entries.forEach { assertEquals(listOf("amd", "mjets"), offered(Battlefield.Space, it)) }
    }

    @Test
    fun `Valkyrie Particle Weave answers a round in which the other side hit`() {
        val weave = party(Infantry to 3).of("sardakk").using("vpw").hopeless()
        val answered = invasion(weave, party(Infantry to 3).sure()).roll().roll()
        assertEquals(1, answered.due().single { it.side == Side.Defender }.hits)
        val silent = invasion(weave, party(Infantry to 3).hopeless())
        assertEquals(Ending.Stalemate, silent.ending)
    }

    @Test
    fun `the L1Z1X bombard again after a round, with dice of their own`() {
        val fights = (1L..40).map { seed ->
            val start = invasion(party(Dreadnought to 5, Infantry to 9).of("l1z1x"), party(Infantry to 30), seed)
            val first = start.roll()
            val round = generateSequence(first) { it.next() }
                .first { it.step == FightStep.Roll(Side.Attacker, RollType.Bombardment) }
            assertEquals(1, round.round)
            fun faces(of: Fight) = of.salvos.last().dice.map { it.face }
            faces(first) to faces(round.roll())
        }
        assertTrue(fights.any { (first, again) -> first != again })
        assertNotEquals(fights.map { it.first }, fights.map { it.second })
    }

    @Test
    fun `the mech of the N'orr hits back at a bombardment that ends a round, and not at the first one`() {
        val attacker = party(Dreadnought to 3, Infantry to 3).of("l1z1x").hopeless()
        val holding = party(Mech to 2).of("sardakk").hopeless()
        fun Fight.sustain() = take(
            Losses(
                sustained = setOf(
                    ids(Side.Defender, Mech).first { id ->
                        sustainable(Side.Defender).any { it.id == id }
                    },
                ),
            ),
        )
        val fights = (1L..200).map { invasion(attacker, holding, it).roll() }
        val before = fights.first { it.due().sumOf { due -> due.hits } == 1 }.sustain()
        assertEquals(FightStep.Roll(Side.Attacker), before.step)

        val after = fights.filter { it.due().isEmpty() }.map { it.roll().roll().roll() }
            .first { it.due().sumOf { due -> due.hits } == 1 }.sustain()
        assertEquals(FightStep.TakeHits(Side.Attacker, 1), after.step)
        assertEquals(1, after.round)
    }

    @Test
    fun `a hit at the start of combat is none of the bombardment's`() {
        val attacker = party(WarSun to 1, Infantry to 2, Mech to 1).of("mentak")
        val holding = party(Infantry to 3, Mech to 1).of("sol")
        val bombed = (1L..200).map { invasion(attacker, holding, it).roll() }.first { it.due().isNotEmpty() }
        assertTrue(bombed.isBeforeLanding)
        assertEquals(1, bombed.sustainable(Side.Defender).size, "nobody has landed")
        val hit = bombed.take(bombed.suggestion()).play(Play.AddHits(Side.Defender, 1))
        assertFalse(hit.isBeforeLanding)
        assertEquals(emptyList(), hit.sustainable(Side.Defender))
    }

    @Test
    fun `X-89 doubles what is hit`() {
        val fight = invasion(party(Infantry to 2).using("x89c4").sure(), party(Infantry to 9))
        assertEquals(4, fight.roll().roll().due().single { it.side == Side.Defender }.hits)
    }

    @Test
    fun `played out it ends as the odds say`() {
        agrees("infantry", party(Infantry to 4), party(Infantry to 3))
        agrees("mechs", party(Infantry to 2, Mech to 1).of("sol"), party(Infantry to 2, Mech to 1).of("sardakk"))
        agrees("bombardment", party(Dreadnought to 2, Infantry to 3), party(Infantry to 4))
        agrees("war sun and pds", party(WarSun to 1, Infantry to 3), party(Infantry to 4, Pds to 2))
        agrees("shield", party(Dreadnought to 3, Infantry to 3), party(Infantry to 2, Pds to 2))
        agrees("harrow", party(Dreadnought to 2, Infantry to 3).of("l1z1x"), party(Infantry to 5))
        agrees("harrow and mechs", party(Dreadnought to 3, Infantry to 3).of("l1z1x"), party(Mech to 3).of("sardakk"))
        agrees("weave", party(Infantry to 3).of("sardakk").using("vpw"), party(Infantry to 4))
        agrees("x89", party(Infantry to 3, Dreadnought to 1).using("x89c4"), party(Infantry to 5))
        agrees("jol-nar", party(Infantry to 4, Mech to 1).of("jolnar"), party(Infantry to 4))
        agrees("l4", party(Infantry to 3).using("l4"), party(Infantry to 2, Pds to 2))
        agrees("disable", party(Dreadnought to 2, Infantry to 3).using("disable"), party(Infantry to 3, Pds to 1))
        agrees("bunker", party(Dreadnought to 2, Infantry to 3), party(Infantry to 3).using("bunker"))
        agrees("hel-titan", party(Infantry to 5), party(Infantry to 1, Pds to 2).of("titans"))
        agrees("mentak", party(Infantry to 2, Mech to 1).of("mentak"), party(Infantry to 1, Mech to 1).of("sol"))
        agrees("shielding", party(Infantry to 2, Mech to 2).of("letnev").using("nes"), party(Infantry to 5))
        agrees("hel-titans left at home", party(Infantry to 3, Pds to 2).of("titans"), party(Infantry to 3))
        val norr = party(Infantry to 1, Mech to 1).of("sardakk")
        val shielded = party(Infantry to 1, Mech to 1).of("letnev").using("nes")
        agrees("shielding against mechs that hit back", norr, shielded)
        agrees("shielding of who lands", shielded, norr)
        agrees("duranium", party(Mech to 2).of("sol").using("da"), party(Infantry to 5))
    }

    /** Every faction and every card that can be switched on, on both sides of an invasion with a bit of everything. */
    @Test
    fun `whatever can be set beforehand works in the battle as in the odds`() {
        fun played(matchup: Matchup, trials: Int = 2000): String? {
            val endings = (1L..trials).map { checkNotNull(matchup.fight(catalog, it)).playOut().ending }
            fun share(vararg of: Ending) = endings.count { it in of }.toDouble() / trials
            val odds = checkNotNull(matchup.odds(catalog))
            val win = share(Ending.Won(Side.Attacker), Ending.NoCombat(Side.Attacker))
            val lose = share(Ending.Won(Side.Defender), Ending.NoCombat(Side.Defender))
            return "played $win $lose, odds ${odds.win} ${odds.lose}"
                .takeIf { abs(win - odds.win) > 0.05 || abs(lose - odds.lose) > 0.05 }
        }
        val factions = listOf(null) + catalog.combatFactions().keys.filterNotNull()
        val wrong = Side.entries.flatMap { side ->
            factions.flatMap { faction ->
                val own = catalog.choices(Battlefield.Ground, side, faction)
                    .filter { faction == null || it !in catalog.choices(Battlefield.Ground, side, null) }
                (listOf(null) + own).mapNotNull { card ->
                    val mech = if (faction == null) 0 else 1
                    fun Party.set() = copy(faction = faction, modifiers = setOfNotNull(card?.id))
                    val landing = party(WarSun to 1, Dreadnought to 1, Mech to mech, Infantry to 3)
                    val holding = party(Mech to mech, Infantry to 4, Pds to 1)
                    val matchup = when (side) {
                        Side.Attacker -> Matchup(Battlefield.Ground, landing.set(), party(Infantry to 5, Pds to 1))
                        Side.Defender -> Matchup(Battlefield.Ground, party(WarSun to 1, Infantry to 5), holding.set())
                    }
                    played(matchup)?.let { "$side ${faction?.value} ${card?.id?.value}: $it" }
                }
            }
        }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `bombarding without landing is no combat and the planet stays`() {
        val attacker = party(Dreadnought to 2)
        (1L..20).forEach { seed ->
            val end = invasion(attacker, party(Infantry to 3), seed).playOut()
            assertEquals(Ending.NoCombat(Side.Defender), end.ending)
        }
        (1L..20).forEach { seed ->
            val end = invasion(attacker, party(Infantry to 1), seed).playOut()
            assertTrue(end.ending == Ending.NoCombat(Side.Defender) || end.ending == Ending.NoCombat(null))
        }
        assertNull(Matchup(Battlefield.Ground, attacker, party(Infantry to 1, Pds to 1)).fight(catalog, 1))
    }

    @Test
    fun `a PDS alone fires at who lands, and may take them all`() {
        val start = invasion(party(Infantry to 1), party(Pds to 2))
        val ends = (1L..100).map { invasion(party(Infantry to 1), party(Pds to 2), it).playOut().ending }.toSet()
        assertEquals(FightStep.Roll(Side.Defender, RollType.SpaceCannon), start.step)
        assertEquals(setOf<Ending?>(Ending.NoCombat(null), Ending.NoCombat(Side.Attacker)), ends)
    }

    @Test
    fun `who takes off all that would land meets no cannon`() {
        val start = invasion(party(WarSun to 1, Infantry to 2), party(Infantry to 9, Pds to 1))
        val rolled = start.roll()
        val taken = if (rolled.due().isEmpty()) rolled else rolled.next()
        val off = taken.play(Play.Remove(Side.Attacker, taken.ids(Side.Attacker, Infantry).toSet()), Side.Attacker)
        assertEquals(Ending.NoCombat(Side.Defender), off.ending)
    }

    @Test
    fun `space cannon defence only by units on the planet, and Xxcha mechs among them`() {
        val fight = invasion(party(Infantry to 2), party(Mech to 2, Flagship to 1).of("xxcha"))
        assertEquals(FightStep.Roll(Side.Defender, RollType.SpaceCannon), fight.step)
        assertEquals(2, fight.toRoll(Side.Defender, RollType.SpaceCannon).size)
    }
}
