package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.RollType.SpaceCannon
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Mech
import orrery.catalog.UnitType.Pds
import orrery.combat.Side.Attacker
import orrery.combat.Side.Defender

private val cannon = setOf(SpaceCannon)

private fun Fight.standing(side: Side, type: UnitType) =
    units(side).filter { it.card.type == type }.sumOf { it.standing }

/** The side whose turn it is fires, and its dice show these [faces]. */
private fun Fight.fire(vararg faces: Int): Fight {
    val side = (step as FightStep.Roll).side
    assertEquals(FightStep.Roll(side, SpaceCannon), step)
    val rolled = perform(FightCommand.Roll(moment, side, SpaceCannon))
    assertEquals(faces.size, rolled.changeable(side)?.dice?.size, "dice")
    return faces.foldIndexed(rolled) { die, now, face ->
        val by = face - checkNotNull(now.changeable(side)).dice[die].face
        if (by == 0) now else now.play(Play.ChangeDie(side, die, by))
    }
}

private fun Fight.lose(side: Side, type: UnitType, count: Int = 1): Fight {
    val ships = ids(side, type).filter { id -> standing(side).any { it.id == id } }.take(count).toSet()
    val after = perform(FightCommand.Take(moment, side, Losses(destroyed = ships)))
    assertNotEquals(this, after)
    return after
}

private fun Fight.sustain(side: Side, ship: Int): Fight {
    val after = perform(FightCommand.Take(moment, side, Losses(sustained = setOf(ship))))
    assertNotEquals(this, after)
    return after
}

class CannonTest {
    @Test
    fun `check 7, two PDS II with Plasma Scoring against Antimass Deflectors make two hits`() {
        val start = fight(
            party(Cruiser to 3).using("amd"),
            party(Cruiser to 1, Pds to 2).upgraded(Pds).using("ps"),
        )
        assertEquals(FightStep.Roll(Defender, SpaceCannon), start.step, "the attacker has none to fire")
        assertEquals(listOf(6, 6, 6), start.dice(Defender).map { it.second })
        val hit = start.fire(5, 6, 10)
        assertEquals(FightStep.TakeHits(Attacker, 2), hit.step)
        assertEquals(1, hit.lose(Attacker, Cruiser, 2).standing(Attacker, Cruiser))
    }

    @Test
    fun `a side without ships fires its cannon, and then there is no combat`() {
        for (side in Side.entries) {
            val matchup = Matchup(attacker = party(Cruiser to 2), defender = party(Pds to 2))
            val start = checkNotNull((if (side == Defender) matchup else matchup.swapped()).fight(catalog, 1))
            assertEquals(FightStep.Roll(side, SpaceCannon), start.step)
            val after = start.fire(6, 5).lose(side.enemy, Cruiser)
            assertEquals(Ending.NoCombat(side.enemy), after.ending)
            assertEquals(1, after.standing(side.enemy, Cruiser))
            assertEquals(Ending.NoCombat(null), start.fire(6, 6).lose(side.enemy, Cruiser, 2).ending)
            assertEquals(Ending.NoCombat(side.enemy), start.play(Play.HoldFire(side)).ending)
        }
        assertAgrees("only cannon", Matchup(attacker = party(Cruiser to 1), defender = party(Pds to 3)))
    }

    /** The first cannon make one hit, a dreadnought sustains it, and all that follows by itself has come. */
    private fun sustained(own: Party): Fight {
        val hit = fight(party(Cruiser to 2, Pds to 1), own).fire(10)
        return hit.sustain(Defender, hit.ids(Defender, Dreadnought).first())
    }

    private fun Fight.directHit() = play(Play.DirectHit(Defender, ids(Defender, Dreadnought).first()))

    @Test
    fun `Direct Hit on the last ship in cannon fire leaves no combat`() {
        val before = sustained(party(Dreadnought to 1))
        assertEquals(FightStep.Roll(Attacker), before.step)
        assertEquals(Ending.NoCombat(Attacker), before.directHit().ending)
    }

