package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.combat.Side.Attacker
import orrery.combat.Side.Defender

private fun Fight.count(side: Side, type: UnitType) = squads(side).filter { it.card.type == type }.sumOf { it.standing }

private fun Fight.rollBoth() = roll().roll()

private fun Fight.lose(vararg ships: Int) = take(Losses(destroyed = ships.toSet())).also { assertNotEquals(this, it) }

private fun Fight.onlyHit(type: UnitType, side: Side) = ids(side, type).first()

class PlayTest {
    // Rolls

    @Test
    fun `a bonus counts for its ships and its round`() {
        val start = fight(party(Dreadnought to 1, Fighter to 2).sure(), party(Dreadnought to 9).hopeless())
        val plain = start.dice(Attacker).map { it.second }
        val up = start.play(Play.Bonus(Attacker, 2, ships = Rollers.OfType(Fighter)))
        assertEquals(listOf(plain[0], plain[1] - 2, plain[2] - 2), up.dice(Attacker).map { it.second })
        val one = up.play(Play.Bonus(Attacker, -1, ships = Rollers.One(start.ids(Attacker, Fighter).last())))
        assertEquals(listOf(plain[0], plain[1] - 2, plain[2] - 1), one.dice(Attacker).map { it.second })
        val whole = one.play(Play.Bonus(Attacker, 1, wholeBattle = true))
        val next = whole.playRound()
        assertEquals(2, next.round)
        assertTrue(next.dice(Attacker).all { (card, needs) -> needs == checkNotNull(card.combat).hitsOn - 11 })
    }

    @Test
    fun `a bonus for another kind of roll leaves the combat dice alone`() {
        val start = fight(party(Destroyer to 1), party(Cruiser to 1))
        val after = start.play(Play.Bonus(Attacker, 1, rolls = setOf(RollType.AntiFighterBarrage)))
        assertEquals(start.toRoll(Attacker), after.toRoll(Attacker))
    }

    @Test
    fun `a bonus changes dice of its round that lie already, and what is owed`() {
        val start = fight(party(Cruiser to 1).sure(), party(Cruiser to 2).hopeless()).rollBoth()
        assertEquals(listOf(FightStep.TakeHits(Defender, 1)), start.due())
        val less = start.play(Play.Bonus(Attacker, -20))
        assertEquals(emptyList(), less.due())
        assertEquals(2, less.round)
    }

    @Test
    fun `chosen dice are rolled again, also by the opponent, and the same ones after a step back`() {
        val start = fight(party(Cruiser to 6), party(Cruiser to 6))
        val rolled = start.roll()
        val before = checkNotNull(rolled.changeable(Attacker)).dice
        val after = rolled.play(Play.Reroll(Attacker, setOf(1, 4)), by = Defender)
        val dice = checkNotNull(after.changeable(Attacker)).dice
        assertEquals(before[0], dice[0])
        assertEquals(listOf(before[1].face, before[4].face), listOf(dice[1].rerolled, dice[4].rerolled))
        assertEquals(after, rolled.play(Play.Reroll(Attacker, setOf(1, 4)), by = Defender))
        assertEquals(rolled.seed, after.seed)
        assertFalse(rolled.fits(Play.Reroll(Attacker, setOf(6))))
        assertFalse(rolled.fits(Play.Reroll(Defender, setOf(0))), "nothing rolled yet")
    }

    @Test
    fun `one die can be changed and its face stays`() {
        val rolled = fight(party(Cruiser to 1).hopeless(), party(Cruiser to 2).sure()).roll()
        val die = checkNotNull(rolled.changeable(Attacker)).dice.single()
        val after = rolled.play(Play.ChangeDie(Attacker, 0, die.needs - die.face))
        val changed = checkNotNull(after.changeable(Attacker)).dice.single()
        assertEquals(die.face, changed.face)
        assertTrue(changed.hits)
    }

