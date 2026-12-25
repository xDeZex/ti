package orrery.combat

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import orrery.catalog.RollType
import orrery.catalog.RollType.AntiFighterBarrage
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Mech
import orrery.catalog.UnitType.Pds
import orrery.catalog.UnitType.WarSun

/** `-Psoak` fights many more battles. */
private val SOAK = System.getProperty("soak") != null
private val BATTLES = if (SOAK) 8_000 else 900
private val MIXED_BATTLES = if (SOAK) 8_000 else 150
private val MIXED_ODDS = if (SOAK) 3_000 else 30
private const val ACTS_WITH_PLAYS = 60

/** Whatever is played and however it is answered: no hit is lost, nothing acts twice, and every battle ends. */
class RandomPlayTest {
    private val setups = listOf(
        party(Destroyer to 3, Dreadnought to 2, Fighter to 3).of("argent").using("da") to
            party(Destroyer to 1, Dreadnought to 2, Carrier to 1, Fighter to 4),
        party(Flagship to 1, Dreadnought to 2, Fighter to 3).of("letnev").using("nes", "da") to
            party(Flagship to 1, Destroyer to 1, Dreadnought to 1, Fighter to 3).of("yin").using("da"),
        party(Flagship to 1, Dreadnought to 2, Fighter to 2).of("l1z1x").using("da") to
            party(Flagship to 1, Dreadnought to 2, Fighter to 3).of("mentak"),
        party(Flagship to 1, Destroyer to 1, Carrier to 1, Fighter to 4).of("saar")
            .copy(cargo = Cargo(infantry = 7, mechs = 1, spaceDock = true)) to
            party(Destroyer to 2, Dreadnought to 1, Carrier to 1, Fighter to 5).of("mentak")
                .copy(cargo = Cargo(infantry = 4, spaceDock = true)),
        party(
            Flagship to 1,
            Dreadnought to 2,
            Carrier to 1,
            Fighter to 3,
            Pds to 2,
        ).of("xxcha").using("ps", "gls", "asc")
            .copy(cargo = Cargo(infantry = 2)) to
            party(Flagship to 1, Dreadnought to 1, Carrier to 1, Fighter to 4, Pds to 3).of("letnev")
                .using("mjets", "nes", "da").copy(cargo = Cargo(infantry = 1, spaceDock = true)),
        party(Dreadnought to 1, Pds to 4).using("ps", "gls") to
            party(Flagship to 1, Cruiser to 1, Pds to 4).of("yin").using("mjets"),
        party(Cruiser to 2, Destroyer to 1, Carrier to 1, Fighter to 2).of("mentak").using("asc") to
            party(Flagship to 1, Cruiser to 1, Destroyer to 1, Dreadnought to 1).of("yin").using("asc", "da"),
        party(Flagship to 1, Dreadnought to 1, Fighter to 2, Pds to 1).of("letnev").using("asc") to
            party(Cruiser to 3, Destroyer to 1, Carrier to 1, Fighter to 2, Pds to 2).of("mentak"),
        party(Pds to 4) to party(Cruiser to 2, Carrier to 1, Fighter to 4).copy(cargo = Cargo(infantry = 1)),
    )

    @Test
    fun `battles answered by the advice stay sound`() = (1..BATTLES).forEach { battle(it, advised = true) }

    @Test
    fun `battles answered against the advice stay sound`() = (1..BATTLES).forEach { battle(it, advised = false) }

    @Test
    fun `battles of any faction, units and cards stay sound`() = (1..MIXED_BATTLES).forEach { seed ->
        val random = Random(seed)
        val start = Matchup(Battlefield.Space, anyParty(random, Battlefield.Space), anyParty(random, Battlefield.Space))
            .fight(catalog, seed.toLong()) ?: return@forEach
        // Who starts with more than there is room for loses some at once, and may have room to spare once others fall.
        val overfull = Side.entries.any { start.hold(it).over > 0 }
        play(start, random, advised = seed % 2 == 0, seed, overfull)
    }

    @Test
    fun `the odds of any matchup add up to one`() = (1..MIXED_ODDS).forEach { seed ->
        val random = Random(seed)
        val field = if (seed % 3 == 0) Battlefield.Ground else Battlefield.Space
        val matchup = Matchup(field, anyParty(random, field), anyParty(random, field))
        val odds = matchup.odds(catalog) ?: return@forEach
        assertEquals(1.0, odds.win + odds.draw + odds.lose + odds.undecided, 1e-6, "seed $seed, $matchup")
    }