    @Test
    fun `Direct Hit in cannon fire is followed by what a loss is followed by`() {
        for (guns in 0..1) {
            val own = party(Dreadnought to 1, Cruiser to 1, Fighter to 1, Pds to guns).copy(cargo = Cargo())
            val after = sustained(own).directHit()
            assertEquals(0, after.standing(Defender, Fighter), "nothing carries it")
            assertEquals(guns == 1, after.step == FightStep.Roll(Defender, SpaceCannon))
        }
        // With two ships left, Assault Cannon is silent after all.
        val before = sustained(party(Dreadnought to 1, Cruiser to 2).using("asc"))
        assertEquals(1, before.standing(Attacker, Cruiser))
        assertEquals(2, before.directHit().standing(Attacker, Cruiser))
    }

    @Test
    fun `hits added while cannon are due leave nothing without room`() {
        val own = party(Carrier to 1, Cruiser to 1, Fighter to 2, Pds to 1).copy(cargo = Cargo())
        val waiting = listOf(fight(party(Cruiser to 2), own), fight(party(Cruiser to 2, Pds to 1), own).fire(1))
        for (due in waiting) {
            assertEquals(FightStep.Roll(Defender, SpaceCannon), due.step)
            val after = due.play(Play.AddHits(Defender, 1)).lose(Defender, Carrier)
            assertEquals(0, after.standing(Defender, Fighter))
            assertEquals(FightStep.Roll(Defender, SpaceCannon), after.step)
        }
    }

    @Test
    fun `hits added to the side that fired are checked too, also when its dice change later`() {
        val own = party(Carrier to 1, Cruiser to 1, Fighter to 2, Pds to 1).copy(cargo = Cargo())
        val missed = fight(own, party(Cruiser to 2, Pds to 1)).fire(1)
        val after = missed.play(Play.AddHits(Attacker, 1)).lose(Attacker, Carrier)
        assertEquals(0, after.standing(Attacker, Fighter))
        val hit = after.play(Play.ChangeDie(Attacker, 0, 9))
        assertEquals(FightStep.TakeHits(Defender, 1), hit.step)
        assertEquals(0, hit.lose(Defender, Cruiser).standing(Attacker, Fighter))
    }

    @Test
    fun `where nobody said what is carried, a side with hits added has to look`() {
        val own = party(Carrier to 1, Cruiser to 1, Fighter to 2, Pds to 1)
        val after = fight(party(Cruiser to 2), own).play(Play.AddHits(Defender, 1)).lose(Defender, Carrier)
        assertEquals(listOf(Defender), after.holdsToCheck())
    }

    @Test
    fun `the attacker is finished before the defender fires, and what is lost by then does not`() {
        val start = fight(party(Cruiser to 2, Pds to 1), party(Flagship to 1, Cruiser to 1, Pds to 1).of("xxcha"))
        assertEquals(FightStep.Roll(Attacker, SpaceCannon), start.step)
        assertEquals(listOf(CombatWindow.SpaceCannonOffense), start.open)
        assertFalse(start.canAnnounce)
        assertEquals(4, start.toRoll(Defender, SpaceCannon).size)
        val hit = start.fire(9)
        assertEquals(FightStep.TakeHits(Defender, 1), hit.step)
        val flagship = hit.ids(Defender, Flagship).single()
        val struck = hit.sustain(Defender, flagship)
        assertEquals(FightStep.Roll(Defender, SpaceCannon), struck.step)
        assertTrue(struck.fits(Play.DirectHit(Defender, flagship)))
        val lost = struck.play(Play.DirectHit(Defender, flagship))
        assertEquals(FightStep.Roll(Defender, SpaceCannon), lost.step)
        assertEquals(listOf(Pds), lost.toRoll(Defender, SpaceCannon).map { it.card.type })
        val done = lost.fire(1)
        assertEquals(FightStep.Roll(Attacker), done.step)
        assertTrue(CombatWindow.StartOfSpaceCombat in done.open)
        assertTrue(done.canAnnounce)
        assertEquals(1, done.round)
    }

    @Test
    fun `firing is up to its owner`() {
        val start = fight(party(Cruiser to 1, Pds to 1), party(Cruiser to 1, Pds to 2))
        assertFalse(start.fits(Play.HoldFire(Defender)))
        val held = start.play(Play.HoldFire(Attacker), by = Attacker)
        assertEquals(FightStep.Roll(Defender, SpaceCannon), held.step)
        val both = held.play(Play.HoldFire(Defender), by = Defender)
        assertEquals(FightStep.Roll(Attacker), both.step)
        assertEquals(emptyList(), both.salvos)
        assertFalse(both.fits(Play.HoldFire(Defender)))
    }