    @Test
    fun `every die knows its ship, and one ship can have a die more, before or after the roll`() {
        val start = fight(party(Dreadnought to 2).sure(), party(Fighter to 9).hopeless())
        val ship = start.ids(Attacker, Dreadnought).last()
        val before = start.play(Play.ExtraDie(Attacker, ship)).roll()
        assertEquals(listOf(0, 1, 1), checkNotNull(before.salvo(Attacker)).dice.map { it.ship })
        val after = start.rollBoth().play(Play.ExtraDie(Attacker, ship))
        assertEquals(listOf(0, 1, 1), checkNotNull(after.salvo(Attacker)).dice.map { it.ship })
        assertEquals(3, after.due().single().hits)
        val next = after.take(after.suggestion())
        assertEquals(2, next.dice(Attacker).size, "for one round")
    }

    @Test
    fun `a die added after the roll is rolled again like the others`() {
        val start = fight(party(Cruiser to 1).hopeless().copy(reroll = true), party(Cruiser to 1))
        val ship = start.ids(Attacker, Cruiser).single()
        val before = start.play(Play.ExtraDie(Attacker, ship)).roll()
        val after = start.roll().play(Play.ExtraDie(Attacker, ship))
        assertEquals(checkNotNull(before.salvo(Attacker)).dice, checkNotNull(after.salvo(Attacker)).dice)
    }

    @Test
    fun `a die shows the same face whatever else is played`() {
        val start = fight(party(Dreadnought to 1, Cruiser to 4), party(Cruiser to 6))
        val ship = start.ids(Attacker, Dreadnought).single()
        fun Fight.faces() = checkNotNull(changeable(Attacker)).dice.filter { it.ship != ship }.map { it.face }
        val rolled = start.roll()
        assertEquals(rolled.faces(), start.play(Play.ExtraDie(Attacker, ship)).roll().faces())
        // Nor does a look at another die's new face, and a step back, change what this one will show.
        val both = rolled.play(Play.Reroll(Attacker, setOf(1))).play(Play.Reroll(Attacker, setOf(2)))
        assertEquals(rolled.play(Play.Reroll(Attacker, setOf(2))).faces()[1], both.faces()[1])
        assertEquals(rolled.play(Play.Reroll(Attacker, setOf(1, 2))).faces(), both.faces())
    }

    @Test
    fun `a die that is rolled again by a card has the first face it would have had`() {
        fun Fight.first() = checkNotNull(salvo(Attacker)).dice.map { it.rerolled ?: it.face }
        for (seed in 1L..100) {
            val start = fight(party(Cruiser to 6).of("letnev").using("munitions"), party(Cruiser to 6), seed)
            assertEquals(start.roll().first(), start.play(Play.Bonus(Attacker, 1)).roll().first())
        }
    }

    // Hits

    @Test
    fun `hits are cancelled before and after they are taken`() {
        val rolled = fight(party(Cruiser to 3).sure(), party(Cruiser to 4).hopeless()).rollBoth()
        assertEquals(3, rolled.cancellable(Defender))
        assertEquals(1, rolled.play(Play.CancelHits(Defender, 2)).due().single().hits)
        assertEquals(2, rolled.play(Play.CancelHits(Defender, 5)).round)
        val (one, two, three) = rolled.ids(Defender, Cruiser)
        val closed = rolled.lose(one, two, three)
        assertEquals(2, closed.round)
        val back = closed.play(Play.CancelHits(Defender, 2))
        assertEquals(1, back.round)
        assertEquals(4, back.count(Defender, Cruiser))
        assertEquals(listOf(FightStep.TakeHits(Defender, 1)), back.due())
        assertEquals(3, back.lose(two).count(Defender, Cruiser))
    }

    @Test
    fun `a cancelled hit does not swallow one that comes later`() {
        val rolled = fight(party(Cruiser to 1).sure(), party(Cruiser to 4).hopeless()).rollBoth()
        val more = rolled.play(Play.CancelHits(Defender, 2)).play(Play.AddHits(Defender, 2))
        assertEquals(2, more.due().single().hits)
    }

    @Test
    fun `hits can be added before any roll and are not cancelled by the next one`() {
        val start = fight(party(Cruiser to 1).sure(), party(Fighter to 3).hopeless())
        val added = start.play(Play.AddHits(Defender, 1))
        assertEquals(FightStep.TakeHits(Defender, 1), added.step)
        val taken = added.lose(added.onlyHit(Fighter, Defender))
        assertEquals(FightStep.Roll(Attacker), taken.step)
        assertEquals(1, taken.round)
        val rolled = taken.rollBoth()
        assertEquals(2, rolled.count(Defender, Fighter))
        assertEquals(1, rolled.cancellable(Defender))
    }

