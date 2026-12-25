package orrery.combat

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import orrery.catalog.RollType

/** Random invasions with damaged units and random late plays: no exception, no dead end, and every save reads back. */
class GroundRandomPlayTest {
    private fun late(party: Party, r: Random) = party.copy(damaged = party.counts.mapValues { r.nextInt(it.value + 1) })

    private fun subset(ids: List<Int>, r: Random): Set<Int> =
        ids.shuffled(r).take(1 + r.nextInt(maxOf(ids.size, 1))).toSet()

    private fun plays(f: Fight, r: Random): Play? {
        val on = Side.entries[r.nextInt(2)]
        val roll = RollType.entries[r.nextInt(RollType.entries.size)]
        val all = listOf<() -> Play?>(
            { Play.Bonus(on, listOf(-2, -1, 1, 2)[r.nextInt(4)], setOf(roll), wholeBattle = r.nextBoolean()) },
            {
                f.squads(on).map {
                    it.card.type
                }.randomOrNull(r)?.let { Play.Bonus(on, 1, setOf(RollType.Combat), Rollers.OfType(it)) }
            },
            { f.standing(on).randomOrNull(r)?.let { Play.Bonus(on, 1, setOf(roll), Rollers.One(it.id)) } },
            {
                f.changeable(on)?.dice?.indices?.toList()?.takeIf {
                    it.isNotEmpty()
                }?.let { Play.Reroll(on, subset(it, r)) }
            },
            { f.changeable(on)?.dice?.indices?.toList()?.randomOrNull(r)?.let { Play.ChangeDie(on, it, 1) } },
            { f.extraDieFor(on, roll).randomOrNull(r)?.let { Play.ExtraDie(on, it.id, roll) } },
            { Play.CancelHits(on, 1 + r.nextInt(3)) },
            { Play.AddHits(on, 1 + r.nextInt(3), r.nextBoolean()) },
            { f.directHitOn(on).randomOrNull(r)?.let { Play.DirectHit(on, it.ship.id) } },
            { f.standing(on).map { it.id }.takeIf { it.isNotEmpty() }?.let { Play.Destroy(on, subset(it, r)) } },
            { f.standing(on).map { it.id }.takeIf { it.isNotEmpty() }?.let { Play.Remove(on, subset(it, r)) } },
            { f.damageable(on).map { it.id }.takeIf { it.isNotEmpty() }?.let { Play.Damage(on, subset(it, r)) } },
            { f.repairable(on).map { it.id }.takeIf { it.isNotEmpty() }?.let { Play.Repair(on, subset(it, r)) } },
            { catalog.arrivals(f, on).randomOrNull(r)?.let { Play.Add(on, it, 1 + r.nextInt(2)) } },
            { Play.Retreat(on, r.nextBoolean()) },
            { Play.HoldFire(on) },
            { Play.FreeRoll(on, 2, 6) },
            { if (r.nextInt(8) == 0) Play.Draw(on) else null },
        )
        return all[r.nextInt(all.size)]()?.takeIf { f.fits(it) }
    }

    private fun randomLosses(f: Fight, r: Random): Losses? {
        val due = f.step as FightStep.TakeHits
        repeat(30) {
            val sustained = f.damageable(due.side).map { it.id }.shuffled(r).take(r.nextInt(due.hits + 1)).toSet()
            val destroyed = f.standing(due.side).map { it.id }.shuffled(r).take(r.nextInt(due.hits + 1)).toSet()
            val losses = Losses(sustained, destroyed)
            if (f.accepts(losses)) return losses
        }
        return null
    }