    @Test
    fun `nobody left to fight means that there was no combat`() {
        val start = fight(party(Cruiser to 1, Pds to 1), party(Cruiser to 1, Pds to 1))
        val gone = start.fire(9).lose(Defender, Cruiser)
        assertEquals(FightStep.Roll(Defender, SpaceCannon), gone.step, "a PDS fires without ships of its own")
        val over = gone.fire(1)
        assertEquals(Ending.NoCombat(Attacker), over.ending)
        assertNull(over.step)
        assertFalse(CombatWindow.StartOfSpaceCombat in over.open)
        val none = gone.fire(10).lose(Attacker, Cruiser)
        assertEquals(Ending.NoCombat(null), none.ending)
        // Reaching back opens it again, and a ship that comes fights.
        val saved = none.play(Play.CancelHits(Attacker, 1))
        assertEquals(Ending.NoCombat(Attacker), saved.ending)
        val joined = over.play(Play.Add(Defender, over.arrival(Defender, Cruiser)))
        assertNull(joined.ending)
        assertEquals(FightStep.Roll(Attacker), joined.step)
        val won = joined.play(Play.Destroy(Defender, joined.standing(Defender).map { it.id }.toSet()))
        assertEquals(Ending.Won(Attacker), won.ending, "that was in the combat")
    }

    @Test
    fun `a ship destroyed once combat has begun was lost in it`() {
        val start = fight(party(Cruiser to 1, Pds to 1), party(Cruiser to 1)).fire(1)
        assertEquals(FightStep.Roll(Attacker), start.step)
        val hit = start.play(Play.AddHits(Defender, 1))
        assertEquals(Ending.Won(Attacker), hit.lose(Defender, Cruiser).ending)
        val early = fight(party(Cruiser to 1, Pds to 1), party(Cruiser to 1)).play(Play.AddHits(Defender, 1))
        assertEquals(Ending.NoCombat(Attacker), early.lose(Defender, Cruiser).ending)
    }

    @Test
    fun `what loses its room is removed before the next one fires`() {
        val fleet = party(Carrier to 1, Dreadnought to 1, Fighter to 3).copy(cargo = Cargo(infantry = 1))
        val start = fight(party(Cruiser to 1, Pds to 1), fleet.copy(counts = fleet.counts + (Pds to 1)))
        val hit = start.fire(9).lose(Defender, Carrier)
        assertEquals(FightStep.Choose(Defender, Aftermath.Capacity, Defender, ships = 3), hit.step)
        assertNull(hit.ending)
        val infantry = hit.units(Defender).single { it.card.type == Infantry }.ships.single().id
        val chosen = (hit.ids(Defender, Fighter).take(2) + infantry).toSet()
        val after = hit.perform(FightCommand.Choose(hit.moment, Defender, Aftermath.Capacity, chosen))
        assertEquals(FightStep.Roll(Defender, SpaceCannon), after.step)
        assertEquals(1, after.standing(Defender, Fighter))
        assertEquals(0, after.standing(Defender, Infantry))
        // It stays so when a battle that ended on it is opened again.
        val over = after.play(Play.HoldFire(Defender)).play(Play.Destroy(Defender, after.standing(Defender).ids()))
        assertEquals(Ending.Won(Attacker), over.ending)
        val back = over.play(Play.Add(Defender, over.arrival(Defender, Cruiser)))
        assertEquals(0, back.standing(Defender, Infantry))
        // Cancelling the hit brings all of them back.
        val cancelled = after.play(Play.CancelHits(Defender, 1))
        assertEquals(listOf(1, 3, 1), listOf(Carrier, Fighter, Infantry).map { cancelled.standing(Defender, it) })
    }