    @Test
    fun `hits for other ships first may not go to a fighter while one is left`() {
        val rolled = fight(party(Fighter to 1).sure(), party(Carrier to 1, Fighter to 3).hopeless()).rollBoth()
        val due = rolled.play(Play.AddHits(Defender, 2, nonFighterFirst = true))
        assertEquals(FightStep.TakeHits(Defender, 3, nonFighter = 2), due.step)
        val fighters = due.ids(Defender, Fighter)
        val carrier = due.onlyHit(Carrier, Defender)
        assertEquals(listOf(FightAdvice.FighterTakesShipHit), due.advice(Losses(destroyed = fighters.toSet())))
        assertTrue(due.accepts(Losses(destroyed = fighters.toSet())), "advised against, not blocked")
        assertEquals(Losses(destroyed = setOf(carrier) + fighters.take(2)), due.suggestion())
        assertEquals(emptyList(), due.advice(due.suggestion()))
    }

    @Test
    fun `an answer takes only the hits there are, and one that comes later is owed on top`() {
        val rolled = fight(party(Cruiser to 2).sure(), party(Dreadnought to 1, Fighter to 2).hopeless()).rollBoth()
        val ship = rolled.onlyHit(Dreadnought, Defender)
        val hit = rolled.take(Losses(setOf(ship), setOf(rolled.onlyHit(Fighter, Defender))))
            .play(Play.DirectHit(Defender, ship))
        val none = listOf(
            hit.play(Play.CancelHits(Defender, 2)),
            hit.play(Play.ChangeDie(Attacker, 0, -30)).play(Play.ChangeDie(Attacker, 1, -30)),
        )
        for (next in none) {
            assertEquals(2, next.round)
            val more = next.play(Play.AddHits(Defender, 1))
            assertEquals(listOf(FightStep.TakeHits(Defender, 1)), more.due())
        }
    }

    @Test
    fun `hits for nobody do not wait for a ship that joins later`() {
        val rolled = fight(party(Cruiser to 2).sure(), party(Cruiser to 1).hopeless()).rollBoth()
        val won = rolled.play(Play.Destroy(Defender, rolled.ids(Defender, Cruiser).toSet()))
        assertEquals(Ending.Won(Attacker), won.ending)
        assertEquals(emptyList(), won.play(Play.Add(Defender, won.arrival(Defender, Fighter), 2)).due())
    }

    // Direct Hit

    @Test
    fun `Direct Hit destroys the ship and leaves the other hit to assign`() {
        val rolled = fight(party(Cruiser to 2).sure(), party(Dreadnought to 1, Fighter to 2).hopeless()).rollBoth()
        val ship = rolled.onlyHit(Dreadnought, Defender)
        val fighter = rolled.onlyHit(Fighter, Defender)
        val taken = rolled.take(Losses(setOf(ship), setOf(fighter)))
        assertEquals(2, taken.round)
        assertEquals(listOf(ship), taken.directHitOn(Defender).map { it.ship.id })
        val hit = taken.play(Play.DirectHit(Defender, ship))
        assertEquals(1, hit.round)
        assertEquals(0, hit.count(Defender, Dreadnought))
        assertEquals(2, hit.count(Defender, Fighter))
        assertEquals(listOf(FightStep.TakeHits(Defender, 1)), hit.due())
        assertEquals(emptyList(), hit.directHitOn(Defender), "one for each sustain")
        val after = hit.lose(fighter)
        assertEquals(1, after.count(Defender, Fighter))
        assertEquals(2, after.round)
    }

    @Test
    fun `Direct Hit answers a side after the other side has answered too`() {
        val fleet = party(Dreadnought to 2, Fighter to 2).sure()
        val rolled = fight(fleet, fleet).rollBoth()
        val (one, two) = rolled.ids(Attacker, Dreadnought)
        val fighters = rolled.ids(Attacker, Fighter)
        val first = rolled.take(Losses(setOf(one, two), fighters.toSet()))
        val hit = first.take(first.suggestion()).play(Play.DirectHit(Attacker, one))
        assertEquals(listOf(FightStep.TakeHits(Attacker, 3)), hit.due(), "the defender's answer stands")
        assertEquals(1, hit.count(Attacker, Dreadnought))
        assertEquals(2, hit.count(Attacker, Fighter))
        // The owner lets the other sustain again and it is answered as well.
        val again = hit.take(Losses(setOf(two), fighters.toSet())).play(Play.DirectHit(Attacker, two))
        assertEquals(listOf(FightStep.TakeHits(Attacker, 2)), again.due())
        assertEquals(Ending.Won(Defender), again.take(again.suggestion()).ending)
    }