    private fun anyParty(random: Random, field: Battlefield): Party {
        val faction = (listOf(null) + catalog.units.mapNotNull { it.factionId }.distinct()).random(random)
        val most = if (field == Battlefield.Space) {
            mapOf(
                Flagship to 1,
                WarSun to 2,
                Dreadnought to 5,
                Cruiser to 8,
                Destroyer to 8,
                Carrier to 4,
                Fighter to 14,
                Pds to 6,
            )
        } else {
            mapOf(Infantry to 12, Mech to 4, Pds to 4, Dreadnought to 3)
        }
        val counts = most.filter { random.nextBoolean() }.mapValues { random.nextInt(1, it.value + 1) }
        val side = if (random.nextBoolean()) Side.Attacker else Side.Defender
        val carries = field == Battlefield.Space && random.nextBoolean()
        return Party(
            faction = faction,
            counts = counts,
            upgraded = counts.keys.filter { random.nextInt(3) == 0 }.toSet(),
            bonus = if (random.nextInt(8) == 0) random.nextInt(-2, 3) else 0,
            reroll = random.nextInt(8) == 0,
            modifiers = catalog.choices(field, side, faction).filter { random.nextInt(8) == 0 }.map { it.id }.toSet(),
            cargo = if (carries) Cargo(random.nextInt(9), random.nextInt(4), random.nextInt(4) == 0) else null,
        )
    }

    private fun battle(seed: Int, advised: Boolean) {
        val random = Random(seed)
        // Often nobody has said what a side carries.
        val (one, two) = setups[seed % setups.size].toList()
            .map { fleet -> fleet.takeIf { random.nextInt(3) > 0 } ?: fleet.copy(cargo = null) }
        val start = if (random.nextBoolean()) fight(one, two, seed.toLong()) else fight(two, one, seed.toLong())
        play(start, random, advised, seed)
    }

    private fun play(start: Fight, random: Random, advised: Boolean, seed: Int, overfull: Boolean = false) {
        val log = mutableListOf<FightCommand>()
        var now = start
        for (act in 1..500) {
            if (now.step == null && act > ACTS_WITH_PLAYS) break
            val play = if (act < ACTS_WITH_PLAYS) now.randomPlay(random).takeIf(now::fits) else null
            val isPlayed = play != null && (now.step == null || random.nextInt(3) == 0)
            val command = when {
                isPlayed -> FightCommand.Play(now.moment, play.on, play)
                now.step == null -> continue
                else -> now.answer(random, advised)
            }
            val next = now.perform(command)
            val where = "seed $seed, act $act, $command"
            assertNotEquals(now, next, where)
            assertEquals(next, next.perform(command), "a second tap, $where")
            assertEquals(next, Json.decodeFromString(Json.encodeToString(next)), where)
            next.assertAccounted(where)
            assertEquals(next.open.distinct(), next.open, "windows, $where")
            if (next.ending != null && next.ending != Ending.Stalemate &&
                next.step == null
            ) {
                next.assertRoom(where, overfull)
            }
            if (isPlayed && play is Play.CancelHits && now.due().any { it.side == play.on }) {
                val left = maxOf(now.openHits(play.on) - play.hits, 0)
                assertEquals(left, next.openHits(play.on), "cancels what is due, $where")
                assertTrue(next.round >= now.round, "goes back, $where")
            }
            if (isPlayed && play is Play.AddHits) {
                assertEquals(now.openHits(play.on) + play.hits, next.openHits(play.on), "added on top, $where")
            }
            now.assertCannonFollowed(command, next, where)
            log += command
            now = next
        }
        assertNotNull(now.ending, "seed $seed ends")
        val sent = log.map { Json.decodeFromString<FightCommand>(Json.encodeToString<FightCommand>(it)) }
        assertEquals(now, sent.fold(start, Fight::perform), "seed $seed, played again")
    }

    /** Before the combat a side that was hit keeps only what it has room for, and nobody wins what never began. */
    private fun Fight.assertCannonFollowed(command: FightCommand, next: Fight, where: String) {
        val play = (command as? FightCommand.Play)?.play
        val side = (command as? FightCommand.Take)?.side ?: (play as? Play.DirectHit)?.on ?: return
        val isAssaulted = next.exchange.replies
            .any { it is Reply.Followed && it.effect == Aftermath.Assault && it.ships.isNotEmpty() }
        val isBefore = if (play == null) fought == 0 else answers(side).last().round == 0
        if (ending != null || !isBefore || isAssaulted) return
        assertTrue(next.ending !is Ending.Won, "won without a combat, $where")
        val hold = next.hold(side)
        if (next.step is FightStep.Roll && hold.isKnown) assertEquals(0, hold.over, "no room for them, $where")
    }

    private fun Fight.assertAccounted(where: String) {
        val isAsked = exchange.handedOut != null && ending == null
        if (isAsked) assertEquals(owed(), due(), where)
        for (side in Side.entries) {
            if (exchange.handedOut != null && due().none { it.side == side }) assertEquals(0, openHits(side), where)
            assertAllThere(side, where)
        }
        val isShot = isAsked && exchanged.lastOrNull()?.roll == AntiFighterBarrage &&
            FightStep.Settle(Side.Defender, Aftermath.Barrage) !in steps
        if (isShot) Side.entries.forEach { assertShot(it, where) }
    }