    @Test
    fun `fighters that cannot stay alone end it without a combat`() {
        val fleet = party(Carrier to 1, Fighter to 2).copy(cargo = Cargo())
        val over = fight(party(Cruiser to 1, Pds to 1), fleet).fire(9).lose(Defender, Carrier)
        assertEquals(Ending.NoCombat(Attacker), over.ending)
        assertEquals(2, over.squads(Defender).sumOf { it.removed })
        val upgraded = fight(party(Cruiser to 1, Pds to 1), fleet.upgraded(Fighter)).fire(9).lose(Defender, Carrier)
        assertEquals(FightStep.Roll(Attacker), upgraded.step)
        // Nobody said what is there: it is only pointed out, until the next roll.
        val unknown = fight(party(Cruiser to 1, Pds to 1), fleet.copy(cargo = null)).fire(9).lose(Defender, Carrier)
        assertEquals(2, unknown.standing(Defender, Fighter))
        assertEquals(listOf(Defender), unknown.holdsToCheck())
        assertEquals(emptyList(), unknown.roll().holdsToCheck())
    }

    @Test
    fun `Maneuvering Jets cancel one hit by themselves, also of dice that change later`() {
        val start = fight(party(Cruiser to 2, Pds to 2), party(Cruiser to 2).using("mjets"))
        val missed = start.fire(1, 1)
        assertEquals(FightStep.Roll(Attacker), missed.step)
        assertEquals(0, missed.cancelled(Defender))
        val one = missed.play(Play.ChangeDie(Attacker, 0, 9))
        assertEquals(1, one.cancelled(Defender))
        assertEquals(FightStep.Roll(Attacker), one.step)
        val two = one.play(Play.ChangeDie(Attacker, 1, 9))
        assertEquals(FightStep.TakeHits(Defender, 1), two.step)
        assertEquals(1, two.cancelled(Defender))
        // Against the other side's cannon alone, and not in the combat.
        assertEquals(0, two.cancelled(Attacker))
    }

    @Test
    fun `Graviton Laser spares fighters, and only its own side's cannon`() {
        val swarm = party(Cruiser to 1, Fighter to 3, Pds to 1)
        val hit = fight(swarm.using("gls"), swarm).fire(9)
        assertEquals(FightStep.TakeHits(Defender, 1, nonFighter = 1), hit.step)
        assertEquals(setOf(hit.ids(Defender, Cruiser).single()), hit.suggestion().destroyed)
        val next = hit.lose(Defender, Cruiser)
        assertEquals(FightStep.TakeHits(Attacker, 1), next.fire(9).step)
    }

    @Test
    fun `the Argent flagship keeps cannon from its own side while it stands`() {
        val argent = party(Flagship to 1, Pds to 1).of("argent")
        val start = fight(argent, party(Cruiser to 1, Pds to 2))
        assertEquals(FightStep.Roll(Attacker, SpaceCannon), start.step)
        assertEquals(emptyList(), start.toRoll(Defender, SpaceCannon))
        assertNotEquals(FightStep.Roll(Defender, SpaceCannon), start.fire(1).step)
    }

    @Test
    fun `combat modifiers are none for cannon, and plays for cannon reach a PDS`() {
        val start = fight(party(Cruiser to 1, Pds to 1).copy(bonus = 3, reroll = true), party(Cruiser to 1))
        assertEquals(listOf(6), start.dice(Attacker).map { it.second })
        val pds = start.toRoll(Attacker, SpaceCannon).single().ship
        assertFalse(start.standing(Attacker).any { it.id == pds }, "it is no ship")
        assertFalse(start.fits(Play.ExtraDie(Attacker, pds)))
        assertFalse(start.fits(Play.Bonus(Attacker, 1, ships = Rollers.OfType(Pds))))
        val more = start.play(Play.ExtraDie(Attacker, pds, SpaceCannon))
            .play(Play.Bonus(Attacker, 2, cannon, Rollers.OfType(Pds)))
        assertEquals(listOf(4, 4), more.dice(Attacker).map { it.second })
        val rolled = more.fire(3, 3)
        assertNull(rolled.salvo(Attacker)?.dice?.firstNotNullOfOrNull { it.rerolled })
        val again = rolled.play(Play.ExtraDie(Attacker, pds, SpaceCannon))
        assertEquals(3, again.changeable(Attacker)?.dice?.size)
        assertEquals(1, again.dice(Attacker).size, "the combat dice are as they were")
    }

    @Test
    fun `a ship that sustained cannon fire can be repaired in the first round`() {
        val start = fight(party(Cruiser to 1, Pds to 1).hopeless(), party(Dreadnought to 1).using("da"))
        val hit = start.fire(9)
        val struck = hit.sustain(Defender, hit.ids(Defender, Dreadnought).single())
        assertEquals(1, struck.squads(Defender).single().damaged)
        assertEquals(1, struck.playOneRound().squads(Defender).single().whole)
    }