    @Test
    fun `Direct Hit and a cancelled hit together leave the right rest`() {
        val rolled = fight(party(Cruiser to 3).sure(), party(Dreadnought to 1, Fighter to 4).hopeless()).rollBoth()
        val ship = rolled.onlyHit(Dreadnought, Defender)
        val (one, two) = rolled.ids(Defender, Fighter)
        val hit = rolled.take(Losses(setOf(ship), setOf(one, two))).play(Play.DirectHit(Defender, ship))
        assertEquals(2, hit.due().single().hits)
        assertEquals(1, hit.play(Play.CancelHits(Defender, 1)).due().single().hits)
        assertEquals(2, hit.play(Play.CancelHits(Defender, 9)).round)
        assertEquals(2, hit.cancellable(Defender))
    }

    @Test
    fun `Direct Hit after the battle was won gives the ship to the other side`() {
        val rolled = fight(party(Dreadnought to 1).sure(), party(Fighter to 1).sure()).rollBoth()
        val won = rolled.take(rolled.suggestion()).let { it.take(it.suggestion()) }
        assertEquals(Ending.Won(Attacker), won.ending)
        val hit = won.play(Play.DirectHit(Attacker, won.onlyHit(Dreadnought, Attacker)))
        assertEquals(Ending.BothGone, hit.ending)
    }

    @Test
    fun `an upgraded dreadnought is immune, which is said and not enforced`() {
        val fleet = party(Dreadnought to 1).hopeless().copy(upgraded = setOf(Dreadnought))
        val rolled = fight(party(Cruiser to 1).sure(), fleet).rollBoth()
        val taken = rolled.take(rolled.suggestion())
        val target = taken.directHitOn(Defender).single()
        assertTrue(target.immune)
        val play = Play.DirectHit(Defender, target.ship.id)
        val command = FightCommand.Play(taken.moment, Attacker, play)
        assertEquals(listOf(FightAdvice.ImmuneToDirectHit), taken.advice(command))
        assertEquals(Ending.Won(Attacker), taken.play(play).ending)
    }

    // Reaching back

    @Test
    fun `a reroll after the round has closed brings it back, until somebody rolls`() {
        val rolled = fight(party(Cruiser to 1).sure(), party(Cruiser to 3).hopeless()).rollBoth()
        val closed = rolled.lose(rolled.onlyHit(Cruiser, Defender))
        assertEquals(1, checkNotNull(closed.changeable(Attacker)).round)
        val again = closed.play(Play.Reroll(Attacker, setOf(0)))
        assertEquals(2, again.round, "it hits once more, so nothing is new")
        val missed = closed.play(Play.ChangeDie(Attacker, 0, -20))
        assertEquals(3, missed.count(Defender, Cruiser))
        assertNull(closed.roll().changeable(Defender))
        assertEquals(2, checkNotNull(closed.roll().changeable(Attacker)).round)
    }

    @Test
    fun `an ending without a hit can still be changed, and the retreat stays announced`() {
        val start = fight(party(Dreadnought to 1).sure(), party(Cruiser to 1).hopeless())
            .play(Play.Bonus(Attacker, -20)).announce(Defender)
        val left = start.rollBoth()
        assertEquals(Ending.Retreated(Defender), left.ending)
        val back = left.play(Play.ChangeDie(Attacker, 0, 30))
        assertNull(back.ending)
        assertEquals(Defender, back.retreating)
        assertEquals(FightStep.TakeHits(Defender, 1), back.step)
        assertEquals(Ending.Won(Attacker), back.take(back.suggestion()).ending)
    }

    @Test
    fun `a stalemate ends when a card lets a side hit`() {
        val stuck = fight(party(Cruiser to 1).hopeless(), party(Cruiser to 1).hopeless())
        assertEquals(Ending.Stalemate, stuck.ending)
        val after = stuck.play(Play.Bonus(Attacker, 10))
        assertNull(after.ending)
        assertEquals(FightStep.Roll(Attacker), after.step)
    }

