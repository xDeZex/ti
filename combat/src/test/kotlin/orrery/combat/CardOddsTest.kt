package orrery.combat

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Mech
import orrery.catalog.UnitType.Pds
import orrery.catalog.UnitType.WarSun

private const val MATCHUPS = 20
private const val PAIRS = 25
private const val SEEDS = 300

/** Cards, odds and battle say the same: each offered card counts, and random mixes of them play out as computed. */
class CardOddsTest {
    private fun shares(m: Matchup, trials: Int): Triple<Double, Double, Double> {
        var w = 0
        var dr = 0
        var l = 0
        for (s in 1L..trials) {
            val start = checkNotNull(m.fight(catalog, s))
            val end = start.playOut()
            // The odds give the planet to a defender of structures alone; ground forces that both die are a draw.
            val isHeld = start.squads(Side.Defender).isEmpty() &&
                end.guns[Side.Defender].orEmpty().any { squad -> squad.ships.any { it.stands } }
            when (end.ending) {
                Ending.Won(Side.Attacker), Ending.NoCombat(Side.Attacker) -> w++
                Ending.Won(Side.Defender), Ending.NoCombat(Side.Defender) -> l++
                Ending.BothGone -> dr++
                Ending.NoCombat(null) -> if (isHeld) l++ else dr++
                else -> {}
            }
        }
        return Triple(w.toDouble() / trials, dr.toDouble() / trials, l.toDouble() / trials)
    }