    private fun broken(f: Fight): String? {
        for (side in Side.entries) {
            val units = f.squads(side) + f.cargo(side) + f.guns[side].orEmpty()
            val ids = units.flatMap { it.ships }.map { it.id }
            if (ids.size != ids.toSet().size) return "$side ids twice"
            if (f.field == Battlefield.Ground &&
                f.squads(side).any { !it.card.isGroundForce }
            ) {
                return "$side non ground force fights"
            }
            if (f.field == Battlefield.Space && f.squads(side).any { !it.card.isShip }) return "$side non ship fights"
            if (f.field == Battlefield.Ground &&
                f.cargo(side).any { s -> s.ships.isNotEmpty() }
            ) {
                return "$side cargo on ground"
            }
        }
        val step = f.step
        if (f.ending == null) {
            if (step !is FightStep.Roll && step !is FightStep.TakeHits &&
                step !is FightStep.Choose
            ) {
                return "waits for $step"
            }
        } else if (step != null && step !is FightStep.Choose) {
            return "over ${f.ending}, waits for $step"
        }
        if (step is FightStep.TakeHits) {
            if (step.hits <= 0 || step.nonFighter > step.hits || step.nonFighter < 0) return "bad hits $step"
            if (step.hits >
                f.squads(step.side).sumOf { it.standing + it.ships.count { s -> s.state == ShipState.Whole } * 2 }
            ) {
                return "more hits than room $step"
            }
            if (!f.accepts(f.suggestion())) return "suggestion not accepted $step ${f.suggestion()}"
        }
        if (step is FightStep.Choose &&
            !f.acceptsChoice(f.suggestedChoice())
        ) {
            return "suggested choice not accepted $step"
        }
        return null
    }

    private fun drive(seed: Long): String? {
        val r = Random(seed)
        val a = allFactions[r.nextInt(allFactions.size)]
        val d = allFactions[r.nextInt(allFactions.size)]
        val matchup =
            Matchup(
                Battlefield.Ground,
                late(randomParty(Battlefield.Ground, Side.Attacker, a, r), r),
                late(randomParty(Battlefield.Ground, Side.Defender, d, r), r),
            )
        val trail = mutableListOf<String>()
        fun describe(why: String) = "seed=$seed: $why\n  $matchup\n  ${trail.takeLast(8)}"
        return try {
            var f = matchup.fight(catalog, seed) ?: return null
            var n = 0
            var played = 0
            var dealtCheck: String? = null
            broken(f)?.let { return describe(it) }
            while (f.step != null || (played < 6 && r.nextInt(3) == 0 && f.canPlay)) {
                if (n++ > 600) return describe("never ends, round ${f.round} step ${f.step}")
                var command: FightCommand? = null
                if (played < 25 && (f.step == null || r.nextInt(3) == 0)) {
                    for (t in 1..20) {
                        val p = plays(f, r) ?: continue
                        command = FightCommand.Play(f.moment, Side.entries[r.nextInt(2)], p)
                        played++
                        break
                    }
                }
                if (command == null) {
                    val step = f.step
                    command = when (step) {
                        null -> break

                        is FightStep.Roll -> if (r.nextInt(8) == 0 && f.fits(Play.HoldFire(step.side))) {
                            FightCommand.Play(f.moment, step.side, Play.HoldFire(step.side))
                        } else {
                            FightCommand.Roll(f.moment, step.side, step.roll)
                        }

                        is FightStep.TakeHits -> FightCommand.Take(
                            f.moment,
                            step.side,
                            (if (r.nextBoolean()) randomLosses(f, r) else null) ?: f.suggestion(),
                        )

                        is FightStep.Choose -> FightCommand.Choose(
                            f.moment,
                            step.side,
                            step.effect,
                            f.suggestedChoice(),
                        )

                        else -> return describe("waits for $step")
                    }
                    if (r.nextInt(10) == 0 && f.canAnnounce) {
                        val s = Side.entries[r.nextInt(2)]
                        command = FightCommand.Announce(f.moment, s, true)
                    }
                }
                trail += "step=${f.step} cmd=$command"
                val next = f.perform(command)
                if (next == f && command !is FightCommand.Announce) return describe("nothing happens")
                f = next
                broken(f)?.let { return describe(it) }
                if (n % 17 == 0 &&
                    f != Json.decodeFromString<Fight>(Json.encodeToString(f))
                ) {
                    return describe("save differs")
                }
            }
            dealtCheck
        } catch (e: Throwable) {
            describe("threw $e at ${e.stackTrace.filter { it.className.startsWith("orrery") }.take(6).joinToString()}")
        }
    }

    @Test
    fun `ground battles with late plays stay sound`() {
        val bad = (1L..BATTLES).mapNotNull(::drive)
        assertEquals(0, bad.size, bad.take(4).joinToString("\n"))
    }

    private companion object {
        const val BATTLES = 1500L
    }
}