    @Test
    fun `what was said and played in the next round holds when the battle comes back from the last`() {
        val rolled = fight(party(Cruiser to 2).sure(), party(Cruiser to 6).hopeless()).rollBoth()
        val next = rolled.take(rolled.suggestion())
        val needs = next.dice(Attacker).first().second
        val ready = next.play(Play.Bonus(Attacker, 1)).play(Play.Retreat(Attacker, leaves = true))
        assertEquals(2, ready.round)
        val back = ready.play(Play.ChangeDie(Attacker, 0, -30))
        assertEquals(1, back.round)
        assertNull(back.retreating)
        assertEquals(1, back.due().single().hits)
        for (again in listOf(back.take(back.suggestion()), ready.play(Play.AddHits(Defender, 1)))) {
            assertEquals(2, again.round)
            assertEquals(Attacker, again.retreating)
            assertEquals(needs - 1, again.dice(Attacker).first().second)
        }
    }

    // Ships

    @Test
    fun `ships are destroyed, damaged and repaired`() {
        val start = fight(party(Dreadnought to 2), party(Cruiser to 1))
        val (one, two) = start.ids(Attacker, Dreadnought)
        val hurt = start.play(Play.Damage(Attacker, setOf(one, two)))
        assertEquals(listOf(one, two), hurt.repairable(Attacker).map { it.id })
        assertEquals(emptyList(), hurt.directHitOn(Attacker), "no hit was sustained")
        assertEquals(start.attacker, hurt.play(Play.Repair(Attacker, setOf(one, two))).attacker)
        val lost = hurt.play(Play.Destroy(Attacker, setOf(one)))
        assertEquals(1, lost.count(Attacker, Dreadnought))
        assertEquals(Ending.Won(Defender), lost.play(Play.Destroy(Attacker, setOf(two))).ending)
        assertEquals(emptyList(), start.damageable(Defender))
        assertFalse(lost.fits(Play.Destroy(Attacker, setOf(one))))
    }

    @Test
    fun `a ship repaired in between is advised not to sustain twice`() {
        val hit = fight(party(Cruiser to 1).sure(), party(Dreadnought to 2).hopeless()).play(Play.AddHits(Defender, 1))
        val ship = hit.onlyHit(Dreadnought, Defender)
        val mended = hit.take(Losses(setOf(ship))).play(Play.Repair(Defender, setOf(ship)))
        assertEquals(1, mended.round)
        val more = mended.play(Play.AddHits(Defender, 1))
        assertEquals(3, more.room(Defender))
        assertEquals(listOf(FightAdvice.SustainsAgain), more.advice(Losses(setOf(ship))))
        assertFalse(ship in more.suggestion().sustained)
        val next = mended.roll()
        assertEquals(4, next.room(Defender), "a new exchange")
    }

    @Test
    fun `a removed unit is no loss, may end the battle and can come back`() {
        val start = fight(party(Cruiser to 2), party(Carrier to 1))
        val alone = start.play(Play.Remove(Attacker, setOf(start.onlyHit(Cruiser, Attacker))))
        assertEquals(1, alone.attacker.single().ships.size)
        val half = alone.roll()
        val won = half.play(Play.Remove(Defender, half.ids(Defender, Carrier).toSet()))
        assertEquals(Ending.Won(Attacker), won.ending)
        val cruiser = catalog.arrivals(won, Defender).single { it.type == Cruiser }
        val back = won.play(Play.Add(Defender, cruiser))
        assertEquals(FightStep.Roll(Defender), back.step, "the attacker has rolled")
        assertEquals(half.salvos, back.salvos)
    }

    @Test
    fun `a unit that joins takes a hit there was no ship for, unless those are gone`() {
        val rolled = fight(party(Cruiser to 3).sure(), party(Fighter to 1).hopeless()).rollBoth()
        assertEquals(1, rolled.due().single().hits)
        val fighter = catalog.arrivals(rolled, Defender).single { it.type == Fighter }
        val more = rolled.play(Play.Add(Defender, fighter, count = 4))
        assertEquals(3, more.due().single().hits)
        assertEquals(5, more.ids(Defender, Fighter).distinct().size)
        val won = rolled.take(rolled.suggestion())
        assertEquals(Ending.Won(Attacker), won.ending)
        val late = won.play(Play.Add(Defender, fighter, count = 2))
        assertEquals(2, late.round)
        assertEquals(2, late.count(Defender, Fighter))
    }