    private fun agreement(field: Battlefield, n: Int) {
        val bad = mutableListOf<String>()
        var seed = 0L
        var done = 0
        while (done < n) {
            val r = Random(++seed)
            val a = allFactions[r.nextInt(allFactions.size)]
            val d = allFactions[r.nextInt(allFactions.size)]
            fun small(p: Party) = p.copy(counts = p.counts.mapValues { minOf(it.value, 2) }, bonus = 0, reroll = false)
            val m =
                Matchup(
                    field,
                    small(randomParty(field, Side.Attacker, a, r)),
                    small(randomParty(field, Side.Defender, d, r)),
                )
            try {
                val odds = m.odds(catalog) ?: continue
                if (m.fight(catalog, 1) == null) {
                    // Disable can leave nothing to roll: no battle, and the odds must then be certain.
                    if (m.fight(catalog, 1) == null) {
                        if (maxOf(odds.win, odds.lose) < 1 - 1e-9) bad += "seed=$seed odds but no battle $m"
                        continue
                    }
                    done++
                    continue
                }
                done++
                fun off(t: Triple<Double, Double, Double>, tol: Double) =
                    abs(t.first - odds.win) > tol || abs(t.second - odds.draw) > tol || abs(t.third - odds.lose) > tol
                if (off(shares(m, 600), 0.07)) {
                    val t = shares(m, 20000)
                    if (off(t, 0.015)) {
                        bad +=
                            "seed=$seed played $t odds ${odds.win} ${odds.draw} ${odds.lose} undecided ${odds.undecided} exact ${odds.exact}\n  $m"
                    }
                }
            } catch (e: Throwable) {
                bad +=
                    "seed=$seed threw $e ${e.stackTrace.filter {
                        it.className.startsWith("orrery")
                    }.take(5).joinToString()}\n  $m"
                done++
            }
        }
        assertEquals(0, bad.size, "${bad.size}\n" + bad.take(5).joinToString("\n"))
    }

    @Test
    fun `space odds as played`() = agreement(Battlefield.Space, MATCHUPS)

    @Test
    fun `ground odds as played`() = agreement(Battlefield.Ground, MATCHUPS)

    private val setups = listOf(
        mapOf(Infantry to 3, Mech to 1, Dreadnought to 1) to mapOf(Infantry to 3, Mech to 1, Pds to 2),
        mapOf(Infantry to 2, Mech to 2, WarSun to 1) to mapOf(Infantry to 4, Mech to 1, Pds to 1),
        mapOf(Infantry to 2, Mech to 2, Dreadnought to 2) to mapOf(Infantry to 2, Mech to 2),
    )

    @Test
    fun `odds agree with play for pairs of cards`() {
        val factions = catalog.combatFactions().keys.filterNotNull()
        val pairs = linkedMapOf<String, Triple<Side, FactionId, Set<CombatModifierId>>>()
        for (side in Side.entries) {
            for (faction in factions) {
                val cards = catalog.choices(Battlefield.Ground, side, faction)
                for (i in cards.indices) {
                    for (j in i + 1 until cards.size) {
                        val both = setOf(cards[i].id, cards[j].id)
                        pairs.getOrPut("$side ${both.map { it.value }.sorted()}") { Triple(side, faction, both) }
                    }
                }
            }
        }
        val wrong = mutableListOf<String>()
        for ((name, pair) in pairs.entries.shuffled(Random(1)).take(PAIRS)) {
            val (side, faction, cards) = pair
            listOf(name.length % setups.size).forEach { n ->
                val (att, def) = setups[n]
                // The N'orr as the enemy of the third, which some texts name.
                val enemy = FactionId(if (n == 2 && faction.value != "sardakk") "sardakk" else "hacan")
                val own = Party(faction, if (side == Side.Attacker) att else def, modifiers = cards)
                val other = Party(enemy, if (side == Side.Attacker) def else att)
                val m = Matchup(
                    Battlefield.Ground,
                    if (side ==
                        Side.Attacker
                    ) {
                        own
                    } else {
                        other
                    },
                    if (side == Side.Attacker) other else own,
                )
                val odds = m.odds(catalog) ?: return@forEach
                if (m.fight(catalog, 1) == null) return@forEach
                fun off(trials: Int, tolerance: Double): String? {
                    var win = 0
                    var draw = 0
                    var lose = 0
                    for (seed in 1L..trials) {
                        when (val e = m.fight(catalog, seed)!!.playOut().ending) {
                            is Ending.Won -> if (e.side == Side.Attacker) win++ else lose++

                            is Ending.NoCombat -> when (e.standing) {
                                Side.Attacker -> win++
                                Side.Defender -> lose++
                                null -> draw++
                            }

                            Ending.BothGone -> draw++

                            else -> {}
                        }
                    }
                    val w = win.toDouble() / trials
                    val d = draw.toDouble() / trials
                    val l = lose.toDouble() / trials
                    val differs =
                        abs(w - odds.win) > tolerance || abs(d - odds.draw) > tolerance ||
                            abs(l - odds.lose) > tolerance
                    return if (differs) "played $w $d $l odds ${odds.win} ${odds.draw} ${odds.lose}" else null
                }
                if (off(600, 0.07) != null) off(20000, 0.015)?.let { wrong += "$name setup $n ${faction.value}: $it" }
            }
        }
        assertEquals(0, wrong.size, wrong.take(5).joinToString("\n"))
    }

    // Every offered card does something

    /** For one of the factions it is offered to. The Corsair is left out: it changes what is carried, not the odds. */
    @Test
    fun `every offered card changes something`() {
        val offered = Battlefield.entries.flatMap { field ->
            Side.entries.flatMap { side ->
                allFactions.flatMap { faction ->
                    catalog.choices(field, side, faction).map { Triple(field, side, it.id) to faction }
                }
            }
        }.groupBy({ it.first }, { it.second })
        val idle = offered.filterKeys { it.third.value != "mentakbt" }.filter { (key, factions) ->
            val (field, side, card) = key
            (1..SEEDS).none { seed ->
                val r = Random(seed)
                val faction = factions[seed % factions.size]
                val drawn = allFactions[r.nextInt(allFactions.size)]
                val enemy = if (seed % 5 == 0) FactionId("sardakk") else drawn
                fun base(s: Side, f: FactionId?) =
                    randomParty(field, s, f, r).copy(modifiers = emptySet(), bonus = 0, reroll = false)
                val own = base(side, faction)
                val other = base(side.enemy, enemy)
                val without = Matchup(
                    field,
                    attacker = if (side == Side.Attacker) own else other,
                    defender = if (side == Side.Attacker) other else own,
                )
                val x = without.odds(catalog)
                val y = without.with(side, own.copy(modifiers = setOf(card))).odds(catalog)
                x != null && y != null && (abs(x.win - y.win) > 1e-9 || abs(x.lose - y.lose) > 1e-9)
            }
        }
        assertEquals(emptySet(), idle.keys)
    }
}