    @Test
    fun `the Letnev flagship repairs itself after cannon fire, but not when there is no combat`() {
        val start = fight(party(Cruiser to 1, Pds to 1), party(Flagship to 1).of("letnev")).fire(9)
        val flagship = start.ids(Defender, Flagship).single()
        assertEquals(1, start.sustain(Defender, flagship).squads(Defender).single().whole)
        val alone = fight(party(Cruiser to 1, Pds to 1), party(Flagship to 1, Pds to 1).of("letnev")).fire(9)
            .sustain(Defender, flagship).fire(9).lose(Attacker, Cruiser)
        assertEquals(Ending.NoCombat(Defender), alone.ending)
        assertEquals(1, alone.squads(Defender).single().damaged)
    }

    @Test
    fun `the Yin flagship takes everything with it, and nobody is left to fire at`() {
        val start = fight(party(Dreadnought to 1, Pds to 1), party(Flagship to 1, Pds to 1).of("yin")).fire(9)
        val flagship = start.ids(Defender, Flagship).single()
        val over = start.sustain(Defender, flagship).play(Play.DirectHit(Defender, flagship))
        assertEquals(Ending.NoCombat(null), over.ending)
        assertEquals(1, over.salvos.size)
    }

    @Test
    fun `a barrage follows with dice of its own`() {
        val start = fight(party(Destroyer to 1, Pds to 1), party(Carrier to 1, Fighter to 2))
        val fired = start.fire(9).lose(Defender, Fighter)
        assertEquals(FightStep.Roll(Attacker, RollType.AntiFighterBarrage), fired.step)
        val after = fired.roll()
        assertEquals(listOf(SpaceCannon, RollType.AntiFighterBarrage), after.salvos.map { it.roll })
        assertEquals(1, after.squads(Defender).single { it.card.type == Fighter }.ships.size - 1)
        assertFalse(after.fits(Play.Bonus(Attacker, 1, cannon)))
    }

    @Test
    fun `check 15, cannon agree with the odds`() {
        val fleet = party(Cruiser to 2, Dreadnought to 1)
        fun Party.beside(vararg guns: Pair<UnitType, Int>) = copy(counts = counts + guns)
        val battery = fleet.beside(Pds to 2)
        val matchups = mapOf(
            "cannon" to (battery to fleet.beside(Pds to 3)),
            "no combat" to (party(Cruiser to 1, Pds to 4) to party(Cruiser to 1, Pds to 4)),
            "Plasma Scoring" to (fleet to battery.using("ps")),
            "Plasma Scoring against Antimass Deflectors" to
                (fleet.using("amd") to battery.upgraded(Pds).using("ps")),
            "Graviton Laser" to (battery.using("gls") to fleet.beside(Fighter to 3)),
            "Maneuvering Jets" to (battery.beside(Pds to 4) to fleet.using("mjets")),
            "Argent flagship" to (party(Flagship to 1).of("argent") to battery),
            "Argent commander" to (battery.of("argent").using("argentcommander") to fleet),
            "Jol-Nar commander" to (battery.of("jolnar").using("jolnarcommander") to fleet),
            "Xxcha flagship" to (party(Flagship to 1).of("xxcha") to party(Cruiser to 4, Pds to 1)),
            "Xxcha mechs" to (fleet to party(Cruiser to 3, Mech to 3).of("xxcha")),
            "Hel-Titans" to (fleet to party(Cruiser to 3, Pds to 2).of("titans").upgraded(Pds)),
            "Yin flagship" to (party(Flagship to 1, Cruiser to 1).of("yin") to battery),
            "Mentak flagship" to (party(Flagship to 1, Pds to 3).of("mentak") to party(Dreadnought to 3)),
            "Duranium Armor" to (battery to party(Dreadnought to 2).using("da")),
        )
        for ((name, sides) in matchups) {
            val matchup = Matchup(attacker = sides.first, defender = sides.second)
            assertAgrees(name, matchup)
            assertAgrees("$name, defending", matchup.swapped())
        }
    }
}

private fun List<Ship>.ids() = map { it.id }.toSet()