    @Test
    fun `ids are never used twice`() {
        val start = fight(party(Cruiser to 1), party(Cruiser to 1))
        val cruiser = catalog.arrivals(start, Attacker).single { it.type == Cruiser }
        val first = start.play(Play.Add(Attacker, cruiser))
        val id = first.ids(Attacker, Cruiser).last()
        val second = first.play(Play.Remove(Attacker, setOf(id))).play(Play.Add(Attacker, cruiser))
        assertNotEquals(id, second.ids(Attacker, Cruiser).last())
    }

    // Retreat and end

    @Test
    fun `a retreat is forced or stopped, at the latest when it has just happened`() {
        val start = fight(party(Dreadnought to 1).sure(), party(Dreadnought to 1).sure())
        val forced = start.roll().play(Play.Retreat(Attacker, leaves = true))
        assertEquals(Attacker, forced.retreating)
        val left = forced.playRound()
        assertEquals(Ending.Retreated(Attacker), left.ending)
        val held = left.play(Play.Retreat(Attacker, leaves = false))
        assertNull(held.ending)
        assertEquals(2, held.round)
        val blocked = start.announce(Defender).play(Play.Retreat(Defender, leaves = false))
        val command = FightCommand.Announce(blocked.moment, Defender, leaves = true)
        assertEquals(listOf(FightAdvice.RetreatBlocked), blocked.advice(command))
        assertEquals(Defender, blocked.perform(command).retreating)
    }

    @Test
    fun `the battle can be called off, and nothing more fits`() {
        val draw = fight(party(Cruiser to 1), party(Cruiser to 1)).roll().play(Play.Draw(Attacker))
        assertEquals(Ending.Draw, draw.ending)
        assertFalse(draw.canPlay)
        assertNull(draw.changeable(Attacker))
        assertFalse(draw.fits(Play.Bonus(Attacker, 1)))
    }

    // The log

    @Test
    fun `two cards alike are two commands and one that comes late is none`() {
        val start = fight(party(Cruiser to 1), party(Cruiser to 1))
        val bonus = Play.Bonus(Attacker, 1)
        fun card(moment: Int) = FightCommand.Play(moment, Attacker, bonus, "Morale Boost")
        val two = start.perform(card(0)).perform(card(0)).perform(card(1))
        assertEquals(List(2) { PlayedCard(1, Attacker, bonus, "Morale Boost") }, two.plays)
        assertEquals(checkNotNull(start.dice(Attacker).single().second) - 2, two.dice(Attacker).single().second)
        assertEquals(two, two.perform(card(3)))
    }

    @Test
    fun `a play can be given its name later, also when the battle has gone on`() {
        val start = fight(party(Cruiser to 1).sure(), party(Cruiser to 1).hopeless())
        val over = start.play(Play.Bonus(Attacker, 1)).playOut()
        val name = FightCommand.Name(play = 0, card = "Morale Boost", moment = over.moment)
        val named = over.perform(name)
        assertEquals("Morale Boost", named.plays.single().card)
        assertEquals(over.copy(plays = named.plays, moment = named.moment), named)
        assertEquals(named, named.perform(name))
        assertNull(named.perform(FightCommand.Name(named.moment, play = 0, card = null)).plays.single().card)
        assertEquals(over, over.perform(name.copy(play = 1)))
        assertEquals(over, over.perform(name.copy(play = -1)))
    }

    @Test
    fun `an answer from before a play does nothing after it`() {
        val rolled = fight(party(Cruiser to 1).sure(), party(Cruiser to 3).hopeless()).rollBoth()
        val answer = FightCommand.Take(rolled.moment, Defender, rolled.suggestion())
        val played = rolled.play(Play.CancelHits(Defender, 1)).play(Play.AddHits(Defender, 1))
        assertEquals(played, played.perform(answer))
        assertNotEquals(played, played.perform(answer.copy(moment = played.moment)))
    }

