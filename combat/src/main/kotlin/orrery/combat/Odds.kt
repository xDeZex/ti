package orrery.combat

import kotlin.random.Random
import orrery.catalog.UnitProfile

/** How a combat ends. The four chances add up to 1. */
data class Odds(
    /** Only the attacker has units left. */
    val win: Double,
    /** Nobody has units left. */
    val draw: Double,
    /** Only the defender has units left, or on the ground never had any but structures and keeps the planet. */
    val lose: Double,
    /** Both still stand: the rounds ran out, or neither side can hit. */
    val undecided: Double,
    /** Units left on average, over all endings. */
    val attackersLeft: Map<UnitProfile, Double>,
    val defendersLeft: Map<UnitProfile, Double>,
    /** False when the fleets were too large to follow every outcome, so [TRIALS] combats were played instead. */
    val exact: Boolean,
)

/** Most outcomes the exact calculation follows before it gives up. */
const val EXACT_LIMIT = 3_000_000
const val TRIALS = 40_000

/** [rounds] stops the combat after that many. Equal arguments give equal odds, also when simulated. */
fun odds(
    field: Battlefield,
    attacker: Force,
    defender: Force,
    rounds: Int? = null,
    exactLimit: Int = EXACT_LIMIT,
    random: Random = Random(seed = 4),
): Odds {
    val battle = battle(field, attacker, defender)
    val exact = battle.exactEndings(rounds, exactLimit)
    val endings = exact ?: battle.simulatedEndings(rounds, TRIALS, random)

    fun chance(attackerStands: Boolean, defenderStands: Boolean) = endings.entries.sumOf { (standing, chance) ->
        val fits = battle.attacker.isEmpty(standing.attacker) != attackerStands &&
            battle.defender.isEmpty(standing.defender) != defenderStands
        if (fits) chance else 0.0
    }

    fun left(corps: Corps, state: (Standing) -> Int): Map<UnitProfile, Double> =
        corps.groups.withIndex().associate { (group, it) ->
            it.card to endings.entries.sumOf { (standing, chance) ->
                chance * corps.count(state(standing), group)
            }
        }

    return Odds(
        win = chance(attackerStands = true, defenderStands = false),
        draw = chance(attackerStands = false, defenderStands = false),
        lose = chance(attackerStands = false, defenderStands = true),
        undecided = chance(attackerStands = true, defenderStands = true),
        attackersLeft = left(battle.attacker) { it.attacker },
        defendersLeft = left(battle.defender) { it.defender },
        exact = exact != null,
    )
}
