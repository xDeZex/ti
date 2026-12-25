package orrery.combat

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.RollType
import orrery.catalog.UnitType

/**
 * Die by die: the hits that the dice on the table make are all taken, unless nobody is left to take them, and no unit
 * is lost or damaged but by an answer to a hit or by an ability that follows.
 */
class HitCountTest {
    private val factions = catalog.combatFactions().keys.toList()

    /** Any answer that the battle accepts, not only the one it suggests. */
    private fun anyAnswer(f: Fight, side: Side, r: Random): Losses {
        repeat(40) {
            val sustained = f.sustainable(side).map { it.id }.filter { r.nextBoolean() }.toSet()
            val destroyed = f.squads(side).flatMap { it.ships }.filter { it.stands }.map { it.id }.shuffled(r)
                .take(r.nextInt((f.step as FightStep.TakeHits).hits + 1)).toSet()
            val losses = Losses(sustained, destroyed)
            if (f.accepts(losses)) return losses
        }
        return f.suggestion()
    }

    private fun count(field: Battlefield, battles: Int) {
        val wrong = mutableListOf<String>()
        var seed = 0L
        var done = 0
        while (done < battles) {
            val r = Random(++seed)
            val a = factions[r.nextInt(factions.size)]
            val d = factions[r.nextInt(factions.size)]
            val m = Matchup(field, randomParty(field, Side.Attacker, a, r), randomParty(field, Side.Defender, d, r))
            var f = m.fight(catalog, seed) ?: continue
            done++
            val dealt = mutableMapOf(Side.Attacker to 0, Side.Defender to 0)
            val taken = mutableMapOf(Side.Attacker to 0, Side.Defender to 0)
            val sustains = mutableMapOf(Side.Attacker to 0, Side.Defender to 0)
            val destroys = mutableMapOf(Side.Attacker to 0, Side.Defender to 0)
            var fought = false
            fun per(side: Side) = if (m.party(side).modifiers.any { it.value == "nes" }) 2 else 1
            fun settle(where: String) {
                for (side in Side.entries) {
                    val hit = dealt.getValue(side)
                    val got = taken.getValue(side)
                    val left = f.squads(side).sumOf { it.standing }
                    val short = got < hit && left > 0
                    val over =
                        got > hit &&
                            (got - hit >= per(side) || sustains.getValue(side) == 0 || destroys.getValue(side) > 0)
                    if (short ||
                        over
                    ) {
                        wrong += "seed=$seed $where $side dealt $hit took $got left $left round ${f.round} $m"
                    }
                    dealt[side] = 0
                    taken[side] = 0
                    sustains[side] = 0
                    destroys[side] = 0
                }
            }
            var guard = 0
            while (f.step != null && guard++ < 500) {
                val step = f.step
                val before = f
                if (step is FightStep.Roll) {
                    val first = step.roll != RollType.Combat || step.side == Side.Attacker ||
                        f.salvos.none { it.round == f.round && it.roll == RollType.Combat }
                    if (first) settle("before ${step.roll}")
                }
                f = when (step) {
                    is FightStep.TakeHits -> {
                        val losses = anyAnswer(f, step.side, r)
                        taken[step.side] =
                            taken.getValue(step.side) + losses.destroyed.size + losses.sustained.size * per(step.side)
                        sustains[step.side] = sustains.getValue(step.side) + losses.sustained.size
                        destroys[step.side] = destroys.getValue(step.side) + losses.destroyed.size
                        // The N'orr mech, in ground combat only.
                        val norr =
                            m.party(step.side).faction?.value == "sardakk" && field == Battlefield.Ground && fought
                        if (norr) {
                            val mechs = f.ids(step.side, UnitType.Mech).toSet()
                            val back = losses.sustained.count { it in mechs }
                            dealt[step.side.enemy] = dealt.getValue(step.side.enemy) + back
                        }
                        f.take(losses)
                    }

                    else -> f.next()
                }
                // Dice that have just been rolled.
                for (salvo in f.salvos.drop(before.salvos.size)) {
                    if (salvo.roll == RollType.AntiFighterBarrage) continue
                    val on = salvo.side.enemy
                    var hits = salvo.dice.sumOf { die ->
                        (if (die.face + die.plus >= die.needs) 1 else 0) +
                            (die.critical?.let { if (die.face >= it.natural) it.hits else 0 } ?: 0)
                    }
                    val doubled = salvo.roll != RollType.SpaceCannon &&
                        m.party(salvo.side).modifiers.any { it.value == "x89c4" }
                    if (doubled) hits *= 2
                    if (salvo.roll == RollType.SpaceCannon && m.party(on).modifiers.any { it.value == "mjets" }) {
                        hits = maxOf(hits - 1, 0)
                    }
                    // Hits on a side with nothing in the fight are for nobody.
                    dealt[on] = dealt.getValue(on) + hits
                    if (salvo.roll == RollType.Combat) {
                        fought = true
                        if (salvo.side == Side.Defender) {
                            // Valkyrie Particle Weave, once both have rolled.
                            val both = f.salvos.filter { it.round == salvo.round && it.roll == RollType.Combat }
                            for (s in both) {
                                if (m.party(s.side.enemy).modifiers.any { it.value == "vpw" } && s.hits > 0) {
                                    dealt[s.side] = dealt.getValue(s.side) + 1
                                }
                            }
                        }
                    }
                }
                // No unit changes but by an answer or by what follows from an ability.
                if (step !is FightStep.TakeHits) {
                    for (side in Side.entries) {
                        val was = before.squads(side).flatMap { it.ships }.associate { it.id to it.state }
                        val now = f.squads(side).flatMap { it.ships }.associate { it.id to it.state }
                        val changed = was.keys.filter { was[it] != now[it] }.toSet()
                        val old = before.exchange.replies
                        val told = f.exchange.replies.filterIsInstance<Reply.Followed>().filter { it !in old }
                            .flatMap { it.ships }.toSet()
                        if (!told.containsAll(changed)) {
                            wrong += "seed=$seed $step $side changed $changed told $told $m"
                        }
                    }
                }
            }
            settle("at the end")
        }
        assertEquals(0, wrong.size, wrong.take(5).joinToString("\n"))
    }

    @Test fun `ground hits die by die`() = count(Battlefield.Ground, 400)

    @Test fun `space hits die by die`() = count(Battlefield.Space, 400)
}