    @Test
    fun `whatever is played, the battle stays sound and ends`() {
        for (seed in 1..300) {
            val random = kotlin.random.Random(seed)
            val fleet = party(Dreadnought to 2, Cruiser to 1, Fighter to 3)
                .copy(damaged = mapOf(Dreadnought to 1), cargo = Cargo(infantry = 2, mechs = 1))
            val foe = party(Dreadnought to 1, Carrier to 2, Fighter to 4)
                .copy(cargo = Cargo(infantry = 4, spaceDock = true))
            val (attacker, defender) = when (seed % 3) {
                0 -> fleet.with(Destroyer, 3).of("argent") to foe.with(Destroyer, 1)
                1 -> fleet.with(Flagship, 1).of("letnev").using("nes", "da") to foe.with(Flagship, 1).of("yin")
                else -> fleet.with(Flagship, 1).of("l1z1x").using("da") to foe.with(Flagship, 1).of("mentak")
            }
            var now = fight(attacker, defender, seed.toLong())
            var acts = 0
            while (now.ending != Ending.Draw && acts++ < 400) {
                val play = if (acts < 60) now.anyPlay(random) else null
                now = when {
                    play != null && now.fits(play) && random.nextInt(3) == 0 -> now.play(play)
                    now.step == null -> if (acts < 60) now else break
                    else -> now.next().also { assertNotEquals(now, it, "seed $seed") }
                }
                now.assertSound("seed $seed, act $acts, $play")
            }
            assertNotNull(now.ending, "seed $seed ends")
        }
    }
}

private fun Fight.anyPlay(random: kotlin.random.Random): Play {
    val side = Side.entries[random.nextInt(2)]
    fun some(ships: List<Ship>) = ships.filter { random.nextInt(3) == 0 }.map { it.id }.toSet()
    fun die() = random.nextInt(6)
    val roll = if (random.nextInt(3) == 0) RollType.AntiFighterBarrage else RollType.Combat
    return when (random.nextInt(12)) {
        0 -> Play.Bonus(side, random.nextInt(-2, 3), setOf(roll), wholeBattle = random.nextBoolean())

        1 -> Play.Reroll(side, setOf(die(), die()))

        2 -> Play.ChangeDie(side, die(), random.nextInt(-5, 6))

        3 -> Play.ExtraDie(side, some(standing(side)).firstOrNull() ?: 0, roll)

        4 -> Play.CancelHits(side, random.nextInt(1, 4))

        5 -> Play.AddHits(side, random.nextInt(1, 4), random.nextBoolean())

        6 -> Play.DirectHit(side, directHitOn(side).firstOrNull()?.ship?.id ?: 0)

        7 -> Play.Destroy(side, some(standing(side)))

        8 -> Play.Damage(side, some(damageable(side)))

        9 -> Play.Repair(side, some(repairable(side)))

        10 -> Play.Add(side, catalog.arrivals(this, side)[random.nextInt(6)])

        else -> if (random.nextBoolean()) {
            Play.Remove(
                side,
                some(standing(side)),
            )
        } else {
            Play.Retreat(side, random.nextBoolean())
        }
    }
}

private fun Fight.assertSound(where: String) {
    if (ending == null) assertTrue(steps.isNotEmpty(), where) else assertTrue(step is FightStep.Choose?, where)
    assertEquals(exchange.unitsAfter(Attacker), attacker, where)
    assertEquals(exchange.unitsAfter(Defender), defender, where)
    if (exchange.handedOut != null && ending == null) assertEquals(owed(), due(), where)
    val step = step
    if (step is FightStep.TakeHits) assertTrue(accepts(suggestion()), where)
    if (step is FightStep.Roll) assertTrue(Side.entries.all { standing(it).isNotEmpty() }, where)
    if (ending is Ending.Won) assertTrue(Side.entries.count { standing(it).isNotEmpty() } <= 1, where)
    if (step == null && ending != Ending.Stalemate) {
        assertTrue(Side.entries.none { hold(it).isKnown && hold(it).over > 0 }, where)
    }
}

private fun Fight.playRound(): Fight {
    val started = round
    var now = this
    while (now.round == started && now.ending == null) {
        now = if (now.step is FightStep.Roll) now.roll() else now.take(now.suggestion())
    }
    return now
}