    /** Nobody has more at the end than there is room for, or has lost what there was room for. */
    private fun Fight.assertRoom(where: String, overfull: Boolean) {
        for (side in holdsToCheck()) {
            assertTrue(!hold(side).isKnown && standing(side).isNotEmpty(), "$side has something to look at, $where")
        }
        Side.entries.map { it to hold(it) }.filter { it.second.isKnown }.forEach { (side, hold) ->
            assertEquals(0, hold.over, "$side has no room, $where")
            val removed = (squads(side) + cargo(side)).sumOf { it.removed }
            val inShips = hold.groundForces + maxOf(hold.fighters - hold.besideDock, 0)
            // What space cannon made homeless is gone before others may bring room.
            assertTrue(overfull || guns.isNotEmpty() || removed == 0 || inShips >= hold.room, "$side had room, $where")
        }
    }

    /** Every hit that was made on [side] is somewhere, but for those that a card has cancelled. */
    private fun Fight.assertAllThere(side: Side, where: String) {
        val played = exchange.replies.filterIsInstance<Reply.Played>().filter { it.side == side }.map { it.play }
        val made = exchanged.filter { it.side == side.enemy }.sumOf { it.hits } +
            played.filterIsInstance<Play.AddHits>().sumOf { it.hits }
        val cancelled = played.filterIsInstance<Play.CancelHits>().sumOf { it.hits }
        val there = tally(side).run { barrage + open.total + wasted + answers.values.sumOf { it.hits } }
        assertTrue(there in made - cancelled..made, "$there of $made hits less $cancelled, $where")
    }

    private fun Fight.assertShot(side: Side, where: String) {
        val shot = exchange.replies.filterIsInstance<Reply.Followed>()
            .filter { it.side == side && it.effect == Aftermath.Barrage }.sumOf { it.ships.size }
        val late = joinedSinceTheHits()
        val left = squads(side).filter { it.card.type == Fighter }.flatMap { it.ships }
            .count { it.stands && it.id !in late }
        assertTrue(shot == barrageOn(side) || (shot < barrageOn(side) && left == 0), "a barrage, $where")
    }

    private fun Fight.answer(random: Random, advised: Boolean): FightCommand = when (val due = checkNotNull(step)) {
        is FightStep.Roll -> FightCommand.Roll(moment, due.side, due.roll)

        is FightStep.TakeHits -> FightCommand.Take(moment, due.side, losses(due.side, random, advised))

        is FightStep.Choose -> {
            val ships = generateSequence { choosable().shuffled(random).take(due.ships).map { it.id }.toSet() }
            FightCommand.Choose(moment, due.side, due.effect, ships.first(::acceptsChoice))
        }

        is FightStep.Settle, is FightStep.Window -> error("never waited for")
    }

    /** Any answer that is taken, not the one that is offered. */
    private fun Fight.losses(side: Side, random: Random, advised: Boolean): Losses {
        fun some(ships: List<Ship>, oneIn: Int) = ships.filter { random.nextInt(oneIn) == 0 }.map { it.id }.toSet()
        val able = if (advised) sustainable(side) else damageable(side)
        return generateSequence { Losses(some(able, oneIn = 2), some(standing(side), oneIn = 3)) }.take(60)
            .firstOrNull { accepts(it) && (!advised || advice(it).isEmpty()) } ?: suggestion()
    }

    private fun Fight.randomPlay(random: Random): Play {
        val side = Side.entries.random(random)
        fun some(ships: List<Ship>) = ships.filter { random.nextInt(4) == 0 }.map { it.id }.toSet()
        val rolls = listOf(AntiFighterBarrage, RollType.SpaceCannon, RollType.Ambush, RollType.Combat, RollType.Combat)
        val roll = rolls.random(random)
        return when (random.nextInt(16)) {
            0 -> Play.Bonus(side, random.nextInt(-3, 4), setOf(roll), wholeBattle = random.nextBoolean())
            1 -> Play.Reroll(side, setOf(random.nextInt(6)))
            2 -> Play.ChangeDie(side, random.nextInt(6), if (random.nextBoolean()) 20 else -20)
            3 -> Play.ExtraDie(side, standing(side).randomOrNull(random)?.id ?: 0, roll)
            4 -> Play.CancelHits(side, random.nextInt(1, 4))
            5, 6 -> Play.AddHits(side, random.nextInt(1, 4), random.nextBoolean())
            7, 8 -> Play.DirectHit(side, directHitOn(side).randomOrNull(random)?.ship?.id ?: 0)
            9 -> Play.Destroy(side, some(standing(side)))
            10 -> Play.Add(side, catalog.arrivals(this, side).random(random))
            11 -> Play.Repair(side, some(repairable(side)))
            12 -> Play.Retreat(side, random.nextBoolean())
            13 -> Play.HoldFire(side)
            14 -> Play.FreeRoll(side, random.nextInt(1, 4), random.nextInt(1, 11))
            else -> Play.Remove(side, some(standing(side)))
        }
    }
}
